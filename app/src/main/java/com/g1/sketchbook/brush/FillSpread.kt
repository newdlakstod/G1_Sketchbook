package com.g1.sketchbook.brush

/** 채울 점마다 [paint]를 한 번씩 부른다. [filled]인 점은 가장자리 값 0으로, 그와 맞닿은 선의 흐린 점은 그 선의 진하기(0~1)로 부른다.
 *  완전히 빈 이웃은 칸이 새는 틈일 수 있어 건드리지 않는다. */
internal inline fun fillSpread(seen: IntArray, w: Int, h: Int, filled: BooleanArray, paint: (index: Int, edge: Float) -> Unit) {
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        if (filled[i]) { paint(i, 0f); continue }
        val alpha = seen[i] ushr 24
        if (alpha == 0) continue
        var beside = false
        for (ny in maxOf(0, y - 1)..minOf(h - 1, y + 1)) for (nx in maxOf(0, x - 1)..minOf(w - 1, x + 1)) if (filled[ny * w + nx]) beside = true
        if (beside) paint(i, alpha / 255f)
    }
}
