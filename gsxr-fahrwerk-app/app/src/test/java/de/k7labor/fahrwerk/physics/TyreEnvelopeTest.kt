package de.k7labor.fahrwerk.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** 1.10: Reifen-Hüllkurve: geometrisch richtig und auf glatter Straße ohne Wirkung. */
class TyreEnvelopeTest {
    private val r = 0.3

    @Test fun smoothRoadUnchanged() {
        val f: (Double) -> Double = { x -> IsoRoad.height(x) }
        val e = TyreEnvelope(f, r)
        for (i in 0 until 2000) { val x = i * 0.037; assertEquals(f(x), e.height(x), 0.0); assertEquals(0.0, e.slope(x), 0.0) }
    }

    @Test fun shortPotholeIsBridged() {
        // 10 cm langes, 50 mm tiefes Loch: der Reifen sinkt nur r − √(r² − 0,05²) ≈ 4,2 mm ein
        val f: (Double) -> Double = { x -> if (x in 10.0..10.1) -0.05 else 0.0 }
        val e = TyreEnvelope(f, r)
        val min = (0..400).minOf { e.height(9.9 + it * 0.001) }
        assertEquals(-(r - sqrt(r * r - 0.05 * 0.05)), min, 0.0015)
    }

    @Test fun edgeBecomesRampWithBackwardSlope() {
        val f: (Double) -> Double = { x -> if (x >= 20.0) 0.03 else 0.0 }
        val e = TyreEnvelope(f, r)
        // Rampe beginnt rund √(2rh − h²) ≈ 13 cm vor der Kante
        val start = sqrt(2 * r * 0.03 - 0.03 * 0.03)
        assertEquals(0.0, e.height(20.0 - start - 0.02), 1e-9)
        assertTrue(e.height(20.0 - start / 2) > 0.003)
        assertEquals(0.03, e.height(20.01), 1e-9)
        // 5 cm vor der Kante liegt der Reifen auf der Ecke: Steigung u/√(r² − u²) ≈ 0,17
        assertEquals(0.05 / sqrt(r * r - 0.05 * 0.05), e.slope(20.0 - 0.05), 0.02)
    }

    /** Größter Höhensprung der Achse an einer Meter-Grenze (dort wechselt die Rechnung zwischen Hüllkurve und Straße). */
    private fun maxBorderJump(f: (Double) -> Double, from: Int, to: Int): Double {
        val e = TyreEnvelope(f, r)
        return (from..to).maxOf { c -> abs(e.height(c.toDouble()) - e.height(c - 1e-9)) }
    }

    @Test fun noJumpAtMeterBordersOnRoughRoad() {
        // Landstraße Klasse C und D: einzelne Meter brauchen die Hüllkurve, dazwischen ist die Straße geneigt
        for (k in listOf(2.0, 4.0)) assertTrue("Klasse k=$k", maxBorderJump({ x -> IsoRoad.height(x) * k }, 1, 200) < 1e-5)
    }

    @Test fun noJumpAtMeterBordersOnCrestWithPothole() {
        // Schlagloch auf der Flanke einer steilen Kuppe (Baukasten): vorher sprang die Achse an der Meter-Grenze um bis zu 68 mm
        for ((hMm, l) in listOf(300.0 to 6.0, 1500.0 to 6.0)) {
            val f: (Double) -> Double = { x -> Feature.CREST.height(x - 10.0, hMm, l) + Feature.POTHOLE.height(x - (10.0 + l * 0.3), 30.0, 0.45) }
            assertTrue("Kuppe $hMm mm / $l m", maxBorderJump(enveloped(f), 1, 30) < 1e-5)
        }
    }
}
