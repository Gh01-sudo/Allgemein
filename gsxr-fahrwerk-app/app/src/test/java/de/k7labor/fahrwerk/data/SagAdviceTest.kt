package de.k7labor.fahrwerk.data

import de.k7labor.fahrwerk.physics.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SagAdviceTest {
    private fun rear(over: Double, pre: Double): SagResult {
        val target = Profile.TRACK.sagR
        return SagAdvice.evaluate(false, 200.0, 190.0, 200.0 - (target + over), Profile.TRACK, pre)
    }

    @Test fun rearAtLimitSaysEndOfRange() {
        val r = rear(5.0, 12.0)
        assertTrue(r.valid)
        assertEquals(12.0, r.newValue!!, 1e-9)
        assertTrue(r.action, r.action.contains("bereits am Ende"))
        assertFalse(r.action, r.action.contains("0,0 mm"))
    }

    @Test fun rearInsideRangeGivesTurn() {
        val r = rear(5.0, 0.0)
        assertTrue(r.action, r.action.startsWith("Mehr Vorspannung"))
        assertEquals(2.0, r.newValue!!, 1e-9)
    }
}
