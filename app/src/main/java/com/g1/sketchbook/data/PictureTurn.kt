package com.g1.sketchbook.data

import android.graphics.Bitmap
import android.graphics.Matrix
import java.io.File
import java.io.RandomAccessFile

/**
 * 그린 방향. 캔버스는 종이의 긴 변을 화면의 긴 변에 맞추려고 종이를 90도씩 돌려 보여 준다. 그래서 태블릿을 눕히고 그린
 * 그림은 파일 안에서 옆으로 누워 있다. 파일의 그림은 그대로 두고, 바로 보려면 시계 방향으로 몇 번 돌려야 하는지(0~3)만 그림 파일의 맨 끝에
 * 짧은 표시로 붙인다. 그림 읽기는 끝의 표시를 무시하므로 예전 앱도 그대로 읽고, 파일을 옮기거나 계정에 올려도 함께 따라간다.
 * 표시가 없으면 0. 빈 종이(null)는 따로 표시해, 다음에 처음 긋는 선이 방향을 새로 정한다.
 */
private val Mark = byteArrayOf('D'.code.toByte(), 'Y'.code.toByte(), 'T'.code.toByte())
private const val BLANK = '-'
private const val MARK_SIZE = 4

internal fun turnMark(turn: Int?): ByteArray = when (turn) {
    0 -> ByteArray(0)
    null -> Mark + BLANK.code.toByte()
    else -> Mark + ('0' + (turn and 3)).code.toByte()
}

/** 그림 파일(또는 그 끝부분)에 적힌 방향. */
internal fun readTurn(bytes: ByteArray): Int? {
    val at = bytes.size - MARK_SIZE
    if (at < 0 || Mark.indices.any { bytes[at + it] != Mark[it] }) return 0
    return when (val c = bytes.last().toInt().toChar()) {
        BLANK -> null
        in '1'..'3' -> c - '0'
        else -> 0
    }
}

internal fun readTurn(file: File): Int? = runCatching {
    RandomAccessFile(file, "r").use { f ->
        val tail = ByteArray(minOf(f.length(), MARK_SIZE.toLong()).toInt())
        f.seek(f.length() - tail.size)
        f.readFully(tail)
        readTurn(tail)
    }
}.getOrDefault(0)

/** [turn]만큼 시계 방향으로 돌려 바로 세운 그림. 돌릴 것이 없으면 받은 그림 그대로다. */
internal fun Bitmap.upright(turn: Int?): Bitmap {
    val q = (turn ?: 0) and 3
    return if (q == 0) this
    else Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(q * 90f) }, true)
}
