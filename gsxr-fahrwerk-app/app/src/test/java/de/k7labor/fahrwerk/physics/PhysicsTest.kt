package de.k7labor.fahrwerk.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PhysicsTest {

    @Test fun calibrationHitsStockSag() {
        val sg = Physics.sags(Setup.STOCK)
        assertEquals(36.0, sg.sagF, 0.3)
        assertEquals(32.0, sg.sagR, 0.3)
        assertTrue("freier Durchhang vorn ${sg.freeF}", sg.freeF in 15.0..30.0)
        assertTrue("freier Durchhang hinten ${sg.freeR}", sg.freeR in 3.0..20.0)
    }

    @Test fun referenceGeometryIsFactory() {
        val p = Physics.referencePose()
        assertEquals(K7.RAKE_DEG, p.rakeDeg, 0.01)
        assertEquals(K7.TRAIL_MM, p.trailMm, 0.2)
        assertEquals(K7.WHEELBASE_MM, p.wheelbaseMm, 0.5)
        assertEquals(K7.SEAT_H_MM, p.seatMm, 0.5)
    }

    @Test fun staticWheelLoadsEqualWeight() {
        for (rider in listOf(50.0, 80.0, 120.0)) {
            val sim = Physics.staticState(Setup.STOCK.with("rider", rider))
            assertEquals(sim.veh.mTotal * G, sim.fzF + sim.fzR, 1.0)
        }
    }

    @Test fun moreRiderMoreSag() {
        val a = Physics.sags(Setup.STOCK.with("rider", 70.0))
        val b = Physics.sags(Setup.STOCK.with("rider", 100.0))
        assertTrue(b.sagF > a.sagF && b.sagR > a.sagR)
    }

    @Test fun preloadDirections() {
        val base = Physics.sags(Setup.STOCK)
        // weniger Ringe sichtbar = mehr Vorspannung = weniger Durchhang
        assertTrue(Physics.sags(Setup.STOCK.with("fPre", 2.0)).sagF < base.sagF)
        assertTrue(Physics.sags(Setup.STOCK.with("rPre", 4.0)).sagR < base.sagR)
    }

    @Test fun brakingReachesTargetAndTransfersLoad() {
        val r = runScenario(ScenarioId.BRAKE, Setup.STOCK, 100.0, Physics.calibration)
        assertEquals(0.8, r.veh.meanDecel, 0.05)
        assertTrue("Gabel taucht ein", r.front.maxX > 70)
        assertEquals(0.0, r.veh.frontLockMs, 0.1)
        assertTrue("Ausfedern hinten gedämpft, kein dauerhaftes Hüpfen: ${r.rear.liftMs}", r.rear.liftMs < 50)
    }

    @Test fun timestepConverged() {
        val a = runScenario(ScenarioId.BUMP, Setup.STOCK, 80.0, Physics.calibration)
        val b = runScenario(ScenarioId.BUMP, Setup.STOCK, 80.0, Physics.calibration, DT / 2)
        assertEquals(a.front.maxX, b.front.maxX, a.front.maxX * 0.01)
        assertEquals(a.rear.maxX, b.rear.maxX, a.rear.maxX * 0.01)
    }

    @Test fun extremeSetupsStayFinite() {
        val lo = Setup(Controls.all.associate { it.key to it.min })
        val hi = Setup(Controls.all.associate { it.key to it.max })
        for (s in listOf(lo, hi, hi.copy(profile = Profile.REGEN), lo.copy(profile = Profile.TRACK))) {
            val r = Physics.runAll(s, 250.0)
            assertTrue(r.overall.isFinite())
            for (x in r.results.values) {
                assertTrue("${x.id} ${x.front}", x.front.maxX.isFinite() && x.rear.maxX.isFinite() && x.score.isFinite())
                for (i in 0 until x.trace.size) assertTrue(x.trace.fzF[i].isFinite() && x.trace.sF[i].isFinite())
            }
        }
    }

    @Test fun lowSpeedStaysFinite() {
        val r = Physics.runAll(Setup.STOCK, 30.0)
        for (x in r.results.values) assertTrue(x.score.isFinite())
    }

    @Test fun moreCompressionDampingLessTravelOnBump() {
        val soft = runScenario(ScenarioId.BRAKE, Setup.STOCK.with("fLS", 20.0), 100.0, Physics.calibration)
        val hard = runScenario(ScenarioId.BRAKE, Setup.STOCK.with("fLS", 4.0), 100.0, Physics.calibration)
        assertTrue(hard.front.maxX < soft.front.maxX)
    }

    @Test fun shakerFindsBodyResonance() {
        val f = Rig.shake(Setup.STOCK, ShakeMode.HEAVE)
        val (fb, _) = f.peak(f.travelF, 0.8, 5.0)
        assertTrue("Aufbau vorn $fb Hz", fb in 1.3..3.5)
    }

    @Test fun recommendationHitsTargetSag() {
        val st = Setup.STOCK.with("rider", 86.0)
        val rec = Physics.recommend(st, 80.0)
        val sg = Physics.sags(rec.setup)
        assertTrue("vorn ${sg.sagF}", abs(sg.sagF - st.profile.sagF) < 1.0)
        assertTrue("hinten ${sg.sagR}", abs(sg.sagR - st.profile.sagR) < 1.5)
        // 110 kg: Vorspannung reicht nicht, Hinweis auf zu weiche Gabelfedern
        val heavy = Physics.recommend(Setup.STOCK.with("rider", 110.0), 80.0)
        assertTrue(heavy.notes.any { it.title.contains("zu weich") })
    }

    @Test fun stockValuesOnGrid() {
        for (c in Controls.all) assertEquals(c.key, c.stock, c.sanitize(c.stock), 1e-9)
    }

    @Test fun checksAllPass() {
        val failed = Checks.run().filter { !it.ok }
        assertTrue(failed.joinToString { "${it.name}: ${it.value}" }, failed.isEmpty())
    }

    @Test fun sanitizeRoundsToGrid() {
        val c = Controls.get("fReb")
        assertEquals(3.0, c.sanitize(3.3), 1e-9)
        assertEquals(20.0, c.sanitize(99.0), 1e-9)
        assertEquals(2.55, Controls.get("pF").sanitize(2.549), 1e-9)
    }

    // ---- 1.2.0: Ventil, Reibung, Reifentemperatur ----

    @Test fun valveMatchesKneeAndIsMonotone() {
        val v = Valve.fromKnee(4000.0, 0.12, 1800.0)
        assertEquals(4000.0 * 0.12, v.force(0.12), 4000.0 * 0.12 * 0.01)
        var last = 0.0
        var i = 1
        while (i <= 800) {
            val f = v.force(i / 100.0)
            assertTrue("monoton bei ${i / 100.0}", f > last)
            last = f; i++
        }
        // knapp über dem Knie gilt die High-Speed-Steigung
        val slope = (v.force(0.14) - v.force(0.13)) / 0.01
        assertEquals(1800.0, slope, 1800.0 * 0.12)
        // Tabelle trifft die Ventilgleichung (Umkehrung)
        for (f in listOf(50.0, 300.0, 480.0, 900.0, 3000.0)) assertEquals(f, v.force(v.velocity(f)), f * 0.003)
    }

    @Test fun hsAdjusterActsAboveKneeOnly() {
        val a = Vehicle(Setup.STOCK, Physics.calibration).damperF
        val b = Vehicle(Setup.STOCK.with("fHS", 0.0), Physics.calibration).damperF
        assertEquals(a.force(0.03), b.force(0.03), a.force(0.03) * 0.002)          // unter dem Knie unverändert
        assertTrue(b.force(1.0) > a.force(1.0) * 1.3)              // HS zu: deutlich mehr Kraft
        val r = Vehicle(Setup.STOCK.with("fReb", 0.0), Physics.calibration).damperF
        assertTrue(r.force(-0.05) < a.force(-0.05) * 1.4)          // Zugstufe zu: Bypass stärker (Vorzeichen: Zug negativ)
        assertTrue(abs(r.force(-1.5)) - abs(a.force(-1.5)) < abs(r.force(-0.05)) * 20) // Shims fest: HS wächst kaum mit
    }

    @Test fun shockCavitationLimitsCompression() {
        val d = Vehicle(Setup.STOCK.with("rHS", 0.0).with("rLS", 0.0), Physics.calibration).damperR
        assertTrue(d.force(5.0) < K7.CAV_F_R)
        assertTrue(d.comp.cavitating(5.0))
        assertTrue(d.force(-5.0) < -K7.CAV_F_R)   // Zugstufe nicht begrenzt
    }

    @Test fun forkBindsUnderBraking() {
        val veh = Vehicle(Setup.STOCK, Physics.calibration)
        assertEquals(0.0, veh.forkFriction(36.0, 0.0, 500.0, 0.0), 1e-12)   // ohne Bewegung keine Reibkraft
        val idle = veh.forkFriction(36.0, 0.2, 480.0, 0.0)
        val brake = veh.forkFriction(90.0, 0.2, -950.0, 700.0)
        assertTrue("Stand $idle N", idle in 40.0..120.0)
        assertTrue("Bremsen $brake N", brake > 2.5 * idle)
        // Sag-Kalibrierung bleibt reibungsfrei (statisches Gleichgewicht)
        assertEquals(36.0, Physics.sags(Setup.STOCK).sagF, 0.3)
    }

    @Test fun tyreTemperatureModel() {
        assertEquals(2.84, hotPressure(2.5, 60.0), 0.02)
        assertEquals(2.5, hotPressure(2.5, 20.0), 1e-9)
        assertEquals(1.0, tyreGrip(K7.T_STOCK), 1e-12)
        assertTrue(tyreGrip(20.0) < 0.95)
        assertTrue(tyreGrip(75.0) > 1.0)
        assertTrue(tyreStiffness(true, 2.5, 20.0) < tyreStiffness(true, 2.5, 60.0))
        // Kalte Reifen blockieren beim harten Bremsen eher
        val cold = runScenario(ScenarioId.FULLBRAKE, Setup.STOCK.with("tT", 10.0), 100.0, Physics.calibration)
        val warm = runScenario(ScenarioId.FULLBRAKE, Setup.STOCK.with("tT", 75.0), 100.0, Physics.calibration)
        assertTrue("kalt ${cold.veh.frontLockMs} / warm ${warm.veh.frontLockMs} ms", cold.veh.frontLockMs >= warm.veh.frontLockMs)
        // Schlupf heizt: nach der Vollbremsung ist der Vorderreifen wärmer als am Anfang
        assertTrue(warm.trace.tempF[warm.trace.size - 1] > 75f)
    }

    @Test fun smallShakeIsHeldByFriction() {
        val small = Rig.shake(Setup.STOCK, ShakeMode.HEAVE, 3.0)
        val big = Rig.shake(Setup.STOCK, ShakeMode.HEAVE, 10.0)
        val i = small.freq.indexOfFirst { it >= 1.5 }
        assertTrue(small.travelF[i] < big.travelF[i])
    }

    @Test fun telemetryDistributionsSumTo100() {
        val r = runScenario(ScenarioId.COUNTRY, Setup.STOCK, 100.0, Physics.calibration)
        val veh = Vehicle(Setup.STOCK, Physics.calibration)
        for (front in listOf(true, false)) {
            assertEquals(100.0, Telemetry.travelHistogram(r.trace, front).sumOf { it.share }, 1e-6)
            assertEquals(100.0, Telemetry.speedHistogram(r.trace, front).sumOf { it.share }, 1e-6)
            assertEquals(100.0, Telemetry.loadHistogram(r.trace, front, if (front) r.staticF else r.staticR).sumOf { it.share }, 1e-6)
        }
        val st = Telemetry.stats(r, veh)
        with(st.splitF) { assertEquals(100.0, hsReb + lsReb + lsComp + hsComp, 1e-6) }
        assertTrue("mittlerer Gabelweg ${st.meanTravelF}", st.meanTravelF in 20.0..60.0)
        assertEquals(10, Telemetry.speedLabels(true).size)
    }
}
