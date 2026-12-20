package de.k7labor.fahrwerk.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Was der Fahrer in einem Abschnitt längs macht. */
enum class LongMode(val label: String) {
    HOLD("Tempo halten"),
    GAS("Gas geben"),
    BRAKE("Bremsen"),
    COAST("Gas zu (Motorbremse)")
}

/**
 * Hindernis in einem Abschnitt. h/l: Beschriftung, Bereich und Standard der beiden Werte
 * (null = Wert gibt es nicht). Höhen in mm, Längen in m (Rillentiefe beim Bahnübergang in mm).
 */
enum class Feature(
    val label: String,
    val hLabel: String?, val hMin: Double, val hMax: Double, val hDef: Double,
    val lLabel: String?, val lMin: Double, val lMax: Double, val lDef: Double
) {
    NONE("Glatte Straße", null, 0.0, 0.0, 0.0, null, 0.0, 0.0, 0.0),
    BUMP("Bodenwelle", "Höhe", 5.0, 80.0, 25.0, "Länge", 0.2, 4.0, 0.6),
    POTHOLE("Schlagloch", "Tiefe", 5.0, 80.0, 30.0, "Länge", 0.15, 1.5, 0.45),
    EDGE("Absatz (Kante)", "Höhe (− = runter)", -50.0, 50.0, 30.0, "Länge bis zurück (0 = bleibt)", 0.0, 20.0, 3.0),
    RAILS("Bahnübergang", "Schienenkopf", 0.0, 30.0, 10.0, "Rillentiefe (mm)", 0.0, 60.0, 30.0),
    CREST("Kuppe", "Höhe", 100.0, 1500.0, 300.0, "Länge", 6.0, 60.0, 30.0),
    WAVES("Wellen-Serie (5 Stück)", "Höhe", 5.0, 80.0, 30.0, "Wellenlänge", 1.0, 12.0, 4.0),
    RIPPLES("Bremsrippen (7 Stück)", "Höhe", 2.0, 20.0, 6.0, "Wellenlänge", 0.5, 3.0, 1.1),
    KERB("Curb (Randstein Rennstrecke)", "Höhe", 5.0, 60.0, 25.0, "Länge", 2.0, 30.0, 8.0),
    COBBLE("Kopfsteinpflaster", "Fugentiefe", 2.0, 25.0, 8.0, "Länge", 5.0, 100.0, 30.0),
    ROUGH("Schlechter Asphalt (ISO C)", null, 0.0, 0.0, 0.0, "Länge", 5.0, 200.0, 40.0);

    /** Strecke (m) ab Beginn, bis das Hindernis vorbei ist. */
    fun span(l: Double): Double = when (this) {
        NONE -> 0.0
        EDGE -> if (l <= 0) 0.05 else l + 0.05
        RAILS -> 1.64
        WAVES -> 5 * l
        RIPPLES -> 7 * l
        else -> l
    }

    /** Straßenhöhe (m) an der Stelle d (m) nach Beginn; h in mm, l in m (beim Bahnübergang Rillentiefe in mm). */
    fun height(d: Double, h: Double, l: Double): Double {
        val hm = h / 1000
        fun wave(len: Double, n: Int) = if (d in 0.0..n * len) (1 - cos(2 * PI * d / len)) * hm / 2 else 0.0
        return when (this) {
            NONE -> 0.0
            BUMP, CREST -> wave(l, 1)
            POTHOLE -> {
                val e = min(0.02, l / 4)
                -hm * smooth(d / e) * (1 - smooth((d - l + e) / e))
            }
            EDGE -> hm * smooth(d / 0.05) - (if (l > 0) hm * smooth((d - l) / 0.05) else 0.0)
            RAILS -> {
                // zwei Schienenköpfe (7 cm breit), daneben innen je eine 6,5 cm breite Rille; Spur 1,435 m
                val groove = -l / 1000
                rail(hm, groove, d, 0.0, 0.07) + rail(hm, groove, d, 1.57, 1.505)
            }
            WAVES -> wave(l, 5)
            RIPPLES -> wave(l, 7)
            KERB -> if (d in 0.0..l)
                (1 - smooth((d - l + 0.3) / 0.3)) * smooth(d / 0.3) * (abs(sin(d * PI / 0.4)) * hm * 0.4 + 0.6 * hm)
            else 0.0
            COBBLE -> if (d in 0.0..l) {
                // Steine 14 cm lang, jeder mit eigener Höhe; dazwischen 2 cm breite Fugen
                val k = floor(d / 0.14)
                val r = d - 0.14 * k
                if (r < 0.02) -sin(r * PI / 0.02) * hm
                else (Random(k.toInt() * 7919 + 13).nextDouble() - 0.5) * 0.25 * hm
            } else 0.0
            ROUGH -> if (d in 0.0..l)
                (1 - smooth((d - l + 2.0) / 2.0)) * smooth(d / 2.0) * IsoRoad.height(d % 250.0 + 3.0) * 2.0
            else 0.0
        }
    }

    companion object {
        private fun rail(head: Double, groove: Double, d: Double, headAt: Double, grooveAt: Double): Double = when {
            d in headAt..headAt + 0.07 -> head
            d in grooveAt..grooveAt + 0.065 -> groove
            else -> 0.0
        }
    }
}

/**
 * Ein Abschnitt der Strecke: Dauer (s), Schräglage (°, + = rechts), Längs-Modus mit Stärke g (in g),
 * Hindernis mit Höhe fH und Länge fL, Zieltempo vTo (km/h, nur beim Bremsen; 0 = bis 5 km/h).
 */
data class Segment(
    val dur: Double,
    val lean: Double = 0.0,
    val long: LongMode = LongMode.HOLD,
    val g: Double = 0.0,
    val feature: Feature = Feature.NONE,
    val fH: Double = 0.0,
    val fL: Double = 0.0,
    val vTo: Double = 0.0
) {
    /** Werte in die erlaubten Bereiche holen; ungültige Zahlen werden zum Standard. */
    fun sanitized(): Segment {
        fun ok(x: Double, lo: Double, hi: Double, def: Double): Double { val c = x.coerceIn(lo, hi); return if (c.isFinite()) c else def }
        return copy(
            dur = ok(dur, 0.5, 15.0, 2.0),
            lean = ok(lean, -55.0, 55.0, 0.0),
            g = ok(g, 0.0, 1.5, 0.0),
            fH = if (feature.hLabel == null) 0.0 else ok(fH, feature.hMin, feature.hMax, feature.hDef),
            fL = if (feature.lLabel == null) 0.0 else ok(fL, feature.lMin, feature.lMax, feature.lDef),
            vTo = if (long == LongMode.BRAKE && vTo.isFinite()) vTo.coerceIn(0.0, 300.0) else 0.0
        )
    }
}

/** Eigene Strecke aus dem Baukasten. hang: Hanging-off 0–1. */
data class Course(val name: String, val segments: List<Segment>, val hang: Double) {
    val duration: Double get() = segments.sumOf { it.dur }

    companion object {
        const val MAX_SEGMENTS = 20
        val DEFAULT = Course(
            "Meine Hausstrecke", listOf(
                Segment(2.0, 0.0, LongMode.HOLD, 0.0, Feature.BUMP, 25.0, 0.6),
                Segment(1.5, 0.0, LongMode.BRAKE, 0.6, Feature.RIPPLES, 6.0, 1.1),
                Segment(2.5, 35.0, LongMode.HOLD),
                Segment(2.0, 15.0, LongMode.GAS, 0.4, Feature.POTHOLE, 20.0, 0.4),
                Segment(2.0, 0.0, LongMode.GAS, 0.5)
            ), 0.5
        )
    }
}

/** Zeitabschnitt der Fahrt (s) mit Längs-Modus, Stärke (m/s²) und Zieltempo (m/s). */
class Phase(val t0: Double, val t1: Double, val mode: LongMode, val acc: Double, val vTo: Double)

/** Übergang der Schräglage ab t0 (s) von from nach to (rad) in dur Sekunden. */
private class LeanRamp(val t0: Double, val from: Double, val to: Double, val dur: Double)

private class PlacedFeature(val x: Double, val f: Feature, val h: Double, val l: Double)

/** Luft- und Rollwiderstand (N) für die Planung (cdA 0,35 m²). */
private fun planDrag(v: Double, mTot: Double) = K7.ROLL_RES * mTot * G + 0.21 * v * v

/**
 * Beschleunigung (m/s²) der Planung in Phase p bei Tempo v zur Zeit t; prevDecel: Verzögerung, mit der die
 * vorige Bremsphase endete (eine Bremsphase setzt dort an, statt von null neu aufzubauen).
 */
fun planAccel(p: Phase, v: Double, t: Double, mTot: Double, prevDecel: Double): Double {
    val drag = planDrag(v, mTot)
    return when (p.mode) {
        LongMode.HOLD -> 0.0
        LongMode.GAS -> min(smooth((t - p.t0) / 0.3) * p.acc, (K7.maxDrive(v, 0.3109).first - drag) / mTot)
        LongMode.BRAKE -> if (v > max(5.0, p.vTo)) -(smooth((t - p.t0) / 0.25) * (p.acc - prevDecel) + prevDecel) else 0.0
        LongMode.COAST -> -drag / mTot - 0.08 * G   // Motorbremse rund 0,08 g
    }
}

/** Tempo (m/s) am Ende der Abschnitte, Start mit v0. */
fun plannedEndSpeed(segments: List<Segment>, v0: Double, mTot: Double): Double {
    var v = v0
    var t0 = 0.0
    var prevDecel = 0.0
    for (s in segments) {
        val p = Phase(t0, t0 + s.dur, s.long, s.g * G, s.vTo / 3.6)
        var t = t0
        var last = prevDecel
        while (t < p.t1) {
            val a = planAccel(p, v, t, mTot, prevDecel)
            last = if (p.mode == LongMode.BRAKE) -a else 0.0
            v = max(3.0, v + a * 0.01)
            t += 0.01
        }
        prevDecel = last
        t0 = p.t1
    }
    return v
}

/**
 * Baut aus Abschnitten eine Fahrsituation: Tempo- und Wegverlauf vorausplanen, Schräglagen-Übergänge
 * (ruhiger bei hohem Tempo), Hindernisse an der Stelle, an der das Vorderrad sie im Abschnitt erreicht.
 * leanLimit: größte sinnvolle Schräglage (°) je Tempo (m/s); null = Schräglagen wie eingegeben.
 * endFromRun (1.13, Hindernis mit Bremsen oder Gas): Beginn der Auswertung aus der Fahrt statt aus dem Plan
 * ([ScenarioDef.endX]); der Plan kennt weder die Haftung noch den Nachlauf des Fahrer-Reglers.
 */
fun courseScenario(
    v0: Double, xFront0: Double, mTot: Double, leanLimit: ((Double) -> Double)?, segments: List<Segment>, hang: Double,
    endFromRun: Boolean = false
): ScenarioDef {
    val segs = segments.map { it.sanitized() }.take(Course.MAX_SEGMENTS)
    val phases = ArrayList<Phase>()
    phases.add(Phase(0.0, 0.5, LongMode.HOLD, 0.0, 0.0))
    var tAcc = 0.5
    for (s in segs) {
        phases.add(Phase(tAcc, tAcc + s.dur, s.long, s.g * G, s.vTo / 3.6))
        tAcc += s.dur
    }
    val total = tAcc
    val nT = (total / 0.01).toInt()
    val size = nT + 2
    val speed = DoubleArray(size)
    val dist = DoubleArray(size)
    var v = v0
    var x = xFront0
    var idx = 0
    var lastDecel = 0.0
    var prevDecel = 0.0
    for (k in 0 until size) {
        val t = k * 0.01
        while (idx < phases.size - 1 && t >= phases[idx].t1) { idx++; prevDecel = lastDecel }
        val a = planAccel(phases[idx], v, t, mTot, prevDecel)
        lastDecel = if (phases[idx].mode == LongMode.BRAKE) -a else 0.0
        speed[k] = v; dist[k] = x
        v = max(3.0, v + a * 0.01)
        x += v * 0.01
    }
    fun at(arr: DoubleArray, t: Double) = arr[(t / 0.01).toInt().coerceIn(0, size - 1)]

    // Schräglage: Übergang je Abschnitt, Dauer nach Winkel und Tempo
    val ramps = ArrayList<LeanRamp>()
    var prev = 0.0
    segs.forEachIndexed { i, s ->
        val p = phases[i + 1]
        val lim = leanLimit?.invoke(at(speed, p.t0))
        val lean = (if (lim != null) s.lean.coerceIn(-lim, lim) else s.lean) * DEG
        val d = lean - prev
        if (abs(d) > 1e-9) {
            val vk = at(speed, p.t0) * 3.6
            val dur = max(min(max(0.45, abs(d) * (1 + 0.6 * ((vk - 120) / 130).coerceIn(0.0, 1.0)) / (40 * DEG)), (p.t1 - p.t0) * 0.9), 0.3)
            ramps.add(LeanRamp(p.t0, prev, lean, dur))
        }
        prev = lean
    }

    // Hindernisse und Ende der Auswertung (Hinterrad hat das letzte Hindernis hinter sich)
    val feats = ArrayList<PlacedFeature>()
    var tFeatEnd = 0.0
    var xFeatEnd = Double.NaN
    val wb = K7.WHEELBASE_MM / 1000
    segs.forEachIndexed { i, s ->
        if (s.feature == Feature.NONE) return@forEachIndexed
        val p = phases[i + 1]
        val tF = p.t0 + min(0.4, s.dur * 0.3)
        val xF = at(dist, tF)
        feats.add(PlacedFeature(xF, s.feature, s.fH, s.fL))
        val xEnd = xF + s.feature.span(s.fL) + wb
        var tc = tF
        while (tc < total && at(dist, tc) < xEnd) tc += 0.01
        // Rest (oder Überschuss) des Wegs mit dem Tempo dort umrechnen: reicht die geplante Strecke nicht,
        // läuft die Auswertung über das Streckenende hinaus, bis das Hinterrad das Hindernis hinter sich hat
        tc += (xEnd - at(dist, tc)) / max(at(speed, tc), 3.0)
        tFeatEnd = max(tFeatEnd, tc)
        xFeatEnd = if (xFeatEnd.isNaN()) xEnd else max(xFeatEnd, xEnd)
    }
    val lateral = segs.any { abs(it.lean) > 0.01 }
    val tEnd = if (feats.isEmpty()) total else max(tFeatEnd, 1.0)
    val road: (Double) -> Double = { xx ->
        var h = 0.0
        for (f in feats) { val d = xx - f.x; if (d >= -0.1) h += f.f.height(d, f.h, f.l) }
        h
    }
    val lean: (Double) -> Double = { t ->
        var l = 0.0
        for (r in ramps) { if (t >= r.t0) l = r.from + smooth((t - r.t0) / r.dur) * (r.to - r.from) else break }
        l
    }
    // Ende aus der Fahrt: geplantes Ende nur als Obergrenze der Rechendauer (mit Reserve: bei wenig Haftung zieht das
    // Motorrad schwächer an, und nach dem Bremsziel hält der Fahrer eher etwas weniger als die geplanten 5 m/s)
    val endX = if (endFromRun && feats.isNotEmpty()) xFeatEnd else Double.NaN
    return ScenarioDef(
        road = enveloped(road), tEnd = tEnd, lean = lean, lateral = lateral,
        tSim = if (endX.isNaN()) max(total, tEnd) + 0.8 else max(total, tEnd * 1.5 + 1.0) + 0.8,
        phases = phases, hang = hang,
        // Abweichung von der Soll-Schräglage erst werten, wenn der Übergang 0,5 s vorbei ist
        scored = { t -> ramps.none { t >= it.t0 && t < it.t0 + it.dur + 0.5 } },
        endX = endX, stopAfterEnd = { te -> max(total, te) + 0.8 }
    )
}
