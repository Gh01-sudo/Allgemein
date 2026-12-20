package de.k7labor.fahrwerk.physics

import kotlin.math.abs

/**
 * Ampel unter einem Einsteller (1.12): Gesamtnote (Setup-Index für das gewählte Einsatzprofil, alle
 * Fahrsituationen) über den ganzen Bereich dieses Einstellers, alle anderen Werte bleiben, wie sie sind.
 * [xs] aufsteigend, [ys] die Gesamtnote je Stützstelle.
 */
class Sweep(
    val key: String, val base: Setup, val speedKmh: Double, val xs: DoubleArray, val ys: DoubleArray,
    /** Werte darunter sind nie grün und zählen nicht als „beste“ (Luftdruck unter dem Richtwert, siehe [Ampel.minSafe]). */
    val minSafe: Double? = null
) {
    init { require(xs.size == ys.size && xs.isNotEmpty()) }

    private fun allowed(x: Double) = minSafe == null || x >= minSafe - 1e-9
    private val bestI = xs.indices.filter { allowed(xs[it]) }.ifEmpty { xs.indices.toList() }.maxBy { ys[it] }
    val best: Double get() = ys[bestI]
    val bestX: Double get() = xs[bestI]
    val worst: Double get() = ys.min()

    /** Alle Werte mit der Note „grün“ (Bereich der besten Einstellung). */
    val greenRange: ClosedFloatingPointRange<Double>
        get() {
            var lo = bestI; var hi = bestI
            while (lo > 0 && levelOf(xs[lo - 1], ys[lo - 1]) == Ampel.GREEN) lo--
            while (hi < xs.size - 1 && levelOf(xs[hi + 1], ys[hi + 1]) == Ampel.GREEN) hi++
            return xs[lo]..xs[hi]
        }

    /** Gesamtnote an x, linear zwischen den Stützstellen. */
    fun scoreAt(x: Double): Double {
        if (x <= xs.first()) return ys.first()
        if (x >= xs.last()) return ys.last()
        var i = 1
        while (xs[i] < x) i++
        val t = (x - xs[i - 1]) / (xs[i] - xs[i - 1])
        return ys[i - 1] + t * (ys[i] - ys[i - 1])
    }

    /** Spannweite der Note über den Bereich (nur erlaubte Werte). */
    val span: Double get() = best - xs.indices.filter { allowed(xs[it]) }.ifEmpty { xs.indices.toList() }.minOf { ys[it] }

    /**
     * Ampelstufe: Abstand zur besten Note, relativ zur Spannweite dieses Einstellers, damit auch Einsteller
     * mit kleinem Einfluss (Dämpfung: unter 1 Punkt) eine Richtung zeigen. Grün höchstens 1 Punkt, gelb höchstens 3 Punkte
     * unter dem besten Wert; rot erst ab 0,5 Punkten Abstand.
     */
    fun level(score: Double): Int {
        val d = best - score
        val g = (Ampel.GREEN_SHARE * span).coerceIn(Ampel.GREEN_MIN, Ampel.GREEN_MAX)
        val y = (Ampel.YELLOW_SHARE * span).coerceIn(Ampel.YELLOW_MIN, Ampel.YELLOW_MAX)
        return when { d <= g -> Ampel.GREEN; d <= y -> Ampel.YELLOW; else -> Ampel.RED }
    }

    private fun levelOf(x: Double, score: Double) = if (!allowed(x)) Ampel.RED else if (flat) Ampel.GREEN else level(score)

    fun levelAt(x: Double) = levelOf(x, scoreAt(x))

    /** Unter dem Richtwert (nur Luftdruck)? */
    fun belowSafe(x: Double) = !allowed(x)

    /** Hat der Einsteller in diesem Bereich überhaupt nennenswerten Einfluss? */
    val flat: Boolean get() = span < Ampel.FLAT

    /** Gilt die Ampel noch für dieses Setup und Tempo? Der eigene Einsteller darf sich ändern. */
    fun matches(st: Setup, speed: Double): Boolean = speed == speedKmh && Ampel.sameExcept(base, st, key)
}

object Ampel {
    const val GREEN = 0
    const val YELLOW = 1
    const val RED = 2
    /** Grenzen der Ampel in Indexpunkten unter dem besten Wert, siehe [Sweep.level]. */
    const val GREEN_SHARE = 0.2
    const val GREEN_MIN = 0.05
    const val GREEN_MAX = 1.0
    const val YELLOW_SHARE = 0.55
    const val YELLOW_MIN = 0.5
    const val YELLOW_MAX = 3.0
    /** Unter so viel Spannweite gilt ein Einsteller als „kaum Einfluss“, alles grün. */
    const val FLAT = 0.15
    /** Höchstens so viele Stützstellen je Einsteller (Rechenzeit: je Stützstelle ein kompletter Lauf aller Situationen). */
    const val MAX_POINTS = 9

    /** Beladung und Bedingungen sind keine Einstellung, dafür gibt es keine Ampel. */
    fun eligible(c: Control) = !c.isLoad

    /** Stützstellen gleichmäßig über den Bereich, auf das Raster gerundet, plus der aktuelle Wert und [extra]. */
    fun samples(c: Control, current: Double, extra: Double? = null): DoubleArray {
        val steps = ((c.max - c.min) / c.step).toLong()
        val n = minOf(MAX_POINTS.toLong(), steps + 1).toInt().coerceAtLeast(2)
        val set = sortedSetOf<Double>()
        for (i in 0 until n) set += c.sanitize(c.min + (c.max - c.min) * i / (n - 1))
        set += c.sanitize(current)
        if (extra != null) set += c.sanitize(extra)
        return set.toDoubleArray()
    }

    /**
     * Stützstellen für die Ampel eines Einstellers. Beim Luftdruck gehört der Richtwert selbst dazu: Das Modell
     * bevorzugt weniger Druck, der beste erlaubte Wert ist also genau der Richtwert. Ohne ihn wäre der nächste
     * Rasterpunkt darüber „am besten“ (hinten 3,05 statt 2,90 bar, Rennstrecke vorn 2,25 statt 2,20 bar).
     */
    fun points(st: Setup, key: String): DoubleArray = samples(Controls.get(key), st[key], minSafe(st, key))

    fun sameExcept(a: Setup, b: Setup, key: String): Boolean =
        a.profile == b.profile && Controls.keys.all { it == key || abs(a[it] - b[it]) < 1e-9 }

    /** Rechnet die Ampel eines Einstellers. null, wenn abgebrochen. */
    suspend fun sweep(st: Setup, speedKmh: Double, key: String, cancelled: () -> Boolean = { false }): Sweep? {
        val xs = points(st, key)
        val ys = DoubleArray(xs.size)
        for (i in xs.indices) {
            if (cancelled()) return null
            val r = Physics.runAllParallel(st.with(key, xs[i]), speedKmh, cancelled = cancelled)
            if (cancelled() || r.results.size != ScenarioId.CLASSIC.size) return null
            ys[i] = r.overall
        }
        return Sweep(key, st, speedKmh, xs, ys, minSafe(st, key))
    }

    /**
     * Untergrenze, die die Ampel nie empfiehlt: Luftdruck unter dem Richtwert (Suzuki bzw. Profil). Das Modell kennt
     * Walkarbeit, Überhitzung und Verschleiß nicht und würde sonst den niedrigsten Druck als besten zeigen.
     */
    fun minSafe(st: Setup, key: String): Double? {
        val (f, r) = Physics.targetPressures(st.profile, st.passenger)
        return when (key) { "pF" -> f; "pR" -> r; else -> null }
    }
}
