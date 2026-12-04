package dev.blakeview.feature.viewer

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpeedLabelTest {
    @Test
    fun `speed labels use the Spanish decimal separator without trailing zeros`() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("es-ES"))
        try {
            assertEquals("1×", speedLabel(1f))
            assertEquals("0,25×", speedLabel(0.25f))
            assertEquals("0,5×", speedLabel(0.5f))
            assertEquals("1,75×", speedLabel(1.75f))
            assertEquals("2,5×", speedLabel(2.5f))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `speed range is 0_25 to 2_5`() {
        assertEquals(0.25f, MIN_SPEED)
        assertEquals(2.5f, MAX_SPEED)
        assertTrue(MIN_SPEED < 1f && 1f < MAX_SPEED)
    }
}
