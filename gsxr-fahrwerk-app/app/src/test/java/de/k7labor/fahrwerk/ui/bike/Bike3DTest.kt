package de.k7labor.fahrwerk.ui.bike

import de.k7labor.fahrwerk.physics.Physics
import de.k7labor.fahrwerk.physics.Setup
import de.k7labor.fahrwerk.physics.Vehicle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Bike3DTest {
    private val opts = Bike3D.Options(false, null, 80.0, 0.0, 0xFF5E6166.toInt(), 0xFFEDEDED.toInt(), 0xFFFFC107.toInt(), 0xFFE53935.toInt())
    private val flat: (Double) -> Double = { 0.0 }

    private fun frame(): BikeFrame {
        val sim = Physics.staticState(Setup.STOCK)
        return BikeFrame(Vehicle(Setup.STOCK, Physics.calibration), SceneState.fromSim(sim))
    }

    /** Kleinste Höhe und mittlere Querlage aller Motorrad-Dreiecke. */
    private fun stats(m: Mesh): Triple<Double, Double, Double> {
        var zMin = 1e9; var ySum = 0.0; var zMax = -1e9; var n = 0
        for (t in 0 until m.n) if (m.kind[t] == 1) for (k in 0 until 3) {
            val y = m.p[t * 9 + k * 3 + 1]; val z = m.p[t * 9 + k * 3 + 2]
            zMin = minOf(zMin, z); zMax = maxOf(zMax, z); ySum += y; n++
        }
        return Triple(zMin, ySum / n, zMax)
    }

    @Test fun uprightBikeStandsOnTheRoad() {
        val m = Bike3D.build(frame(), 0.0, 0.0, flat, opts)
        val (zMin, yMean, zMax) = stats(m)
        assertEquals("Reifen berühren die Fahrbahn", 0.0, zMin, 0.012)
        assertTrue("symmetrisch: $yMean", abs(yMean) < 0.02)
        assertTrue("Höhe mit Fahrer $zMax", zMax in 1.2..1.45)
        assertTrue("Dreiecke ${m.n}", m.n in 3000..30000)
    }

    @Test fun rightLeanTiltsTopToNegativeY() {
        val m = Bike3D.build(frame(), 40.0, 0.0, flat, opts)
        val (zMin, yMean, _) = stats(m)
        assertTrue("Schwerpunkt der Punkte nach rechts (−y): $yMean", yMean < -0.15)
        assertTrue("nicht im Boden: $zMin", zMin > -0.02)
    }

    @Test fun earClipCoversConcavePolygon() {
        val l = listOf(V2(0.0, 0.0), V2(2.0, 0.0), V2(2.0, 2.0), V2(1.0, 0.8), V2(0.0, 2.0))
        val tris = Shapes.earClip(l)
        assertEquals(3, tris.size)
        var area = 0.0
        for (t in tris) { val a = l[t[0]]; val b = l[t[1]]; val c = l[t[2]]; area += abs((b.x - a.x) * (c.z - a.z) - (c.x - a.x) * (b.z - a.z)) / 2 }
        assertEquals(2.0 * 2.0 - 0.5 * 2.0 * 1.2, area, 1e-9)
    }

    @Test fun renderFindsPartsAndCastsShadow() {
        val f = frame()
        val m = Bike3D.build(f, 0.0, 0.0, flat, opts)
        val cam = Camera(V3(f.cg.x, 0.0, 0.62), View3D.LEFT.orbit, 1080f, 900f)
        val fr = Bike3D.render(m, cam, 0.0, null, 0)
        assertTrue(fr.count > 1000)
        assertTrue("Schatten ${fr.shadowCount}", fr.shadowCount > 500)
        // Vorderrad-Mitte auf den Bildschirm rechnen und antippen
        val a = f.frontAxle
        val d = cam.depth(a.x, 0.06, a.z)
        val part = fr.hit(cam.sx(a.x, 0.06, a.z, d), cam.sy(a.x, 0.06, a.z, d))
        assertNotNull(part)
        assertTrue("getroffen: $part", part == BikePart.FRONT_WHEEL || part == BikePart.FORK)
        // Rückseiten geschlossener Körper fallen weg: weniger als alle Dreiecke
        assertTrue(fr.count < m.n)
    }

    @Test fun technicalViewTapsPartsBehindTheShell() {
        val f = frame()
        val cam = Camera(V3(f.cg.x, 0.0, 0.62), View3D.LEFT.orbit, 1080f, 900f)
        val p = f.clamp - f.forkUp * 0.20   // linkes Gabelrohr unter der oberen Brücke, von der Seite hinter der Verkleidung
        fun tap(technical: Boolean): BikePart? {
            val o = Bike3D.Options(technical, null, 80.0, 0.0, 0xFF5E6166.toInt(), 0xFFEDEDED.toInt(), 0xFFFFC107.toInt(), 0xFFE53935.toInt())
            val fr = Bike3D.render(Bike3D.build(f, 0.0, 0.0, flat, o), cam, 0.0, null, 0)
            val d = cam.depth(p.x, 0.105, p.z)
            return fr.hit(cam.sx(p.x, 0.105, p.z, d), cam.sy(p.x, 0.105, p.z, d))
        }
        assertEquals("außen verdeckt die Verkleidung die Gabel", BikePart.CHASSIS, tap(false))
        assertEquals("durchsichtig trifft man die sichtbare Gabel", BikePart.FORK, tap(true))
    }

    @Test fun roadStaysVisibleWhenZoomedInAndMarkingsLieOnTop() {
        val f = frame()
        val m = Bike3D.build(f, 0.0, 0.0, flat, opts)
        for (o in listOf(View3D.THREE_Q.orbit, View3D.LEFT.orbit.copy(dist = 1.6), View3D.RIGHT.orbit.copy(dist = 1.9))) {
            val cam = Camera(V3(f.cg.x, 0.0, 0.62), o, 1080f, 900f)
            val fr = Bike3D.render(m, cam, 0.0, null, 0)
            // Mitte des unteren Bildrands liegt auf der Fahrbahn (Kamera über der Fahrbahn: abgeschnitten, nicht weggelassen)
            var covered = false
            for (t in 0 until fr.roadCount) if (inTri(540f, 880f, fr.verts, t * 6)) covered = true
            assertTrue("Fahrbahn unten im Bild bei $o", covered)
            // helle Markierungen kommen nach jeder Fahrbahnfläche (sonst übermalt der Asphalt sie)
            var lastSurface = -1; var firstMark = Int.MAX_VALUE; var marks = 0
            for (t in 0 until fr.roadCount) {
                if (((fr.colors[t * 3] shr 16) and 0xFF) > 0xB0) { firstMark = minOf(firstMark, t); marks++ } else lastSurface = t
            }
            assertTrue("Markierungen sichtbar bei $o", marks > 0)
            assertTrue("Markierungen über der Fläche bei $o: $lastSurface / $firstMark", lastSurface < firstMark)
        }
    }

    private fun inTri(px: Float, py: Float, v: FloatArray, o: Int): Boolean {
        val d1 = (px - v[o + 2]) * (v[o + 1] - v[o + 3]) - (v[o] - v[o + 2]) * (py - v[o + 3])
        val d2 = (px - v[o + 4]) * (v[o + 3] - v[o + 5]) - (v[o + 2] - v[o + 4]) * (py - v[o + 5])
        val d3 = (px - v[o]) * (v[o + 5] - v[o + 1]) - (v[o + 4] - v[o]) * (py - v[o + 1])
        return !((d1 < 0 || d2 < 0 || d3 < 0) && (d1 > 0 || d2 > 0 || d3 > 0))
    }
}
