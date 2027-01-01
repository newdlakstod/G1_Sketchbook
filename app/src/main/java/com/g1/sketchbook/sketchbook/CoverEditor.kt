package com.g1.sketchbook.sketchbook

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.g1.sketchbook.brush.AboveAnchor
import com.g1.sketchbook.brush.ColorPickerCard
import com.g1.sketchbook.brush.IconBookLine
import com.g1.sketchbook.brush.IconColorRing
import com.g1.sketchbook.readmode.composePageBitmap
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.theme.DaymoryTeal
import com.g1.sketchbook.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CoverTabs = listOf("색", "사진", "내 그림")

/** 바로 고를 수 있는 표지 색. 첫 번째가 기본색이다. */
private val CoverSwatches = listOf(
    0xFFFFBF2A to "노랑", 0xFFE58B6B to "살구", 0xFFD9A5A5 to "분홍", 0xFF7FA99B to "초록", 0xFF8FB3CC to "하늘",
    0xFF1E2D4C to "남색", 0xFFCEC0BB to "회갈색", 0xFFF6F1E6 to "미색", 0xFF8A6A4F to "갈색",
)

/** 표지에서 바꾼 것. 저장을 눌러야 책에 반영된다. */
internal data class CoverEditSelection(val color: Long?, val removeCover: Boolean = false) {
    /** 색을 고르면 사진 표지는 뺀다. 둘 다 있으면 사진이 색을 가린다. */
    fun withColor(value: Long) = copy(color = value, removeCover = true)
    fun imageApplied() = copy(removeCover = false)
    fun requestImageRemoval() = copy(removeCover = true)
}

/** 표지 꾸미기(2027-01-02 사용자가 고른 1안). 큰 표지를 보면서 색, 사진, 내 그림 중에서 고르고 이름도 표지 아래에서 바로 고친다.
 *  고른 것은 바로 큰 표지에 보이고 저장을 눌러야 남는다. 종이 재질과 크기는 이미 그린 쪽에 쓰이므로 여기서 바꾸지 않는다.
 *  움직임은 21st.dev의 Glide Pill Tabs(미끄러지는 알약)와 Animated Color Selector(튀어 오르는 테두리)를 참고했다. */
@Composable
internal fun EditCoverDialog(
    book: Sketchbook,
    repo: SketchbookRepository?,
    onCancel: () -> Unit,
    onSave: (name: String, newCover: Bitmap?, removeCover: Boolean, newColor: Long?) -> Unit,
    onToggleFav: () -> Unit,
    onDelete: () -> Unit,
    /** 이 책을 읽기모드로 연다 — null이면 버튼이 안 보인다. */
    onRead: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(book.id) { mutableStateOf(book.name) }
    var existingCover by remember(book.id) { mutableStateOf<Bitmap?>(null) }
    var tab by remember(book.id) { mutableIntStateOf(0) }
    LaunchedEffect(book.id, book.coverVersion, repo) {
        existingCover = withContext(Dispatchers.IO) { repo?.loadCover(book.id) }
        if (existingCover != null) tab = 1
    }
    var selection by remember(book.id) { mutableStateOf(CoverEditSelection(book.coverColor)) }
    // 새로 고른 표지 그림과, 범위를 다시 고를 때 쓰는 자르기 전 그림.
    var pickedCover by remember(book.id) { mutableStateOf<Bitmap?>(null) }
    var source by remember(book.id) { mutableStateOf<Bitmap?>(null) }
    var pickedPage by remember(book.id) { mutableIntStateOf(-1) }
    var cropping by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val cover = pickedCover ?: existingCover.takeUnless { selection.removeCover }
    val color = selection.color?.let { Color(it) } ?: DefaultSketchbookCoverColor

    fun useImage(whole: Bitmap, cropped: Bitmap, page: Int) {
        source = whole; pickedCover = cropped; pickedPage = page; selection = selection.imageApplied()
    }
    fun dropImage() { pickedCover = null; source = null; pickedPage = -1 }

    val pickImage = rememberLauncherForActivityResult(remember { ActivityResultContracts.PickVisualMedia() }) { uri: Uri? ->
        if (uri != null) scope.launch {
            loading = true; error = null
            val decoded = withContext(Dispatchers.IO) { runCatching { decodeCoverBitmap(context, uri, 1600) }.getOrNull() }
            loading = false
            if (decoded != null) { pickedPage = -1; cropping = decoded }
            else error = "이미지를 불러오지 못했습니다. 다른 이미지를 선택해주세요."
        }
    }

    // 갤러리에 다녀온 직후 새 Dialog를 하나 더 열면 일부 기기에서 창이 붙지 않았다(2026-08-20). 창 하나 안에서 내용만 바꾼다.
    Dialog(onDismissRequest = { if (cropping != null) cropping = null else onCancel() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        cropping?.let { raw ->
            CoverImageCropContent(raw, Dimens.Home.coverRatio, onApply = { useImage(raw, it, pickedPage); cropping = null }, onCancel = { cropping = null })
            return@Dialog
        }
        // 표지가 바뀌면 살짝 들렸다 내려앉는다.
        val lift = remember { Animatable(0f) }
        var first by remember { mutableStateOf(true) }
        LaunchedEffect(color, pickedCover, selection.removeCover) {
            if (first) { first = false; return@LaunchedEffect }
            lift.snapTo(1f); lift.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
        }
        val rise = remember { Animatable(1f) }
        LaunchedEffect(Unit) { rise.animateTo(0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) }

        val bigCover: @Composable (Modifier) -> Unit = { size ->
            val shown by animateColorAsState(color, tween(260), label = "표지색")
            Crossfade(cover, size.aspectRatio(Dimens.Home.coverRatio).graphicsLayer {
                scaleX = 1f + 0.05f * lift.value; scaleY = scaleX; rotationY = -10f * lift.value; cameraDistance = 14f * density
            }.shadow(14.dp, SketchbookCoverShape, clip = false), tween(260), label = "표지 그림") { image ->
                SketchbookCover(Modifier.fillMaxSize(), shown, image?.let { BitmapPainter(it.asImageBitmap()) })
            }
        }
        val nameField: @Composable () -> Unit = { CoverName(name) { name = it } }
        val choices: @Composable ColumnScope.() -> Unit = {
            CoverTabBar(tab) { tab = it }
            Spacer(Modifier.height(14.dp))
            AnimatedContent(tab, transitionSpec = {
                val way = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(220)) { it / 5 * way } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(160)) { -it / 5 * way } + fadeOut(tween(120))) using SizeTransform(clip = false)
            }, label = "고르는 칸") { at ->
                Box(Modifier.fillMaxWidth().heightIn(min = 116.dp), contentAlignment = Alignment.TopCenter) {
                    when (at) {
                        0 -> CoverColors(color.toArgb().toLong() and 0xFFFFFFFFL, cover == null) { dropImage(); selection = selection.withColor(it) }
                        1 -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            WideButton(Icons.Filled.AddPhotoAlternate, if (loading) "불러오는 중" else if (cover != null) "다른 사진 고르기" else "사진 고르기") {
                                if (!loading) { error = null; pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                            }
                            if (cover != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                source?.let { raw -> SmallButton(Icons.Filled.Crop, "범위 고르기") { cropping = raw } }
                                SmallButton(Icons.Filled.HideImage, "사진 빼기") { dropImage(); selection = selection.requestImageRemoval() }
                            }
                            error?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
                        }
                        else -> CoverPages(book, repo, pickedPage, onRange = source?.takeIf { pickedPage >= 0 }?.let { raw -> { cropping = raw } }) { page, whole ->
                            useImage(whole, whole.centerCrop(Dimens.Home.coverRatio), page)
                        }
                    }
                }
            }
        }
        val actions: @Composable () -> Unit = {
            // 읽기는 이 창을 닫으므로, 저장하지 않은 것이 있으면 막아 둔다.
            val untouched = name == book.name && pickedCover == null && selection == CoverEditSelection(book.coverColor)
            Row(Modifier.fillMaxWidth()) {
                onRead?.let { CoverAction(IconBookLine, "읽기", enabled = untouched, onClick = it) }
                CoverAction(if (book.fav) Icons.Filled.Star else Icons.Filled.StarBorder, "즐겨찾기", if (book.fav) Color(0xFFE0A100) else MaterialTheme.colorScheme.onSurface, onClick = onToggleFav)
                CoverAction(Icons.Filled.Delete, "삭제", MaterialTheme.colorScheme.error, onClick = onDelete)
            }
        }
        val header: @Composable () -> Unit = {
            val ready = name.isNotBlank() && !loading
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
                IconButton(onCancel, Modifier.align(Alignment.CenterStart)) { Icon(Icons.Filled.Close, "저장하지 않고 닫기") }
                Text("표지 꾸미기", Modifier.align(Alignment.Center), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Box(
                    Modifier.align(Alignment.CenterEnd).alpha(if (ready) 1f else 0.4f)
                        .bounceClick(ready) { onSave(name, pickedCover, selection.removeCover, selection.color) }
                        .semantics { role = Role.Button }
                        .background(DaymoryTeal, CircleShape).padding(horizontal = 18.dp, vertical = 10.dp),
                ) { Text("저장", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0x55000000)).imePadding(), contentAlignment = Alignment.BottomCenter) {
            // 자판이 올라와 높이가 줄어도 배치가 바뀌지 않게 기기 방향으로 정한다. 바뀌면 이름 칸이 새로 그려져 자판이 닫힌다.
            val wide = maxWidth >= 600.dp && LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
            val tablet = maxWidth >= 600.dp
            val room = maxHeight
            val shape = if (tablet) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                (if (tablet) Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = if (wide) 860.dp else 480.dp).heightIn(max = if (wide) 560.dp else 780.dp)
                else Modifier.padding(top = 12.dp))
                    .fillMaxSize().graphicsLayer { translationY = size.height * 0.25f * rise.value; alpha = 1f - rise.value }
                    .clip(shape).background(MaterialTheme.colorScheme.background),
            ) {
                header()
                if (wide) Row(Modifier.weight(1f)) {
                    Column(Modifier.weight(0.9f).fillMaxHeight().padding(20.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f, fill = false)) { bigCover(Modifier.heightIn(max = 360.dp).fillMaxHeight()) }
                        Spacer(Modifier.height(14.dp)); nameField()
                    }
                    Column(Modifier.weight(1.1f).fillMaxHeight().background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(24.dp)) {
                        choices(); Spacer(Modifier.height(24.dp)); actions()
                    }
                } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(10.dp))
                    bigCover(Modifier.height((room * 0.38f).coerceIn(180.dp, 360.dp)))
                    Spacer(Modifier.height(14.dp)); nameField(); Spacer(Modifier.height(18.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(MaterialTheme.colorScheme.surface).padding(20.dp)) {
                        choices(); Spacer(Modifier.height(16.dp)); actions()
                    }
                }
            }
        }
    }
}

/** 표지 아래에서 바로 고치는 이름. 앱 전체와 같이 20자까지. */
@Composable
private fun CoverName(name: String, onName: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val ink = MaterialTheme.colorScheme.onBackground
    Row(Modifier.widthIn(max = 300.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Edit, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            name, { onName(it.take(20)) }, Modifier.weight(1f, fill = false).widthIn(min = 120.dp).padding(horizontal = 8.dp).semantics { contentDescription = "스케치북 이름" },
            textStyle = LocalTextStyle.current.copy(color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            singleLine = true, cursorBrush = SolidColor(DaymoryTeal),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
        Text("${name.length}/20", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 고른 칸으로 알약이 미끄러져 가는 탭. */
@Composable
private fun CoverTabBar(tab: Int, onTab: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(4.dp)) {
        val each = maxWidth / CoverTabs.size
        val x by animateDpAsState(each * tab, spring(0.78f, Spring.StiffnessMediumLow), label = "알약")
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(each).fillMaxHeight().shadow(2.dp, CircleShape).background(MaterialTheme.colorScheme.surface, CircleShape))
        Row(Modifier.fillMaxSize()) {
            CoverTabs.forEachIndexed { i, label ->
                val ink by animateColorAsState(if (i == tab) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, label = "탭 글자")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onTab(i) }.semantics { selected = i == tab },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = ink, fontSize = 14.sp, fontWeight = if (i == tab) FontWeight.Bold else FontWeight.Medium) }
            }
        }
    }
}

/** 색 아홉 가지와 직접 고르기. [shown]이 false면 사진이 덮고 있어 아무 색도 고른 것으로 보이지 않는다. */
@Composable
private fun CoverColors(now: Long, shown: Boolean, onColor: (Long) -> Unit) {
    var wheel by remember { mutableStateOf(false) }
    val preset = CoverSwatches.any { it.first == now }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (line in CoverSwatches.chunked(5)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for ((c, label) in line) Swatch(Color(c), label, shown && c == now) { onColor(c) }
            if (line.size < 5) Box {
                Swatch(if (preset || !shown) Color.Transparent else Color(now), "직접 고르기", shown && !preset, custom = true) { wheel = true }
                if (wheel) Popup(AboveAnchor(with(LocalDensity.current) { 8.dp.roundToPx() }, with(LocalDensity.current) { 12.dp.roundToPx() }), { wheel = false }, PopupProperties(focusable = true)) {
                    ColorPickerCard(now, onColor)
                }
            }
        }
    }
}

@Composable
private fun Swatch(color: Color, label: String, on: Boolean, custom: Boolean = false, onClick: () -> Unit) {
    val ring by animateFloatAsState(if (on) 1f else 0f, spring(0.5f, Spring.StiffnessMediumLow), label = "테두리")
    Box(Modifier.size(50.dp).bounceClick(onClick = onClick).semantics { contentDescription = label; selected = on; role = Role.RadioButton }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 0.7f + 0.3f * ring; scaleY = scaleX; alpha = ring.coerceIn(0f, 1f) }.border(2.5.dp, DaymoryTeal, CircleShape))
        Box(
            Modifier.size(38.dp).graphicsLayer { scaleX = 1f - 0.04f * ring; scaleY = scaleX }.clip(CircleShape).background(color)
                .then(if (custom || color.luminance() > 0.8f) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { if (custom) Icon(IconColorRing, null, Modifier.size(28.dp), tint = Color.Unspecified) }
    }
}

/** 이 스케치북에 그린 쪽들. 누르면 종이까지 합친 그림이 표지가 된다. */
@Composable
private fun CoverPages(book: Sketchbook, repo: SketchbookRepository?, picked: Int, onRange: (() -> Unit)?, onPick: (Int, Bitmap) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = remember(book.id, repo) { (0 until book.pageCount).filter { (repo?.pageUpdatedAt(book.id, it) ?: 0L) > 0L } }
    if (pages.isEmpty()) {
        Text("아직 그린 페이지가 없어요", Modifier.padding(top = 36.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val paper = remember(book.bgKey) { BitmapFactory.decodeResource(context.resources, bgDrawable(book.bgKey)) }
    /** 종이 위에 얹은 한 쪽. 눕혀 그린 쪽은 누운 종이로. */
    fun render(page: Int, width: Int): Bitmap? {
        val ink = repo?.loadPageThumb(book.id, page, width) ?: return null
        val h = width * ink.height / ink.width
        return composePageBitmap(ink, paper, width, h.coerceAtLeast(1))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            items(pages, key = { it }) { p ->
                var thumb by remember { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(p) { thumb = withContext(Dispatchers.IO) { runCatching { render(p, 200) }.getOrNull() } }
                val on = p == picked
                val edge by animateColorAsState(if (on) DaymoryTeal else MaterialTheme.colorScheme.outlineVariant, label = "고른 쪽")
                Box(
                    Modifier.width(70.dp).height(96.dp).bounceClick {
                        scope.launch { withContext(Dispatchers.IO) { runCatching { render(p, 900) }.getOrNull() }?.let { onPick(p, it) } }
                    }.semantics { contentDescription = "${p + 1}쪽 그림"; selected = on; role = Role.Button }
                        .clip(RoundedCornerShape(10.dp)).background(Color.White).border(if (on) 2.5.dp else 1.dp, edge, RoundedCornerShape(10.dp)),
                ) { thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
            }
        }
        onRange?.let { SmallButton(Icons.Filled.Crop, "범위 고르기", it) }
    }
}

@Composable
private fun WideButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).bounceClick(onClick = onClick).semantics { role = Role.Button }.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) { Icon(icon, null, Modifier.size(22.dp)); Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SmallButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.height(44.dp).bounceClick(onClick = onClick).semantics { role = Role.Button }.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(horizontal = 16.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) { Icon(icon, null, Modifier.size(18.dp)); Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun RowScope.CoverAction(icon: ImageVector, label: String, tint: Color = MaterialTheme.colorScheme.onSurface, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).alpha(if (enabled) 1f else 0.35f).bounceClick(enabled, onClick = onClick).semantics(mergeDescendants = true) { role = Role.Button }.padding(vertical = 8.dp),
        Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally,
    ) { Icon(icon, null, tint = tint); Text(label, color = tint, fontSize = 12.sp) }
}

/** 가운데를 [ratio](가로/세로) 모양으로 자른다. */
private fun Bitmap.centerCrop(ratio: Float): Bitmap {
    val w = minOf(width, (height * ratio).toInt()).coerceAtLeast(1)
    val h = minOf(height, (width / ratio).toInt()).coerceAtLeast(1)
    return Bitmap.createBitmap(this, (width - w) / 2, (height - h) / 2, w, h)
}
