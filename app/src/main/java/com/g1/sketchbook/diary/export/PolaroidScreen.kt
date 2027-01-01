package com.g1.sketchbook.diary.export

import android.content.Context
import android.graphics.Bitmap
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.g1.sketchbook.R
import com.g1.sketchbook.brush.AboveAnchor
import com.g1.sketchbook.brush.BrushType
import com.g1.sketchbook.brush.BrushView
import com.g1.sketchbook.brush.EraserSizeRange
import com.g1.sketchbook.brush.FavoritesGridPopup
import com.g1.sketchbook.brush.IconSliderRow
import com.g1.sketchbook.brush.brushSizeRange
import com.g1.sketchbook.data.SessionStore
import com.g1.sketchbook.data.deriveLibraryPalette

private val CardRatio = PolaroidSpec.card.width / PolaroidSpec.card.height

/** 폴라로이드 꾸미기 화면. 사진 아래 흰 칸에만 쓰고 그릴 수 있고, 꾸민 내용은 저장된 이미지에만 남는다.
 *  노트에서 열면 [date]가 null이고 날짜를 넣는 스위치가 없다. [bitmap]은 화면에 쓰는 그림이고, 저장할 때는 [loadFull]로 원래 크기를 다시 읽는다. */
@Composable
internal fun PolaroidScreen(date: String?, bitmap: Bitmap, loadFull: () -> Bitmap?, onClose: () -> Unit, previewMode: Boolean = false, startWithDate: Boolean = true,
                            saveName: String = "daymory_${date}_polaroid") {
    val ctx = LocalContext.current
    val typeface = remember(ctx) { handwriting(ctx) }
    val photoPaint = remember(bitmap) { coverPaint(bitmap, PolaroidSpec.photo) }
    val session = remember(ctx) { if (previewMode) null else SessionStore(ctx) }
    val favorites = remember(session) { session?.quickFavorites ?: SessionStore.DefaultFavorites.take(SessionStore.QuickFavoritesCount) }
    val palette = remember(session) { session?.let { deriveLibraryPalette(it.libraries, it.activeLibraryIds) } ?: SessionStore.DefaultFavorites }

    var view by remember { mutableStateOf<BrushView?>(null) }
    var showDate by remember { mutableStateOf(startWithDate) }
    var whole by remember { mutableStateOf(false) }   // 전체 보기(그리기 꺼짐) / 크게 쓰기
    var brush by remember { mutableStateOf(BrushType.PEN) }
    var erasing by remember { mutableStateOf(false) }
    var color by remember { mutableLongStateOf(favorites.first()) }
    var penSize by remember { mutableFloatStateOf(8f) }
    var pencilSize by remember { mutableFloatStateOf(6f) }
    var eraserSize by remember { mutableFloatStateOf(40f) }
    var touching by remember { mutableStateOf(false) }
    var hasInk by remember { mutableStateOf(false) }   // 흰 칸에 지금 남아 있는 필기가 있는지(다 지우면 false)
    var askLeave by remember { mutableStateOf(false) }
    val exporter = rememberExporter(onClose)

    val size = when { erasing -> eraserSize; brush == BrushType.PEN -> penSize; else -> pencilSize }

    ExportScaffold(
        "폴라로이드 꾸미기", exporter.saving, canSave = true,
        onBack = { if (hasInk) askLeave = true else onClose() },
        onSave = {
            val ink = view?.exportContent()
            val shownDate = date?.takeIf { showDate }
            exporter.save(saveName) { renderPolaroid(loadFull() ?: bitmap, ink, shownDate, typeface) }
        },
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val margin = 12.dp
            val roomW = maxWidth - margin * 2
            val roomH = maxHeight - margin * 2
            // 크게 쓰기: 폭을 채우되 흰 칸이 화면 높이의 40%와 남은 자리를 넘지 않게 한다.
            val stripLimit = minOf(LocalConfiguration.current.screenHeightDp.dp * 0.4f, roomH)
            val stripRatio = PolaroidSpec.card.width / (PolaroidSpec.card.height - PolaroidSpec.photo.bottom)
            val cardW = if (whole) minOf(roomW, roomH * CardRatio) else minOf(roomW, stripLimit * stripRatio)
            val cardH = cardW / CardRatio
            val k = cardW / PolaroidSpec.card.width   // 카드 좌표 1 = k dp
            Box(
                Modifier.fillMaxSize().padding(margin)
                    .wrapContentSize(if (cardH <= roomH) Alignment.Center else Alignment.BottomCenter, unbounded = true),
            ) {
                Box(Modifier.size(cardW, cardH).shadow(4.dp).background(Color(POLAROID_CARD))) {
                    Canvas(Modifier.fillMaxSize()) {
                        val scale = this.size.width / PolaroidSpec.card.width
                        drawIntoCanvas {
                            val c = it.nativeCanvas
                            c.save()
                            c.scale(scale, scale)
                            drawPolaroidCard(c, photoPaint, date?.takeIf { showDate }, typeface)
                            c.restore()
                        }
                    }
                    val ink = PolaroidSpec.ink
                    Box(Modifier.offset(k * ink.left, k * ink.top).size(k * ink.width, k * ink.height)) {
                        if (!hasInk && !touching && !whole) WritingHint()
                        AndroidView(
                            modifier = Modifier.fillMaxSize().clip(InsideEdge),
                            factory = { c ->
                                val v = BrushView(c).apply {
                                    // 투명한 종이: 아래에 깔린 카드와 날짜가 그대로 비친다.
                                    paper = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888)
                                    locked = true
                                    initCanvas(ink.width.toInt(), ink.height.toInt())
                                }
                                view = v
                                SingleTouchFrame(c).apply { addView(v) }
                            },
                            update = { frame ->
                                val v = frame.getChildAt(0) as BrushView
                                v.brush = brush; v.color = color.toInt(); v.strokeSize = size; v.erasing = erasing
                                v.drawEnabled = !whole && !exporter.saving
                                v.onStrokeEnd = { hasInk = v.hasDrawing() }
                                frame.onTouching = { touching = it }
                            },
                        )
                        if (whole) Box(Modifier.fillMaxSize().clickable(onClickLabel = "크게 쓰기") { whole = false })
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (date != null) SwitchPill("날짜 넣기", showDate) { showDate = it }
            Surface(onClick = { whole = !whole }, shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                Box(Modifier.height(44.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text(if (whole) "크게 쓰기" else "전체 보기", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Surface(
            Modifier.align(Alignment.CenterHorizontally).padding(start = 10.dp, end = 10.dp, bottom = 12.dp).widthIn(max = 480.dp),
            shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp,
        ) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val faded = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                val strong = MaterialTheme.colorScheme.onSurface
                // 전체 보기에서 도구를 고르면 바로 쓸 수 있게 크게 쓰기로 돌아간다.
                fun pick(b: BrushType?) { if (b == null) erasing = true else { brush = b; erasing = false }; whole = false }
                ToolCell("되돌리기", { view?.undo() }) { Icon(Icons.AutoMirrored.Filled.Undo, null, tint = strong) }
                ToolCell("다시 실행", { view?.redo() }) { Icon(Icons.AutoMirrored.Filled.Redo, null, tint = strong) }
                VerticalDivider(Modifier.height(24.dp))
                listOf(
                    Triple("펜", R.drawable.brush_fountain, BrushType.PEN), Triple("색연필", R.drawable.brush_pencil, BrushType.CRAYON),
                    Triple("지우개", R.drawable.brush_eraser, null),
                ).forEach { (label, icon, type) ->
                    val on = if (type == null) erasing else !erasing && brush == type
                    ToolCell(label, { pick(type) }) {
                        Image(painterResource(icon), null, Modifier.size(25.dp), colorFilter = ColorFilter.tint(if (on) strong else faded))
                    }
                }
                VerticalDivider(Modifier.height(24.dp))
                favorites.forEachIndexed { i, c ->
                    val on = !erasing && color == c
                    ToolCell("색 ${i + 1}", { color = c; erasing = false; whole = false }) {
                        Box(
                            Modifier.size(26.dp).border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color(0x33000000), CircleShape)
                                .padding(if (on) 4.dp else 1.dp).clip(CircleShape).background(Color(c)),
                        )
                    }
                }
                val anchor = with(LocalDensity.current) { AboveAnchor(8.dp.roundToPx(), 12.dp.roundToPx()) }
                var paletteOpen by remember { mutableStateOf(false) }
                ToolCell("팔레트", { paletteOpen = true }) {
                    Icon(Icons.Filled.Palette, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (paletteOpen) Popup(anchor, { paletteOpen = false }, PopupProperties(focusable = true)) {
                        FavoritesGridPopup(palette, color, erasing, onColor = { color = it; erasing = false; whole = false; paletteOpen = false }, onManage = null)
                    }
                }
                var sizeOpen by remember { mutableStateOf(false) }
                ToolCell("굵기", { sizeOpen = true }) {
                    Box(Modifier.size(26.dp).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size((4f + size / 6f).coerceAtMost(18f).dp).background(if (erasing) faded else strong, CircleShape))
                    }
                    if (sizeOpen) Popup(anchor, { sizeOpen = false }, PopupProperties(focusable = true)) {
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
                            Box(Modifier.width(260.dp).padding(horizontal = 16.dp, vertical = 10.dp)) {
                                IconSliderRow(
                                    Icons.Filled.LineWeight, "굵기", "%.0f".format(size), size,
                                    if (erasing) EraserSizeRange else brushSizeRange(brush),
                                    onChange = { if (erasing) eraserSize = it else if (brush == BrushType.PEN) penSize = it else pencilSize = it },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text("꾸민 내용이 사라져요") },
            confirmButton = { TextButton(onClick = { askLeave = false; onClose() }) { Text("나가기") } },
            dismissButton = { TextButton(onClick = { askLeave = false }) { Text("계속 꾸미기") } },
        )
    }
}

/** 쓸 수 있는 자리를 알려 주는 점선. 저장 이미지에는 들어가지 않는다. */
@Composable
private fun WritingHint() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(1.dp)) {
            val dash = 6.dp.toPx()
            drawRoundRect(
                Color(0xFF00806F), cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
            )
        }
        Text("여기에 쓰거나 그려보세요", fontSize = 14.sp, color = Color(0xFF858585))
    }
}

/** 도구막대 한 칸. 아이콘보다 넓은 칸 전체가 눌린다. */
@Composable
private fun RowScope.ToolCell(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** [BrushView]가 종이 가장자리에 그리는 얇은 테두리를 가린다 — 흰 칸은 카드와 이어져 보여야 한다. */
private val InsideEdge = GenericShape { size, _ -> addRect(Rect(0f, 0f, size.width, size.height).deflate(3f)) }

private fun BrushView.hasDrawing(): Boolean {
    val bmp = exportContent() ?: return false
    val pixels = IntArray(bmp.width * bmp.height)
    bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    return inkBounds(pixels, bmp.width, bmp.height).also { bmp.recycle() } != null
}

/** 첫 손가락만 안쪽 [BrushView]에 넘긴다. 두 번째 손가락부터는 확대·이동 제스처가 되어 흰 칸이 움직이기 때문이다.
 *  첫 손가락을 먼저 떼면 거기서 획을 끝내고, 모두 뗄 때까지 나머지 손가락은 무시한다. */
private class SingleTouchFrame(context: Context) : FrameLayout(context) {
    var onTouching: (Boolean) -> Unit = {}
    private var firstId = 0
    private var ended = false

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { firstId = e.getPointerId(0); ended = false; onTouching(true) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onTouching(false)
            MotionEvent.ACTION_POINTER_DOWN -> return true
            MotionEvent.ACTION_POINTER_UP -> {
                if (!ended && e.getPointerId(e.actionIndex) == firstId) {
                    ended = true
                    val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                }
                return true
            }
        }
        return if (ended) true else super.dispatchTouchEvent(e)
    }
}
