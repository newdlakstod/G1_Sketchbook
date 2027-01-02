package com.g1.sketchbook.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.g1.sketchbook.SketchApp
import com.g1.sketchbook.backup.reconcileBackup
import com.g1.sketchbook.backup.syncProblem
import com.g1.sketchbook.backup.syncSettingsUpIfChanged
import com.g1.sketchbook.ui.theme.ThemeMode
import com.google.firebase.auth.FirebaseUser
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RootState(
    val user: FirebaseUser? = null,
    val nickname: String? = null,
    val needsNickname: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** 계정 이미지 파일이 바뀔 때마다 올라간다 — 스케치북 표지의 coverVersion과 같은 캐시 무효화
     *  용도(파일 경로는 고정이라 이 값이 바뀌어야 Compose가 다시 읽어온다). */
    val avatarVersion: Int = 0,
    val tab: Int = 0, // Home is the first tab
    val openBookId: String? = null, // when set, a sketchbook canvas is shown full-screen
    /** [openBookId]가 열릴 때 처음 보여줄 페이지 — 목록 탭 3열 페이지 썸네일을 더블탭해서 특정
     *  페이지로 바로 들어갈 때만 값을 쓴다. null이면 마지막으로 보던 페이지. */
    val readingBookId: String? = null, // when set, read mode for this sketchbook is full-screen
    val openDiaryDate: String? = null, // when set, the diary editor for this date is full-screen
    val posterMonth: Pair<Int, Int>? = null, // (year, month) → 달력 포스터 저장 화면
    val openDay: String? = null, // 하루 보기에 펼친 날(yyyy-MM-dd)
    val monthOpen: Boolean = false, // 그림 달력이 열려 있는지
    val yearOpen: Int? = null, // 연력이 열려 있으면 그 해
    val pickedDay: String? = null, // 그림 달력에서 마지막으로 고른 날 — 다른 화면에 다녀와도 그대로 둔다
    val uid: String? = null,        // Firebase uid, needed for shared sketchbooks
    /** Bumped after every successful background sync — HomeTab/SketchbookTab watch this to
     *  know when to re-read from disk (reconcileBackup writes files directly, bypassing
     *  Compose's normal recomposition triggers). */
    val syncGeneration: Int = 0,
    /** 마지막 동기화가 안 된 까닭. 잘 됐으면 null. */
    val syncProblem: String? = null,
    val syncing: Boolean = false,
)

/** Top-level app state for Phase 1: auth, nickname onboarding, theme, and bottom-tab selection. */
class RootViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as SketchApp).graph

    private var syncing: Job? = null
    private var syncingUid: String? = null

    private val _state = MutableStateFlow(
        RootState(
            user = graph.authClient.currentUser,
            nickname = graph.sessionStore.nickname,
            needsNickname = graph.authClient.currentUser != null && graph.sessionStore.nickname.isNullOrBlank(),
            theme = graph.sessionStore.themeMode.toThemeMode(),
            uid = graph.authClient.currentUser?.uid,
        )
    )
    val state: StateFlow<RootState> = _state.asStateFlow()

    /** [activityContext] must be an Activity context — GoogleAuthClient needs it to show the
     *  account-picker sheet; an Application context can hang or crash on some devices. */
    fun signIn(activityContext: Context) {
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            graph.authClient.signIn(activityContext).fold(
                onSuccess = { user ->
                    graph.switchAccount(user.uid)
                    val nick = graph.sessionStore.nickname
                    _state.value = _state.value.copy(
                        user = user, busy = false, uid = user.uid,
                        needsNickname = nick.isNullOrBlank(), nickname = nick,
                        theme = graph.sessionStore.themeMode.toThemeMode(),
                        avatarVersion = _state.value.avatarVersion + 1,
                    )
                    syncNow(activityContext)
                },
                onFailure = { e ->
                    _state.value = _state.value.copy(busy = false, error = e.message ?: "로그인 실패")
                },
            )
        }
    }

    /** Full pull+merge pass against the cloud backup — called right after sign-in and again every
     *  time the app comes back to the foreground (MainActivity's lifecycle observer). No-ops while
     *  signed out. */
    fun syncNow(context: Context) {
        val uid = _state.value.uid ?: return
        // The coroutine can outlive the Activity this was called from (fast rotation, or navigating
        // away right at ON_START); reconcileBackup only needs a Context for file access.
        val appContext = context.applicationContext
        if (syncing?.isActive == true && syncingUid == uid) return   // 앞의 동기화가 아직 돌고 있다
        syncingUid = uid
        _state.update { it.copy(syncing = true) }
        syncing = viewModelScope.launch(Dispatchers.IO) {
            val problem = try {
                reconcileBackup(appContext, uid, graph.backupRepository)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("RootViewModel", "syncNow failed", e)
                syncProblem(e)
            }
            // 중간에 막혔어도 그때까지 받은 것은 화면에 보여 준다. reconcileSettings는 SessionStore에 바로 쓰므로
            // 상태에도 다시 옮기고, 탭들이 새 파일을 읽게 한다.
            withContext(Dispatchers.Main) {
                // 동기화가 끝나기 전에 로그아웃했거나 계정을 바꿨으면 화면에 반영하지 않는다.
                _state.update {
                    if (it.uid != uid) it else it.copy(
                        needsNickname = it.needsNickname && graph.sessionStore.nickname.isNullOrBlank(),
                        theme = graph.sessionStore.themeMode.toThemeMode(),
                        nickname = graph.sessionStore.nickname,
                        avatarVersion = it.avatarVersion + 1,
                        syncGeneration = it.syncGeneration + 1,
                        syncProblem = problem, syncing = false,
                    )
                }
            }
        }
    }

    /** Pushes the current settings snapshot to the cloud backup — called from MainActivity's
     *  ON_STOP so brush/gesture/grid-column changes made during the session sync without needing a
     *  push call at every individual setter (see the plan's Global Constraints). No-ops while
     *  signed out. */
    fun flushSettings() {
        val uid = _state.value.uid ?: return
        val session = graph.sessionStore
        // 이 계정이 이 기기에서 아직 한 번도 동기화되지 않았으면 올리지 않는다 — 방금 로그인한 계정의
        // 빈 기본 설정이 클라우드의 진짜 설정을 덮어쓰게 된다.
        if (session.settingsSyncedMark == null) return
        viewModelScope.launch(Dispatchers.IO) { syncSettingsUpIfChanged(session, graph.backupRepository, uid) }
    }

    fun saveNickname(name: String) {
        val n = name.trim()
        if (n.isBlank()) return
        graph.sessionStore.nickname = n
        _state.value = _state.value.copy(nickname = n, needsNickname = false)
    }

    fun signOut() {
        graph.authClient.signOut()
        _state.value = _state.value.copy(user = null, needsNickname = false, uid = null, syncProblem = null, syncing = false)
    }

    fun selectTab(i: Int) { _state.value = _state.value.copy(tab = i) }
    fun openBook(id: String) { _state.value = _state.value.copy(openBookId = id) }
    fun openReader(id: String) { _state.value = _state.value.copy(readingBookId = id) }
    fun closeReader() { _state.value = _state.value.copy(readingBookId = null) }
    /** 목록 탭 3열 페이지 썸네일 더블탭 전용 — 그 페이지를 바로 펼친 채로 스케치 모드에 들어간다. */
    fun closeBook() { _state.value = _state.value.copy(openBookId = null) }
    fun openDiary(date: String) { _state.value = _state.value.copy(openDiaryDate = date) }
    fun closeDiary() { _state.value = _state.value.copy(openDiaryDate = null) }
    fun openPoster(year: Int, month: Int) { _state.value = _state.value.copy(posterMonth = year to month) }
    fun closePoster() { _state.value = _state.value.copy(posterMonth = null) }
    /** 그림 달력을 [date]가 골라진 채로 연다. */
    fun openMonth(date: String) { _state.value = _state.value.copy(monthOpen = true, yearOpen = null, pickedDay = date) }
    fun closeMonth() { _state.value = _state.value.copy(monthOpen = false) }
    fun openYear(year: Int) { _state.value = _state.value.copy(yearOpen = year) }
    fun closeYear() { _state.value = _state.value.copy(yearOpen = null) }
    fun pickDay(date: String) { _state.value = _state.value.copy(pickedDay = date) }
    /** 하루 보기를 열거나 다른 날로 넘긴다. 달력에서도 그날이 골라져 있게 한다. */
    fun openDay(date: String) { _state.value = _state.value.copy(openDay = date, pickedDay = date) }
    fun closeDay() { _state.value = _state.value.copy(openDay = null) }

    fun setTheme(mode: ThemeMode) {
        graph.sessionStore.themeMode = mode.name.lowercase()
        _state.value = _state.value.copy(theme = mode)
        flushSettings()
    }

    fun setAvatarImage(bmp: Bitmap) {
        val session = graph.sessionStore
        viewModelScope.launch(Dispatchers.IO) {
            try { session.saveAvatarImage(bmp) } catch (_: java.io.IOException) {
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(getApplication(), com.g1.sketchbook.sketchbook.SaveFailedText, android.widget.Toast.LENGTH_LONG).show()
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                _state.value = _state.value.copy(avatarVersion = _state.value.avatarVersion + 1)
                flushSettings()
            }
        }
    }

    private fun String.toThemeMode() = when (this) {
        "light" -> ThemeMode.LIGHT
        "dark" -> ThemeMode.DARK
        else -> ThemeMode.SYSTEM
    }
}
