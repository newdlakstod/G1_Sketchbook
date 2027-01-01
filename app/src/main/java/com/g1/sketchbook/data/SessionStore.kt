package com.g1.sketchbook.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.g1.sketchbook.brush.BrushType
import com.g1.sketchbook.brush.ToolbarDock
import com.g1.sketchbook.brush.GestureAction
import com.g1.sketchbook.brush.GestureFingers
import com.g1.sketchbook.brush.GestureMotion
import com.g1.sketchbook.brush.defaultGesture
import com.g1.sketchbook.ui.theme.Dimens
import java.io.File
import java.io.FileOutputStream

/** Local persistence for user preferences that should survive app restarts. */
class SessionStore(context: Context, uid: String? = null) {
    private val storage = AccountStorage.of(context, uid)
    private val prefs = storage.prefs("g1_session")
    private val avatarFile = File(storage.filesDir, "avatar.png")

    /** User's chosen nickname (null until they set it after first sign-in). */
    var nickname: String?
        get() = prefs.getString(KEY_NICK, null)
        set(value) = prefs.edit().apply {
            if (value.isNullOrBlank()) remove(KEY_NICK) else putString(KEY_NICK, value)
        }.apply()

    /** Theme preference: "system" | "light" | "dark". */
    var themeMode: String
        get() = prefs.getString(KEY_THEME, "system") ?: "system"
        set(value) = prefs.edit().putString(KEY_THEME, value).apply()

    /** 계정 이미지(갤러리에서 선택) — 파일이 없으면(한 번도 선택 안 했으면) 기본 실루엣 아이콘을
     *  대신 보여준다(호출부 책임, 여기선 null만 반환). */
    fun saveAvatarImage(bmp: Bitmap) {
        FileOutputStream(avatarFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** 계정 이미지가 바뀌면 달라지는 값. */
    val avatarVersion: Long get() = avatarFile.lastModified()
    fun loadAvatarImage(): Bitmap? = if (avatarFile.exists()) BitmapFactory.decodeFile(avatarFile.absolutePath) else null

    /** 툴바에 항상 보이는 빠른 접근 색상 3개 — [paletteColors]와 서로 독립이다. 아직 한 번도 따로
     *  저장한 적 없으면 그 시점의 [paletteColors] 앞 3개를 그대로 복사해서 시작한다. */
    var quickFavorites: List<Long>
        get() {
            val raw = prefs.getString(KEY_QUICK_FAVS, null)
            val parsed = raw?.let { runCatching { it.split(",").map { s -> s.toLong() } }.getOrNull() }
            return parsed?.takeIf { it.size == QuickFavoritesCount }
                ?: paletteColors.take(QuickFavoritesCount).ifEmpty { DefaultFavorites.take(QuickFavoritesCount) }
        }
        set(value) = prefs.edit().putString(KEY_QUICK_FAVS, value.joinToString(",")).apply()

    /** 색상 라이브러리 전체 목록 — 각각 정확히 [LibraryColorCount]개 색. [activeLibraryIds]가
     *  가리키는 최대 [ActiveLibraryCount]개가 합쳐져 실제 "팔레트"([paletteColors])가 된다 —
     *  팔레트 자체는 저장하지 않고 매번 이 값에서 계산한다(단일 진실 공급원은 라이브러리들 자체).
     *  한 번도 저장한 적 없으면(첫 실행, 또는 라이브러리 개념이 생기기 전 버전에서 올라온 경우)
     *  [DefaultFavorites] 21색을 [LibraryColorCount]개씩 3등분해서 기본 라이브러리 3개를 만든다
     *  (사용자 결정: 예전 21색 팔레트 데이터는 마이그레이션하지 않고 버림). */
    var libraries: List<ColorLibrary>
        get() {
            val raw = prefs.getString(KEY_LIBRARIES, null) ?: return defaultLibraries()
            return parseLibraries(raw) ?: defaultLibraries()
        }
        set(value) = prefs.edit().putString(KEY_LIBRARIES, serializeLibraries(value)).apply()

    /** 팔레트를 구성하는 라이브러리 id — 선택한 순서대로, 최대 [ActiveLibraryCount]개. 한 번도
     *  저장한 적 없으면 [libraries]의 처음 [ActiveLibraryCount]개를 자동으로 선택한다(기본
     *  라이브러리 3개가 막 만들어진 직후 포함 — 그 결과 첫 실행 화면은 예전 21색 팔레트와 똑같이
     *  보인다). */
    var activeLibraryIds: List<String>
        get() {
            val raw = prefs.getString(KEY_ACTIVE_LIBRARIES, null)
            val parsed = raw?.split(",")?.filter { it.isNotBlank() }
            return parsed ?: libraries.take(ActiveLibraryCount).map { it.id }
        }
        set(value) = prefs.edit().putString(KEY_ACTIVE_LIBRARIES, value.joinToString(",")).apply()

    /** [libraries]/[activeLibraryIds]를 조합한 실제 팔레트 색상(선택한 라이브러리가 3개 미만이면
     *  그만큼만) — 저장하지 않고 매번 계산한다. */
    val paletteColors: List<Long> get() = deriveLibraryPalette(libraries, activeLibraryIds)

    private fun defaultLibraries(): List<ColorLibrary> =
        DefaultFavorites.chunked(LibraryColorCount).mapIndexed { i, colors ->
            ColorLibrary(id = "default-${i + 1}", name = "라이브러리 ${i + 1}", colors = colors)
        }

    /** 손가락 수([GestureFingers])와 동작마다 고른 기능. 고른 적이 없으면 [defaultGesture]. */
    fun gesture(fingers: Int, motion: GestureMotion): GestureAction =
        prefs.getString(gestureKey(fingers, motion), null)?.let { runCatching { GestureAction.valueOf(it) }.getOrNull() } ?: defaultGesture(fingers, motion)
    fun setGesture(fingers: Int, motion: GestureMotion, action: GestureAction) =
        prefs.edit().putString(gestureKey(fingers, motion), action.name).apply()

    // 한 번 터치는 예전 버전에서 고른 값을 그대로 이어 쓴다.
    private fun gestureKey(fingers: Int, motion: GestureMotion) = when {
        motion == GestureMotion.TAP && fingers == 2 -> KEY_GESTURE_2TAP
        motion == GestureMotion.TAP && fingers == 3 -> KEY_GESTURE_3TAP
        else -> "gesture_${fingers}_${motion.name}"
    }

    /** 스케치북 목록 표지 크기 — 크게/작게 중 사용자가 고르면, 실제 한 줄에 몇 개가 들어가는지는 화면
     *  폭에 맞춰 자동으로 계산된다(GridCells.Adaptive, 2026-08-27). 예전엔 3/4/5열을 직접 골랐었다 —
     *  기존 사용자의 그 값은 Int로 저장돼 있어 같은 키를 Boolean으로 읽으면 크래시 나므로 새 키를 쓴다. */
    var largeCovers: Boolean
        get() = prefs.getBoolean(KEY_COVER_SIZE_LARGE, true)
        set(value) = prefs.edit().putBoolean(KEY_COVER_SIZE_LARGE, value).apply()

    /** 스케치북 화면에서 마지막으로 쓰던 브러시 색상/굵기/투명도 — 앱을 다시 켜도 이어서 쓸 수 있게
     *  저장한다. 지우개를 쓰던 중이었어도 다시 들어오면 붓부터 시작한다. */
    var brushColor: Long
        get() = prefs.getLong(KEY_BRUSH_COLOR, DefaultFavorites[0])
        set(value) = prefs.edit().putLong(KEY_BRUSH_COLOR, value).apply()

    /** 손으로 옮겨 둔 버튼바 자리. [screen]은 어느 화면의 어느 방향인지. 옮긴 적이 없으면 null. 이 기기에만 둔다. */
    fun toolbarDock(screen: String): ToolbarDock? =
        prefs.getString(KEY_TOOLBAR_DOCK + screen, null)?.let { runCatching { ToolbarDock.valueOf(it) }.getOrNull() }
    fun setToolbarDock(screen: String, dock: ToolbarDock) = prefs.edit().putString(KEY_TOOLBAR_DOCK + screen, dock.name).apply()

    /** 마지막으로 쓰던 붓. 일기, 개인 스케치북, 공유 스케치북이 같이 쓴다. 이 기기에만 둔다. */
    var lastBrush: BrushType
        get() = prefs.getString(KEY_LAST_BRUSH, null)?.let { runCatching { BrushType.valueOf(it) }.getOrNull() } ?: BrushType.PEN
        set(value) = prefs.edit().putString(KEY_LAST_BRUSH, value.name).apply()

    fun brushSize(type: BrushType): Float = prefs.getFloat(KEY_BRUSH_SIZE_PREFIX + type.name, defaultBrushSize(type))
    fun setBrushSize(type: BrushType, value: Float) = prefs.edit().putFloat(KEY_BRUSH_SIZE_PREFIX + type.name, value).apply()

    fun brushOpacity(type: BrushType): Float = prefs.getFloat(KEY_BRUSH_OPACITY_PREFIX + type.name, 100f)
    fun setBrushOpacity(type: BrushType, value: Float) = prefs.edit().putFloat(KEY_BRUSH_OPACITY_PREFIX + type.name, value).apply()

    var eraserSize: Float
        get() = prefs.getFloat(KEY_ERASER_SIZE, Dimens.Brush.eraserWidth)
        set(value) = prefs.edit().putFloat(KEY_ERASER_SIZE, value).apply()

    var eraserOpacity: Float
        get() = prefs.getFloat(KEY_ERASER_OPACITY, 100f)
        set(value) = prefs.edit().putFloat(KEY_ERASER_OPACITY, value).apply()

    var eraserBlur: Float
        get() = prefs.getFloat(KEY_ERASER_BLUR, 0f)
        set(value) = prefs.edit().putFloat(KEY_ERASER_BLUR, value).apply()

    /** 마지막으로 구글 계정 백업과 설정값을 맞춘 시각(0 = 한 번도 안 함) — 클라우드 설정값의
     *  updatedAt과 비교해서 더 최신이면 받아올지 판단하는 데 쓴다. 설정값은 필드마다 따로가
     *  아니라 통째로 한 항목으로 동기화하므로, 이 값 하나면 충분하다. */
    var settingsSyncedAt: Long
        get() = prefs.getLong(KEY_SETTINGS_SYNCED_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_SETTINGS_SYNCED_AT, value).apply()

    /** 마지막으로 계정과 맞춘 설정 내용을 나타내는 값. 지금 내용과 다르면 아직 안 올린 변경이 있다. */
    var settingsSyncedMark: String?
        get() = prefs.getString(KEY_SETTINGS_SYNCED_MARK, null)
        set(value) = prefs.edit().putString(KEY_SETTINGS_SYNCED_MARK, value).apply()

    private fun defaultBrushSize(type: BrushType): Float = when (type) {
        BrushType.BALL, BrushType.PEN -> Dimens.Brush.penWidth
        BrushType.CRAYON -> Dimens.Brush.crayonWidth
        BrushType.WATER, BrushType.WATER_DRY -> Dimens.Brush.waterWidth
        BrushType.INK -> Dimens.Brush.inkWidth
        BrushType.GOUACHE -> Dimens.Brush.gouacheWidth
        BrushType.OIL -> Dimens.Brush.oilWidth
    }

    companion object {
        private const val KEY_NICK = "nickname"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_FAVS = "fav_colors"
        private const val KEY_QUICK_FAVS = "quick_fav_colors"
        private const val KEY_GESTURE_2TAP = "gesture_2tap"
        private const val KEY_GESTURE_3TAP = "gesture_3tap"
        private const val KEY_GRID_COLUMNS = "grid_columns" // 더 안 씀(옛 3/4/5열 값, Int) — largeCovers가 새 키를 씀
        private const val KEY_COVER_SIZE_LARGE = "cover_size_large"
        private const val KEY_BRUSH_COLOR = "brush_color"
        private const val KEY_BRUSH_SIZE_PREFIX = "brush_size_"
        private const val KEY_BRUSH_OPACITY_PREFIX = "brush_opacity_"
        private const val KEY_ERASER_SIZE = "eraser_size"
        private const val KEY_ERASER_OPACITY = "eraser_opacity"
        private const val KEY_ERASER_BLUR = "eraser_blur"
        private const val KEY_SETTINGS_SYNCED_AT = "settings_synced_at"
        private const val KEY_SETTINGS_SYNCED_MARK = "settings_synced_mark"
        private const val KEY_TOOLBAR_DOCK = "toolbar_dock_"
        private const val KEY_LAST_BRUSH = "last_brush"
        private const val KEY_LIBRARIES = "color_libraries"
        private const val KEY_ACTIVE_LIBRARIES = "active_color_libraries"
        const val QuickFavoritesCount = 3
        val DefaultFavorites = listOf(
            0xFF1E2D4CL, 0xFFACBDAAL, 0xFFE05454L, 0xFFE0A53CL, 0xFF6E9646L,
            0xFF000000L, 0xFFFFFFFFL, 0xFF808080L, 0xFF2B4C9BL, 0xFF4DABF7L,
            0xFF4ECDC4L, 0xFF9775FAL, 0xFFCE7A7AL, 0xFFFF8FA3L, 0xFFFFD93DL,
            0xFF6B4226L, 0xFF2F5233L, 0xFF4B0082L, 0xFFD3D3D3L, 0xFFFF7F50L,
            0xFFB8860BL,
        )
    }
}
