package com.g1.sketchbook.diary

import org.junit.Assert.assertEquals
import org.junit.Test

class DiaryMonthTest {
    private val today = "2027-01-02"

    @Test
    fun thisMonthPicksToday() = assertEquals(today, dayToShow(setOf("2027-01-01"), 2027, 0, today))

    @Test
    fun otherMonthsPickTheLastPicture() = assertEquals("2026-12-31", dayToShow(setOf("2026-12-04", "2026-12-31", "2026-12-09"), 2026, 11, today))

    @Test
    fun emptyMonthsPickTheFirstDay() = assertEquals("2026-11-01", dayToShow(emptySet(), 2026, 10, today))

    @Test
    fun picturesOfOtherMonthsAreIgnored() = assertEquals("2026-11-01", dayToShow(setOf("2026-12-04"), 2026, 10, today))
}
