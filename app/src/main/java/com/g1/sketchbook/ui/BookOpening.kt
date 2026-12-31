package com.g1.sketchbook.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.g1.sketchbook.sketchbook.Sketchbook
import com.g1.sketchbook.sketchbook.SketchbookCover
import com.g1.sketchbook.sketchbook.SketchbookCoverShape
import com.g1.sketchbook.sketchbook.SketchbookRepository
import com.g1.sketchbook.sketchbook.bgDrawable
import com.g1.sketchbook.ui.theme.Dimens
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 홈에서 연 책 한 권 — 나갈 때 같은 자리로 덮으며 돌아가려고 책을 덮을 때까지 들고 있는다. */
class OpenedBook(
    val book: Sketchbook,
    /** 표지가 있던 자리(화면 전체 기준 px). */
    val cover: Rect,
    val color: Color,
    val photo: ImageBitmap?,
    /** 펼친 화면에 보일 쪽 그림. 백그라운드에서 불린다. */
    val loadPage: (landscape: Boolean) -> Bitmap?,
)

/** 책 펼치기·덮기 움직임. 화면 전환 위에 덮어 그리므로 [BookOpeningOverlay]를 가장 위에 둔다. */
class BookOpening(private val scope: CoroutineScope) {
    var opened by mutableStateOf<OpenedBook?>(null)
        private set
    internal var showing by mutableStateOf(false)
        private set
    /** 움직이는 동안에는 아래 화면이 눌리지 않게 막는다. */
    internal var blocking by mutableStateOf(false)
        private set
    internal var page by mutableStateOf<ImageBitmap?>(null)
        private set
    /** 0 = 덮인 표지, 1 = 다 펼친 화면. */
    internal val progress = Animatable(0f)
    internal val alpha = Animatable(0f)
    internal var screen by mutableStateOf(IntSize.Zero)
    private var openedOn = IntSize.Zero
    private var opening = false
    private var closing = false
    private var job: Job? = null

    /** 표지를 펼친 다음 [onOpened]로 실제 화면을 연다. */
    fun open(book: OpenedBook, onOpened: () -> Unit) {
        if (opening || closing) return
        opening = true
        opened = book
        openedOn = screen
        page = null
        blocking = true
        job?.cancel()
        job = scope.launch {
            progress.snapTo(0f)
            alpha.snapTo(1f)
            showing = true
            launch { page = load(book) }
            progress.animateTo(1f, tween(850, easing = LinearEasing))
            onOpened()
            // 캔버스가 뜨는 동안의 멈칫함이 안 보이도록 첫 화면이 그려진 뒤에 걷어 낸다.
            repeat(2) { withFrameNanos { } }
            opening = false
            blocking = false
            alpha.animateTo(0f, tween(220))
            showing = false
        }
    }

    /** [onClosed]로 화면을 닫고 표지를 덮는다. 홈에서 연 책이 아니거나 그사이 화면을 돌렸으면 바로 닫는다. */
    fun close(onClosed: () -> Unit) {
        if (closing) return
        val book = opened
        if (book == null || opening || screen != openedOn) {
            job?.cancel()
            finish()
            onClosed()
            return
        }
        closing = true
        blocking = true
        job?.cancel()
        job = scope.launch {
            alpha.snapTo(0f)
            progress.snapTo(1f)
            page = load(book)
            showing = true
            alpha.animateTo(1f, tween(120))
            onClosed()
            repeat(2) { withFrameNanos { } }
            progress.animateTo(0f, tween(700, easing = LinearEasing))
            finish()
        }
    }

    private fun finish() {
        opened = null; page = null
        showing = false; blocking = false
        opening = false; closing = false
    }

    private suspend fun load(book: OpenedBook): ImageBitmap? = withContext(Dispatchers.IO) {
        // 그림을 못 읽어도(메모리 부족 포함) 빈 종이로 펼친다.
        runCatching { book.loadPage(screen.width > screen.height)?.asImageBitmap() }.getOrNull()
    }
}

/** 없으면(미리보기 등) 움직임 없이 바로 연다. */
val LocalBookOpening = staticCompositionLocalOf<BookOpening?> { null }

private val TurnEasing = CubicBezierEasing(0.5f, 0f, 0.3f, 1f)
private val PaperColor = Color(0xFFFBF6EA)

@Composable
fun BookOpeningOverlay(state: BookOpening) {
    if (state.blocking) {
        BackHandler { }
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        })
    }
    val opened = state.opened ?: return
    if (!state.showing) return
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val bars = WindowInsets.systemBars
    val target = remember(opened, state.screen, density, bars, direction) {
        with(density) {
            val gap = Dimens.Canvas.outerPadding.toPx()
            fitPage(
                Rect(
                    bars.getLeft(this, direction) + gap, bars.getTop(this) + gap,
                    state.screen.width - bars.getRight(this, direction) - gap, state.screen.height - bars.getBottom(this) - gap,
                ),
                opened.book.size.ratio,
            )
        }
    }
    val background = MaterialTheme.colorScheme.background
    fun grow() = FastOutSlowInEasing.transform(((state.progress.value - 0.08f) / 0.92f).coerceIn(0f, 1f))
    fun turn() = TurnEasing.transform(state.progress.value.coerceIn(0f, 1f))
    // 90도를 넘으면 표지 안쪽 면이 보인다(150도까지 돈다).
    val inside by remember(state) { derivedStateOf { turn() * CoverTurn > 90f } }

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = state.alpha.value }.drawBehind { drawRect(background, alpha = grow()) }) {
        Box(
            Modifier.layout { measurable, constraints ->
                val g = grow()
                val left = lerp(opened.cover.left, target.left, g)
                val top = lerp(opened.cover.top, target.top, g)
                val w = lerp(opened.cover.width, target.width, g).toInt().coerceAtLeast(1)
                val h = lerp(opened.cover.height, target.height, g).toInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(left.toInt(), top.toInt()) }
            },
        ) {
            Box(
                Modifier.matchParentSize().graphicsLayer {
                    shape = RoundedCornerShape(topEnd = 14.dp * (1f - grow()), bottomEnd = 14.dp * (1f - grow()))
                    clip = true
                }.background(PaperColor),
            ) {
                state.page?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds) }
            }
            Box(
                Modifier.matchParentSize().graphicsLayer {
                    val t = turn()
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    rotationY = -CoverTurn * t
                    cameraDistance = 21f * this.density
                    alpha = ((1f - t) / 0.2f).coerceIn(0f, 1f)
                },
            ) {
                if (inside) {
                    Box(Modifier.matchParentSize().clip(SketchbookCoverShape).background(lerp(opened.color, Color.White, 0.45f)))
                } else {
                    SketchbookCover(Modifier.matchParentSize(), opened.color, opened.photo?.let { BitmapPainter(it) })
                }
            }
        }
    }
}

private const val CoverTurn = 150f

/** [area] 안에 쪽을 가득 맞춘 자리. 캔버스와 같이 쪽의 긴 변을 화면의 긴 변에 맞춘다. */
internal fun fitPage(area: Rect, pageRatio: Float): Rect {
    val ratio = if ((area.width > area.height) != (pageRatio > 1f)) 1f / pageRatio else pageRatio
    val w = min(area.width, area.height * ratio)
    val h = w / ratio
    return Rect(area.center.x - w / 2, area.center.y - h / 2, area.center.x + w / 2, area.center.y + h / 2)
}

/** 마지막으로 보던 쪽을 종이 위에 그린 작은 그림. 캔버스처럼 화면 방향에 맞춰 90도 돌린다. */
fun renderBookPage(ctx: Context, repo: SketchbookRepository, book: Sketchbook, landscape: Boolean): Bitmap {
    val pageW = book.size.pxW()
    val pageH = book.size.pxH()
    val scale = 1400f / max(pageW, pageH)
    val w = (pageW * scale).toInt()
    val h = (pageH * scale).toInt()
    val turned = (pageW > pageH) != landscape
    val out = Bitmap.createBitmap(if (turned) h else w, if (turned) w else h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    if (turned) { c.translate(h.toFloat(), 0f); c.rotate(90f) }
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    BitmapFactory.decodeResource(ctx.resources, bgDrawable(book.bgKey))?.let { paper ->
        val turnPaper = (paper.width > paper.height) != (w > h)
        val pw = if (turnPaper) paper.height else paper.width
        val ph = if (turnPaper) paper.width else paper.height
        val s = max(w.toFloat() / pw, h.toFloat() / ph)
        val m = Matrix()
        m.postTranslate(-paper.width / 2f, -paper.height / 2f)
        if (turnPaper) m.postRotate(90f)
        m.postScale(s, s)
        m.postTranslate(w / 2f, h / 2f)
        c.drawBitmap(paper, m, paint)
    }
    val page = repo.lastPage(book.id).coerceIn(0, (book.pageCount - 1).coerceAtLeast(0))
    repo.loadPageThumb(book.id, page, 700)?.let { c.drawBitmap(it, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), paint) }
    return out
}
