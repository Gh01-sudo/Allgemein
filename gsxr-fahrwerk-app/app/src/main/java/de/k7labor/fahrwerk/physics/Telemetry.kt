package de.k7labor.fahrwerk.physics

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Auswertung wie bei einem Datenlogger: Verteilungen über die Messzeit (ab 0,25 s, Einschwingen
 * ausgenommen), getrennt nach Low- und High-Speed und nach Druck- und Zugstufe.
 */
object Telemetry {
    const val T_START = 0.25

    /** Ein Balken eines Histogramms: Beschriftung und Anteil der Messzeit in %. */
    data class Bin(val label: String, val share: Double)

    /** Anteile in Geschwindigkeitsbereichen (LS/HS × Druck/Zug) in %. */
    data class SpeedSplit(val hsReb: Double, val lsReb: Double, val lsComp: Double, val hsComp: Double)

    data class Stats(
        val meanTravelF: Double, val meanTravelR: Double,
        val rmsVF: Double, val rmsVR: Double,
        val splitF: SpeedSplit, val splitR: SpeedSplit,
        val maxFric: Double, val tempEndF: Double, val tempEndR: Double
    )

    fun startIndex(tr: Trace): Int {
        for (i in 0 until tr.size) if (tr.t[i] >= T_START) return i
        return 0
    }

    /** Histogramm mit festen Grenzen; Werte außerhalb zählen zum ersten bzw. letzten Balken. */
    fun histogram(v: FloatArray, tr: Trace, edges: DoubleArray, labels: List<String>, scale: Double = 1.0): List<Bin> {
        require(labels.size == edges.size - 1)
        val cnt = IntArray(labels.size)
        val i0 = startIndex(tr)
        var n = 0
        for (i in i0 until tr.size) {
            val x = v[i] * scale
            var b = 0
            while (b < labels.size - 1 && x >= edges[b + 1]) b++
            cnt[b]++; n++
        }
        return labels.indices.map { Bin(labels[it], if (n == 0) 0.0 else cnt[it] * 100.0 / n) }
    }

    fun travelHistogram(tr: Trace, front: Boolean): List<Bin> {
        val travel = if (front) K7.TRAVEL_F_MM else K7.TRAVEL_R_MM
        val edges = DoubleArray(11) { travel * it / 10 }
        val labels = (0 until 10).map { "${it * 10}–${(it + 1) * 10}" }
        // ausgefedert unter 0 mm zählt zum ersten, über das Ende hinaus zum letzten Balken
        return histogram(if (front) tr.sF else tr.xR, tr, edges, labels)
    }

    /** Grenzen der Geschwindigkeits-Histogramme in m/s (vorn axial, hinten an der Kolbenstange halb so groß). */
    fun speedEdges(front: Boolean): DoubleArray {
        val k = if (front) 1.0 else 0.5
        return doubleArrayOf(-1e9, -1.0 * k, -0.5 * k, -0.25 * k, -0.1 * k, 0.0, 0.1 * k, 0.25 * k, 0.5 * k, 1.0 * k, 1e9)
    }

    fun speedLabels(front: Boolean): List<String> {
        val e = speedEdges(front)
        val out = mutableListOf<String>()
        // 0,125 nicht zu „0,13“ runden: dritte Stelle nur, wenn nötig
        fun e(v: Double) = fmt(v, if (abs(v * 100 - Math.round(v * 100)) > 1e-9) 3 else 2)
        for (i in 0 until e.size - 1) {
            val a = e[i]; val b = e[i + 1]
            out += when {
                a < -1e8 -> "< ${e(b)}"
                b > 1e8 -> "> ${e(a)}"
                else -> "${e(a)}…${e(b)}"
            }
        }
        return out
    }

    fun speedHistogram(tr: Trace, front: Boolean): List<Bin> =
        histogram(if (front) tr.vF else tr.vR, tr, speedEdges(front), speedLabels(front))

    /** Radlast in % der statischen Last. */
    fun loadHistogram(tr: Trace, front: Boolean, static: Double): List<Bin> {
        val edges = doubleArrayOf(-1e9, 5.0, 50.0, 75.0, 90.0, 110.0, 125.0, 150.0, 200.0, 1e9)
        val labels = listOf("ohne Last", "5–50", "50–75", "75–90", "90–110", "110–125", "125–150", "150–200", "> 200")
        return histogram(if (front) tr.fzF else tr.fzR, tr, edges, labels, 100.0 / max(static, 1.0))
    }

    fun split(v: FloatArray, tr: Trace, kneeComp: Double, kneeReb: Double): SpeedSplit {
        val i0 = startIndex(tr)
        var a = 0; var b = 0; var c = 0; var d = 0
        for (i in i0 until tr.size) {
            val x = v[i]
            when {
                x <= -kneeReb -> a++
                x < 0 -> b++
                x < kneeComp -> c++
                else -> d++
            }
        }
        val n = max(1, a + b + c + d).toDouble()
        return SpeedSplit(a * 100 / n, b * 100 / n, c * 100 / n, d * 100 / n)
    }

    fun stats(r: ScenarioResult, veh: Vehicle): Stats {
        val tr = r.trace
        val i0 = startIndex(tr)
        var sF = 0.0; var sR = 0.0; var vF2 = 0.0; var vR2 = 0.0; var fr = 0.0
        val n = max(1, tr.size - i0)
        for (i in i0 until tr.size) {
            sF += tr.sF[i]; sR += tr.xR[i]
            vF2 += tr.vF[i].toDouble() * tr.vF[i]; vR2 += tr.vR[i].toDouble() * tr.vR[i]
            fr = max(fr, abs(tr.fricF[i].toDouble()))
        }
        val last = max(0, tr.size - 1)
        return Stats(
            sF / n, sR / n, sqrt(vF2 / n), sqrt(vR2 / n),
            split(tr.vF, tr, veh.damperF.comp.kneeV, veh.damperF.reb.kneeV),
            split(tr.vR, tr, veh.damperR.comp.kneeV, veh.damperR.reb.kneeV),
            fr, tr.tempF[last].toDouble(), tr.tempR[last].toDouble()
        )
    }
}
