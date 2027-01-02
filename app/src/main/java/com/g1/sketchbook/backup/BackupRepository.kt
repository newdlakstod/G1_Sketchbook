package com.g1.sketchbook.backup

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.g1.sketchbook.data.PageLayers
import com.g1.sketchbook.data.layerText
import com.g1.sketchbook.data.readLayerText
import com.g1.sketchbook.data.readTurn
import com.g1.sketchbook.data.turnMark
import com.g1.sketchbook.data.await
import com.g1.sketchbook.sketchbook.MAX_PAGES
import com.g1.sketchbook.sketchbook.Sketchbook
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Google-account backup: personal sketchbooks, diary, and settings synced across a user's devices
 * via Firebase Realtime Database (base64-encoded JPEGs — no Firebase Storage, see
 * docs/superpowers/specs/2026-08-24-google-account-backup-sync-design.md for why). Shared
 * sketchbooks are NOT covered here — those already sync live via ShareRepository.
 */
class BackupRepository {
    data class RemoteImage(val updatedAt: Long, val bmp: Bitmap, val turn: Int?, val layers: PageLayers? = null)

    private val root by lazy { FirebaseDatabase.getInstance().reference.child("backups") }

    /** [preserveAlpha]는 스케치북 페이지·다이어리 합성본에 사용 — exportContent()로 만든 페이지는 종이 없이 필기만
     *  투명 배경으로 저장되는데, JPEG은 알파 채널이 없어 투명한 곳이 검은색으로 눌러 붙는다(태블릿↔폰
     *  전환 시 배경이 검게 보이던 원인). 다이어리 합성본도 구버전 데이터에 투명 픽셀이 남을 수 있어
     *  PNG로 보존한다. 표지·아바타는 불투명 JPEG로 용량을 아낀다. */
    private fun encode(bmp: Bitmap, maxSide: Int = 1800, quality: Int = 90, preserveAlpha: Boolean = false, turn: Int? = 0): String {
        val s = min(1f, maxSide.toFloat() / max(bmp.width, bmp.height))
        val scaled = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true) else bmp
        val out = ByteArrayOutputStream()
        if (preserveAlpha) scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        else scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        out.write(turnMark(turn))
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** 그림은 앱 전체에서 한 장씩만 올리고 서버가 받을 때까지 기다린다. 한 장이 글자로 수 MB라서 기다리지 않고 이어 보내면 아직 못 보낸
     *  것이 메모리에 쌓여 앱이 꺼진다. 연결이 끊겨 앞의 것이 아직 남아 있으면 이번 것은 건너뛴다. 이 기기의 저장 시각이 더 최신이므로
     *  다음 동기화 때 올라간다. 서버가 받았으면 true. 화면 스레드에서 부르지 않는다. */
    private fun sendImage(ref: DatabaseReference, payload: () -> Map<String, Any?>): Boolean =
        synchronized(imageLine) {
            if (unsent?.isComplete == false) return false
            // 그림을 글자로 바꾸다 메모리가 모자라도 앱이 꺼지지 않게 한다. 다음 동기화 때 다시 올린다.
            val body = try { payload() } catch (e: OutOfMemoryError) { Log.w("Backup", "picture too large for memory", e); return false }
            val task = ref.setValue(body)
            unsent = task
            runCatching { Tasks.await(task, 60, TimeUnit.SECONDS) }
                .onFailure { Log.w("Backup", "upload failed", it); uploadError = it.cause ?: it }.isSuccess
        }

    /** 올린 그림 끝에 적힌 그린 방향. */
    fun imageTurn(base64: String): Int? = readTurn(Base64.decode(base64, Base64.NO_WRAP))

    fun decodeImage(base64: String): Bitmap? = runCatching {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()

    fun pushSketchbookMeta(uid: String, book: Sketchbook) {
        root.child(uid).child("sketchbooks").child(book.id).child("meta").setValue(
            mapOf(
                "name" to book.name, "sizeKey" to book.sizeKey, "bgKey" to book.bgKey,
                "createdAt" to book.createdAt, "pageCount" to book.pageCount, "fav" to book.fav,
                "coverColor" to (book.coverColor ?: Long.MIN_VALUE), "updatedAt" to book.updatedAt,
            ),
        )
    }

    fun pushSketchbookCover(uid: String, bookId: String, bmp: Bitmap, updatedAt: Long): Boolean =
        sendImage(root.child(uid).child("sketchbooks").child(bookId).child("cover")) { mapOf("updatedAt" to updatedAt, "image" to encode(bmp)) }

    /** Marks the cover removed instead of deleting the node — same reason [deleteSketchbook] leaves a
     *  tombstone: a hard remove is indistinguishable from "never had a cover" on another device's
     *  next pull, which would push its own stale cover back and resurrect it. */
    fun deleteSketchbookCover(uid: String, bookId: String, updatedAt: Long) {
        root.child(uid).child("sketchbooks").child(bookId).child("cover")
            .setValue(mapOf("removed" to true, "updatedAt" to updatedAt))
    }

    fun pushSketchbookPage(uid: String, bookId: String, index: Int, bmp: Bitmap, turn: Int?, updatedAt: Long, layers: PageLayers?): Boolean =
        sendImage(root.child(uid).child("sketchbooks").child(bookId).child("pages").child(index.toString())) {
            // 레이어를 모르는 예전 앱은 합친 그림(image)만 읽는다. 그 앱이 고쳐 올리면 layers가 없어져 여기서도 한 장으로 바뀐다.
            val image = encode(bmp, preserveAlpha = true, turn = turn)
            mapOf("updatedAt" to updatedAt, "image" to image, "layers" to encodeLayers(layers, MAX_PAGE_TEXT - image.length))
        }

    /** 레이어별 그림을 한 장씩 읽어 글자로 바꾼다. 하나라도 못 읽으면 합친 그림만 올린다.
     *  한 번에 보낼 수 있는 크기(16MB)를 넘으면 그 쪽은 영영 백업되지 않으므로, [room]글자를 넘을 때도 합친 그림만 올린다. */
    private fun encodeLayers(layers: PageLayers?, room: Int): Map<String, String>? {
        if (layers == null) return null
        val out = mutableMapOf("info" to layerText(layers.infos, layers.active))
        var left = room
        for (l in layers.infos) {
            val bmp = layers.picture(l.id) ?: return null
            val text = encode(bmp, preserveAlpha = true); bmp.recycle()
            left -= text.length
            if (left < 0) return null
            out["p${l.id}"] = text
        }
        return out
    }
    private fun readLayers(s: DataSnapshot): PageLayers? {
        val (infos, active) = s.child("info").getValue(String::class.java)?.let { readLayerText(it) } ?: return null
        return PageLayers(infos, active) { id -> s.child("p$id").getValue(String::class.java)?.let { decodeImage(it) } }.loaded()
    }

    /** No tombstone needed here (unlike [deleteSketchbookCover]): the only caller is a page reorder,
     *  which immediately re-pushes the full new page set from the same device in the same operation —
     *  there's no window for another device to see a bare absence and misread it. */
    fun deleteSketchbookPage(uid: String, bookId: String, index: Int) {
        root.child(uid).child("sketchbooks").child(bookId).child("pages").child(index.toString()).removeValue()
    }

    /** Tombstones the book instead of removing the node outright — a hard remove would look like
     *  "never existed" to another device's next pull, which would resurrect it as a brand-new push. */
    fun deleteSketchbook(uid: String, bookId: String) {
        root.child(uid).child("sketchbooks").child(bookId)
            .setValue(mapOf("deleted" to true, "updatedAt" to ServerValue.TIMESTAMP))
    }

    /** 공유 스케치북 참여 사실을 계정에 기록 — 그림 데이터는 안 실음(ShareRepository가 이미 실시간
     *  공유). 다른 기기의 다음 동기화가 이 [code]로 로컬 카드를 자동으로 만들어 볼 수 있게 해준다. */
    fun pushSharedBookRef(uid: String, code: String, name: String, sizeKey: String, bgKey: String, createdAt: Long) {
        root.child(uid).child("sharedBooks").child(code)
            .setValue(mapOf("name" to name, "sizeKey" to sizeKey, "bgKey" to bgKey, "createdAt" to createdAt, "deleted" to false))
    }

    /** 툼스톤 — 하드 삭제하면 "원래 없었음"과 구분이 안 돼서 다른 기기가 되살린다(다른 delete* 함수와 동일 이유). */
    fun deleteSharedBookRef(uid: String, code: String) {
        root.child(uid).child("sharedBooks").child(code).setValue(mapOf("deleted" to true))
    }

    fun pushColorLibrary(uid: String, library: RemoteColorLibrary) {
        root.child(uid).child("colorLibraries").child(library.id).setValue(
            mapOf("name" to library.name, "colors" to library.colors, "updatedAt" to library.updatedAt, "deleted" to false),
        )
    }

    /** 툼스톤 — 하드 삭제하면 다른 기기가 "원래 없었음"으로 잘못 읽고 되살린다([deleteSharedBookRef]와 동일 이유). */
    fun deleteColorLibrary(uid: String, id: String, updatedAt: Long) {
        root.child(uid).child("colorLibraries").child(id).setValue(mapOf("deleted" to true, "updatedAt" to updatedAt))
    }

    /** [contentBmp] is the separate stroke-only layer ([DiaryRepository.loadContent]) — null for a
     *  diary day that predates that feature (or hasn't been redrawn since), same as the local file
     *  possibly not existing. Pushed with [preserveAlpha]=true (like sketchbook pages) since it's a
     *  transparent PNG, not the opaque composite. */
    fun pushDiaryDay(uid: String, date: String, bmp: Bitmap, turn: Int?, updatedAt: Long, contentBmp: Bitmap?, layers: PageLayers?): Boolean =
        sendImage(root.child(uid).child("diary").child(date)) {
            val image = encode(bmp, preserveAlpha = true, turn = turn)
            val payload = mutableMapOf<String, Any?>("updatedAt" to updatedAt, "image" to image)
            if (contentBmp != null) {
                val content = encode(contentBmp, preserveAlpha = true, turn = turn)
                payload["content"] = content
                payload["layers"] = encodeLayers(layers, MAX_PAGE_TEXT - image.length - content.length)
            }
            payload
        }

    /** [avatarBmp] is encoded here (mirrors the other pushX functions taking a raw Bitmap) —
     *  [record].avatarBase64 is a read-direction-only field (populated by [pullIndex]), ignored here. */
    fun pushSettings(uid: String, record: RemoteSettings, avatarBmp: Bitmap?) {
        val payload = mutableMapOf<String, Any?>(
            "themeMode" to record.themeMode,
            "activeLibraryIds" to record.activeLibraryIds, "quickFavorites" to record.quickFavorites, "gesture2Tap" to record.gesture2Tap,
            "gesture3Tap" to record.gesture3Tap, "gestures" to record.gestures,
            "largeCovers" to record.largeCovers, "brushColor" to record.brushColor,
            "brushSizes" to record.brushSizes, "brushOpacities" to record.brushOpacities,
            "eraserSize" to record.eraserSize, "eraserOpacity" to record.eraserOpacity,
            "eraserBlur" to record.eraserBlur, "updatedAt" to record.updatedAt,
        )
        // updateChildren treats an explicit null as "delete this key", so a device that hasn't set a
        // nickname yet would wipe the one already in the cloud — same reason avatarImage is conditional.
        if (record.nickname != null) payload["nickname"] = record.nickname
        if (avatarBmp != null) payload["avatarImage"] = encode(avatarBmp)
        root.child(uid).child("settings").updateChildren(payload)
    }

    /** [ref] 바로 아래 이름만 읽는다. 앱용 SDK는 아래의 그림까지 통째로 받기 때문에 이것만 REST로 묻는다. */
    private suspend fun childNames(ref: DatabaseReference): List<String> =
        // 시계가 어긋난 기기 등에서 저장된 로그인 확인값이 거절되면 새로 받아 한 번 더 묻는다.
        try { childNames(ref, freshToken = false) } catch (e: BackupDenied) { childNames(ref, freshToken = true) }

    private suspend fun childNames(ref: DatabaseReference, freshToken: Boolean): List<String> {
        val user = FirebaseAuth.getInstance().currentUser ?: throw BackupDenied("not signed in")
        val token = answered(20_000) { user.getIdToken(freshToken).await() }.token ?: throw BackupDenied("no token")
        val http = URL("$ref.json?shallow=true&auth=$token").openConnection() as HttpURLConnection
        try {
            http.connectTimeout = 15_000; http.readTimeout = 15_000
            val code = http.responseCode
            if (code == 401 || code == 403) throw BackupDenied("backup list: $code")
            if (code != 200) throw IOException("backup list: $code")
            val body = http.inputStream.bufferedReader().use { it.readText() }.trim()
            return if (body == "null") emptyList() else JSONObject(body).keys().asSequence().toList()
        } finally { http.disconnect() }
    }

    /** 읽는 도중 연결이 끊기면 Firebase는 그 요청에 답도 오류도 주지 않는다. 기다릴 시간을 정해 두지 않으면 동기화가 영영 끝나지 않는다. */
    private suspend fun DatabaseReference.read(path: String, wait: Long = 30_000): DataSnapshot = answered(wait) { child(path).get().await() }

    private suspend fun <T : Any> answered(wait: Long, ask: suspend () -> T): T =
        withTimeoutOrNull(wait) { ask() } ?: throw SocketTimeoutException("no answer in ${wait / 1000}s")

    /** 그림 한 장과 그 저장 시각. 계정의 그림을 한꺼번에 들고 있지 않도록 필요한 것만 그때 읽는다. */
    suspend fun pullPage(uid: String, bookId: String, index: Int): RemoteImage? =
        readImage(root.child(uid).read("sketchbooks/$bookId/pages/$index", IMAGE_WAIT))

    suspend fun pullCover(uid: String, bookId: String): RemoteImage? = readImage(root.child(uid).read("sketchbooks/$bookId/cover", IMAGE_WAIT))

    private fun readImage(s: DataSnapshot): RemoteImage? {
        val at = s.child("updatedAt").getValue(Long::class.java) ?: return null
        val image = s.child("image").getValue(String::class.java) ?: return null
        return decodeImage(image)?.let { RemoteImage(at, it, imageTurn(image), readLayers(s.child("layers"))) }
    }

    suspend fun pullDiaryDay(uid: String, date: String): RemoteDiaryDay? {
        val s = root.child(uid).read("diary/$date", IMAGE_WAIT)
        return RemoteDiaryDay(
            updatedAt = s.child("updatedAt").getValue(Long::class.java) ?: return null,
            image = s.child("image").getValue(String::class.java) ?: return null,
            contentBase64 = s.child("content").getValue(String::class.java),
            layers = readLayers(s.child("layers")),
        )
    }

    private suspend fun pullBook(user: DatabaseReference, id: String): RemoteSketchbook = coroutineScope {
        val book = user.child("sketchbooks").child(id)
        val metaRead = async { book.read("meta") }
        val deletedRead = async { book.read("deleted") }
        val deletedAtRead = async { book.read("updatedAt") }
        val coverAtRead = async { book.read("cover/updatedAt") }
        val coverRemovedRead = async { book.read("cover/removed") }
        val meta = metaRead.await()
        val deleted = deletedRead.await().getValue(Boolean::class.java) ?: false
        val pageCount = meta.child("pageCount").getValue(Int::class.java) ?: MAX_PAGES
        val pages = if (deleted) emptyMap() else (0 until pageCount).map { i ->
            async { book.read("pages/$i/updatedAt").getValue(Long::class.java)?.let { i to it } }
        }.awaitAll().filterNotNull().toMap()
        RemoteSketchbook(
            id = id,
            name = meta.child("name").getValue(String::class.java) ?: "",
            sizeKey = meta.child("sizeKey").getValue(String::class.java) ?: "a4",
            bgKey = meta.child("bgKey").getValue(String::class.java) ?: "watercolor",
            createdAt = meta.child("createdAt").getValue(Long::class.java) ?: 0L,
            pageCount = pageCount,
            fav = meta.child("fav").getValue(Boolean::class.java) ?: false,
            coverColor = meta.child("coverColor").getValue(Long::class.java)?.takeIf { it != Long.MIN_VALUE },
            updatedAt = meta.child("updatedAt").getValue(Long::class.java) ?: deletedAtRead.await().getValue(Long::class.java) ?: 0L,
            deleted = deleted,
            coverUpdatedAt = coverAtRead.await().getValue(Long::class.java),
            coverRemoved = coverRemovedRead.await().getValue(Boolean::class.java) ?: false,
            pages = pages,
            legacyVector = meta.child("vector").getValue(Boolean::class.java) ?: false,
        )
    }

    /** 계정에 있는 것들의 목록과 저장 시각, 설정. 그림은 들어 있지 않다([pullPage], [pullCover], [pullDiaryDay]). */
    suspend fun pullIndex(uid: String): RemoteSnapshot = coroutineScope {
        val user = root.child(uid)
        val top = childNames(user)
        val sketchbooks = if ("sketchbooks" in top) childNames(user.child("sketchbooks")).map { pullBook(user, it) } else emptyList()
        val diary = if ("diary" in top) childNames(user.child("diary")).map { date ->
            async { user.read("diary/$date/updatedAt").getValue(Long::class.java)?.let { date to it } }
        }.awaitAll().filterNotNull().toMap() else emptyMap()

        // 없앤 벡터 스케치북과 스탬프 붓의 흔적을 지운다.
        val legacy = legacyVectorRemoteCleanup(sketchbooks, hasStampBrushes = "stampBrushes" in top)
        legacy.bookIds.forEach { user.child("sketchbooks").child(it).removeValue() }
        if (legacy.removeStampBrushes) user.child("stampBrushes").removeValue()

        val s = user.read("settings")
        val settings = if (!s.exists()) null else RemoteSettings(
            nickname = s.child("nickname").getValue(String::class.java),
            themeMode = s.child("themeMode").getValue(String::class.java) ?: "system",
            activeLibraryIds = s.child("activeLibraryIds").children.mapNotNull { it.getValue(String::class.java) },
            quickFavorites = s.child("quickFavorites").children.mapNotNull { it.getValue(Long::class.java) },
            gesture2Tap = s.child("gesture2Tap").getValue(String::class.java) ?: "NONE",
            gesture3Tap = s.child("gesture3Tap").getValue(String::class.java) ?: "NONE",
            gestures = s.child("gestures").children.mapNotNull { c ->
                c.key?.let { k -> c.getValue(String::class.java)?.let { k to it } }
            }.toMap(),
            largeCovers = s.child("largeCovers").getValue(Boolean::class.java) ?: true,
            brushColor = s.child("brushColor").getValue(Long::class.java) ?: 0xFF1E2D4CL,
            brushSizes = s.child("brushSizes").children.associate {
                (it.key ?: "") to (it.getValue(Double::class.java)?.toFloat() ?: 0f)
            },
            brushOpacities = s.child("brushOpacities").children.associate {
                (it.key ?: "") to (it.getValue(Double::class.java)?.toFloat() ?: 100f)
            },
            eraserSize = s.child("eraserSize").getValue(Double::class.java)?.toFloat() ?: 10f,
            eraserOpacity = s.child("eraserOpacity").getValue(Double::class.java)?.toFloat() ?: 100f,
            eraserBlur = s.child("eraserBlur").getValue(Double::class.java)?.toFloat() ?: 0f,
            avatarBase64 = s.child("avatarImage").getValue(String::class.java),
            updatedAt = s.child("updatedAt").getValue(Long::class.java) ?: 0L,
        )

        val sharedBooks = user.read("sharedBooks").children.mapNotNull { c ->
            val code = c.key ?: return@mapNotNull null
            RemoteSharedBookRef(
                code = code,
                name = c.child("name").getValue(String::class.java) ?: "공유 스케치북",
                sizeKey = c.child("sizeKey").getValue(String::class.java) ?: "a4",
                bgKey = c.child("bgKey").getValue(String::class.java) ?: "watercolor",
                createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L,
                deleted = c.child("deleted").getValue(Boolean::class.java) ?: false,
            )
        }

        val colorLibraries = user.read("colorLibraries").children.mapNotNull { c ->
            val id = c.key ?: return@mapNotNull null
            RemoteColorLibrary(
                id = id,
                name = c.child("name").getValue(String::class.java) ?: "",
                colors = c.child("colors").children.mapNotNull { it.getValue(Long::class.java) },
                updatedAt = c.child("updatedAt").getValue(Long::class.java) ?: 0L,
                deleted = c.child("deleted").getValue(Boolean::class.java) ?: false,
            )
        }

        RemoteSnapshot(nonVectorRemoteBooks(sketchbooks), diary, settings, sharedBooks, colorLibraries)
    }

    companion object {
        private const val IMAGE_WAIT = 90_000L
        /** 한 쪽이나 하루치 일기를 한 번에 올릴 수 있는 글자 수. 서버는 16MB까지 받는다. */
        private const val MAX_PAGE_TEXT = 15_000_000
        private val imageLine = Any()
        private var unsent: Task<Void>? = null

        /** 마지막 그림 올리기가 안 된 까닭. */
        @Volatile internal var uploadError: Throwable? = null
            private set
    }
}
