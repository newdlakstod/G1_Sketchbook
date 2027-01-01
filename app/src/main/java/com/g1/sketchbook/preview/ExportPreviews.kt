package com.g1.sketchbook.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.g1.sketchbook.diary.export.FrameStrip
import com.g1.sketchbook.diary.export.FrameStyle
import com.g1.sketchbook.diary.export.MonthPosterScreen
import com.g1.sketchbook.diary.export.PolaroidScreen
import com.g1.sketchbook.diary.export.PosterDay
import com.g1.sketchbook.ui.IconSaveCalendar
import com.g1.sketchbook.ui.IconSaveFrame
import com.g1.sketchbook.ui.IconSavePolaroid
import com.g1.sketchbook.ui.IconSaveSketch
import com.g1.sketchbook.ui.IconSaveTransparent
import com.g1.sketchbook.ui.SaveChip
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
    val sketch = remember { sampleDiarySketch() }
    var style by remember { mutableStateOf(FrameStyle.ANTIQUE) }
    val none = {}
    SaveOptions(listOf(
        SaveOption("액자", IconSaveFrame, onClick = none, corner = { SaveChip("날짜", checked = true, onClick = none) },
            controls = { FrameStrip(sketch, style) { style = it } }),
        SaveOption("스케치", IconSaveSketch, onClick = none), SaveOption("투명 배경", IconSaveTransparent, onClick = none),
        SaveOption("폴라로이드", IconSavePolaroid, onClick = none, controls = { SaveChip("글씨 쓰기", onClick = none) }),
        SaveOption("달력", IconSaveCalendar, onClick = none, controls = { SaveChip("달력 꾸미기", onClick = none) }),
    ))
}

@Preview(name = "26 Save sheet - sketchbook", showBackground = true, backgroundColor = 0xFFF4F0E7, widthDp = 360)
@Composable
private fun SketchbookSaveSheetPreview() = DaymoryTheme(mode = ThemeMode.LIGHT) {
    val sketch = remember { sampleDiarySketch() }
    var style by remember { mutableStateOf(FrameStyle.ANTIQUE) }
    SaveOptions(listOf(
        SaveOption("액자", IconSaveFrame, onClick = {}, controls = { FrameStrip(sketch, style) { style = it } }),
        SaveOption("스케치", IconSaveSketch, onClick = {}), SaveOption("투명 배경", IconSaveTransparent, onClick = {}),
        SaveOption("폴라로이드", IconSavePolaroid, onClick = {}, controls = { SaveChip("글씨 쓰기", onClick = {}) }),
    ))
}
