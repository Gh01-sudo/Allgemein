package de.k7labor.fahrwerk.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

class LateralTest {

    @Test fun eigenSolverFindsKnownValues() {
        // Block mit −1 ± 2i und reellen Werten 3 und −0,5
        val a = arrayOf(
            doubleArrayOf(-1.0, 2.0, 0.0, 0.0),
            doubleArrayOf(-2.0, -1.0, 0.0, 0.0),
            doubleArrayOf(0.0, 0.0, 3.0, 1.0),
            doubleArrayOf(0.0, 0.0, 0.0, -0.5)
        )
        val ev = Eigen.eigenvalues(a)!!.sortedBy { it.first * 10 + it.second }
        val want = listOf(-1.0 to -2.0, -1.0 to 2.0, -0.5 to 0.0, 3.0 to 0.0).sortedBy { it.first * 10 + it.second }
        for ((g, w) in ev.zip(want)) {
            assertEquals(w.first, g.first, 1e-9)
            assertEquals(w.second, g.second, 1e-9)
        }
    }

    @Test fun lateralTyreIsOddAndSaturates() {
        val d = 2000.0
        assertEquals(-LatTyre.fy(true, 0.05, 0.0, d), LatTyre.fy(true, -0.05, 0.0, d), 1e-9)
        assertTrue(abs(LatTyre.fy(true, 0.5, 0.0, d)) <= d + 1e-9)
        // Sturz allein (ohne Schräglauf) erzeugt eine deutliche Seitenkraft
        assertTrue(abs(LatTyre.fy(false, 0.0, 0.5, d)) > 0.3 * d)
    }

    @Test fun stockIsStableWithDamper() {
        val s = StabilityAnalysis.run(Setup.STOCK, withDamper = true)
        assertEquals(StabilityAnalysis.SPEEDS_KMH.size, s.speeds.size)
        for (i in s.speeds.indices) {
            val v = s.speeds[i]
            if (v in 40.0..250.0) {
                val w = s.weave[i]; val b = s.wobble[i]
                assertNotNull("Pendeln bei $v km/h", w); assertNotNull("Lenkerschlagen bei $v km/h", b)
                assertTrue("Pendeln stabil bei $v km/h: ${w!!.damping}", w.damping > 0.0)
                assertTrue("Lenkerschlagen stabil bei $v km/h: ${b!!.damping}", b.damping > 0.0)
                assertTrue("Pendelfrequenz bei $v km/h: ${w.freqHz}", w.freqHz in 0.3..4.5)
                assertTrue("Lenkerschlag-Frequenz bei $v km/h: ${b.freqHz}", b.freqHz in 5.0..16.0)
            }
        }
    }

    @Test fun damperRaisesWobbleDamping() {
        val with = StabilityAnalysis.run(Setup.STOCK, withDamper = true)
        val without = StabilityAnalysis.run(Setup.STOCK, withDamper = false)
        val i = with.speeds.indexOfFirst { it == 200.0 }
        val a = with.wobble[i]!!.damping; val b = without.wobble[i]!!.damping
        assertTrue("mit Dämpfer $a, ohne $b", a > b + 0.02)
        // Seit 1.5 verwindet sich der Rahmen: das dämpft Lenkerschlagen bei hohem Tempo auch ohne Lenkungsdämpfer
        // schwach (Sharp, Evangelou, Limebeer 2004). Der Dämpfer muss trotzdem über den ganzen Bereich deutlich mehr bringen.
        for (v in listOf(100.0, 150.0, 250.0)) {
            val k = with.speeds.indexOfFirst { it == v }
            val dw = with.wobble[k]!!.damping; val dn = without.wobble[k]!!.damping
            assertTrue("bei $v km/h mit Dämpfer $dw, ohne $dn", dw > 2 * dn && dn < 0.06)
        }
    }

    @Test fun cornerReachesTargetLeanWithoutCrash() {
        for (v in listOf(50.0, 100.0, 180.0)) {
            val r = runScenario(ScenarioId.CORNER, Setup.STOCK, v, Physics.calibration)
            assertFalse("Sturz bei $v km/h", r.veh.crash)
            val target = r.veh.leanTarget
            assertTrue("Schräglage bei $v km/h: ${r.veh.maxLean} (Ziel $target)", abs(r.veh.maxLean - target) < 6.0)
            assertTrue("Abweichung bei $v km/h: ${r.veh.leanDev}", r.veh.leanDev < 6.0)
            assertTrue("Haftungsausnutzung bei $v km/h: ${r.veh.latUseMax}", r.veh.latUseMax in 0.4..1.0)
            // Kurve nach rechts: Schräglage positiv, Gegenlenken zuerst nach links (positiver Lenkwinkel)
            val tr = r.trace
            assertTrue(tr.lean[tr.size - 1] > 10f)
        }
    }

    @Test fun cornerSimulatesBothBumpsAndSettling() {
        // die Wellen liegen nach dem Einlenken; der Verlauf muss danach noch ein Ausschwingfenster haben
        for (v in listOf(30.0, 250.0)) {
            val r = runScenario(ScenarioId.CORNER, Setup.STOCK, v, Physics.calibration)
            val tEndTrace = r.trace.t[r.trace.size - 1]
            assertTrue("Verlauf bis $tEndTrace s, Wellen bis ${r.tEnd} s bei $v km/h", tEndTrace >= r.tEnd + 0.5)
        }
    }

    @Test fun cornerNoCrashAcrossSpeedsProfilesAndTyreTemps() {
        val cases = Profile.entries.map { Setup.STOCK.copy(profile = it) } +
            listOf(Setup.STOCK.with("tT", 10.0), Setup.STOCK.with("rider", 140.0).with("passenger", 110.0).with("luggage", 15.0))
        for (st in cases) for (v in listOf(30.0, 60.0, 120.0, 180.0, 250.0)) {
            val r = runScenario(ScenarioId.CORNER, st, v, Physics.calibration)
            assertFalse("Sturz ${st.profile} tT=${st.tT} Fahrer=${st.rider} bei $v km/h", r.veh.crash)
            assertTrue("Ziel-Schräglage ${r.veh.leanTarget}", r.veh.leanTarget in 0.0..40.0)
        }
    }

    @Test fun cornerLeanAccountsForGripAndDrive() {
        val warm = cornerLean(1.1, 1.0, 0.0, 30.0)
        assertTrue(cornerLean(1.1, 0.7, 0.0, 30.0) < warm)
        assertTrue(cornerLean(1.1, 1.0, 0.6, 30.0) < warm)
        assertEquals(0.0, cornerLean(0.6, 1.0, 0.7, 30.0), 1e-12)   // Antrieb braucht mehr als die ganze Haftung
    }

    @Test fun steerPulseDecays() {
        for (v in listOf(60.0, 150.0)) {
            val r = runScenario(ScenarioId.PULSE, Setup.STOCK, v, Physics.calibration)
            assertFalse("Sturz bei $v km/h", r.veh.crash)
            assertTrue("Ausschlag bei $v km/h: ${r.veh.steerPeak}", r.veh.steerPeak > 0.05)
            assertTrue("Rest bei $v km/h: ${r.veh.steerRest} von ${r.veh.steerPeak}", r.veh.steerRest < 0.6 * r.veh.steerPeak)
            // Ausschlag nur aus der freien Phase, nicht aus dem Gegenlenken des Fahrers nach der Übernahme
            var free = 0.0
            for (i in 0 until r.trace.size) if (r.trace.t[i] > 0.5f && r.trace.t[i] < PULSE_FREE.toFloat()) free = max(free, abs(r.trace.steer[i].toDouble()))
            assertEquals("Ausschlag bis zur Übernahme bei $v km/h", free, r.veh.steerPeak, 1e-6)
            var lean = 0.0
            for (i in 0 until r.trace.size) lean = max(lean, abs(r.trace.lean[i].toDouble()))
            assertTrue("Schräglage bleibt klein bei $v km/h: $lean", lean < 15.0)
        }
    }

    @Test fun rightCornerYawsRight() {
        val r = runScenario(ScenarioId.CORNER, Setup.STOCK, 100.0, Physics.calibration)
        val i = r.trace.size - 1
        assertTrue("Schräglage rechts ${r.trace.lean[i]}", r.trace.lean[i] > 10f)
        assertTrue("Gieren nach rechts (negativ) ${r.trace.yawRate[i]}", r.trace.yawRate[i] < -5f)
    }
}
