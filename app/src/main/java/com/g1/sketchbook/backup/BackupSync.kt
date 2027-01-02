package com.g1.sketchbook.backup

import android.content.Context
import com.g1.sketchbook.brush.BrushType
import com.g1.sketchbook.brush.GestureAction
import com.g1.sketchbook.brush.GestureFingers
import com.g1.sketchbook.brush.GestureMotion
import com.g1.sketchbook.data.ColorLibrary
import com.g1.sketchbook.data.SessionStore
import com.g1.sketchbook.diary.DiaryRepository
import com.g1.sketchbook.diary.canDrawDiary
import com.g1.sketchbook.sketchbook.MAX_PAGES
import com.g1.sketchbook.sketchbook.Sketchbook
import com.g1.sketchbook.sketchbook.SketchbookRepository
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** Runs one full reconcile pass: pulls everything from the cloud, compares against local state
 *  item-by-item via [decideSyncAction], and applies whichever side is newer. Called on sign-in and
 *  whenever the app returns to the foreground (see MainActivity's lifecycle observer) — this is
 *  what makes phone/tablet sync "automatic" without a manual button. */
suspend fun reconcileBackup(context: Context, uid: String, backup: BackupRepository) {
    // 도는 중에 계정이 바뀌어도 이 패스는 끝까지 [uid]의 로컬 자료만 읽고 쓴다.
    val sketchbookRepo = SketchbookRepository(context, uid)
    val diaryRepo = DiaryRepository(context, uid)
    val session = SessionStore(context, uid)
    val remote = backup.pullIndex(uid)

    // 가벼운 것부터 맞춘다. 그림이 많아 오래 걸리는 사이 앱을 닫아도 이 기기의 옛 설정이 계정 것을 덮지 않는다.
    reconcileSettings(session, backup, uid, remote.settings)
    reconcileSharedBooks(sketchbookRepo, backup, uid, remote.sharedBooks)
    reconcileColorLibraries(session, backup, uid, remote.colorLibraries)
    val misses = Misses { BackupRepository.uploadError }
    reconcileSketchbooks(sketchbookRepo, backup, uid, remote.sketchbooks, misses)
    reconcileDiary(diaryRepo, backup, uid, remote.diary, misses)
    misses.report()
}

/** 그림 한 장이 막혀도 나머지는 계속 맞춘다. 연달아 [GIVE_UP]장이 막히면 연결 문제로 보고 멈춘다. */
internal class Misses(private val uploadError: () -> Throwable?) {
    private var count = 0
    private var inRow = 0
    private var last: Throwable? = null

    suspend fun attempt(block: suspend () -> Boolean) {
        val problem = try {
            if (block()) null else uploadError() ?: IOException("upload not accepted")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e
        }
        if (problem == null) { inRow = 0; return }
        count++; inRow++; last = problem
        if (inRow >= GIVE_UP) report()
    }

    fun report() { last?.let { throw BackupIncomplete(count, it) } }

    companion object { const val GIVE_UP = 3 }
}

/** 공유 스케치북은 그림이 아니라 "참여 중"이라는 사실만 동기화한다(계정의 다른 기기에 같은 코드의
 *  로컬 카드를 자동으로 만들어줌) — 실제 그림은 이미 ShareRepository의 실시간 세션이 기기와 무관하게
 *  공유한다. 코드가 키라 last-write-wins 타임스탬프 비교가 필요 없고, 존재/툼스톤 두 상태만 있다. */
private fun reconcileSharedBooks(repo: SketchbookRepository, backup: BackupRepository, uid: String, remote: List<RemoteSharedBookRef>) {
    val local = repo.list().filter { it.shared && it.code != null }
    val remoteByCode = remote.associateBy { it.code }
    // 이번 패스에서 툼스톤 때문에 방금 지운 코드는 아래 두 번째 루프에서 다시 안 올린다 — local은
    // 지우기 전 스냅샷이라 그대로 두면 방금 지운 걸 바로 되살려 올리게 된다.
    val justDeleted = mutableSetOf<String>()

    for (ref in remote) {
        val existing = local.firstOrNull { it.code == ref.code }
        if (ref.deleted) {
            if (existing != null) { repo.delete(existing.id); justDeleted += ref.code }
        } else if (existing == null) {
            repo.create(ref.name, ref.sizeKey, ref.bgKey, shared = true, code = ref.code)
        }
    }
    for (book in local) {
        val code = book.code ?: continue
        if (code in justDeleted) continue
        val ref = remoteByCode[code]
        if (ref == null || ref.deleted) backup.pushSharedBookRef(uid, code, book.name, book.sizeKey, book.bgKey, book.createdAt)
    }
}

/** [SessionStore.libraries]와 원격 `colorLibraries`를 맞춘다 — [reconcileSharedBooks]와 같은
 *  툼스톤 방식: 원격에만 있고 로컬에 없으면 받아서 추가, 원격에서 지워졌으면(deleted=true) 로컬
 *  에서도 삭제, 양쪽에 다 있는데 이름/색이 다르면(다른 기기에서 수정 후 푸시된 경우) 원격 내용으로
 *  덮어쓴다 — 모든 편집이 [com.g1.sketchbook.data.ColorLibrarySync]를 통해 즉시(디바운스 후) 푸시
 *  되므로 원격을 신뢰해도 안전하다, 로컬에만 있거나(또는 원격이 이미 지운 걸 로컬은 아직 갖고
 *  있으면) 원격에 올린다. */
private fun reconcileColorLibraries(session: SessionStore, backup: BackupRepository, uid: String, remote: List<RemoteColorLibrary>) {
    val local = session.libraries
    val remoteById = remote.associateBy { it.id }
    val localIds = local.map { it.id }.toSet()
    var next = local

    for (r in remote) {
        if (r.deleted) {
            if (r.id in localIds) next = next.filter { it.id != r.id }
        } else if (r.id !in localIds) {
            next = next + ColorLibrary(r.id, r.name, r.colors)
        } else {
            next = next.map { if (it.id == r.id) ColorLibrary(r.id, r.name, r.colors) else it }
        }
    }
    if (next != local) session.libraries = next

    // 원격 삭제가 방금 위에서 반영됐다면(next에서 사라짐) activeLibraryIds에 남은 참조도 같이 정리
    // 한다 — 안 그러면 라이브러리 관리 팝업의 "N/3 선택됨" 카운트가 다음 수동 토글 전까지 틀어진다.
    val prunedActive = session.activeLibraryIds.filter { id -> next.any { it.id == id } }
    if (prunedActive != session.activeLibraryIds) session.activeLibraryIds = prunedActive

    for (library in next) {
        val r = remoteById[library.id]
        if (r == null || r.deleted) {
            backup.pushColorLibrary(uid, RemoteColorLibrary(library.id, library.name, library.colors, System.currentTimeMillis(), false))
        }
    }
}

private suspend fun reconcileSketchbooks(repo: SketchbookRepository, backup: BackupRepository, uid: String, remote: List<RemoteSketchbook>, misses: Misses) {
    val local = repo.list().filter { !it.shared }
    val remoteById = remote.associateBy { it.id }
    val allIds = (local.map { it.id } + remote.map { it.id }).toSet()

    for (id in allIds) {
        val l = local.firstOrNull { it.id == id }
        val r = remoteById[id]

        when (decideSyncAction(l?.updatedAt, r?.updatedAt, r?.deleted ?: false)) {
            SyncAction.DELETE_LOCAL -> repo.delete(id)
            SyncAction.PULL -> if (r != null) {
                repo.upsert(Sketchbook(id, r.name, r.sizeKey, r.bgKey, r.createdAt, r.pageCount, r.fav,
                    coverColor = r.coverColor, updatedAt = r.updatedAt))
            }
            SyncAction.PUSH -> if (l != null) backup.pushSketchbookMeta(uid, l)
            SyncAction.NOOP -> {}
        }
        if (r?.deleted == true) continue // just tombstoned/deleted locally above — nothing else to sync for it

        // mtime > 0 은 파일 존재 확인 그 자체다(없으면 File.lastModified()가 0) — 있는지 보려고
        // 표지 비트맵을 통째로 디코드할 이유가 없다.
        val localCoverAt = repo.coverUpdatedAt(id).takeIf { it > 0L }
        when (decideSyncAction(localCoverAt, r?.coverUpdatedAt, r?.coverRemoved ?: false)) {
            SyncAction.DELETE_LOCAL -> repo.removeCover(id)
            // 받아온 표지 파일의 mtime을 원격 타임스탬프로 되돌려 찍는다 — 안 그러면 "방금 저장 =
            // 지금"이라 다음 동기화가 이걸 곧바로 되밀어 올린다(핑퐁 + 매번 JPEG 재인코딩).
            SyncAction.PULL -> misses.attempt {
                backup.pullCover(uid, id)?.let { (at, bmp) -> repo.saveCover(id, bmp); repo.setCoverUpdatedAt(id, at); bmp.recycle() }
                true
            }
            SyncAction.PUSH -> misses.attempt { repo.loadCover(id)?.let { backup.pushSketchbookCover(uid, id, it, repo.coverUpdatedAt(id)) } ?: true }
            SyncAction.NOOP -> {}
        }

        val pageCount = maxOf(l?.pageCount ?: 0, r?.pageCount ?: MAX_PAGES)
        for (index in 0 until pageCount) {
            val localPageAt = repo.pageUpdatedAt(id, index).takeIf { it > 0L }
            val remotePageAt = r?.pages?.get(index)
            when (decideSyncAction(localPageAt, remotePageAt)) {
                SyncAction.PULL -> misses.attempt {
                    backup.pullPage(uid, id, index)?.let { (at, bmp, turn, layers) -> repo.savePage(id, index, bmp, turn, layers); repo.setPageUpdatedAt(id, index, at); bmp.recycle() }
                    true
                }
                SyncAction.PUSH -> misses.attempt {
                    repo.loadPage(id, index)?.let { bmp ->
                        backup.pushSketchbookPage(uid, id, index, bmp, repo.pageTurn(id, index), repo.pageUpdatedAt(id, index), repo.loadLayers(id, index)).also { bmp.recycle() }
                    } ?: true
                }
                else -> {}
            }
        }
    }
}

private suspend fun reconcileDiary(repo: DiaryRepository, backup: BackupRepository, uid: String, remote: Map<String, Long>, misses: Misses) {
    val allDates = (repo.listDates() + remote.keys).toSet()
    val rollbackUnsafeRecovery = repo.needsUnsafeRecoveryRollback()
    val today = repo.today()
    for (date in allDates) {
        val locked = date < today && !canDrawDiary(date, today)
        val localAt = if (repo.hasEntry(date)) repo.updatedAt(date) else null
        when (decideDiarySyncAction(localAt, remote[date], rollbackUnsafeRecovery, locked)) {
            // 합성 이미지(image)와 별도 필기 레이어(content)를 같이 당겨온다 — content가 없으면(옛
            // 기기가 이 기능 이전 버전으로 올렸거나 그 기기에서도 아직 없던 날) 합성본만 받는다([shouldDropStaleDiaryContent]). 예전엔
            // content를 아예 동기화 안 해서, 폰에서 그린 오늘 일기를 태블릿에서 열면 합성 이미지만
            // 받아오고(hasEntry=true) content는 영영 안 생겨서(hasContent=false) "투명 배경 PNG로
            // 다운로드"가 그 기기에서는 항상 "기존 일기는 지원 안 해요" 오류만 떴다(2026-08-30,
            // "오늘일기 저장하기에서 투명배경 저장 계속 오류" 리포트로 원인 확정).
            SyncAction.PULL -> misses.attempt {
                backup.pullDiaryDay(uid, date)?.let { remoteDay ->
                    backup.decodeImage(remoteDay.image)?.let { composite ->
                        val turn = backup.imageTurn(remoteDay.image)
                        val content = remoteDay.contentBase64?.let { backup.decodeImage(it) }
                        // 쓰지 못했는데 시각만 찍으면 옛 그림이 최신인 줄 알고 다시 받지 않는다.
                        if (!repo.save(date, composite, turn)) throw IOException("diary not saved: $date")
                        repo.setUpdatedAt(date, remoteDay.updatedAt)
                        if (content != null) repo.saveContent(date, content, turn, remoteDay.layers)
                        else if (shouldDropStaleDiaryContent(remoteHasContent = false, isLockedPastDate = locked)) repo.removeContent(date)
                    }
                }
                true
            }
            SyncAction.PUSH -> misses.attempt {
                repo.load(date)?.let { image ->
                    val content = repo.loadContent(date)
                    backup.pushDiaryDay(uid, date, image, repo.turn(date), repo.updatedAt(date), content, repo.loadLayers(date)).also { image.recycle(); content?.recycle() }
                } ?: true
            }
            SyncAction.DELETE_LOCAL, SyncAction.NOOP -> {} // diary has no delete feature — tombstones never occur
        }
    }
    if (rollbackUnsafeRecovery) repo.markUnsafeRecoveryRollbackComplete()
}

/** Settings always "exist" locally (SessionStore has defaults from the start), so unlike sketchbook
 *  pages/covers there's no PUSH-if-local-exists-and-remote-doesn't case to weigh — this is simpler
 *  than [decideSyncAction]: seed the cloud on first ever sync, otherwise pull only if the cloud is
 *  strictly newer than what we last synced from (frequent local changes — brush size, gestures —
 *  are pushed by the ON_STOP catch-all in MainActivity, not tracked field-by-field here). */
private fun reconcileSettings(session: SessionStore, backup: BackupRepository, uid: String, remote: RemoteSettings?) {
    if (remote == null) {
        syncSettingsUp(session, backup, uid)
    } else if (remote.updatedAt > session.settingsSyncedAt) {
        applyRemoteSettings(session, backup, remote)
    } else if (session.settingsSyncedMark != settingsMark(session)) {
        syncSettingsUp(session, backup, uid)   // 지난번에 앱이 꺼지거나 해서 못 올린 변경
    }
}

/** 지금 설정을 한 줄로 나타낸 값. 마지막으로 계정과 맞춘 값과 같으면 바뀐 것이 없다. */
private fun settingsMark(session: SessionStore): String = "${settingsRecord(session, 0L)}|${session.avatarVersion}".hashCode().toString()

/** 바뀐 것이 있을 때만 올린다. 보기만 하고 닫은 기기가 다른 기기에서 바꾼 설정을 옛 값으로 덮지 않게 한다. */
fun syncSettingsUpIfChanged(session: SessionStore, backup: BackupRepository, uid: String) {
    if (session.settingsSyncedMark != settingsMark(session)) syncSettingsUp(session, backup, uid)
}

/** Pushes the current settings snapshot (including the avatar image, if any) and records the sync
 *  point. Called both by [reconcileSettings] and directly by RootViewModel/MainActivity whenever a
 *  setting changes that should sync right away (theme, avatar) or when the app backgrounds. */
fun syncSettingsUp(session: SessionStore, backup: BackupRepository, uid: String) {
    val now = System.currentTimeMillis()
    backup.pushSettings(uid, settingsRecord(session, now), session.loadAvatarImage())
    session.settingsSyncedAt = now
    session.settingsSyncedMark = settingsMark(session)
}

private fun settingsRecord(session: SessionStore, at: Long) = RemoteSettings(
    nickname = session.nickname, themeMode = session.themeMode,
    activeLibraryIds = session.activeLibraryIds, quickFavorites = session.quickFavorites,
    gesture2Tap = session.gesture(2, GestureMotion.TAP).name, gesture3Tap = session.gesture(3, GestureMotion.TAP).name,
    gestures = GestureFingers.flatMap { n -> GestureMotion.entries.map { m -> "${n}_${m.name}" to session.gesture(n, m).name } }.toMap(),
    largeCovers = session.largeCovers,
    brushColor = session.brushColor,
    brushSizes = BrushType.entries.associate { it.name to session.brushSize(it) },
    brushOpacities = BrushType.entries.associate { it.name to session.brushOpacity(it) },
    eraserSize = session.eraserSize, eraserOpacity = session.eraserOpacity, eraserBlur = session.eraserBlur,
    avatarBase64 = null, updatedAt = at,
)

private fun applyRemoteSettings(session: SessionStore, backup: BackupRepository, r: RemoteSettings) {
    if (r.nickname != null) session.nickname = r.nickname
    session.themeMode = r.themeMode
    // 원격 activeLibraryIds가 비어있는 건 "사용자가 정말 0개를 골랐음"과 "이 기능 이전 버전이
    // 마지막으로 쓴 계정이라 이 키 자체가 없었음"을 구분할 수 없다 — 후자인 채로 덮어쓰면 새 기기/
    // 재설치가 팔레트를 통째로 비운 채 시작한다(quickFavorites가 바로 아래서 이미 같은 이유로
    // size 체크하는 것과 동일한 방어). 빈 값은 무시하고 로컬 기본값을 유지한다.
    if (r.activeLibraryIds.isNotEmpty()) session.activeLibraryIds = r.activeLibraryIds
    if (r.quickFavorites.size == SessionStore.QuickFavoritesCount) session.quickFavorites = r.quickFavorites
    val gestures = r.gestures.ifEmpty { mapOf("2_TAP" to r.gesture2Tap, "3_TAP" to r.gesture3Tap) }
    for (n in GestureFingers) for (m in GestureMotion.entries) {
        gestures["${n}_${m.name}"]?.let { name -> runCatching { GestureAction.valueOf(name) }.getOrNull() }?.let { session.setGesture(n, m, it) }
    }
    session.largeCovers = r.largeCovers
    session.brushColor = r.brushColor
    BrushType.entries.forEach { t ->
        r.brushSizes[t.name]?.let { session.setBrushSize(t, it) }
        r.brushOpacities[t.name]?.let { session.setBrushOpacity(t, it) }
    }
    session.eraserSize = r.eraserSize
    session.eraserOpacity = r.eraserOpacity
    session.eraserBlur = r.eraserBlur
    r.avatarBase64?.let { b64 -> backup.decodeImage(b64)?.let { session.saveAvatarImage(it) } }
    session.settingsSyncedAt = r.updatedAt
    session.settingsSyncedMark = settingsMark(session)
}
