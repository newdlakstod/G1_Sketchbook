package com.g1.sketchbook.ui.main

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.g1.sketchbook.data.SessionStore
import com.g1.sketchbook.sketchbook.Catalog
import com.g1.sketchbook.sketchbook.DefaultSketchbookCoverColor
import com.g1.sketchbook.sketchbook.HomeCoverShape
import com.g1.sketchbook.sketchbook.Sketchbook
import com.g1.sketchbook.sketchbook.SketchbookCover
import com.g1.sketchbook.sketchbook.SketchbookRepository
import com.g1.sketchbook.sketchbook.decodeCoverBitmap
import com.g1.sketchbook.ui.LocalBookOpening
import com.g1.sketchbook.ui.OpenedBook
import com.g1.sketchbook.ui.bounceClick
import com.g1.sketchbook.ui.renderBookPage
import com.g1.sketchbook.ui.theme.Dimens
import com.g1.sketchbook.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MainScreen(
    nickname: String,
    avatarVersion: Int,
    tab: Int,
    theme: ThemeMode,
    myUid: String,
    /** Bumped by RootViewModel after each successful background sync — the tabs that cache a list
     *  behind a local `refresh` counter re-read from disk when this changes. */
    syncGeneration: Int = 0,
    /** 마지막 동기화가 안 된 까닭(잘 됐으면 null)과 다시 하기. 설정 탭에 보여 준다. */
    syncProblem: String? = null, syncing: Boolean = false, onSync: () -> Unit = {},
    onTab: (Int) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onRename: (String) -> Unit,
    onSetAvatarImage: (Bitmap) -> Unit,
    onOpenBook: (String) -> Unit,
    /** 표지 수정 창의 "읽기" — 읽기모드로 바로 연다. */
    onReadBook: (String) -> Unit = {},
    onOpenDiary: (String) -> Unit,
    /** 일기 달력([com.g1.sketchbook.diary.DiaryCalendarScreen])에 그대로 넘긴다. */
    pickedDay: String? = null,
    onPickDay: (String) -> Unit = {},
    onOpenDay: (String) -> Unit = {},
    onOpenPoster: (Int, Int) -> Unit = { _, _ -> },
    returnedFrom: String? = null,
    onReturned: () -> Unit = {},
    previewBooks: List<Sketchbook>? = null,
    previewDiaryDates: Set<String>? = null,
) {
    val content: @Composable () -> Unit = {
        when (tab) {
            0 -> HomeTab(
                onOpenBook = onOpenBook,
                onReadBook = onReadBook,
                nickname = nickname,
                onGoToShareTab = { onTab(2) },
                myUid = myUid,
                syncGeneration = syncGeneration,
                previewBooks = previewBooks,
            )
            1 -> com.g1.sketchbook.sketchbook.SketchbookTab(
                nickname = nickname, myUid = myUid, onOpenBook = onOpenBook, onReadBook = onReadBook,
                syncGeneration = syncGeneration,
                previewBooks = previewBooks,
            )
            2 -> com.g1.sketchbook.sketchbook.SketchbookTab(
                nickname = nickname, myUid = myUid, onOpenBook = onOpenBook, onReadBook = onReadBook,
                initialShowShared = true, syncGeneration = syncGeneration,
                previewBooks = previewBooks,
            )
            3 -> com.g1.sketchbook.diary.DiaryCalendarScreen(
                onOpenDiary = onOpenDiary,
                onOpenDay = onOpenDay,
                onOpenPoster = onOpenPoster,
                pickedDay = pickedDay,
                onPickDay = onPickDay,
                returnedFrom = returnedFrom,
                onReturned = onReturned,
                previewMarkedDates = previewDiaryDates,
                syncGeneration = syncGeneration,
            )
            else -> SettingsTab(nickname, avatarVersion, theme, onTheme, onSignOut, onRename, onSetAvatarImage, syncProblem, syncing, onSync)
        }
    }
    MainTabLayout(tab, onTab) { content() }
}

@Composable
private fun HomeTab(
    onOpenBook: (String) -> Unit,
    onReadBook: (String) -> Unit,
    nickname: String,
    onGoToShareTab: () -> Unit,
    myUid: String,
    syncGeneration: Int = 0,
    previewBooks: List<Sketchbook>? = null,
) {
    val context = LocalContext.current
    val repo = if (previewBooks == null) remember(context) { SketchbookRepository(context) } else null
    val scope = rememberCoroutineScope()
    val backup = remember { com.g1.sketchbook.backup.BackupRepository() }
    var refresh by remember { mutableStateOf(0) }
    // 백그라운드 동기화가 파일을 직접 써서 Compose가 모르므로, 동기화가 끝나면 목록을 다시 읽는다.
    LaunchedEffect(syncGeneration) { if (syncGeneration > 0) refresh++ }
    val allBooks = previewBooks ?: remember(repo, refresh) { repo!!.list() }
    // 우상단 개인/공유 아이콘 버튼으로 노트를 전환해서 봄 — 스케치북 리스트 탭의 개인/공유받음
    // 필터와 같은 개념, 홈 캐러셀에도 적용.
    // 책을 덮으며 돌아온 길이면 그 책이 있던 쪽(개인/공유)을 그대로 보여 준다.
    val opening = LocalBookOpening.current
    var showShared by remember { mutableStateOf(opening?.opened?.book?.shared ?: false) }
    val books = remember(allBooks, showShared) { allBooks.filter { it.shared == showShared } }
    // 표지 길게 눌러 수정 — 목록탭(SketchbookListScreen)의 CoverCard와 같은 다이얼로그를 재사용.
    var editing by remember { mutableStateOf<Sketchbook?>(null) }
    var pendingDelete by remember { mutableStateOf<Sketchbook?>(null) }
    var creating by remember { mutableStateOf(false) }
    MainTabPage(
        title = "Draw your time",
        contentSidePadding = 0.dp,
        actions = {
            IconButton(onClick = { showShared = false }) {
                Icon(com.g1.sketchbook.brush.IconUserLine, "개인",
                    tint = if (!showShared) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { showShared = true }) {
                Icon(com.g1.sketchbook.brush.IconPeopleLine, "공유",
                    tint = if (showShared) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    ) {
        // 홈 캐러셀은 공통 헤더 여백과 달리 화면 양쪽 끝까지 사용한다.
        Box(Modifier.fillMaxSize()) {
            if (books.isEmpty()) {
                Column(Modifier.align(Alignment.Center).padding(horizontal = Dimens.Screen.sideMargin),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (showShared) "아직 공유 스케치북이 없어요" else "아직 스케치북이 없어요",
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.material3.Button(onClick = { if (showShared) onGoToShareTab() else creating = true }) {
                        Text(if (showShared) "만들거나 참여하기" else "스케치북 만들기")
                    }
                }
            } else {
                HomeCarousel(
                    books, repo, firstBookId = opening?.opened?.book?.id,
                    onOpen = { book, cover, color, photo ->
                        if (opening == null || repo == null) onOpenBook(book.id)
                        else opening.open(
                            OpenedBook(book, cover, color, photo) { wide -> renderBookPage(context.applicationContext, repo, book, wide) },
                        ) { onOpenBook(book.id) }
                    },
                    onLongPress = { editing = it },
                )
            }
        }
    }

    if (creating) {
        com.g1.sketchbook.sketchbook.CreateWizard(
            nickname = nickname, myUid = myUid, repo = repo, initialType = com.g1.sketchbook.sketchbook.WType.PERSONAL,
            onDismiss = { creating = false },
            onCreated = { book -> creating = false; refresh++; onOpenBook(book.id) },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("스케치북 삭제") },
            text = { Text("'${target.name}' 을(를) 삭제할까요?\n안에 그린 그림도 함께 사라지고 되돌릴 수 없어요.") },
            confirmButton = {
                TextButton(onClick = { repo?.let { r -> com.g1.sketchbook.sketchbook.deleteSynced(scope, r, backup, myUid, target.id) }; refresh++; pendingDelete = null }) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("취소") } },
        )
    }

    editing?.let { target ->
        // books에서 최신 상태를 다시 찾아 쓴다 — 즐겨찾기 토글 등으로 갱신돼도 다이얼로그가 스냅샷에
        // 머무르지 않도록(목록탭 EditCoverDialog 호출부와 동일 패턴).
        val current = allBooks.firstOrNull { it.id == target.id } ?: target
        com.g1.sketchbook.sketchbook.EditCoverDialog(
            book = current,
            repo = repo,
            onCancel = { editing = null },
            onSave = { name, newCover, removeCover, newColor ->
                repo?.let { r ->
                    com.g1.sketchbook.sketchbook.renameSynced(scope, r, backup, myUid, current.id, name)
                    if (newCover != null) {
                        if (!com.g1.sketchbook.sketchbook.saveCoverSynced(scope, r, backup, myUid, current.id, newCover))
                            android.widget.Toast.makeText(context, com.g1.sketchbook.sketchbook.SaveFailedText, android.widget.Toast.LENGTH_LONG).show()
                    }
                    else if (removeCover) com.g1.sketchbook.sketchbook.removeCoverSynced(scope, r, backup, myUid, current.id)
                    com.g1.sketchbook.sketchbook.setCoverColorSynced(scope, r, backup, myUid, current.id, newColor)
                }
                refresh++; editing = null
            },
            onToggleFav = { repo?.let { r -> com.g1.sketchbook.sketchbook.toggleFavSynced(scope, r, backup, myUid, current.id) }; refresh++ },
            onDelete = { editing = null; pendingDelete = current },
            onRead = { editing = null; onReadBook(current.id) },
        )
    }
}

/** 태블릿 홈에서 가운데 노트의 높이(dp). 너비는 화면의 절반까지, 높이는 그림자와 기울기가 잘리지 않을 만큼 남긴다.
 *  휴대폰 크기보다 작아지지는 않는다. */
internal fun tabletCoverHeight(areaWidth: Float, areaHeight: Float): Float =
    minOf(areaWidth * 0.5f / Dimens.Home.coverRatio, areaHeight - 72f).coerceAtLeast(Dimens.Home.carouselCenterH.value)

/** 휴대폰 홈에서 가운데 노트의 높이(dp). 너비는 화면의 60%까지, 높이는 그림자가 잘리지 않을 만큼 남긴다. 작은 화면에서도 예전 크기보다 작아지지는 않는다. */
internal fun phoneCoverHeight(areaWidth: Float, areaHeight: Float): Float =
    minOf(areaWidth * 0.6f / Dimens.Home.coverRatio, areaHeight - 40f).coerceAtLeast(Dimens.Home.carouselCenterH.value)

/** 표지를 옆으로 넘기는 입체 책장 — 가운데 책은 정면을 보고, 옆 책은 비스듬히 돌아 뒤로 물러난다.
 *  가운데 표지를 누르면 [onOpen](책, 표지 자리, 표지색, 표지 사진)으로 열고, 옆 표지를 누르면 가운데로 온다.
 *  길게 누르면 수정 창. 아래 제목은 항상 가운데 책 하나만 설명한다. */
@Composable
private fun HomeCarousel(
    books: List<Sketchbook>, repo: SketchbookRepository?,
    /** 처음에 가운데 둘 책. 없으면 맨 앞. */
    firstBookId: String?,
    onOpen: (Sketchbook, Rect, Color, ImageBitmap?) -> Unit, onLongPress: (Sketchbook) -> Unit,
) {
    val listState = rememberLazyListState(books.indexOfFirst { it.id == firstBookId }.coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    // LazyRow + snap fling은 손을 떼도 관성이 이어지다가 멈추는 순간에만 가까운 표지로 맞춰진다
    // (HorizontalPager는 한 장마다 관성이 끊겼다).
    val snapFling = rememberSnapFlingBehavior(listState)
    // 지금 화면 가운데에 가장 가까운 표지의 인덱스 — 아래 타이틀·점 인디케이터가 이 값 하나만 본다.
    val centeredIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val viewCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - viewCenter) }?.index ?: 0
        }
    }
    val centeredBook = books.getOrNull(centeredIndex)
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // 남는 자리에 맞춰 노트를 키운다.
            val h = (if (tablet) tabletCoverHeight(maxWidth.value, maxHeight.value) else phoneCoverHeight(maxWidth.value, maxHeight.value)).dp
            val w = h * Dimens.Home.coverRatio
            // 책 한 권의 자리 = 표지 너비의 86%. 옆 책은 돌아가고 작아져 좁아 보이므로 가운데 책과 겹치지 않고 거의 맞닿는다.
            val slot = w * 0.86f
            val thumbPx = with(LocalDensity.current) { w.roundToPx() }.coerceAtLeast(400)
            // 표지가 자기 칸보다 넓다. 화면 밖 칸의 책도 미리 그려져 있어야 갑자기 나타나지 않으므로
            // 목록 자체를 화면보다 양쪽으로 한 칸씩 넓게 둔다.
            val rowWidth = maxWidth + slot * 2
            LazyRow(
                state = listState,
                flingBehavior = snapFling,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.requiredWidth(rowWidth).wrapContentHeight().align(if (tablet) Alignment.Center else Alignment.TopCenter),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = (rowWidth - slot) / 2),
            ) {
                itemsIndexed(books, key = { _, b -> b.id }) { index, book ->
                    // 가운데에서 몇 칸 떨어졌는지(왼쪽은 음수). 스크롤하는 동안 매 프레임 바뀌므로
                    // graphicsLayer 안에서만 읽어 화면을 다시 구성하지 않는다.
                    fun away(slotPx: Float): Float {
                        val info = listState.layoutInfo
                        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return 9f
                        return (item.offset + item.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f) / slotPx
                    }
                    // 갤러리에서 고른 표지 이미지가 있으면 그걸, 없으면 (커스텀 지정 시) coverColor, 그것도
                    // 없으면 기본색을 보여준다(목록탭 CoverCard와 동일). coverVersion을 키에 넣어야 같은 id라도
                    // 표지 사진이 바뀌면 다시 읽어온다.
                    var cover by remember(book.id) { mutableStateOf<ImageBitmap?>(null) }
                    LaunchedEffect(book.id, book.coverVersion, repo, thumbPx) {
                        cover = withContext(Dispatchers.IO) { repo?.loadCoverThumb(book.id, thumbPx)?.asImageBitmap() }
                    }
                    // 표지가 사진이면 책을 펼칠 때 보이는 안쪽 색은 검정으로 고정 — book.coverColor에는 사진 적용 전 색이 남아 있다.
                    val stackColor = if (cover != null) Color.Black else (book.coverColor?.let { Color(it) } ?: DefaultSketchbookCoverColor)
                    // 표지가 놓인 자리 — 누를 때 한 번 읽으면 되므로 상태로 두지 않는다.
                    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
                    val depth by remember(index) { derivedStateOf { kotlin.math.abs(index - centeredIndex) } }
                    Box(
                        Modifier.zIndex(-depth.toFloat()).width(slot).height(h + 32.dp)
                            .graphicsLayer {
                                val d = away(slot.toPx())
                                val far = kotlin.math.abs(d)
                                val near = d.coerceIn(-1f, 1f)
                                val rest = d - near
                                // 옆 책은 10% 작고, 그 바깥 책은 조금씩 더 작아진다.
                                val size = (1f - 0.1f * kotlin.math.abs(near)) * 900f / (900f + 60f * kotlin.math.abs(rest))
                                scaleX = size
                                scaleY = size
                                rotationY = -38f * near
                                cameraDistance = 12.5f * density * (h / Dimens.Home.carouselCenterH)   // 커져도 기울기가 같아 보이게
                                alpha = (3.5f - far).coerceIn(0f, 1f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                            .bounceClick(onLongClick = { onLongPress(book) }) {
                                val at = placed[0]?.takeIf { it.isAttached }
                                if (index != centeredIndex || at == null) scope.launch { listState.animateScrollToItem(index) }
                                else {
                                    // 누르는 순간의 살짝 줄어든 크기 대신 원래 크기를 쓴다.
                                    val center = at.findRootCoordinates().localBoundingBoxOf(at, clipBounds = false).center
                                    val half = Offset(at.size.width / 2f, at.size.height / 2f)
                                    onOpen(book, Rect(center - half, center + half), stackColor, cover)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        SketchbookCover(
                            modifier = Modifier.requiredWidth(w).height(h).onGloballyPositioned { placed[0] = it }
                                .shadow(12.dp, HomeCoverShape),
                            coverColor = stackColor,
                            coverImage = cover?.let { androidx.compose.ui.graphics.painter.BitmapPainter(it) },
                            shape = HomeCoverShape,
                        ) {
                            if (book.shared) {
                                Text("🤝", fontSize = 15.sp, modifier = Modifier.align(Alignment.TopEnd)
                                    .padding(8.dp).background(Color(0x33000000), CircleShape).padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                            // 옆으로 밀려난 책은 검정 22%까지 어두워진다.
                            Box(Modifier.matchParentSize().drawBehind {
                                drawRect(Color.Black, alpha = 0.22f * kotlin.math.abs(away(slot.toPx())).coerceAtMost(1f))
                            })
                        }
                    }
                }
            }
        }

        // 가운데 표지 하나만의 정보 — 위: 스케치북 이름(큰 타이틀), 아래: 생성일·캔버스 사이즈·배경명
        // (작은 타이틀). 캐러셀이 넘어갈 때마다 centeredIndex가 바뀌면서 이 블록만 다시 그려진다.
        Spacer(Modifier.height(14.dp))
        Text(
            centeredBook?.name ?: "", fontSize = Dimens.Home.carouselTitleSp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            centeredBook?.let { b ->
                val bgLabel = Catalog.backgrounds.firstOrNull { it.key == b.bgKey }?.label ?: b.bgKey
                "${b.dateLabel} · ${b.size.label} · $bgLabel"
            } ?: "",
            fontSize = Dimens.Home.carouselSubtitleSp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )

        // 점 인디케이터 — 지금 몇 번째 스케치북인지 한눈에.
        if (books.size > 1) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(books.size) { i ->
                    val selected = i == centeredIndex
                    Box(
                        Modifier.size(if (selected) 8.dp else 5.dp).clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SettingsTab(nickname: String, avatarVersion: Int, theme: ThemeMode, onTheme: (ThemeMode) -> Unit,
                        onSignOut: () -> Unit, onRename: (String) -> Unit, onSetAvatarImage: (Bitmap) -> Unit,
                        syncProblem: String?, syncing: Boolean, onSync: () -> Unit) {
    var confirmSignOut by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val session = remember { SessionStore(context) }
    val scope = rememberCoroutineScope()
    // 계정 이미지 — 갤러리에서 골라 512px로 다운샘플 디코드 후 저장(표지 사진 선택과 동일 패턴).
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { decodeCoverBitmap(context, uri, 512) }
            bmp?.let(onSetAvatarImage)
        }
    }
    MainTabPage(
        title = "Setting",
        modifier = Modifier.verticalScroll(rememberScrollState()),
        contentFillsRemaining = false,
        landscapeMaxWidth = Dimens.Landscape.settingsWidth,
        actions = {
            // 화면 테마 — 라이트/다크 토글 스위치(시안처럼). "시스템" 값이면 지금 실제로 보이는
            // 쪽(라이트/다크)을 스위치 상태로 보여주되, 건드리는 순간부터는 명시적 라이트/다크로
            // 고정된다(토글 하나로 3단계를 표현할 수 없어서 — 다시 "시스템 따라가기"로 되돌리는
            // 별도 진입점은 없음).
            val isDark = when (theme) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            Switch(
                checked = isDark,
                onCheckedChange = { onTheme(if (it) ThemeMode.DARK else ThemeMode.LIGHT) },
                thumbContent = {
                    Icon(
                        if (isDark) Icons.Filled.DarkMode else Icons.Filled.LightMode, null,
                        modifier = Modifier.size(14.dp),
                    )
                },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.onSurface,
                    checkedThumbColor = MaterialTheme.colorScheme.surface,
                    checkedIconColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) {
        SettingLabel("프로필")
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable {
                    pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Avatar(avatarVersion, 56.dp) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("별명", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(nickname, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("계정 이미지를 눌러 갤러리에서 선택", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { editing = true }) { Icon(Icons.Filled.Edit, "별명 수정") }
            }
            // 동기화가 안 됐을 때만 까닭과 함께 보인다.
            if (syncProblem != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("계정 동기화를 마치지 못했어요", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        Text(syncProblem, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onSync, enabled = !syncing) { Text(if (syncing) "맞추는 중" else "다시 시도") }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        SettingLabel("제스처")
        GestureSettings(session)
        Spacer(Modifier.height(18.dp))
        SettingLabel("정보")
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🦆", fontSize = 28.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Daymory", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("아날로그 감성 스케치북", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("v${com.g1.sketchbook.BuildConfig.VERSION_NAME}", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = MaterialTheme.shapes.small) { Text("로그아웃") }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("로그아웃") },
            text = { Text("로그아웃할까요?\n이 기기의 그림은 지워지지 않고, 같은 계정으로 다시 로그인하면 그대로 볼 수 있어요.") },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("로그아웃") } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("취소") } },
        )
    }

    if (editing) {
        var name by remember { mutableStateOf(nickname) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("별명 수정") },
            text = {
                OutlinedTextField(name, { name = it.take(16) }, singleLine = true,
                    label = { Text("별명") }, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onRename(name); editing = false }) { Text("저장") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
}

/** 계정 이미지 — 한 번이라도 갤러리에서 골랐으면 그 사진(원형 크롭), 아니면 로그인 실루엣
 *  아이콘(동그란 머리+몸통, [Icons.Filled.Person])을 기본값으로 보여준다. [avatarVersion]이
 *  바뀔 때만 파일을 다시 읽는다(스케치북 표지의 coverVersion과 같은 캐시무효화 패턴). */
@Composable
private fun Avatar(avatarVersion: Int, size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(avatarVersion) { bmp = withContext(Dispatchers.IO) { SessionStore(context).loadAvatarImage() } }
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), "계정 이미지", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Filled.Person, "기본 계정 이미지", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.7f))
        }
    }
}
