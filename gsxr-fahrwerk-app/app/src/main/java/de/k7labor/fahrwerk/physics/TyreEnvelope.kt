package de.k7labor.fahrwerk.physics

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Geometrische Hüllkurve des Reifens (1.10). Ein Rad mit Radius [r] kann einer scharfen Kante oder einem
 * kurzen Loch nicht punktgenau folgen: Die Achse bewegt sich auf der Hüllkurve eines Kreises, der über die
 * Straße rollt (z(x) = max über u von road(x+u) + √(r² − u²) − r). Eine 30-mm-Kante wird so zu einer Rampe von
 * rund √(2·r·h) ≈ 13 cm, ein kurzes Schlagloch wird teilweise überbrückt, und der Anstieg drückt das Rad nach
 * hinten (Längskraft −Fz·Steigung, „effective forward slope“, vgl. Zegelaar 1998, Pacejka „Tyre and Vehicle
 * Dynamics“ Kap. 10). Die Verformung des Reifens selbst rechnet das Modell weiter mit der Reifenfeder.
 *
 * Rechenaufwand: Die Straße wird je Meter einmal in 5-mm-Schritten abgetastet. Ist sie dort überall flacher
 * gekrümmt als der Reifen (bei der normalen Fahrbahnrauigkeit der Fall), wird sie unverändert durchgereicht;
 * nur an Kanten, Schienen, Schlaglöchern wird die Hüllkurve gebildet. Ergebnisse auf glatter Straße bleiben
 * damit genau wie vorher.
 */
class TyreEnvelope(private val f: (Double) -> Double, private val r: Double) {
    private val h = 0.005
    private val nU = Math.round(r / h).toInt()
    private val lift = DoubleArray(2 * nU + 1) { val u = (it - nU) * h; sqrt((r * r - u * u).coerceAtLeast(0.0)) - r }
    private val curvLimit = 0.5 / r
    /** Zuletzt benutzte Meter-Abschnitte; null-Eintrag = glatt, Straße direkt verwenden. */
    private val cache = object : LinkedHashMap<Int, DoubleArray?>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, DoubleArray?>?) = size > 6
    }

    private fun chunk(c: Int): DoubleArray? {
        if (cache.containsKey(c)) return cache[c]
        val x0 = c.toDouble()
        val m = Math.round(1.0 / h).toInt()          // Punkte je Meter
        val n = m + 2 * nU + 1                       // Abtastpunkte von x0 − r bis x0 + 1 + r
        val g = DoubleArray(n) { f(x0 + (it - nU) * h) }
        var maxCurv = 0.0
        // Krümmung über 2 cm gemessen: kleine Knicke aus der Tabellen-Interpolation der Fahrbahn zählen nicht als Kante
        val k = 4; val d = k * h
        for (i in k until n - k) maxCurv = maxOf(maxCurv, abs(g[i + k] - 2 * g[i] + g[i - k]) / (d * d))
        val out = if (maxCurv < curvLimit) null else DoubleArray(m + 1) { i ->
            val c0 = i + nU
            var m = Double.NEGATIVE_INFINITY
            for (j in -nU..nU) { val v = g[c0 + j] + lift[j + nU]; if (v > m) m = v }
            m
        }
        cache[c] = out
        return out
    }

    /** Höhe, auf der die Achse (minus Radius) ohne Reifenverformung stünde (m). */
    fun height(x: Double): Double {
        val c = floor(x).toInt()
        val a = chunk(c) ?: return f(x)
        val p = (x - c) / h
        val i = p.toInt().coerceIn(0, a.size - 2)
        val w = p - i
        return a[i] * (1 - w) + a[i + 1] * w
    }

    /** Steigung der Hüllkurve (dz/dx); 0 auf glatter Straße, damit sich dort nichts ändert. */
    fun slope(x: Double): Double {
        if (chunk(floor(x).toInt()) == null && chunk(floor(x + h).toInt()) == null && chunk(floor(x - h).toInt()) == null) return 0.0
        return (height(x + h / 2) - height(x - h / 2)) / h
    }
}
