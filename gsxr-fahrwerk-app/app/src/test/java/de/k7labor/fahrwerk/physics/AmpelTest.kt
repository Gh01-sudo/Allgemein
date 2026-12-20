package de.k7labor.fahrwerk.physics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmpelTest {
    @Test fun samplesCoverRangeOnGridAndIncludeCurrent() {
        for (c in Controls.all.filter { Ampel.eligible(it) }) {
            val xs = Ampel.samples(c, c.stock)
            assertTrue(c.key, xs.size in 2..Ampel.MAX_POINTS + 1)
            assertEquals(c.key, c.min, xs.first(), 1e-9)
            assertEquals(c.key, c.max, xs.last(), 1e-9)
            assertTrue(c.key, xs.any { kotlin.math.abs(it - c.stock) < 1e-9 })
            for (i in 1 until xs.size) assertTrue(c.key, xs[i] > xs[i - 1])
            for (x in xs) assertEquals(c.key, c.sanitize(x), x, 1e-9)
        }
    }

    @Test fun levelsAndInterpolation() {
        val sw = Sweep("fReb", Setup.STOCK, 80.0, doubleArrayOf(0.0, 10.0, 20.0), doubleArrayOf(80.0, 90.0, 87.5))
        assertEquals(10.0, sw.bestX, 1e-9)
        assertEquals(85.0, sw.scoreAt(5.0), 1e-9)
        // Spannweite 10: grün bis 1 Punkt, gelb bis 3 Punkte unter dem besten Wert
        assertEquals(Ampel.GREEN, sw.levelAt(10.0))
        assertEquals(Ampel.YELLOW, sw.levelAt(20.0))
        assertEquals(Ampel.RED, sw.levelAt(0.0))
        // Kleine Spannweite (Dämpfung): relative Grenzen, aber rot erst ab 0,5 Punkten
        val small = Sweep("fReb", Setup.STOCK, 80.0, doubleArrayOf(0.0, 10.0, 20.0), doubleArrayOf(88.0, 88.9, 88.5))
        assertEquals(Ampel.GREEN, small.levelAt(10.0))
        assertEquals(Ampel.YELLOW, small.levelAt(20.0))
        assertEquals(Ampel.RED, small.levelAt(0.0))
        val flat = Sweep("fLS", Setup.STOCK, 80.0, doubleArrayOf(0.0, 20.0), doubleArrayOf(88.0, 88.1))
        assertTrue(flat.flat); assertEquals(Ampel.GREEN, flat.levelAt(0.0))
        assertEquals(10.0..10.0, sw.greenRange)
        assertTrue(sw.matches(Setup.STOCK.with("fReb", 3.0), 80.0))
        assertTrue(!sw.matches(Setup.STOCK.with("rReb", 3.0), 80.0))
        assertTrue(!sw.matches(Setup.STOCK, 90.0))
    }

    @Test fun pressureBelowTargetIsNeverRecommended() {
        val sw = Sweep("pR", Setup.STOCK, 80.0, doubleArrayOf(1.8, 2.5, 2.9, 3.2), doubleArrayOf(88.7, 88.5, 88.3, 88.0), minSafe = 2.9)
        assertEquals(2.9, sw.bestX, 1e-9)
        assertEquals(Ampel.RED, sw.levelAt(1.8))
        assertTrue(sw.belowSafe(2.5))
        assertEquals(Ampel.GREEN, sw.levelAt(2.9))
        assertEquals(2.9, Ampel.minSafe(Setup.STOCK, "pR")!!, 1e-9)
    }

    @Test fun pressureSweepAlwaysSamplesTheTarget() {
        // Das Modell bevorzugt weniger Druck: Fehlt der Richtwert unter den Stützstellen, wäre der nächste Rasterpunkt
        // darüber „am besten“ (hinten 3,05 statt 2,90 bar, Rennstrecke vorn 2,25 statt 2,20 bar)
        fun has(xs: DoubleArray, x: Double) = xs.any { kotlin.math.abs(it - x) < 1e-9 }
        assertTrue(has(Ampel.points(Setup.STOCK.with("pR", 2.5), "pR"), 2.9))
        assertTrue(has(Ampel.points(Setup.STOCK.with("pR", 3.2), "pR"), 2.9))
        assertTrue(has(Ampel.points(Setup.STOCK.copy(profile = Profile.TRACK), "pF"), 2.2))
        // Ohne Richtwert (Dämpfung) bleibt es bei Raster plus aktuellem Wert
        assertTrue(Ampel.points(Setup.STOCK, "fReb").contentEquals(Ampel.samples(Controls.get("fReb"), Setup.STOCK.fReb)))
        // Mit Richtwert unter den Stützstellen ist er die beste erlaubte Einstellung, sobald weniger Druck besser rechnet
        val sw = Sweep("pR", Setup.STOCK, 80.0, doubleArrayOf(2.85, 2.9, 3.05), doubleArrayOf(88.32, 88.27, 88.17), minSafe = 2.9)
        assertEquals(2.9, sw.bestX, 1e-9)
    }

    @Test fun realSweepFindsBestAtLeastAsGoodAsCurrent() = runBlocking {
        val st = Setup.STOCK
        val t0 = System.nanoTime()
        val sw = Ampel.sweep(st, 80.0, "fReb")
        val ms = (System.nanoTime() - t0) / 1e6
        assertNotNull(sw); sw!!
        println("Ampel fReb: ${sw.xs.size} Punkte in ${"%.0f".format(ms)} ms, xs=${sw.xs.toList()} ys=${sw.ys.map { "%.2f".format(it) }}")
        val cur = Physics.runAll(st, 80.0).overall
        assertEquals(cur, sw.scoreAt(st.fReb), 1e-6)
        assertTrue(sw.best >= cur - 1e-9)
    }
}
