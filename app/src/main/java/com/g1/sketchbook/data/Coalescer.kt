package com.g1.sketchbook.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 짧은 사이에 여러 번 온 요청을 모아 [action]을 한 번만 한다. 그림 한 장의 사본은 15MB가 넘어, 선을 그을 때마다 만들면
 * 저장보다 빨리 쌓여 메모리가 바닥난다. 마지막 요청 뒤 [quiet]ms 동안 조용하거나 첫 요청에서 [longest]ms가 지나면,
 * [busy]가 아닐 때 실행한다. 한 스레드(화면)에서만 쓴다.
 */
internal class Coalescer(
    private val scope: CoroutineScope, private val quiet: Long, private val longest: Long, private val busy: () -> Boolean = { false },
    private val action: () -> Unit,
) {
    var pending = false; private set
    private var since = 0L
    private var job: Job? = null

    private fun clock() = System.nanoTime() / 1_000_000

    fun request() {
        if (!pending) { pending = true; since = clock() }
        job?.cancel()
        job = scope.launch {
            delay(minOf(quiet, since + longest - clock()).coerceAtLeast(0))
            while (busy()) delay(50)
            if (pending) { pending = false; action() }
        }
    }

    /** 기다리던 일이 있으면 지금 한다. */
    fun now() { if (pending) { cancel(); action() } }

    fun cancel() { pending = false; job?.cancel() }
}
