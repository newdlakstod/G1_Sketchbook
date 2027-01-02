package com.g1.sketchbook.data

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * 아직 파일에 못 쓴 쪽들. 저장 공간이 꽉 차는 등 [save]가 [IOException]으로 막히면 그림을 버리지 않고 들고 있다가 다시 쓴다.
 * 쓰기는 한 번에 하나씩 부른다([LatestWriter]).
 */
internal class UnsavedPages<T : Any>(private val save: (Int, T) -> Unit) {
    private val kept = ConcurrentHashMap<Int, T>()
    private val failed = ConcurrentHashMap.newKeySet<Int>()

    /** 쓰려다 막힌 쪽들. */
    val stuck: Set<Int> get() = failed.toSet()

    operator fun get(page: Int): T? = kept[page]
    operator fun set(page: Int, item: T) { kept[page] = item }

    /** 썼으면 true. 그 사이 더 새 그림이 들어왔으면 그것은 계속 들고 있는다. */
    fun write(page: Int, item: T): Boolean = try {
        save(page, item)
        kept.remove(page, item)
        failed.remove(page)
        true
    } catch (_: IOException) {
        failed.add(page)
        false
    }

    /** 남은 것을 모두 쓴다. 하나가 막혀도 나머지는 써 본다. 모두 썼으면 true. */
    fun writeAll(): Boolean = kept.entries.map { it.key to it.value }.map { (page, item) -> write(page, item) }.all { it }
}
