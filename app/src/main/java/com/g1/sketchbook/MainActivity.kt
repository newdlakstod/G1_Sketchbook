package com.g1.sketchbook

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.g1.sketchbook.ui.BookOpening
import com.g1.sketchbook.ui.BookOpeningOverlay
import com.g1.sketchbook.ui.LocalBookOpening
import com.g1.sketchbook.ui.LocalSavedPhotos
import com.g1.sketchbook.ui.LoginScreen
import com.g1.sketchbook.ui.NicknameDialog
import com.g1.sketchbook.ui.RootViewModel
import com.g1.sketchbook.ui.SavedPhotoOverlay
import com.g1.sketchbook.ui.SavedPhotos
import com.g1.sketchbook.ui.SplashScreen
import com.g1.sketchbook.ui.main.MainScreen
import com.g1.sketchbook.ui.theme.DaymoryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keepPhoneUpright(resources.configuration)
        enableEdgeToEdge()
        setContent { AppRoot() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keepPhoneUpright(newConfig)
    }

    /** 휴대폰(짧은 쪽 600dp 미만)은 세로로만 쓴다. 접는 폰은 접으면 세로, 펼치면 태블릿처럼 돌아간다. */
    private fun keepPhoneUpright(config: Configuration) {
        requestedOrientation = if (config.smallestScreenWidthDp < 600) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

@Composable
private fun AppRoot(vm: RootViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 폰↔태블릿 자동 동기화: 앱이 포그라운드로 올라올 때마다 클라우드 백업을 받아와 병합하고,
    // 백그라운드로 내려갈 때 지금 설정값을 올린다(브러시 색상/굵기처럼 자주 바뀌는 값을 매번
    // 따로 안 올리고 여기서 한 번에 흘려보내는 지점 — GoogleAccountBackupSync 계획 참고).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.syncNow(context)
                Lifecycle.Event.ON_STOP -> vm.flushSettings()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val scope = rememberCoroutineScope()
    val opening = remember { BookOpening(scope) }
    val savedPhotos = remember { SavedPhotos() }
    DaymoryTheme(mode = state.theme) {
      CompositionLocalProvider(LocalBookOpening provides opening, LocalSavedPhotos provides savedPhotos) {
       Box(Modifier.fillMaxSize().onSizeChanged { opening.screen = it }) {
        var splash by remember { mutableStateOf(true) }
        when {
            splash -> SplashScreen(onEnter = { splash = false })
            state.user == null -> LoginScreen(busy = state.busy, error = state.error, onSignIn = { vm.signIn(context) })
            state.needsNickname -> {
                LoginScreen(busy = false, error = null, onSignIn = {})
                NicknameDialog(onCancel = vm::signOut, onConfirm = vm::saveNickname)
            }
            state.openBookId != null -> com.g1.sketchbook.sketchbook.SketchbookCanvasScreen(
                bookId = state.openBookId!!, myUid = state.uid ?: "", myName = state.nickname ?: "나",
                onBack = { opening.close(vm::closeBook) },
            )
            state.readingBookId != null -> com.g1.sketchbook.readmode.ReadBookScreen(
                bookId = state.readingBookId!!, onBack = vm::closeReader,
            )
            state.openDiaryDate != null -> com.g1.sketchbook.diary.DiaryEditorScreen(
                date = state.openDiaryDate!!, myUid = state.uid ?: "", onBack = vm::closeDiary,
            )
            state.posterMonth != null -> com.g1.sketchbook.diary.DiaryPosterScreen(
                year = state.posterMonth!!.first, month = state.posterMonth!!.second, onClose = vm::closePoster,
            )
            state.openDay != null -> com.g1.sketchbook.diary.DiaryDayScreen(
                date = state.openDay!!, onBack = vm::closeDay, onNavigate = vm::openDay, onOpenDiary = vm::openDiary,
            )
            state.yearOpen != null -> com.g1.sketchbook.diary.DiaryYearScreen(
                year = state.yearOpen!!, onBack = vm::closeYear, onYear = vm::openYear, onOpenDay = vm::openDay, onOpenMonth = vm::openMonth,
                syncGeneration = state.syncGeneration,
            )
            state.monthOpen -> com.g1.sketchbook.diary.DiaryMonthScreen(
                onBack = vm::closeMonth, day = state.pickedDay, onPickDay = vm::pickDay, onOpenDay = vm::openDay,
                onOpenDiary = vm::openDiary, onOpenPoster = vm::openPoster, onOpenYear = vm::openYear, syncGeneration = state.syncGeneration,
            )
            else -> MainScreen(
                nickname = state.nickname ?: "친구",
                avatarVersion = state.avatarVersion,
                tab = state.tab,
                theme = state.theme,
                myUid = state.uid ?: "",
                syncGeneration = state.syncGeneration,
                syncProblem = state.syncProblem, syncing = state.syncing, onSync = { vm.syncNow(context) },
                onTab = vm::selectTab,
                onTheme = vm::setTheme,
                onSignOut = vm::signOut,
                onRename = vm::saveNickname,
                onSetAvatarImage = vm::setAvatarImage,
                onOpenBook = vm::openBook,
                onReadBook = vm::openReader,
                onOpenDiary = vm::openDiary,
                pickedDay = state.pickedDay,
                onOpenMonth = vm::openMonth,
            )
        }
        BookOpeningOverlay(opening)
        SavedPhotoOverlay(savedPhotos)
       }
      }
    }
}
