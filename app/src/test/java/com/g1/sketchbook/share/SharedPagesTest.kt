package com.g1.sketchbook.share

import org.junit.Assert.assertEquals
import org.junit.Test

class SharedPagesTest {
    @Test fun `그림은 바꾼 순서를 따라 옮겨진다`() {
        val old = mapOf(0 to "a", 1 to "b", 2 to "c")
        assertEquals(mapOf(0 to "c", 1 to "a", 2 to "b"), movedPages(old, listOf(2, 0, 1)))
    }

    @Test fun `안 그린 페이지는 옮긴 자리에서도 비어 있다`() {
        val old = mapOf(0 to "a", 2 to "c")
        assertEquals(mapOf(1 to "a", 2 to "c"), movedPages(old, listOf(1, 0, 2)))
    }

    @Test fun `접속 중일 때만 LIVE로 보인다`() {
        assertEquals("3p · LIVE", pageBadgeText(2, pinned = false, online = true))
        assertEquals("3p", pageBadgeText(2, pinned = true, online = true))
        assertEquals("3p · 나감", pageBadgeText(2, pinned = false, online = false))
        assertEquals("3p", pageBadgeText(2, pinned = false, online = null))
    }
}
