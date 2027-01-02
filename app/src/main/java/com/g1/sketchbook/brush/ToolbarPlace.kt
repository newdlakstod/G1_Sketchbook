package com.g1.sketchbook.brush

import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.g1.sketchbook.data.SessionStore
import kotlin.math.max
import kotlin.math.min
import kotlin.reflect.KProperty

/** 옆으로 세운 버튼바가 종이를 가리지 않는 데 드는 폭(dp): 바깥 여백 8 + 막대 46 + 틈 2. */
private const val SIDE_BAR_ROOM = 56f
internal val SideBarRoom = SIDE_BAR_ROOM.dp

/** 버튼바를 처음 둘 자리. 종이 옆에 버튼바가 들어갈 빈 곳이 있으면 왼쪽, 없으면 위. 크기는 dp이고 [pageRatio]는 종이의 가로/세로. */
internal fun startDock(width: Float, height: Float, pageRatio: Float): ToolbarDock {
    if (width <= height) return ToolbarDock.TOP
    val long = max(pageRatio, 1f / pageRatio)   // 캔버스는 종이의 긴 변을 화면의 긴 변에 맞춘다.
    val side = (width - min(width, height * long)) / 2f
    return if (side >= SIDE_BAR_ROOM) ToolbarDock.LEFT else ToolbarDock.TOP
}

/** 버튼바 자리. 값을 바꾸면(손으로 옮기면) 기억해서 다음에도 거기서 시작한다. */
class ToolbarPlace internal constructor(start: ToolbarDock, private val save: (ToolbarDock) -> Unit) {
    private var dock by mutableStateOf(start)
    operator fun getValue(owner: Any?, property: KProperty<*>) = dock
    operator fun setValue(owner: Any?, property: KProperty<*>, value: ToolbarDock) { dock = value; save(value) }
}

/** [screen]은 기억할 이름(가로와 세로는 따로 기억한다). [pageRatio]가 null이면 늘 위에서 시작한다. */
@Composable
internal fun rememberToolbarPlace(session: SessionStore?, screen: String, pageRatio: Float?): ToolbarPlace {
    val view = LocalView.current
    val density = LocalDensity.current.density
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val name = screen + if (wide) "_wide" else "_tall"
    return remember(session, name) {
        // 그리는 화면은 상태바와 내비게이션 바 자리까지 쓰므로 창 전체의 크기를 잰다.
        val window = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) view.context.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
            else Rect(0, 0, view.rootView.width, view.rootView.height)
        val start = session?.toolbarDock(name)
            ?: pageRatio?.let { startDock(window.width() / density, window.height() / density, it) } ?: ToolbarDock.TOP
        ToolbarPlace(start) { session?.setToolbarDock(name, it) }
    }
}
