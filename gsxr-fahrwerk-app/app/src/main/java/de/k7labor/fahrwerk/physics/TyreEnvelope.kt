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
 *
 * Übergänge: Auf geneigter Fahrbahn liegt die Hüllkurve auch ohne Kante etwas über der Straße (≈ r·s²/2 bei
 * Steigung s; auf rauer Landstraße Zehntelmillimeter, an der Flanke einer steilen Kuppe Zentimeter). Damit die
 * Achse an der Grenze zwischen einem Meter mit Hüllkurve und einem durchgereichten Meter nicht springt, reicht die
 * Hüllkurve von einer Kante aus so weit in die Nachbarmeter, bis sie an einer Grenze höchstens [EPS] über der
 * Straße liegt.
 */
class TyreEnvelope(private val f: (Double) -> Double, private val r: Double) {
    private val h = 0.005
    private val m = Math.round(1.0 / h).toInt()          // Punkte je Meter
    private val nU = Math.round(r / h).toInt()
    private val lift = DoubleArray(2 * nU + 1) { val u = (it - nU) * h; sqrt((r * r - u * u).coerceAtLeast(0.0)) - r }
    private val curvLimit = 0.5 / r
    /** Zuletzt benutzte Meter-Abschnitte; null-Eintrag = Straße direkt verwenden. */
    private val cache = object : LinkedHashMap<Int, DoubleArray?>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, DoubleArray?>?) = size > 6
    }
    /** Je Meter: krümmt sich die Straße dort irgendwo schärfer als der Reifen (Kante, Loch, Schiene)? */
    private val edgy = HashMap<Int, Boolean>()
    /** Je Meter-Grenze b: so weit liegt die Hüllkurve bei x = b über der Straße (m). */
    private val gap = HashMap<Int, Double>()

    /** Abtastpunkte des Meters c samt Reifenradius davor und dahinter (von c − r bis c + 1 + r). */
    private fun samples(c: Int): DoubleArray {
        val x0 = c.toDouble()
        return DoubleArray(m + 2 * nU + 1) { f(x0 + (it - nU) * h) }
    }

    private fun isEdgy(c: Int): Boolean = edgy.getOrPut(c) {
        val g = samples(c)
        // Krümmung über 2 cm gemessen: kleine Knicke aus der Tabellen-Interpolation der Fahrbahn zählen nicht als Kante
        val k = 4; val d = k * h
        var maxCurv = 0.0
        for (i in k until g.size - k) maxCurv = maxOf(maxCurv, abs(g[i + k] - 2 * g[i] + g[i - k]) / (d * d))
        maxCurv >= curvLimit
    }

    private fun gapAt(b: Int): Double = gap.getOrPut(b) {
        val x = b.toDouble()
        var best = Double.NEGATIVE_INFINITY
        for (j in -nU..nU) { val v = f(x + j * h) + lift[j + nU]; if (v > best) best = v }
        best - f(x)
    }

    /**
     * Hüllkurve im Meter c? An Kanten ja; außerdem in den Nachbarmetern, solange die Hüllkurve an jeder Grenze
     * bis zur Kante merklich über der Straße liegt. Sonst spränge die Achse dort von der Hüllkurve auf die Straße.
     */
    private fun useEnvelope(c: Int): Boolean {
        if (isEdgy(c)) return true
        var k = c
        while (k > c - SPREAD && gapAt(k) > EPS) { k--; if (isEdgy(k)) return true }
        k = c
        while (k < c + SPREAD && gapAt(k + 1) > EPS) { k++; if (isEdgy(k)) return true }
        return false
    }

    private fun chunk(c: Int): DoubleArray? {
        if (cache.containsKey(c)) return cache[c]
        val out = if (!useEnvelope(c)) null else {
            val g = samples(c)
            DoubleArray(m + 1) { i ->
                val c0 = i + nU
                var best = Double.NEGATIVE_INFINITY
                for (j in -nU..nU) { val v = g[c0 + j] + lift[j + nU]; if (v > best) best = v }
                best
            }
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

    private companion object {
        /** Größter Höhensprung (m) an der Grenze zwischen Hüllkurve und durchgereichter Straße (Reifendämpfung: < 20 N). */
        const val EPS = 2e-6
        /** So viele Meter reicht die Hüllkurve höchstens von einer Kante weg. */
        const val SPREAD = 64
    }
}
