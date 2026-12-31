package com.g1.sketchbook.brush

import org.junit.Assert.assertEquals
import org.junit.Test

class PageTopTest {
    @Test fun smallGapGoesAboveThePage() = assertEquals(78f, pageTop(free = 78f, bar = 60f), 0.01f)

    @Test fun largeGapCentresThePageBelowTheBar() = assertEquals(195f, pageTop(free = 330f, bar = 60f), 0.01f)

    @Test fun withoutATopBarThePageIsCentred() = assertEquals(39f, pageTop(free = 78f, bar = 0f), 0.01f)

    @Test fun pageAsTallAsTheScreenStaysAtTheTop() = assertEquals(0f, pageTop(free = 0f, bar = 60f), 0.01f)
}
