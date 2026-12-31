package com.g1.sketchbook.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.g1.sketchbook.diary.export.FrameScreen
import com.g1.sketchbook.diary.export.MonthPosterScreen
import com.g1.sketchbook.diary.export.PolaroidScreen
import com.g1.sketchbook.diary.export.PosterDay
import com.g1.sketchbook.ui.IconSaveCalendar
import com.g1.sketchbook.ui.IconSaveFrame
import com.g1.sketchbook.ui.IconSavePolaroid
import com.g1.sketchbook.ui.IconSaveSketch
import com.g1.sketchbook.ui.IconSaveTransparent
import com.g1.sketchbook.ui.SaveOption
import com.g1.sketchbook.ui.SaveOptions
import com.g1.sketchbook.ui.theme.DaymoryTheme
import com.g1.sketchbook.ui.theme.ThemeMode

private const val SAMPLE_DATE = "2026-12-24"

@Preview(name = "22 Export - polaroid", showBackground = true, widthDp = 475, heightDp = 751)
@Composable
private fun PolaroidPreview() = DaymoryTheme(mode = ThemeMode.LIGHT) {
    val sketch = remember { sampleDiarySketch() }
    PolaroidScreen(SAMPLE_DATE, sketch, loadFull = { null }, onClose = {}, previewMode = true)
}

@Preview(name = "23 Export - frame", showBackground = true, widthDp = 475, heightDp = 751)
@Composable
private fun FramePreview() = DaymoryTheme(mode = ThemeMode.LIGHT) {
    val sketch = remember { sampleDiarySketch() }
    FrameScreen(SAMPLE_DATE, sketch, loadFull = { null }, onClose = {})
}

@Preview(name = "24 Export - month poster", showBackground = true, widthDp = 475, heightDp = 751)
@Composable
private fun MonthPosterPreview() = DaymoryTheme(mode = ThemeMode.LIGHT) {
    MonthPosterScreen(
        2026, 11, onClose = {},
        loadDay = { date -> if (date.takeLast(2).toInt() % 3 == 0) PosterDay(sampleDiarySketch(), inkOnly = false) else null },
    )
}

@Preview(name = "25 Save sheet - diary", showBackground = true, backgroundColor = 0xFFF4F0E7, widthDp = 360)
@Composable
private fun DiarySaveSheetPreview() = DaymoryTheme(mode = ThemeMode.LIGHT) {
    SaveOptions(listOf(
        SaveOption("스케치", IconSaveSketch) {}, SaveOption("투명 배경", IconSaveTransparent) {},
        SaveOption("폴라로이드", IconSavePolaroid) {}, SaveOption("액자", IconSaveFrame) {}, SaveOption("달력", IconSaveCalendar) {},
    ))
}

@Preview(name = "26 Save sheet - sketchbook", showBackground = true, backgroundColor = 0xFFF4F0E7, widthDp = 360)
@Composable
private fun SketchbookSaveSheetPreview() = DaymoryTheme(mode = ThemeMode.LIGHT) {
    SaveOptions(listOf(SaveOption("스케치", IconSaveSketch) {}, SaveOption("투명 배경", IconSaveTransparent) {}))
}
