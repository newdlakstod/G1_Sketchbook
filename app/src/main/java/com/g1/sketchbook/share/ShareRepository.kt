package com.g1.sketchbook.share

import com.g1.sketchbook.data.await
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.random.Random

/**
 * Real-time "draw together" sessions on Firebase Realtime Database (free tier, no Storage).
 *
 * Layout:
 * ```
 * shareSessions/{CODE}/
 *   host: uid
 *   createdAt: ts
 *   bookName: string      — host가 정한 스케치북 이름. 참여하는 쪽 카드 이름으로 쓴다(옛 세션엔 없음).
 *   teacherMode: bool     — host-only 토글("선생님모드"). true면 host의 현재 페이지 스냅샷을
 *                           다른 참가자들이 자기 캔버스 위에 50% 투명도 가이드로 겹쳐 본다.
 *   slots/{uid}/  { name, role, currentPage, snapshots/{pageIndex}(base64), updatedAt,
 *                 online }   — 지금 이 화면을 열어 두었는지. 옛 버전 앱은 안 쓰므로 없을 수 있다.
 * ```
 * Each participant keeps their own canvas; we sync a downscaled Base64 snapshot per page whenever
 * that page changes (stroke end or page switch), keyed by page index — so others can browse any of
 * a participant's [com.g1.sketchbook.sketchbook.MAX_PAGES] pages, not just whichever one they're
 * currently on. `currentPage` says which one is "live" (drives the default view). Max [MAX_SLOTS]
 * participants.
 */
class ShareRepository {

    private val root = FirebaseDatabase.getInstance().reference.child("shareSessions")

    /** One participant's latest state within a session. */
    data class Slot(
        val uid: String,
        val name: String,
        val role: String,
        val currentPage: Int,          // page they're actively drawing right now (the "live" view)
        val snapshots: Map<Int, String>, // pageIndex -> Base64 JPEG, only pages they've pushed so far
        val updatedAt: Long,
        /** true=접속 중, false=나감, null=모름(접속 상태를 안 남기는 옛 버전 앱). */
        val online: Boolean? = null,
    )

    data class SessionState(
        val exists: Boolean,
        val slots: List<Slot>,
        val host: String? = null,
        val teacherMode: Boolean = false,
    )

    /** Creates a fresh session with the caller as host, returning the invite code. */
    suspend fun createSession(uid: String, name: String, bookName: String): String {
        val code = reserveCode()
        val node = root.child(code)
        node.child("host").setValue(uid).await()
        node.child("createdAt").setValue(ServerValue.TIMESTAMP).await()
        writeSlot(code, uid, name, role = "host")
        setBookName(code, bookName)
        return code
    }

    /** host만 부른다. 이름은 부가 정보라 저장에 실패해도 세션 만들기·그리기를 막지 않는다(결과를 안 기다림). */
    fun setBookName(code: String, bookName: String) {
        if (bookName.isNotBlank()) root.child(code).child("bookName").setValue(bookName)
    }

    /** Joins an existing session as guest, returning the host's book name (null for sessions made before
     *  names were stored). Fails if it doesn't exist or is already full. */
    suspend fun joinSession(code: String, uid: String, name: String): Result<String?> {
        val normalized = code.trim().uppercase()
        val snap = root.child(normalized).get().await()
        if (!snap.exists()) return Result.failure(IllegalStateException("세션을 찾을 수 없어요. 코드를 확인해 주세요."))
        val slots = snap.child("slots")
        val already = slots.hasChild(uid)
        if (!already && slots.childrenCount >= MAX_SLOTS) return Result.failure(IllegalStateException("세션 정원(${MAX_SLOTS}명)이 가득 찼어요."))
        writeSlot(normalized, uid, name, role = "guest")
        return Result.success(snap.child("bookName").getValue(String::class.java)?.takeIf { it.isNotBlank() })
    }

    /** Pushes the caller's latest canvas snapshot for [page] (fire-and-forget) — also marks [page]
     *  as their current/"live" page so viewers who haven't pinned a specific page see this one. */
    fun pushSnapshot(code: String, uid: String, page: Int, base64: String) {
        val slot = root.child(code).child("slots").child(uid)
        slot.updateChildren(mapOf(
            "currentPage" to page,
            "snapshots/$page" to base64,
            "updatedAt" to ServerValue.TIMESTAMP,
        ))
    }

    /** 페이지 순서를 바꾼 뒤 내가 올려 둔 그림들도 같은 순서로 옮긴다. [snapshots]는 옮긴 뒤의 모습이고,
     *  그림이 없는 자리는 지운다. 한 번에 써서 상대가 중간 상태를 보지 않게 한다. */
    fun reorderSnapshots(code: String, uid: String, snapshots: Map<Int, String>, pageCount: Int, currentPage: Int) {
        val slot = root.child(code).child("slots").child(uid)
        val updates = mutableMapOf<String, Any?>("currentPage" to currentPage, "updatedAt" to ServerValue.TIMESTAMP)
        for (i in 0 until pageCount) updates["snapshots/$i"] = snapshots[i]
        slot.updateChildren(updates)
    }

    /** 공유 화면을 보고 있는 동안 접속 중으로 표시한다. 돌려준 함수를 부르면 나간 것으로 바뀐다.
     *  앱이 꺼지거나 인터넷이 끊겨도 서버가 대신 나감으로 바꾸도록 예약해 둔다. */
    fun trackPresence(code: String, uid: String): () -> Unit {
        val online = root.child(code).child("slots").child(uid).child("online")
        val connected = FirebaseDatabase.getInstance().getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // 다시 연결될 때마다 예약이 사라지므로 매번 새로 건다.
                if (snapshot.getValue(Boolean::class.java) == true) {
                    online.onDisconnect().setValue(false)
                    online.setValue(true)
                }
            }
            override fun onCancelled(error: DatabaseError) { /* 접속 표시만 안 될 뿐 그리기에는 지장 없다 */ }
        }
        connected.addValueEventListener(listener)
        return {
            connected.removeEventListener(listener)
            online.onDisconnect().cancel()
            online.setValue(false)
        }
    }

    /** host만 부르는 게 맞다(다른 화면에서 role을 미리 확인해서 버튼 자체를 host에게만 보여줌) —
     *  여기선 그 권한을 다시 검사하지 않는다(다른 write들과 같은 신뢰 수준). */
    fun setTeacherMode(code: String, enabled: Boolean) {
        root.child(code).child("teacherMode").setValue(enabled)
    }

    /** host가 게스트에게 호스트 권한을 넘긴다(2026-08-30 요청) — host만 부르는 게 맞다(다른 write들과
     *  같은 신뢰 수준, [setTeacherMode]와 동일). session의 host 필드와 두 슬롯의 role을 한 번에
     *  갱신해서 중간 상태(둘 다 host, 또는 둘 다 guest)가 관측되지 않게 한다. */
    fun transferHost(code: String, fromUid: String, toUid: String) {
        root.child(code).updateChildren(mapOf(
            "host" to toUid,
            "slots/$fromUid/role" to "guest",
            "slots/$toUid/role" to "host",
        ))
    }

    /** Emits the session's participants whenever anything changes. */
    fun observeSession(code: String): Flow<SessionState> = callbackFlow {
        val ref = root.child(code)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val slots = snapshot.child("slots").children.mapNotNull { c ->
                    val uid = c.key ?: return@mapNotNull null
                    val snapshots = c.child("snapshots").children.mapNotNull { sc ->
                        val pageIndex = sc.key?.toIntOrNull() ?: return@mapNotNull null
                        val b64 = sc.getValue(String::class.java) ?: return@mapNotNull null
                        pageIndex to b64
                    }.toMap()
                    Slot(
                        uid = uid,
                        name = c.child("name").getValue(String::class.java) ?: "친구",
                        role = c.child("role").getValue(String::class.java) ?: "guest",
                        currentPage = c.child("currentPage").getValue(Int::class.java) ?: 0,
                        snapshots = snapshots,
                        updatedAt = c.child("updatedAt").getValue(Long::class.java) ?: 0L,
                        online = c.child("online").getValue(Boolean::class.java),
                    )
                }
                trySend(SessionState(
                    exists = snapshot.exists(),
                    slots = slots,
                    host = snapshot.child("host").getValue(String::class.java),
                    teacherMode = snapshot.child("teacherMode").getValue(Boolean::class.java) ?: false,
                ))
            }
            override fun onCancelled(error: DatabaseError) { /* keep last state */ }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    private suspend fun writeSlot(code: String, uid: String, name: String, role: String) {
        root.child(code).child("slots").child(uid).updateChildren(
            mapOf("name" to name, "role" to role, "updatedAt" to ServerValue.TIMESTAMP)
        ).await()
    }

    /** Finds an unused 6-char code (skips look-alike characters). */
    private suspend fun reserveCode(): String {
        repeat(8) {
            val code = (1..6).map { ALPHABET.random() }.joinToString("")
            if (!root.child(code).get().await().exists()) return code
        }
        // Extremely unlikely fallback: append randomness.
        return (1..6).map { ALPHABET.random() }.joinToString("") + Random.nextInt(10)
    }

    companion object {
        private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val MAX_SLOTS = 4
    }
}

/** 페이지 순서를 바꾼 뒤의 그림들. [order]\[새 위치\] = 그 자리에 온 예전 페이지 번호. */
internal fun <T> movedPages(old: Map<Int, T>, order: List<Int>): Map<Int, T> =
    order.mapIndexedNotNull { new, from -> old[from]?.let { new to it } }.toMap()

/** 상대 칸 오른쪽 아래 표시. 지금 접속 중일 때만 LIVE, 나갔으면 나감, 모르면 페이지 번호만. */
internal fun pageBadgeText(page: Int, pinned: Boolean, online: Boolean?): String = "${page + 1}p" + when {
    online == false -> " · 나감"
    online == true && !pinned -> " · LIVE"
    else -> ""
}
