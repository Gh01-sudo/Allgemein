package de.k7labor.fahrwerk.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.13: neue Einstellungen je Fahrsituation. */
class ScenarioParamsTest {
    private val cal = Physics.calibration
    private val st = Setup.STOCK

    private fun run(id: ScenarioId, p: Map<String, Double>, v: Double = 80.0) = runScenario(ScenarioSpec(id, p), st, v, cal)

    private fun ok(r: ScenarioResult, what: String) {
        assertTrue("$what: Note ${r.score}", r.score.isFinite() && r.score in 0.0..100.0)
        assertTrue("$what: leer", r.trace.size > 100)
        for (i in 0 until r.trace.size) assertTrue("$what: NaN", r.trace.sF[i].isFinite() && r.trace.xR[i].isFinite())
    }

    @Test fun everyScenarioHasCommonParams() {
        for (id in ScenarioId.entries) {
            assertTrue(id.name, id.params.any { it.key == "vk" && it.common })
            assertTrue(id.name, id.params.any { it.key == "grip" && it.common })
        }
    }

    @Test fun defaultsUnchanged() {
        // Standardwerte müssen dasselbe ergeben wie ohne Parameter (Setup-Index bleibt vergleichbar)
        for (id in listOf(ScenarioId.BUMP, ScenarioId.BRAKE, ScenarioId.CORNER, ScenarioId.COUNTRY)) {
            val defs = id.params.associate { it.key to it.def }
            assertEquals(id.name, run(id, emptyMap()).score, run(id, defs).score, 1e-9)
        }
    }

    @Test fun newParamsAtExtremesStayStable() {
        val cases = listOf(
            ScenarioId.BUMP to listOf("shape", "cnt", "gap", "lon"),
            ScenarioId.POTHOLE to listOf("lon"),
            ScenarioId.RIPPLES to listOf("lon"),
            ScenarioId.BRAKE to listOf("rise", "dur", "h"),
            ScenarioId.FULLBRAKE to listOf("rise", "front"),
            ScenarioId.ACCEL to listOf("rise", "dur"),
            ScenarioId.CORNER to listOf("len", "n"),
            ScenarioId.COUNTRY to listOf("seed", "lon"),
            ScenarioId.EDGE to listOf("lon"),
            ScenarioId.WAVES to listOf("lon")
        )
        for ((id, keys) in cases) for (k in keys) {
            val d = id.params.first { it.key == k }
            for (x in listOf(d.min, d.max)) ok(run(id, mapOf(k to x)), "${id.name} $k=$x")
        }
    }

    @Test fun ownSpeedAndGripChangeTheRun() {
        val base = run(ScenarioId.BUMP, emptyMap())
        val fast = run(ScenarioId.BUMP, mapOf("vk" to 160.0))
        ok(fast, "BUMP 160")
        assertEquals(160.0, fast.trace.speed[0].toDouble(), 1.0)
        assertEquals(80.0, base.trace.speed[0].toDouble(), 1.0)
        val wet = run(ScenarioId.CORNER, mapOf("grip" to 60.0))
        ok(wet, "CORNER nass")
        assertTrue("nass weniger Schräglage", wet.veh.leanTarget < run(ScenarioId.CORNER, emptyMap()).veh.leanTarget)
    }

    @Test fun shapesDiffer() {
        val r1 = run(ScenarioId.BUMP, mapOf("shape" to 1.0)); val r3 = run(ScenarioId.BUMP, mapOf("shape" to 3.0))
        assertNotEquals(r1.front.maxX, r3.front.maxX, 1e-6)
        // Bremsen auf der Welle: Tempo am Ende kleiner
        val br = run(ScenarioId.BUMP, mapOf("lon" to -0.4))
        assertTrue(br.trace.speed[br.trace.size - 1] < 75f)
    }

    @Test fun defaultWindowsAsBefore() {
        // Standard wie bis 1.12: gleiche Auswertefenster und Rechendauer, sonst änderte sich der Setup-Index ohne Änderung am Setup
        val br = run(ScenarioId.BRAKE, emptyMap())
        assertEquals(2.4, br.tEnd, 1e-9)
        assertEquals(1501, br.trace.size)
        val ct = run(ScenarioId.COUNTRY, emptyMap())
        assertEquals(T_SIM, ct.tEnd, 1e-9)
        assertEquals(1501, ct.trace.size)
    }

    private fun maxAfter(r: ScenarioResult, a: FloatArray, t0: Double): Double {
        var m = 0.0
        for (i in 0 until r.trace.size) if (r.trace.t[i] >= t0) m = maxOf(m, kotlin.math.abs(a[i].toDouble()))
        return m * 1000
    }

    /** Wie oft das Hinterrad über die Schwelle (mm) hinauf fährt, also über wie viele Wellen. */
    private fun crossings(r: ScenarioResult, mm: Double): Int {
        var n = 0
        for (i in 1 until r.trace.size) if (r.trace.roadR[i - 1] * 1000 < mm && r.trace.roadR[i] * 1000 >= mm) n++
        return n
    }

    @Test fun obstaclesEndBeforeEvaluation() {
        // Bremsrippen enden mit der Bremsung; das Hinterrad hat sie hinter sich, bevor das Ausschwingen zählt
        val br = run(ScenarioId.BRAKE, mapOf("h" to 6.0))
        assertTrue("Rippen nach dem Ende", maxAfter(br, br.trace.roadR, br.tEnd) < 1.0)   // nur Grundrauheit (0,8 mm)
        // Beim Bremsen auf Wellen erreicht das Hinterrad alle Wellen, und zwar vor dem Ende der Auswertung
        val rp = run(ScenarioId.RIPPLES, mapOf("n" to 20.0, "len" to 3.0, "lon" to -0.6))
        assertEquals(20, crossings(rp, 3.0))
        // höchstens der letzte Hauch einer Welle (der Regler fährt nicht ganz genau den geplanten Tempoverlauf)
        assertTrue(maxAfter(rp, rp.trace.roadR, rp.tEnd) < 0.1)
        // Bodenwellen: nur der Rest der Reifen-Hüllkurve an der letzten Welle, wie ohne Bremsen (Standard 30 km/h: 0,44 mm)
        val bp = run(ScenarioId.BUMP, mapOf("cnt" to 4.0, "gap" to 20.0, "lon" to -0.6), 30.0)
        assertEquals(4, crossings(bp, 10.0))
        assertTrue(maxAfter(bp, bp.trace.roadR, bp.tEnd) < 0.5)
        // wenig Haftung und Gas: das Motorrad beschleunigt viel schwächer als geplant, erreicht aber alle Wellen vor der Auswertung
        val wg = run(ScenarioId.BUMP, mapOf("cnt" to 4.0, "gap" to 20.0, "lon" to 0.5, "grip" to 30.0), 30.0)
        assertEquals(4, crossings(wg, 10.0))
        assertTrue(maxAfter(wg, wg.trace.roadR, wg.tEnd) < 0.5)
        // nach der Bremsung (unter 4 m/s) hält der Fahrer das Tempo, statt immer langsamer auszurollen
        assertEquals(4.0, bp.trace.speed[bp.trace.size - 1] / 3.6, 0.15)
        // Wellen-Serie (als Strecke gebaut): mit Gas bei wenig Haftung und mit Bremsen keine Welle in der Auswertung
        for (m in listOf(mapOf("lon" to 0.5, "grip" to 30.0), mapOf("lon" to -0.6))) {
            val ws = run(ScenarioId.WAVES, m, 30.0)
            assertEquals(m.toString(), 5, crossings(ws, 10.0))
            assertTrue(m.toString(), maxAfter(ws, ws.trace.roadR, ws.tEnd) < 0.5)
        }
        // Landstraße: auch bei 300 km/h im letzten Abschnitt Unebenheit bis zum Ende
        val ct = run(ScenarioId.COUNTRY, mapOf("seed" to 10.0, "vk" to 300.0))
        val n = ct.trace.size
        var last = 0.0
        for (i in 1 until n) if (kotlin.math.abs(ct.trace.roadF[i] - ct.trace.roadF[i - 1]) > 1e-7) last = ct.trace.t[i].toDouble()
        assertTrue("Straße endet bei $last s", last > ct.trace.t[n - 1] - 0.05)
    }

    @Test fun paramTexts() {
        val vk = COMMON_PARAMS.first { it.key == "vk" }
        assertEquals("wie oben", vk.text(0.0))
        assertEquals("120 km/h", vk.text(120.0))
        // eigenes Tempo unter 15 km/h rastet auf 15 km/h ein, so wie gerechnet wird
        assertEquals(15.0, vk.sanitize(5.0), 1e-9)
        assertEquals(0.0, vk.sanitize(0.0), 1e-9)
        assertEquals(20.0, vk.sanitize(20.0), 1e-9)
        assertTrue(ScenarioId.ACCEL.params.first { it.key == "rise" }.hint.contains("Gas"))
        val shape = ScenarioId.BUMP.params.first { it.key == "shape" }
        assertEquals("eckig", shape.text(3.0))
    }
}
