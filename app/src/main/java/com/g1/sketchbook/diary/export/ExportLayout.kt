package com.g1.sketchbook.diary.export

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

/** 달력 포스터 좌표. 목업 크기(468×624) 기준이고 [SCALE]배로 저장한다. */
internal object PosterSpec {
    const val WIDTH = 468f
    const val HEIGHT = 624f
    const val SCALE = 2048f / WIDTH
    val grid = ExportRect(36f, 124f, 396f, 465f)
    const val CELL_WIDTH = 396f / 7f

    fun cell(row: Int, col: Int, weeks: Int): ExportRect {
        val h = grid.height / weeks
        return ExportRect(grid.left + col * CELL_WIDTH, grid.top + row * h, CELL_WIDTH, h)
    }

    /** 칸에서 날짜 숫자 아래, 그림이 들어가는 자리. */
    fun inkArea(cell: ExportRect) = ExportRect(cell.left + 3f, cell.top + 22f, cell.width - 6f, cell.height - 26f)
}

/** 일요일부터 시작하는 달력의 주 수(4~6). [firstDow]는 1일의 요일(일요일 0). */
internal fun monthWeeks(firstDow: Int, days: Int): Int = (firstDow + days + 6) / 7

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

/** 그려진 부분 [ink]를 [area] 가운데에 맞춘 자리. 종이 전체를 맞출 때의 [MAX_INK_ZOOM]배까지만 키워서
 *  점 하나만 찍은 일기가 지나치게 커지지 않게 한다. */
internal fun inkPlacement(paperWidth: Float, paperHeight: Float, ink: ExportRect, area: ExportRect): ExportRect {
    val paperFit = minOf(area.width / paperWidth, area.height / paperHeight)
    val scale = minOf(area.width / ink.width, area.height / ink.height, paperFit * MAX_INK_ZOOM)
    val w = ink.width * scale
    val h = ink.height * scale
    return ExportRect(area.left + (area.width - w) / 2, area.top + (area.height - h) / 2, w, h)
}

private const val INK_ALPHA = 16
private const val MAX_INK_ZOOM = 1.6f
