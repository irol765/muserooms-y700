package io.github.muserooms.ui.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupProgressTest {
    @Test
    fun `a device set up before the passcode screen starts at it`() {
        assertEquals(3, firstNewStep(done = 1))
    }

    @Test
    fun `a device that has been through this version is offered nothing`() {
        assertNull(firstNewStep(done = SETUP_VERSION))
    }

    @Test
    fun `the first of several new screens comes first`() {
        assertEquals(2, firstNewStep(done = 1, since = intArrayOf(1, 2, 3)))
    }

    @Test
    fun `every numbered screen has its version`() {
        assertEquals(SETUP_STEPS, SETUP_STEP_SINCE.size)
        assertEquals(SETUP_VERSION, SETUP_STEP_SINCE.max())
    }
}
