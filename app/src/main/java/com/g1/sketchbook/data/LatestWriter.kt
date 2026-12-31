package com.g1.sketchbook.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 같은 대상(한 페이지, 하루치 일기)에 대한 백그라운드 저장이 겹칠 때 옛 상태가 나중에 끝나 최신
 * 상태를 덮어쓰는 것을 막는다. 저장을 "요청하는 순간" [ticket]을 받고 실제 저장은 [write]로 한다 —
 * 그 사이 같은 key에 더 새로운 요청이 있었으면 건너뛰고, 한 번에 하나씩만 쓴다.
 */
internal class LatestWriter {
    private val counter = AtomicLong()
    private val latest = ConcurrentHashMap<String, Long>()
    private val lock = Any()

    fun ticket(key: String): Long = counter.incrementAndGet().also { latest[key] = it }

    /** 실제로 썼으면 true, 더 새로운 요청이 있어 건너뛰었으면 false. */
    fun write(key: String, ticket: Long, block: () -> Unit): Boolean = synchronized(lock) {
        if (latest[key] != ticket) return@synchronized false
        block()
        true
    }
}
