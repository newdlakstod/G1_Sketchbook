package com.g1.sketchbook.backup

import com.g1.sketchbook.data.PageLayers

/** One sketchbook's page/cover/meta as read from Firebase — plain data, no Android/Firebase types,
 *  so [decideSyncAction] can be unit-tested without a device or emulator. */
data class RemoteSketchbook(
    val id: String, val name: String, val sizeKey: String, val bgKey: String,
    val createdAt: Long, val pageCount: Int, val fav: Boolean, val coverColor: Long?,
    val updatedAt: Long, val deleted: Boolean,
    val coverUpdatedAt: Long?,
    /** 표지 삭제 툼스톤 — 노드를 지우면 "원래 표지가 없었음"과 구분이 안 돼서 다른 기기가 되살린다. */
    val coverRemoved: Boolean = false,
    val pages: Map<Int, Long>, // index -> updatedAt
    /** Cleanup-only marker for retired vector books. Such rows never enter normal reconciliation. */
    val legacyVector: Boolean = false,
)

/** 공유 스케치북은 실제 그림이 아니라 "이 계정이 이 코드에 참여 중"이라는 사실만 계정 전체에
 *  동기화한다 — 그림 자체는 이미 ShareRepository의 실시간 세션으로 기기와 무관하게 공유되므로,
 *  여기선 다른 기기에도 같은 로컬 카드를 자동으로 만들어주는 데 필요한 정보만 있으면 된다. */
data class RemoteSharedBookRef(
    val code: String, val name: String, val sizeKey: String, val bgKey: String,
    val createdAt: Long, val deleted: Boolean,
)

/** 색상 라이브러리 하나의 백업용 표현 — [SessionStore.libraries]의 [ColorLibrary]와 1:1 대응.
 *  [deleted]는 툼스톤 — 이 기기에서 지운 라이브러리를 다른 기기에도 지우라고 알리는 용도
 *  ([RemoteSharedBookRef]와 같은 패턴). */
data class RemoteColorLibrary(
    val id: String,
    val name: String,
    val colors: List<Long>,
    val updatedAt: Long,
    val deleted: Boolean,
)

/** [contentBase64] is the separate stroke-only transparent layer (same file [DiaryRepository.loadContent]
 *  reads/writes locally) — null for days pushed before this existed, or by an older app version. Synced
 *  alongside the composite [image] so "투명 배경 PNG로 다운로드" keeps working after a diary crosses devices,
 *  not just on the device it was drawn on (2026-08-30, was composite-only until now). */
data class RemoteDiaryDay(val updatedAt: Long, val image: String, val contentBase64: String?, val layers: PageLayers? = null)

data class RemoteSnapshot(
    val sketchbooks: List<RemoteSketchbook>,
    val diary: Map<String, Long>, // date -> updatedAt
    val settings: RemoteSettings?,
    val sharedBooks: List<RemoteSharedBookRef>,
    val colorLibraries: List<RemoteColorLibrary>,
)

data class RemoteSettings(
    val nickname: String?, val themeMode: String,
    /** 팔레트를 구성하는 라이브러리 id(선택 순서대로, 최대 3개) — 라이브러리 자체(이름·색상)는
     *  [RemoteColorLibrary] 목록으로 별도 동기화된다. */
    val activeLibraryIds: List<String>,
    /** 즐겨찾기 3색 — [activeLibraryIds]와 독립. */
    val quickFavorites: List<Long>,
    /** 예전 버전과 주고받는 두 칸. 이 버전부터는 [gestures]에 전부 있다. */
    val gesture2Tap: String, val gesture3Tap: String,
    /** "손가락수_동작" → 기능 이름. 예전 버전이 올린 기록이면 비어 있다. */
    val gestures: Map<String, String>,
    val largeCovers: Boolean, val brushColor: Long,
    val brushSizes: Map<String, Float>, val brushOpacities: Map<String, Float>,
    val eraserSize: Float, val eraserOpacity: Float, val eraserBlur: Float,
    val avatarBase64: String?, val updatedAt: Long,
)

/** 계정이 백업을 읽거나 쓰는 것을 거절당했다. */
class BackupDenied(message: String) : java.io.IOException(message)

/** 그림 [count]장을 못 맞추고 끝났다. [cause]는 마지막으로 막힌 까닭. */
class BackupIncomplete(val count: Int, cause: Throwable) : java.io.IOException("$count pictures not synced", cause)

/** 설정 화면에 보여 줄, 동기화가 안 된 까닭. */
fun syncProblem(e: Throwable): String {
    val root = if (e is BackupIncomplete) e.cause ?: e else e
    val why = when {
        root is BackupDenied || root.message.orEmpty().contains("permission", ignoreCase = true) ->
            "계정 확인이 안 됐어요. 로그아웃했다가 다시 로그인해 주세요."
        root is java.io.IOException || root is java.util.concurrent.TimeoutException || root.message.orEmpty().contains("network", ignoreCase = true) ->
            "인터넷 연결이 끊기거나 느려요."
        else -> "${root.javaClass.simpleName}: ${root.message.orEmpty().take(80)}"
    }
    return if (e is BackupIncomplete) "그림 ${e.count}장을 맞추지 못했어요. $why" else why
}

/** What to do with one synced item (a sketchbook's meta, one page, one cover, one diary day). */
enum class SyncAction { PUSH, PULL, DELETE_LOCAL, NOOP }

/** [localUpdatedAt]/[remoteUpdatedAt] are epoch millis; null means the item doesn't exist on that
 *  side. [remoteDeleted] is only meaningful for sketchbooks (tombstone) — when true every other
 *  field is ignored: the item is deleted locally if we still have it, otherwise left alone. Ties
 *  (equal timestamps) resolve to NOOP — the item is already in sync, so re-uploading it would just
 *  re-encode and re-send identical bytes on every single reconcile pass. */
fun decideSyncAction(localUpdatedAt: Long?, remoteUpdatedAt: Long?, remoteDeleted: Boolean = false): SyncAction {
    if (remoteDeleted) return if (localUpdatedAt != null) SyncAction.DELETE_LOCAL else SyncAction.NOOP
    return when {
        localUpdatedAt == null && remoteUpdatedAt == null -> SyncAction.NOOP
        localUpdatedAt == null -> SyncAction.PULL
        remoteUpdatedAt == null -> SyncAction.PUSH
        remoteUpdatedAt > localUpdatedAt -> SyncAction.PULL
        remoteUpdatedAt == localUpdatedAt -> SyncAction.NOOP
        else -> SyncAction.PUSH
    }
}

/** 새 합성본을 받았는데 필기 레이어는 같이 안 왔을 때, 로컬에 남은 옛 필기를 버려야 하는지. 오늘 일기는 다시
 *  열어 그릴 수 있어서, 옛 필기를 남겨두면 편집기가 그걸 원본으로 보고 새 합성본의 그림을 덮어쓴다. 합성본에
 *  그림이 다 들어 있으므로 버려도 보이는 그림은 그대로다. 잠긴 지난 날은 편집되지 않으니 그대로 둔다. */
fun shouldDropStaleDiaryContent(remoteHasContent: Boolean, isLockedPastDate: Boolean): Boolean =
    !remoteHasContent && !isLockedPastDate

/**
 * v2.16.0의 잘못된 자동 복구가 잠긴 과거 일기 합성본을 로컬에서 다시 저장한 경우에만, 한 번
 * 원격 사본을 우선해 되돌린다. 오늘 일기나 원격 사본이 없는 일기는 절대 버리지 않는다.
 */
fun decideDiarySyncAction(
    localUpdatedAt: Long?,
    remoteUpdatedAt: Long?,
    rollbackUnsafeRecovery: Boolean,
    isLockedPastDate: Boolean,
): SyncAction {
    if (
        rollbackUnsafeRecovery &&
        isLockedPastDate &&
        localUpdatedAt != null &&
        remoteUpdatedAt != null &&
        localUpdatedAt > remoteUpdatedAt
    ) {
        return SyncAction.PULL
    }
    return decideSyncAction(localUpdatedAt, remoteUpdatedAt)
}
