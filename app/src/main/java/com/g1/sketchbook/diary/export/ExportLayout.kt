package com.g1.sketchbook.diary.export

import com.g1.sketchbook.diary.YearLayout

/** 내보내기 이미지의 좌표 계산. 안드로이드에 기대지 않아 단위 테스트로 확인한다. */
internal data class ExportRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height
}

/** 액자 이미지(2048×3072) 기준 좌표. 여섯 장 모두 그림 자리가 같다. */
internal object FrameSpec {
    const val WIDTH = 2048f
    const val HEIGHT = 3072f
    const val OUT_HEIGHT = 2730f   // 3:4

    /** 실제 그림 자리(512, 812, 1024×1448)보다 조금 크게 덮어 가장자리에 흰 틈이 안 보이게 한다. */
    val picture = ExportRect(509f, 809f, 1030f, 1455f)
    const val DATE_CENTER_Y = 2811f
    const val DATE_SIZE = 92f

    /** 3:4로 자를 때 덜어 낼 위쪽 높이. 날짜가 있으면 아래를 더 남긴다. */
    fun cropTop(showDate: Boolean): Float = if (showDate) 290f else 170f
}

/** 폴라로이드 저장 이미지 좌표. [card]는 이미지 기준, 나머지는 카드 왼쪽 위 기준이다. */
internal object PolaroidSpec {
    const val WIDTH = 1872f
    const val HEIGHT = 2872f
    val card = ExportRect(160f, 144f, 1552f, 2552f)
    val photo = ExportRect(88f, 88f, 1376f, 1944f)
    /** 쓰고 그릴 수 있는 곳. 사진 위로는 넘어가지 않는다. */
    val ink = ExportRect(40f, 2064f, 1472f, 456f)
    const val DATE_RIGHT = 1464f
    const val DATE_CENTER_Y = 2456f
    const val DATE_SIZE = 68f
}

/** 그림 자리의 가로세로 비율과 많이 다른 종이를 통째로 담을 바탕 크기. 비슷하면 null. */
internal fun photoCanvas(width: Int, height: Int): Pair<Int, Int>? {
    val want = PolaroidSpec.photo.width / PolaroidSpec.photo.height
    val ratio = width.toFloat() / height
    return when {
        ratio in want * 0.9f..want * 1.1f -> null
        ratio > want -> width to (width / want).toInt()
        else -> (height * want).toInt() to height
    }
}

/** 달력 포스터(3:4) 좌표. 달력은 연력과 같은 [YearLayout]에 한 달만 크게 놓은 것이다. */
internal object PosterSpec {
    const val WIDTH = 2048f
    const val HEIGHT = 2730f
    const val SIDE = 130f
    const val TITLE_BASELINE = 260f
    const val TITLE_SIZE = 170f
    private const val TOP = 200f
    private const val BOTTOM = 130f

    /** 그림이 칸을 채우는 비율. 크게 보는 한 장이라 연력보다 그림 사이를 조금 더 띄운다. */
    const val FILL = 0.86f

    /** [month]월만 놓은 달력. 달 숫자 자리는 제목과의 사이로 비워 둔다. */
    fun layout(year: Int, month: Int) = YearLayout(year, WIDTH - SIDE * 2, HEIGHT - TOP - BOTTOM, 1, first = month, count = 1)

    /** 주가 적은 달에 남는 자리의 절반. 제목과 달력을 함께 이만큼 내려 가운데에 놓는다. */
    fun shift(layout: YearLayout) = (HEIGHT - TOP - BOTTOM - layout.height).coerceAtLeast(0f) / 2f

    /** 달력의 위쪽 자리([shift]를 빼고). */
    const val CALENDAR_TOP = TOP
}

/** 투명한 그림에서 실제로 그려진 부분. 비어 있으면 null. */
internal fun inkBounds(pixels: IntArray, width: Int, height: Int): ExportRect? {
    var minX = width; var minY = height; var maxX = -1; var maxY = -1
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if (pixels[row + x] ushr 24 > INK_ALPHA) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                maxY = y
            }
        }
    }
    if (maxX < 0) return null
    return ExportRect(minX.toFloat(), minY.toFloat(), (maxX - minX + 1).toFloat(), (maxY - minY + 1).toFloat())
}

private const val INK_ALPHA = 16
