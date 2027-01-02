package com.g1.sketchbook.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.g1.sketchbook.diary.DiaryDayScreen
import com.g1.sketchbook.diary.DiaryMonthScreen
import com.g1.sketchbook.diary.DiaryYearScreen
import com.g1.sketchbook.sketchbook.SketchbookTab
import com.g1.sketchbook.sketchbook.WType
import com.g1.sketchbook.ui.main.MainTabLayout
import com.g1.sketchbook.ui.theme.DaymoryTheme
import com.g1.sketchbook.ui.theme.ThemeMode

private const val PREVIEW_WIDTH = 475
private const val PREVIEW_HEIGHT = 751

@Preview(name = "10 Create personal sketchbook", showBackground = true, widthDp = PREVIEW_WIDTH, heightDp = PREVIEW_HEIGHT)
@Composable
private fun CreatePersonalPreview() = WizardPreview(WType.PERSONAL)

@Preview(name = "11 Create shared sketchbook", showBackground = true, widthDp = PREVIEW_WIDTH, heightDp = PREVIEW_HEIGHT)
@Composable
private fun CreateSharedPreview() = WizardPreview(WType.SHARED_NEW)

@Preview(name = "12 Join shared sketchbook", showBackground = true, widthDp = PREVIEW_WIDTH, heightDp = PREVIEW_HEIGHT)
@Composable
private fun JoinSharedPreview() = WizardPreview(WType.SHARED_JOIN)

@Preview(name = "15 Picture calendar", showBackground = true, widthDp = PREVIEW_WIDTH, heightDp = PREVIEW_HEIGHT)
@Composable
private fun PictureCalendarPreview() = PreviewTheme { PictureCalendarSample() }

@Preview(name = "15L Picture calendar (landscape)", showBackground = true, widthDp = 1280, heightDp = 800)
@Composable
private fun PictureCalendarLandscapePreview() = PreviewTheme { PictureCalendarSample() }

@Composable
private fun PictureCalendarSample() = DiaryMonthScreen(
    onBack = {}, day = "2026-08-12", onOpenDiary = {}, onOpenPoster = { _, _ -> },
    previewMarkedDates = PreviewDiaryDates, previewPicture = remember { sampleDiarySketch(paper = false) },
)

@Preview(name = "15Y Year calendar", showBackground = true, widthDp = PREVIEW_WIDTH, heightDp = PREVIEW_HEIGHT)
@Composable
private fun YearCalendarPreview() = PreviewTheme { YearCalendarSample() }

@Preview(name = "15YL Year calendar (landscape)", showBackground = true, widthDp = 1280, heightDp = 800)
@Composable
private fun YearCalendarLandscapePreview() = PreviewTheme { YearCalendarSample() }

@Composable
private fun YearCalendarSample() {
    val sketch = remember { sampleDiarySketch(paper = false) }
    DiaryYearScreen(year = 2026, onBack = {}, onYear = {}, onOpenDay = {}, onOpenMonth = {}, previewPictures = PreviewDiaryDates.associateWith { sketch })
}

@Preview(name = "16 Diary day - empty", showBackground = true, widthDp = PREVIEW_WIDTH, heightDp = PREVIEW_HEIGHT)
@Composable
private fun DiaryDayEmptyPreview() = PreviewTheme { DiaryDayScreen(date = "2026-08-17", onBack = {}, previewMode = true) }

// 가로 화면의 왼쪽 메뉴까지 보이도록 MainTabLayout으로 감싼다.
@Preview(name = "17 Sketchbook list - landscape", showBackground = true, widthDp = PREVIEW_HEIGHT, heightDp = PREVIEW_WIDTH)
@Composable
private fun SketchbookListLandscapePreview() = PreviewTheme {
    MainTabLayout(tab = 1, onTab = {}) {
        SketchbookTab(nickname = "Minjun", myUid = "preview-user", onOpenBook = {}, previewBooks = PreviewBooks)
    }
}

@Composable
private fun WizardPreview(type: WType) = PreviewTheme {
    SketchbookTab(
        nickname = "Minjun",
        myUid = "preview-user",
        onOpenBook = {},
        openWizardAs = type,
        previewBooks = PreviewBooks,
    )
}

@Composable
private fun PreviewTheme(content: @Composable () -> Unit) {
    DaymoryTheme(mode = ThemeMode.LIGHT, content = content)
}
