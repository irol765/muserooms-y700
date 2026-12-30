package io.github.muserooms.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallFigureTest {
    @Test
    fun `a wide video keeps its width and a tall one its height`() {
        assertEquals(FitScale(1f, 0.5f), aspectFit(350f, 350f, 1280, 640))
        assertEquals(FitScale(0.5f, 1f), aspectFit(350f, 350f, 640, 1280))
        assertEquals(FitScale(1f, 1f), aspectFit(350f, 350f, 480, 480))
    }

    @Test
    fun `nothing to fit before the sizes are known`() {
        assertNull(aspectFit(0f, 350f, 640, 480))
        assertNull(aspectFit(350f, 350f, 0, 0))
    }
}
