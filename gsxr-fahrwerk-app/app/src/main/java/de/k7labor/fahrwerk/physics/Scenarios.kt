package de.k7labor.fahrwerk.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/**
 * Fahrsituationen. classic: gehört zum festen Prüfprogramm (Gesamtnote, Vergleich mit Serie);
 * lateral: wird mit dem räumlichen Kurvenmodell gerechnet bzw. als Kurvenfahrt bewertet.
 */
enum class ScenarioId(
    val title: String, val short: String, val scored: Boolean, val info: String,
    val classic: Boolean = true, val lateral: Boolean = false
) {
    BUMP("Bodenwelle", "Bodenwelle", true, "Einzelne Welle bei konstantem Tempo"),
    POTHOLE("Schlagloch", "Schlagloch", true, "Loch mit scharfen Kanten"),
    RIPPLES("Bremsrippen", "Rippen", true, "Kurze Wellen hintereinander, wie vor Ampeln und Kurven"),
    BRAKE("Starke Bremsung", "Bremsen", true, "Fahrer bremst auf die eingestellte Verzögerung, Aufteilung vorn/hinten einstellbar"),
    ACCEL("Beschleunigung", "Beschleunigen", true, "Gas auf bis zur Zielbeschleunigung, Motorkennlinie und Gänge"),
    CORNER("Kurve mit Wellen", "Kurve", true, "Fahrer lenkt ein (Gegenlenken) auf bis zu 40° Schräglage, je nach Reibwert und Reifentemperatur weniger; zwei Wellen mitten in der Kurve", lateral = true),
    COUNTRY("Landstraße nach ISO 8608", "Landstraße", true, "Zufällige Unebenheit nach ISO 8608, Klasse einstellbar (A sehr gut bis D schlecht)"),
    FULLBRAKE("Vollbremsung ohne ABS", "Vollbremsung", false, "Grenzbereich: Stoppie oder blockierendes Vorderrad"),
    PULSE("Lenkimpuls bei Geradeausfahrt", "Lenkimpuls", false, "Kurzer Schlag auf den Lenker (wie eine Spurrille), danach Hände locker: zeigt Pendeln und Lenkerschlagen und wie schnell beides abklingt", lateral = true),
    CHICANE("Wechselkurve", "Wechselkurve", false, "Rechts in Schräglage, dann zügig nach links umlegen wie in einer Schikane", false, true),
    TRAILBRAKE("Bremsen in Schräglage", "Bremsen in Kurve", false, "Anbremsen und mit Restbremse einlenken (Trail-Braking): Vorderreifen teilt sich Brems- und Seitenkraft", false, true),
    EXIT("Gas am Kurvenausgang", "Kurvenausgang", false, "Aus der Schräglage Gas geben und dabei aufrichten: Kettenzug hebt das Heck, Hinterreifen teilt sich Antrieb und Seitenkraft", false, true),
    RAILS("Bahnübergang", "Bahnübergang", false, "Zwei Schienen mit Rillen quer zur Fahrbahn", false),
    EDGE("Absatz in der Fahrbahn", "Kante", false, "Scharfe Kante hoch (Fräskante, Baustelle) und einige Meter später wieder runter", false),
    WAVES("Wellen-Serie", "Wellen", false, "Fünf lange Bodenwellen hintereinander: zeigt, ob sich die Federung aufschaukelt", false),
    WHEELIE("Vollgas mit Wheelie", "Wheelie", false, "Volles Gas: das Vorderrad hebt ab, der Fahrer nimmt ab der eingestellten Höhe Gas weg (die K7 hat keine Wheelie-Kontrolle)", false),
    CREST("Sprungkuppe", "Kuppe", false, "Kuppe, über die das Motorrad leicht wird oder abhebt, mit Landung", false),
    LAP("Rennstrecken-Runde", "Runde", false, "Ausschnitt einer Runde: Vollgas ab dem gewählten Tempo, Anbremsen über Rippen auf Kurventempo, Einlenken mit Restbremse, Curb, Gas, Schikane links-rechts", false, true),
    CUSTOM("Eigene Strecke", "Eigene", false, "Selbst zusammengestellt im Baukasten unten", false, true);

    /** Einstellbare Werte dieser Fahrsituation. */
    val params: List<ParamDef> get() = scenarioParams(this)

    companion object {
        /** Das feste Prüfprogramm (Gesamtnote, Vergleich mit Serie). */
        val CLASSIC: List<ScenarioId> = entries.filter { it.classic }
    }
}

/** Einstellbarer Wert einer Fahrsituation. */
data class ParamDef(
    val key: String, val label: String, val min: Double, val max: Double, val step: Double,
    val unit: String, val def: Double, val decimals: Int = 0, val hint: String = "",
    /** Auswahl statt Zahl (1.13): Text je Stufe ab [min], z. B. „rund“, „Schwelle“, „eckig“. */
    val labels: List<String>? = null,
    /** Text für den Wert 0 (1.13), z. B. „wie oben“ beim Tempo. */
    val zeroText: String? = null,
    /** Gilt für alle Fahrsituationen (Tempo, Fahrbahn) statt nur für diese (1.13). */
    val common: Boolean = false,
    /** Kleinster Wert außer 0 (1.13): Werte dazwischen rasten hier ein, z. B. eigenes Tempo mindestens 15 km/h. */
    val minIfSet: Double? = null
) {
    /** Anzeige eines Werts: Auswahltext, Text für 0 oder Zahl mit Einheit. */
    fun text(v: Double): String {
        // Stufe i = min + i · step, wie die Auswahl-Chips (ScenarioControls)
        labels?.let { l -> val i = Math.round((v - min) / step).toInt(); if (i in l.indices) return l[i] }
        if (zeroText != null && kotlin.math.abs(v) < 1e-9) return zeroText
        return (fmt(v, decimals) + " " + unit).trim()
    }

    /** In den Bereich holen und auf die Schrittweite runden; ungültige Zahlen werden zum Standard. */
    fun sanitize(x: Double): Double {
        if (!x.isFinite()) return def
        val r = Math.round((x.coerceIn(min, max) - min) / step) * step
        val s = (r + min).coerceIn(min, max)
        // sonst zeigte der Regler z. B. „5 km/h“, gerechnet würde aber mit dem Mindestwert
        return if (minIfSet != null && s > 1e-9 && s < minIfSet) minIfSet else s
    }
}

/** Für jede Fahrsituation (1.13): eigenes Tempo und eigene Fahrbahn-Haftung. */
val COMMON_PARAMS = listOf(
    ParamDef("vk", "Tempo in dieser Situation", 0.0, 300.0, 5.0, "km/h", 0.0, 0,
        "„wie oben“ = Tempo-Regler im Prüfstand. Ein eigenes Tempo gilt nur für diese Situation (mindestens 15 km/h).", zeroText = "wie oben", common = true, minIfSet = 15.0),
    ParamDef("grip", "Fahrbahn-Haftung", 30.0, 130.0, 5.0, "%", 100.0, 0,
        "100 % = Reibwert des Einsatzprofils. Nass etwa 65 %, Laub oder Rollsplitt etwa 40 %, warmer griffiger Asphalt etwa 115 %.", common = true)
)

/** Dabei bremsen oder Gas geben (1.13), für Situationen auf gerader Strecke. */
val LON_PARAM = ParamDef("lon", "Dabei bremsen (−) oder Gas geben (+)", -0.6, 0.5, 0.05, "g", 0.0, 2,
    "0 = Tempo halten. −0,4 g = kräftig bremsen, wie vor einer Ampel. +0,3 g = zügig beschleunigen.", zeroText = "Tempo halten")

/** Wie schnell der Fahrer Bremse oder Gas aufbaut (1.13). */
val RISE_PARAM = ParamDef("rise", "Bremse aufbauen in", 0.1, 1.0, 0.05, "s", 0.3, 2, "Kurz = Bremse ruckartig ziehen, lang = feinfühlig anbremsen")

val HANG_PARAM = ParamDef("hang", "Hanging-off", 0.0, 100.0, 10.0, "%", 50.0, 0, "0 = Fahrer geht mit, 100 = hängt weit nach innen (Knie am Boden)")

fun scenarioParams(id: ScenarioId): List<ParamDef> = specificParams(id) + COMMON_PARAMS

private fun specificParams(id: ScenarioId): List<ParamDef> = when (id) {
    ScenarioId.BUMP -> listOf(
        ParamDef("h", "Höhe", 5.0, 80.0, 1.0, "mm", 25.0), ParamDef("len", "Länge", 0.2, 4.0, 0.1, "m", 0.6, 1),
        ParamDef("shape", "Form", 1.0, 3.0, 1.0, "", 1.0, 0, "Rund wie eine Bodenwelle, Schwelle mit flacher Oberseite (Bremsschwelle), eckig mit steilen Flanken wie eine Kante", labels = listOf("rund", "Schwelle", "eckig")),
        ParamDef("cnt", "Anzahl hintereinander", 1.0, 4.0, 1.0, "", 1.0), ParamDef("gap", "Abstand", 1.0, 20.0, 0.5, "m", 4.0, 1, "Abstand zwischen den Wellen, wenn es mehrere sind"),
        LON_PARAM
    )
    ScenarioId.POTHOLE -> listOf(ParamDef("h", "Tiefe", 5.0, 80.0, 1.0, "mm", 30.0), ParamDef("len", "Länge", 0.15, 1.5, 0.05, "m", 0.45, 2), LON_PARAM)
    ScenarioId.RIPPLES -> listOf(
        ParamDef("h", "Höhe", 2.0, 20.0, 0.5, "mm", 6.0, 1), ParamDef("len", "Wellenlänge", 0.5, 3.0, 0.1, "m", 1.1, 1),
        ParamDef("n", "Anzahl", 2.0, 20.0, 1.0, "", 7.0), LON_PARAM
    )
    ScenarioId.BRAKE -> listOf(
        ParamDef("g", "Verzögerung", 0.2, 1.0, 0.05, "g", 0.8, 2), ParamDef("front", "Anteil vorn", 50.0, 100.0, 5.0, "%", 85.0),
        RISE_PARAM, ParamDef("dur", "Bremsdauer", 0.6, 3.0, 0.1, "s", 1.8, 1),
        ParamDef("h", "Rippen beim Bremsen", 0.0, 20.0, 1.0, "mm", 0.0, 0, "Bremsrippen auf der Bremsstrecke (Wellenlänge 1,1 m), 0 = glatt", zeroText = "keine")
    )
    ScenarioId.ACCEL -> listOf(
        ParamDef("g", "Ziel-Beschleunigung", 0.1, 1.2, 0.05, "g", 0.6, 2),
        RISE_PARAM.copy(label = "Gas aufziehen in", hint = "Kurz = Gas ruckartig aufreißen, lang = Gas gefühlvoll aufziehen"),
        ParamDef("dur", "Dauer", 0.6, 3.0, 0.1, "s", 1.4, 1)
    )
    ScenarioId.CORNER -> listOf(
        ParamDef("use", "Ausnutzung der Haftung", 40.0, 98.0, 1.0, "%", 82.0, 0, "Wie viel vom möglichen Schräglagenwinkel der Fahrer nutzt (höchstens 40° Schräglage im Standard)"),
        ParamDef("h", "Höhe der Wellen", 0.0, 40.0, 1.0, "mm", 15.0),
        ParamDef("len", "Länge der Wellen", 0.3, 3.0, 0.1, "m", 1.0, 1), ParamDef("n", "Anzahl Wellen", 0.0, 4.0, 1.0, "", 2.0),
        HANG_PARAM
    )
    ScenarioId.COUNTRY -> listOf(
        ParamDef("cls", "Straßenklasse", 1.0, 4.0, 1.0, "", 2.0, 0, "Nach ISO 8608: A sehr gut bis D schlecht", labels = listOf("A sehr gut", "B gut", "C mäßig", "D schlecht")),
        ParamDef("seed", "Straßenabschnitt", 1.0, 10.0, 1.0, "", 1.0, 0, "Anderer Abschnitt derselben Straße (gleiche Klasse, andere Unebenheiten)"),
        LON_PARAM
    )
    ScenarioId.FULLBRAKE -> listOf(ParamDef("g", "Verzögerung", 0.8, 1.4, 0.05, "g", 1.1, 2), RISE_PARAM, ParamDef("front", "Anteil vorn", 50.0, 100.0, 5.0, "%", 85.0))
    ScenarioId.PULSE -> listOf(ParamDef("tq", "Stärke des Schlags", 5.0, 60.0, 1.0, "Nm", 25.0), ParamDef("dur", "Dauer", 0.05, 0.3, 0.01, "s", 0.1, 2))
    ScenarioId.CHICANE -> listOf(ParamDef("lean", "Schräglage", 10.0, 50.0, 1.0, "°", 32.0), ParamDef("hold", "Haltezeit je Seite", 0.2, 3.0, 0.1, "s", 0.6, 1), HANG_PARAM)
    ScenarioId.TRAILBRAKE -> listOf(ParamDef("lean", "Schräglage", 10.0, 50.0, 1.0, "°", 28.0), ParamDef("g", "Restbremse in der Kurve", 0.05, 0.8, 0.05, "g", 0.3, 2), HANG_PARAM)
    ScenarioId.EXIT -> listOf(ParamDef("lean", "Schräglage", 10.0, 50.0, 1.0, "°", 36.0), ParamDef("g", "Gas (Ziel-Beschleunigung)", 0.1, 1.2, 0.05, "g", 0.4, 2), HANG_PARAM)
    ScenarioId.RAILS -> listOf(ParamDef("h", "Schienenkopf über Fahrbahn", 0.0, 30.0, 1.0, "mm", 10.0), ParamDef("len", "Rillentiefe", 0.0, 60.0, 1.0, "mm", 30.0), LON_PARAM)
    ScenarioId.EDGE -> listOf(ParamDef("h", "Höhe (− = runter)", -50.0, 50.0, 1.0, "mm", 30.0), ParamDef("len", "Länge bis zurück (0 = bleibt)", 0.0, 20.0, 0.5, "m", 3.0, 1), LON_PARAM)
    ScenarioId.WAVES -> listOf(ParamDef("h", "Höhe", 5.0, 80.0, 1.0, "mm", 30.0), ParamDef("len", "Wellenlänge", 1.0, 12.0, 0.5, "m", 4.0, 1), LON_PARAM)
    ScenarioId.WHEELIE -> listOf(
        ParamDef("gas", "Gas", 30.0, 100.0, 5.0, "%", 100.0),
        ParamDef("limit", "Fahrer nimmt Gas weg ab", 2.0, 40.0, 1.0, "°", 12.0, 0, "Nickwinkel, ab dem der Fahrer das Gas zurückdreht")
    )
    ScenarioId.CREST -> listOf(ParamDef("h", "Höhe", 100.0, 1500.0, 50.0, "mm", 300.0), ParamDef("len", "Länge", 6.0, 60.0, 1.0, "m", 30.0), LON_PARAM)
    ScenarioId.LAP -> listOf(ParamDef("use", "Ausnutzung der Haftung", 50.0, 98.0, 1.0, "%", 80.0), HANG_PARAM.copy(def = 100.0))
    ScenarioId.CUSTOM -> emptyList()
}

/** Wert eines Parameters: aus params (bereinigt) oder der Standard. */
fun scenarioParam(id: ScenarioId, params: Map<String, Double>, key: String): Double {
    val d = id.params.first { it.key == key }
    return params[key]?.let { d.sanitize(it) } ?: d.def
}

/** Stehen alle Parameter auf Standard? */
fun isDefaultParams(id: ScenarioId, params: Map<String, Double>): Boolean =
    id.params.all { abs(scenarioParam(id, params, it.key) - it.def) < 1e-9 }

/** Fahrsituation mit ihren Einstellungen (und bei „Eigene Strecke“ der Strecke). */
data class ScenarioSpec(val id: ScenarioId, val params: Map<String, Double> = emptyMap(), val course: Course? = null)

const val T_SIM = 3.0
const val DT = 0.0002
const val REC = 10   // jeden 10. Schritt aufzeichnen = 2 ms
const val LAT_SUB = 5 // Kurvenmodell jeden 5. Schritt (1 ms)

/** Aufgezeichneter Verlauf einer Fahrsituation. */
class Trace(n: Int) {
    val t = FloatArray(n)
    val sF = FloatArray(n)      // Gabelweg mm
    val xR = FloatArray(n)      // Radweg hinten mm (innen)
    val fzF = FloatArray(n)
    val fzR = FloatArray(n)
    val fxF = FloatArray(n)
    val fxR = FloatArray(n)
    val pitch = FloatArray(n)   // Grad
    val seatAcc = FloatArray(n) // m/s² senkrecht
    val speed = FloatArray(n)   // km/h
    val slipF = FloatArray(n)
    val slipR = FloatArray(n)
    val qx = FloatArray(n); val qz = FloatArray(n); val qth = FloatArray(n); val qs = FloatArray(n); val qphi = FloatArray(n)
    val roadF = FloatArray(n); val roadR = FloatArray(n)
    val lean = FloatArray(n)    // Schräglage ° (+ = rechts)
    val steer = FloatArray(n)   // Lenkwinkel ° (+ = links)
    val yawRate = FloatArray(n) // °/s
    val steerTq = FloatArray(n) // Lenkmoment des Fahrers Nm
    val useF = FloatArray(n)    // Haftungsausnutzung 0–1
    val useR = FloatArray(n)
    val slipAngF = FloatArray(n) // Schräglaufwinkel °
    val slipAngR = FloatArray(n)
    val vF = FloatArray(n)      // Gabel-Geschwindigkeit axial m/s (+ = Einfedern)
    val vR = FloatArray(n)      // Kolbenstange Federbein m/s (+ = Einfedern)
    val fricF = FloatArray(n)   // Reibkraft Gabel N
    val tempF = FloatArray(n)   // Reifentemperatur °C
    val tempR = FloatArray(n)
    val oilF = FloatArray(n)    // Öltemperatur Gabel °C
    val oilR = FloatArray(n)    // Öltemperatur Federbein °C
    val twist = FloatArray(n)   // Rahmenverwindung °
    val torso = FloatArray(n)   // Oberkörper gegenüber Rahmen °
    val hip = FloatArray(n)     // Gesäß seitlich m (+ = links)
    val bend = FloatArray(n)    // Gabelbiegung längs mm
    val throttle = FloatArray(n) // Gasgriff 0–1 (Antrieb / größter Antrieb)
    val brakeG = FloatArray(n)  // Soll-Verzögerung g
    val tuck = FloatArray(n)    // Fahrerhaltung 0 = aufrecht, 1 = geduckt
    val bob = FloatArray(n)     // Fahrer federt gegenüber dem Sitz, m (+ = nach oben, 1.11)
    var size = 0
}

data class AxleKpi(
    val usage: Double, val maxX: Double, val minX: Double, val static: Double,
    val bottom: Boolean, val topout: Boolean, val cv: Double, val liftMs: Double,
    val settle: Double, val over: Double
)

data class VehKpi(
    val seatRms: Double, val maxPitch: Double, val minPitch: Double,
    val meanDecel: Double, val frontLockMs: Double, val rearLockMs: Double, val stoppieMs: Double,
    val wheelieMs: Double, val spinMs: Double, val distance: Double, val vEnd: Double,
    /** Kurve: größte Haftungsausnutzung, Zeit am Limit, Abweichung von der Soll-Schräglage, Sturz. */
    val latUseMax: Double = 0.0, val slideMs: Double = 0.0, val leanDev: Double = 0.0, val crash: Boolean = false,
    /** Lenkimpuls: größter Lenkausschlag nach dem Impuls bis zur Übernahme durch den Fahrer (°) und was davon nach 0,5–1 s noch übrig ist (°). */
    val steerPeak: Double = 0.0, val steerRest: Double = 0.0,
    /** Größte Schräglage im Verlauf (°, Betrag). */
    val maxLean: Double = 0.0,
    /** Soll-Schräglage des Fahrers (°), abhängig von Reibwert, Reifentemperatur und Antriebsbedarf. */
    val leanTarget: Double = 0.0
)

data class SubScores(val comfort: Double, val grip: Double, val control: Double, val reserve: Double)

class ScenarioResult(
    val id: ScenarioId, val trace: Trace, val front: AxleKpi, val rear: AxleKpi, val veh: VehKpi,
    val sF: SubScores, val sR: SubScores, val score: Double, val tEnd: Double, val staticF: Double, val staticR: Double,
    /** Straßenhöhe über x (m), für die Darstellung. */
    val road: (Double) -> Double,
    /** Mit Kurvenmodell gerechnet (Schräglage, Lenkung, Seitenkräfte im Verlauf). */
    val lateral: Boolean = false
)

/** Straßenprofil nach ISO 8608 (Klasse B), fest vorberechnet (gleicher Zufallswert = gleiche Straße). */
object IsoRoad {
    private const val STEP = 0.01
    // 1.13: Landstraße mit eigenem Tempo bis 300 km/h (250 m in 3 s) ab Abschnitt 10 (108 m versetzt) braucht rund 360 m
    private const val LEN = 400.0
    private val table: FloatArray by lazy {
        val n = (LEN / STEP).toInt() + 2
        val out = FloatArray(n)
        val rnd = Random(8608)
        val gd0 = 64e-6   // m³, Klasse B (geometrisches Mittel)
        val n0 = 0.1
        val k = 160
        val nMin = 0.05; val nMax = 6.0
        val amps = DoubleArray(k); val freqs = DoubleArray(k); val phases = DoubleArray(k)
        for (i in 0 until k) {
            val a = nMin * (nMax / nMin).pow(i.toDouble() / k)
            val b = nMin * (nMax / nMin).pow((i + 1.0) / k)
            val nc = sqrt(a * b)
            val gd = gd0 * (nc / n0).pow(-2.0)
            amps[i] = sqrt(2 * gd * (b - a))
            freqs[i] = 2 * PI * nc
            phases[i] = rnd.nextDouble() * 2 * PI
        }
        for (j in 0 until n) {
            val x = j * STEP
            var h = 0.0
            for (i in 0 until k) h += amps[i] * sin(freqs[i] * x + phases[i])
            out[j] = h.toFloat()
        }
        // Start bei 0 einblenden
        val fade = (3.0 / STEP).toInt()
        for (j in 0 until min(fade, n)) out[j] = (out[j] * smooth(j.toDouble() / fade)).toFloat()
        out
    }

    fun height(x: Double): Double {
        if (x <= 0) return 0.0
        val f = x / STEP
        val i = f.toInt()
        if (i >= table.size - 1) return table.last().toDouble()
        val r = f - i
        return table[i] * (1 - r) + table[i + 1] * r
    }
}

fun smooth(x0: Double): Double { val x = x0.coerceIn(0.0, 1.0); return x * x * (3 - 2 * x) }

/** Reifen umhüllt kurze Kanten: Mittelwert über die Aufstandslänge (ca. 10 cm). */
internal fun enveloped(f: (Double) -> Double): (Double) -> Double = { x -> (f(x - 0.05) + 2 * f(x) + f(x + 0.05)) / 4 }

/** Welle (1 − cos) der Länge l und Höhe h (m), beginnend bei x = 0. */
private fun cosBump(x: Double, h: Double, l: Double) = if (x in 0.0..l) h * (1 - cos(2 * PI * x / l)) / 2 else 0.0

class ScenarioDef(
    val road: (Double) -> Double,
    val tEnd: Double,
    val lean: (Double) -> Double = { 0.0 },
    val brakeDecel: (Double) -> Double = { 0.0 },
    val accel: (Double) -> Double = { 0.0 },
    /** Räumliches Kurvenmodell mitrechnen. */
    val lateral: Boolean = false,
    /** Lenkmoment von außen (Nm), statt Fahrer-Regler; null = Regler hält die Soll-Schräglage. */
    val steerPulse: ((Double) -> Double)? = null,
    /** Rechendauer (s); länger als [T_SIM], wenn das Ereignis so spät endet, dass sonst kein Ausschwingen mehr bleibt. */
    val tSim: Double = T_SIM,
    /** Abschnitte mit Längs-Modus (Strecken); null = brakeDecel/accel gelten. */
    val phases: List<Phase>? = null,
    /** Hanging-off 0–1. */
    val hang: Double = 0.0,
    /** Zählt die Abweichung von der Soll-Schräglage zu diesem Zeitpunkt? */
    val scored: (Double) -> Boolean = { true },
    /** Bremskraft-Anteil vorn. */
    val frontShare: Double = 0.85,
    /** Nickwinkel (°), ab dem der Fahrer Gas wegnimmt (Wheelie). */
    val wheelieLimit: Double = 12.0,
    /** Gasgriff höchstens so weit (Anteil der vollen Antriebskraft). */
    val driveScale: Double = 1.0,
    /** Fahrer dosiert das Gas so, dass das Vorderrad am Boden bleibt (aus beim Wheelie). */
    val keepFrontDown: Boolean = true,
    /** Ist die Bremsung vorbei (unter 4 m/s), hält der Fahrer das Tempo, bei dem sie endet (1.13, gerade Strecke). */
    val holdAfterBrake: Boolean = false,
    /**
     * Vorderachse (x, m), ab der die Auswertung zählt (1.13, gerade Strecke mit Bremsen oder Gas); NaN = [tEnd] gilt.
     * Das Ende kommt dann aus der Fahrt: der Regler fährt den geplanten Tempoverlauf nie ganz genau, und bei wenig
     * Haftung beschleunigt oder bremst das Motorrad schwächer als geplant. [tEnd] ist dann nur der Plan, [tSim] die
     * längste Rechendauer; gerechnet wird bis [stopAfterEnd].
     */
    val endX: Double = Double.NaN,
    /** Mit [endX]: Ende der Rechnung (s) zum wirklichen Beginn der Auswertung; gerade Strecke 0,4 s danach, mindestens [T_SIM]. */
    val stopAfterEnd: (Double) -> Double = { max(T_SIM, it + 0.4) }
)

const val PULSE_FREE = 1.3

/** Einlenkdauer (s): bei hohem Tempo lenkt ein Fahrer ruhiger ein (1,5 s bis 150 km/h, 2,1 s bei 250 km/h). */
fun cornerRamp(v: Double): Double = 1.5 + 0.6 * ((v * 3.6 - 150.0) / 100.0).coerceIn(0.0, 1.0)

/**
 * Soll-Schräglage der Kurve (rad): der Fahrer nutzt den Anteil use (Standard 82 %) des Haftwinkels
 * atan(μ · Temperaturfaktor) (in engen Kehren bei 30 km/h entsprechend weniger, 75/82), höchstens 40° · use/82 %.
 * driveUse: Antriebskraft hinten / Radlast hinten, die nötig ist, um das Tempo gegen den Luftwiderstand zu halten.
 * Sie geht nach der Reibungsellipse von der Seitenhaftung ab (bei 250 km/h rund 0,6).
 */
fun cornerLean(mu: Double, grip: Double = 1.0, driveUse: Double = 0.0, v: Double = 30.0, use: Double = 0.82): Double {
    val f = mu * grip
    val side = f * sqrt(max(0.0, 1.0 - (driveUse / f).let { it * it }))
    val k = (0.75 + 0.07 * ((v * 3.6 - 30.0) / 30.0).coerceIn(0.0, 1.0)) * use / 0.82
    return min(max(use / 0.82, 1.0) * 40 * DEG, k * atan(side))
}

/**
 * Größte Schräglage (rad), bei der beide Reifen die Seitenkraft noch tragen: vorn wird die Radlast durch den
 * Luftwiderstand (Angriff hoch über der Straße) kleiner, hinten braucht der Antrieb gegen Luft und Rollen einen Teil der Haftung.
 */
fun leanLimit(mu: Double, grip: Double, v: Double, mTot: Double, fzF: Double, fzR: Double): Double {
    val f = mu * grip
    val drag = 0.2268 * v * v
    val shift = 0.882 * drag / 1.415          // Lastverlagerung durch den Luftwiderstand (N)
    val front = max(1.0, fzF - shift)
    val share = fzF / max(fzF + fzR, 1.0)
    val need = K7.ROLL_RES * mTot * G + drag
    val aF = front * f / (mTot * share)
    val rearSide = f * (fzR + shift)
    val aR = sqrt(max(0.0, rearSide * rearSide - need * need)) / ((1 - share) * mTot)
    return atan(min(aF, aR) / G)
}

/** Nötige Antriebskraft hinten je Radlast hinten bei konstantem Tempo v (m/s). */
fun driveUse(v: Double, mTot: Double, fzR: Double): Double = (0.21 * v * v + K7.ROLL_RES * mTot * G) / max(fzR, 1.0)

/** Bremsmoment des Motors am Hinterrad (Nm) bei geschlossenem Gas im passenden Gang. */
fun engineBrakeTorque(v: Double, rollRadius: Double): Double {
    if (v < 3.0) return 0.0
    val ratio = K7.overallRatio(K7.maxDrive(v, rollRadius).second)
    val rpm = v / rollRadius * ratio * 60 / (2 * PI)
    return min((min(rpm / 13500.0, 1.0) * 0.7 + 0.3) * 28.0, 15.4) * ratio
}

/**
 * Haltung des Fahrers: [geduckt 0–1, Verschiebung nach vorn (m), nach oben (m)].
 * Geduckt ab 90 km/h (voll ab 150), nicht beim Bremsen, in Schräglage über 10° weniger; beim Bremsen stützt er sich nach vorn.
 */
fun riderPosture(v: Double, brakeG: Double, lean: Double, out: DoubleArray) {
    val tuck = (1 - smooth(brakeG / 0.2)) * (1 - 0.6 * smooth((lean - 10 * DEG) / (15 * DEG))) * smooth((v * 3.6 - 90) / 60)
    out[0] = tuck
    out[1] = min(brakeG, 1.0) * 0.04 + tuck * 0.04
    out[2] = 0.03 - tuck * 0.075
}

/**
 * Fahrsituation bauen. xFront0/xRear0: Radaufstandspunkte im Stand; grip: Temperaturfaktor der Reifen;
 * drive: [driveUse]; fzF/fzR: Radlasten im Stand.
 */
fun scenarioDef(
    id: ScenarioId, v: Double, xFront0: Double, xRear0: Double, mu: Double = 1.1, grip: Double = 1.0, drive: Double = 0.0,
    params: Map<String, Double> = emptyMap(), mTot: Double = 280.0, course: Course? = null, fzF: Double = 1400.0, fzR: Double = 1350.0
): ScenarioDef {
    fun p(key: String) = scenarioParam(id, params, key)
    val d = xFront0 + max(v * 0.4, 3.0)
    val wbm = K7.WHEELBASE_MM / 1000
    val ramp = { t: Double, a: Double, t0: Double, t1: Double -> a * smooth((t - t0) / 0.3) * (1 - smooth((t - t1) / 0.25)) }
    val texture = { x: Double -> 0.0008 * sin(x * 7.3) * sin(x * 2.1) }
    val limit = { vv: Double -> leanLimit(mu, grip, vv, mTot, fzF, fzR) * 0.92 / DEG }
    fun course(segs: List<Segment>, hang: Double, clamp: Boolean = true, endFromRun: Boolean = false) =
        courseScenario(v, xFront0, mTot, if (clamp) limit else null, segs, hang, endFromRun)
    val hold = LongMode.HOLD; val gas = LongMode.GAS; val brake = LongMode.BRAKE; val coast = LongMode.COAST
    // 1.13: Bremse bzw. Gas mit einstellbarer Aufbauzeit
    val rampR = { t: Double, a: Double, t0: Double, t1: Double, rise: Double -> a * smooth((t - t0) / rise) * (1 - smooth((t - t1) / 0.25)) }
    // 1.13: „Dabei bremsen oder Gas geben“ auf gerader Strecke: ab 0,2 s, 0,3 s Aufbau, bis zum Ende
    // (Rundungsrest der Schrittweite um 0 zählt als „Tempo halten“)
    val lon = (if (id.params.any { it.key == "lon" }) p("lon") else 0.0).let { if (abs(it) < 1e-9) 0.0 else it }
    val lonBrake: (Double) -> Double = if (lon < 0) { t -> -lon * G * smooth((t - 0.2) / 0.3) } else { _ -> 0.0 }
    val lonAccel: (Double) -> Double = if (lon > 0) { t -> lon * G * smooth((t - 0.2) / 0.3) } else { _ -> 0.0 }
    val lonMode = if (lon < 0) brake else if (lon > 0) gas else hold
    // Zeit (s), bis das Vorderrad den Weg dist (m) zurückgelegt hat. Mit Bremsen oder Gas nach dem geplanten
    // Tempoverlauf wie im Fahrer-Regler: unter 4 m/s ist die Bremsung vorbei, Gas höchstens so viel, wie der Motor
    // gegen Luft und Rollen schafft. Nur der Plan: das wirkliche Ende kommt aus der Fahrt ([ScenarioDef.endX]).
    fun timeTo(dist: Double): Double {
        if (lon == 0.0) return dist / v
        var t = 0.0; var x = 0.0; var vv = v; var braking = lon < 0
        while (x < dist && t < 120.0) {
            if (braking && vv < 4.0) braking = false
            val acc = if (lon < 0) (if (braking) -lonBrake(t) else 0.0)
            else min(lonAccel(t), (K7.maxDrive(vv, 0.3109).first - K7.ROLL_RES * mTot * G - 0.21 * vv * vv) / mTot)
            vv = max(1.0, vv + acc * 0.002); x += vv * 0.002; t += 0.002
        }
        return t
    }
    // Gerade Strecke. dist: Weg der Vorderachse, bis auch das Hinterrad das letzte Hindernis hinter sich hat; null =
    // Unebenheit bis zum Ende (Landstraße, ohne Ausschwingfenster). Mit Bremsen oder Gas kommen später liegende Wellen
    // sonst erst nach dem Beginn der Auswertung (oder gar nicht): der Regler hinkt dem Plan etwas nach, und bei wenig
    // Haftung schafft das Motorrad die gewünschte Beschleunigung nicht. Darum zählt dann, wo das Motorrad wirklich ist.
    fun straight(road: (Double) -> Double, dist: Double?): ScenarioDef {
        if (dist == null) return ScenarioDef(road, T_SIM, brakeDecel = lonBrake, accel = lonAccel, holdAfterBrake = lon < 0)
        val plan = timeTo(dist)
        if (lon == 0.0) return ScenarioDef(road, plan, tSim = max(T_SIM, plan + 0.4))
        // längste Rechendauer: Gas bringt mindestens das Anfangstempo, Bremsen endet mit gehaltenem Tempo (beides mit Reserve)
        val tMax = max(plan, dist / v) * 1.25 + 1.0
        return ScenarioDef(
            road, plan, brakeDecel = lonBrake, accel = lonAccel, tSim = max(T_SIM, tMax + 0.4),
            holdAfterBrake = lon < 0, endX = xFront0 + dist
        )
    }
    return when (id) {
        ScenarioId.BUMP -> {
            val l = p("len"); val h = p("h") / 1000
            val shape = Math.round(p("shape")).toInt(); val n = Math.round(p("cnt")).toInt(); val gp = p("gap")
            fun one(x: Double): Double = when (shape) {
                // Schwelle: je ein Viertel Rampe, dazwischen flach
                2 -> if (x !in 0.0..l) 0.0 else h * min(1.0, min(smooth(x / (l * 0.25)), smooth((l - x) / (l * 0.25))))
                // eckig: 1 cm Flanken (der Reifen rundet sie über die Hüllkurve ab)
                3 -> if (x !in 0.0..l) 0.0 else h * min(1.0, min(x, l - x) / 0.01)
                else -> cosBump(x, h, l)
            }
            val total = n * l + (n - 1) * gp
            straight(enveloped { x -> var z = 0.0; for (i in 0 until n) z += one(x - d - i * (l + gp)); z }, d + total + wbm - xFront0)
        }
        ScenarioId.POTHOLE -> {
            val l = p("len"); val h = p("h")
            straight(enveloped { x -> Feature.POTHOLE.height(x - d, h, l) }, d + l + wbm - xFront0)
        }
        ScenarioId.RIPPLES -> {
            val w = p("len"); val l = p("n") * w; val h = p("h") / 1000   // ganze Wellen, kein Sprung am Ende
            straight({ x -> if (x in d..d + l) h * (1 - cos(2 * PI * (x - d) / w)) / 2 else 0.0 }, d + l + wbm - xFront0)
        }
        ScenarioId.BRAKE -> {
            val a = p("g") * G; val rise = p("rise"); val dur = p("dur"); val h = p("h") / 1000
            val decel = { t: Double -> rampR(t, a, 0.4, 0.4 + dur, rise) }
            // wie bis 1.12 (Standard 2,4 s): Auswertung ab dem Lösen der Bremse
            var tEnd = max(2.4, 0.4 + dur + 0.2)
            var road = texture
            if (h > 0) {
                // Rippen ab dem Bremspunkt (Weg in 0,4 s), Wellenlänge 1,1 m, bis zum Ende der Bremsstrecke: Weg mit der
                // geplanten Verzögerung, bis die Bremse gelöst ist (Rampe aus oder unter 4 m/s wie im Fahrer-Regler)
                var t = 0.4; var vb = v; var xb = 0.0
                while (t < 0.4 + dur + 0.25 && vb >= 4.0) { vb -= decel(t) * 0.002; xb += vb * 0.002; t += 0.002 }
                val len = max(1.0, floor(xb / 1.1)) * 1.1   // ganze Wellen, kein Sprung am Ende
                val x0 = xFront0 + v * 0.4
                road = { x -> texture(x) + if (x in x0..x0 + len) h * (1 - cos(2 * PI * (x - x0) / 1.1)) / 2 else 0.0 }
                // Auswertung erst, wenn auch das Hinterrad die Rippen hinter sich hat
                tEnd = max(tEnd, t + wbm / max(vb, 4.0))
            }
            ScenarioDef(road, tEnd, brakeDecel = decel, frontShare = p("front") / 100, tSim = max(T_SIM, tEnd + 0.4))
        }
        ScenarioId.FULLBRAKE -> {
            val a = p("g") * G; val rise = p("rise")
            ScenarioDef(texture, 2.4, brakeDecel = { t -> rampR(t, a, 0.4, 2.2, rise) }, frontShare = p("front") / 100)
        }
        ScenarioId.ACCEL -> {
            val a = p("g") * G; val rise = p("rise"); val dur = p("dur")
            val tEnd = max(2.0, 0.4 + dur + 0.2)
            ScenarioDef(texture, tEnd, accel = { t -> rampR(t, a, 0.4, 0.4 + dur, rise) }, tSim = max(T_SIM, tEnd + 0.4))
        }
        ScenarioId.CORNER -> {
            val use = p("use") / 100
            val lean = min(cornerLean(mu, grip, drive, v, use), leanLimit(mu, grip, v, mTot, fzF, fzR) * use)
            val rmp = cornerRamp(v)
            val dc = xFront0 + max(v * (rmp + 0.7), 8.0)   // Wellen, wenn die Schräglage steht
            val wl = p("len"); val nW = Math.round(p("n")).toInt()
            val gap = maxOf(v * 0.35, 4.0, wl + 0.5)
            val h = p("h") / 1000
            val tEnd = max(2.4, (dc + max(nW - 1, 0) * gap + wl + wbm - xFront0) / v)
            ScenarioDef(
                { x -> var z = 0.0; for (i in 0 until nW) z += cosBump(x - dc - i * gap, h, wl); z * cos(lean) },
                tEnd,
                lean = { t -> lean * smooth((t - 0.2) / rmp) },
                lateral = true,
                // die Wellen kommen erst nach dem Einlenken: danach noch 0,6 s Ausschwingen rechnen
                tSim = max(T_SIM, tEnd + 0.6),
                hang = p("hang") / 100
            )
        }
        ScenarioId.COUNTRY -> {
            val k = 2.0.pow(p("cls") - 2)   // Klasse A halbe, C doppelte, D vierfache Amplitude von B
            val off = (p("seed") - 1) * 12.0   // anderer Abschnitt derselben Straße
            // Unebenheit bis zum Ende: kein Ausschwingfenster anhängen (wie bis 1.12), sonst zählte die weiterlaufende
            // Straße als Nachschwingen und die Note fiele ohne jede Änderung am Setup
            straight({ x -> IsoRoad.height(x - xRear0 + 0.5 + off) * k }, null)
        }
        ScenarioId.PULSE -> {
            // Halbsinus; Standard 25 Nm ab 100 km/h, bei wenig Tempo sanfter
            val amp = p("tq") * (10.0 + 15.0 * min(1.0, v / 27.8)) / 25.0
            val dur = p("dur")
            ScenarioDef(texture, T_SIM, lateral = true, steerPulse = { t -> if (t in 0.4..0.4 + dur) amp * sin(PI * (t - 0.4) / dur) else 0.0 })
        }
        ScenarioId.CHICANE -> {
            val lean = p("lean"); val hd = p("hold")
            course(listOf(Segment(0.8), Segment(hd + 1.0, lean), Segment(hd + 1.6, -lean), Segment(2.0)), p("hang") / 100)
        }
        ScenarioId.TRAILBRAKE -> {
            val lean = p("lean"); val g = p("g")
            course(
                listOf(Segment(1.2, 0.0, brake, min(0.9, 0.45 + g)), Segment(2.0, lean, brake, g), Segment(1.5, lean, hold), Segment(1.5, 0.0, gas, 0.2)),
                p("hang") / 100
            )
        }
        ScenarioId.EXIT -> {
            val lean = p("lean"); val g = p("g")
            course(
                listOf(Segment(0.5), Segment(2.2, lean), Segment(1.2, lean * 0.75, gas, g * 0.6), Segment(1.8, lean * 0.2, gas, g), Segment(1.0, 0.0, gas, g)),
                p("hang") / 100
            )
        }
        ScenarioId.RAILS -> course(listOf(Segment(2.5, long = lonMode, g = abs(lon), feature = Feature.RAILS, fH = p("h"), fL = p("len"))), 0.0, endFromRun = lon != 0.0)
        ScenarioId.EDGE -> course(listOf(Segment(p("len") / max(v, 3.0) + 2.0, long = lonMode, g = abs(lon), feature = Feature.EDGE, fH = p("h"), fL = p("len"))), 0.0, endFromRun = lon != 0.0)
        ScenarioId.WAVES -> course(listOf(Segment(p("len") * 5 / max(v, 3.0) + 1.0, long = lonMode, g = abs(lon), feature = Feature.WAVES, fH = p("h"), fL = p("len"))), 0.0, endFromRun = lon != 0.0)
        ScenarioId.CREST -> course(listOf(Segment(p("len") / max(v, 3.0) + 1.5, long = lonMode, g = abs(lon), feature = Feature.CREST, fH = p("h"), fL = p("len"))), 0.0, endFromRun = lon != 0.0)
        ScenarioId.WHEELIE -> {
            val c = course(listOf(Segment(0.4), Segment(3.0, 0.0, gas, 1.5), Segment(1.2, 0.0, coast)), 0.0)
            ScenarioDef(
                c.road, c.tEnd, tSim = c.tSim, phases = c.phases,
                wheelieLimit = p("limit"), driveScale = p("gas") / 100, keepFrontDown = false
            )
        }
        ScenarioId.LAP -> {
            val use = p("use") / 100
            val leanMax = atan(mu) / DEG * use
            val gBrake1 = 1.05 * use * mu / 1.25
            val gBrake2 = 0.85 * use * mu / 1.25
            val gTrail = use * 0.3
            val segs = ArrayList<Segment>()
            segs.add(Segment(3.0, 0.0, gas, 1.0))
            val vCorner = gTrail * G * 1.4 * 3.6 + 85.0   // km/h
            segs.add(Segment(((plannedEndSpeed(segs, v, mTot) - vCorner / 3.6) / (gBrake1 * G) + 0.2).coerceIn(0.6, 9.0), 0.0, brake, gBrake1, Feature.RIPPLES, 6.0, 1.1, vCorner))
            segs.add(Segment(1.4, leanMax * 0.8, brake, gTrail, vTo = 80.0))
            segs.add(Segment(1.4, leanMax, coast))
            segs.add(Segment(1.6, leanMax * 0.5, gas, 0.45, Feature.KERB, 15.0, 6.0))
            segs.add(Segment(2.5, 0.0, gas, 1.0, Feature.BUMP, 20.0, 1.5))
            segs.add(Segment(((plannedEndSpeed(segs, v, mTot) - 110 / 3.6) / (G * gBrake2) + 0.2).coerceIn(0.6, 9.0), 0.0, brake, gBrake2, vTo = 110.0))
            segs.add(Segment(1.6, -leanMax * 0.85, coast))
            segs.add(Segment(1.8, leanMax * 0.85, hold))
            segs.add(Segment(2.0, 0.0, gas, 1.0, Feature.KERB, 15.0, 5.0))
            course(segs, p("hang") / 100)
        }
        ScenarioId.CUSTOM -> {
            val c = course ?: Course.DEFAULT
            course(c.segments, c.hang, clamp = false)
        }
    }
}

/** Fährt eine Fahrsituation mit ihren Einstellungen. */
fun runScenario(spec: ScenarioSpec, st: Setup, speedKmh: Double, cal: Calibration, cancelled: () -> Boolean = { false }): ScenarioResult =
    runScenario(spec.id, st, speedKmh, cal, DT, spec.params, spec.course, cancelled)

/** Regler-Speicher: ein Regler je 20-km/h-Stufe, das Integral wandert beim Wechsel mit. */
private class ControllerCache(val lat: Lateral, val staticLoads: Pair<Double, Double>) {
    private val map = HashMap<Int, LeanController>()
    private var current: LeanController? = null
    fun get(v: Double): LeanController {
        val bin = max(1, Math.round(max(v, 5.0) * 3.6 / 20.0).toInt())
        val c = map.getOrPut(bin) { LeanController(lat, bin * 20.0 / 3.6, staticLoads) }
        current?.let { if (it !== c) c.integ = it.integ }
        current = c
        return c
    }
}

/**
 * Fährt eine Situation mit dem vollen Mehrkörpermodell. Der „Fahrer“ ist ein Regler:
 * hält das Tempo, bremst bzw. beschleunigt auf die Zielverzögerung ohne ABS oder Traktionskontrolle,
 * lenkt (Schräglage), hängt in Kurven nach innen, duckt sich bei hohem Tempo und nimmt bei einem Wheelie Gas weg.
 * cancelled wird alle 1 s Rechenzeit (5000 Schritte) gefragt; dann endet die Rechnung mit dem bisherigen Verlauf.
 */
fun runScenario(
    id: ScenarioId, st: Setup, speedKmh: Double, cal: Calibration, dt: Double = DT,
    params: Map<String, Double> = emptyMap(), course: Course? = null, cancelled: () -> Boolean = { false }
): ScenarioResult {
    val veh = Vehicle(st, cal)
    // 1.13: eigenes Tempo und eigene Fahrbahn-Haftung je Situation
    val vOwn = scenarioParam(id, params, "vk")
    val v0 = (if (vOwn < 1.0) speedKmh else max(vOwn, 15.0)) / 3.6
    val mu = st.profile.mu * scenarioParam(id, params, "grip") / 100
    // Gleichgewicht im Stand bestimmen
    val probe = Sim(veh, FLAT_ROAD, mu)
    probe.settleStatic()
    val xF0 = probe.pfX; val xR0 = probe.prX
    val mTot = veh.mTotal
    val gripT = tyreGrip(st.tT)
    val sc = scenarioDef(
        id, v0, xF0, xR0, mu, gripT, driveUse(v0, mTot, probe.fzR),
        params, mTot, course, probe.fzF, probe.fzR
    )
    // 1.10: Achsen folgen der Hüllkurve von Vorder- bzw. Hinterreifen statt der Straße punktgenau
    val envF = TyreEnvelope(sc.road, veh.rf); val envR = TyreEnvelope(sc.road, veh.rr)
    val road = object : Road {
        override fun height(wheel: Int, x: Double, t: Double) = if (wheel == 0) envF.height(x) else envR.height(x)
        override fun slope(wheel: Int, x: Double, t: Double) = if (wheel == 0) envF.slope(x) else envR.slope(x)
    }
    val sim = Sim(veh, road, mu)
    val posture = DoubleArray(3)
    riderPosture(v0, 0.0, 0.0, posture)
    var tuck = posture[0]; var rdx = posture[1]; var rdz = posture[2]
    sim.cdA = K7.CDA_UP - (K7.CDA_UP - K7.CDA_TUCK) * tuck
    sim.cpH = K7.CP_H_UP - (K7.CP_H_UP - K7.CP_H_TUCK) * tuck
    sim.riderDx = rdx; sim.riderDz = rdz
    sim.settleStatic()
    sim.startRolling(v0)
    val staticF = sim.fzF; val staticR = sim.fzR

    // Räumliches Kurvenmodell, gekoppelt: Fahrwerk liefert Lasten, Längskräfte und Geometrie, die Kurve die Schräglage
    var lat: Lateral? = null
    var ctl: ControllerCache? = null
    if (sc.lateral) {
        val l = Lateral(PlaneGeo.from(sim), K7.steerDamping(v0))
        l.nF = staticF; l.nR = staticR; l.muRoad = mu
        l.start(v0)
        ctl = ControllerCache(l, staticF to staticR)
        lat = l
    }
    var crashed = false
    var crashLean = 60 * DEG
    var leanReached = -1.0
    var leanDev = 0.0
    var slide = 0.0
    var useMax = 0.0
    var widen = 0.0          // so weit richtet der Fahrer auf, wenn ein Reifen am Limit ist (rad)
    var offset = 0.0         // Schwerpunkt durch Hanging-off weiter innen (rad)
    var lastRef = 0.0        // letzte Soll-Schräglage des Rahmens (rad)

    val nSteps = Math.round(sc.tSim / dt).toInt()
    val rec = Math.round(REC * DT / dt).toInt().coerceAtLeast(1)
    val tr = Trace(nSteps / rec + 1)
    var vRef = v0
    var integ = 0.0
    var brakingDone = false
    var prevSeatVz = 0.0
    var seatAccAcc = 0.0
    var seatCount = 0
    val seatBx = veh.seatX; val seatBz = veh.seatZ
    // Bremsweg und mittlere Verzögerung, nur solange wirklich gebremst wird
    var tBrakeStart = -1.0; var xBrakeStart = 0.0
    var tBrakeEnd = -1.0; var xBrakeEnd = 0.0
    // Strecken: aktuelle Phase, Verzögerung am Ende der vorigen, Bremsziel erreicht
    var phaseIdx = -1
    var prevDecel = 0.0
    var lastDecel = 0.0
    var brakeTargetReached = false
    var fzFFilt = staticF    // Radlast vorn geglättet (0,1 s), für die Gas-Dosierung
    var launch = 1.0         // Gas-Freigabe 0–1 (Vorderrad am Boden halten)
    val gripStatic = tyreGrip(st.tT)
    // 1.13: Beginn der Auswertung aus der Fahrt ([ScenarioDef.endX]), danach noch Ausschwingen bis [ScenarioDef.stopAfterEnd]
    var tEnd = sc.tEnd
    var tStop = Double.POSITIVE_INFINITY

    for (i in 0..nSteps) {
        if (i > 0 && i % 5000 == 0 && cancelled()) break
        val t = i * dt
        if (tStop == Double.POSITIVE_INFINITY && sim.pfX >= sc.endX) { tEnd = t; tStop = sc.stopAfterEnd(t) }   // NaN: nie
        if (t > tStop + 1e-9) break
        val v = sim.qd[0]
        val leanRef = sc.lean(t)
        var phi = leanRef
        if (lat != null && i % LAT_SUB == 0) {
            val dtl = LAT_SUB * dt
            if (i % (LAT_SUB * 10) == 0) lat.updateGeo(PlaneGeo.from(sim))
            if (sc.hang > 0) {
                // Fahrer rutscht schon 0,6 s vor der Kurve nach innen (Gesäß) und neigt den Oberkörper
                val ahead = sc.lean(t + 0.6)
                val look = if (abs(ahead) > abs(leanRef)) ahead else leanRef
                val amt = smooth(abs(look) / (25 * DEG)) * sc.hang
                val k = min(1.0, dtl / 0.15)
                val sgn = if (look < 0) -1.0 else 1.0
                lat.hipShift += (-sgn * K7.HANG_HIP * amt - lat.hipShift) * k
                lat.torsoRef += (sgn * K7.HANG_TORSO * amt - lat.torsoRef) * k
            }
            // Versatz des Gesamtschwerpunkts durch Gesäß und Oberkörper
            val g = lat.geo
            val m = g.m1 + g.m2 + g.mTorso + K7.M_WHEEL_F + K7.M_WHEEL_R
            val side = (g.mTorso * (lat.hipShift - sin(lat.torsoRef) * g.torsoZ) + lat.hipShift * g.mLower) / m
            val zCg = (g.rr * K7.M_WHEEL_R + g.rf * K7.M_WHEEL_F + (g.hipZ + g.torsoZ + g.rr) * g.mTorso +
                (g.c2z + g.rr) * g.m2 + (g.c1z + g.rr) * g.m1) / m
            offset = -atan(side / max(zCg, 0.2))
            val c = cos(lat.q[3] + offset) / cos(offset)
            lat.nF = sim.fzF * c; lat.nR = sim.fzR * c
            lat.fxF = sim.fxF; lat.fxR = sim.fxR
            lat.muRoad = mu; lat.gripF = sim.gripF; lat.gripR = sim.gripR
            lat.cornF = sim.cornF; lat.cornR = sim.cornR
            lat.uRef = sim.qd[0]
            lat.damperC = K7.steerDamping(sim.qd[0])
            val refDot = (sc.lean(t + 1e-3) - sc.lean(t - 1e-3)) / 2e-3
            val pulse = sc.steerPulse
            if (pulse == null && !crashed) {
                // ist ein Reifen am Limit, richtet der Fahrer langsam auf (bis 25 °/s), sonst geht er zurück (8 °/s)
                val u = max(lat.useF, lat.useR)
                val rate = if (u > 0.95) min(1.0, (u - 0.95) / 0.05) * 25 * DEG else -8 * DEG
                widen = (widen + rate * dtl).coerceIn(0.0, abs(leanRef))
            }
            val sgnRef = if (leanRef < 0) -1.0 else 1.0
            val refBike = (abs(leanRef) - widen) * sgnRef - offset
            val refRaw = leanRef - offset
            // Lenkimpuls: bis PULSE_FREE (1,3 s) Hände locker, danach fängt der Fahrer das Motorrad wieder (Ziel aufrecht)
            lat.torque = if (pulse == null || t >= PULSE_FREE) ctl!!.get(sim.qd[0]).torque(lat, refBike, refDot, offset, dtl) else pulse(t)
            if (!crashed) {
                val before = lat.q[3]
                lat.step(dtl)
                if (abs(lat.q[3]) > 60 * DEG || !lat.q[3].isFinite()) {
                    val s = if (lat.q[3].isNaN()) before else lat.q[3]
                    crashLean = (if (s < 0) -1.0 else 1.0) * 60 * DEG
                    crashed = true
                }
                if (crashed) {
                    sim.latUseF = 0.0; sim.latUseR = 0.0; sim.latHeatF = 0.0; sim.latHeatR = 0.0
                } else {
                    // größte Ausnutzung nur bei tragendem Reifen; ein Rad, das über eine Welle entlastet wird, zählt als Rutschen
                    if (sim.fzF > 0.3 * staticF && sim.fzR > 0.3 * staticR) useMax = max(useMax, max(lat.useF, lat.useR))
                    val leaning = abs(lat.q[3] + offset) > 3 * DEG
                    if ((lat.useF > 0.98 && (leaning || sim.fzF > 0.1 * staticF)) || (lat.useR > 0.98 && (leaning || sim.fzR > 0.1 * staticR))) slide += dtl * 1000
                    if (leanReached < 0 && t > 0.2 + cornerRamp(v0)) leanReached = t
                    if (leanReached >= 0 && pulse == null && sc.scored(t)) leanDev = max(leanDev, abs(lat.q[3] - refRaw) / DEG)
                    sim.latUseF = lat.latUseF; sim.latUseR = lat.latUseR
                    sim.latHeatF = abs(tan(lat.alphaF) * lat.fyF * lat.uRef)
                    sim.latHeatR = abs(tan(lat.alphaR) * lat.fyR * lat.uRef)
                }
                lastRef = refRaw
            }
        }
        if (lat != null) phi = if (crashed) crashLean else lat.q[3]
        val leanTot = phi + offset
        sim.gEff = cos(offset) * G / cos(leanTot)
        val drag = K7.ROLL_RES * mTot * G + abs(v) * sim.cdA * 0.5 * K7.RHO * v

        // Längs: Soll-Verzögerung/-Beschleunigung aus der Phase oder der Situation
        var aBrake: Double
        var aAcc: Double
        var coasting = false
        var vBase = vRef
        val ph = sc.phases
        if (ph != null) {
            var k = max(phaseIdx, 0)
            while (k < ph.size - 1 && t >= ph[k].t1) k++
            val p = ph[k]
            if (k != phaseIdx) {
                brakeTargetReached = false
                phaseIdx = k
                prevDecel = lastDecel
                vBase = v          // neue Phase: Tempo-Sollwert beim aktuellen Tempo
                integ = 0.0
            }
            aBrake = 0.0; aAcc = 0.0
            when (p.mode) {
                LongMode.HOLD -> {}
                LongMode.GAS -> {
                    aAcc = smooth((t - p.t0) / 0.3) * p.acc
                    if (lat != null) {
                        // in Schräglage nur so viel Beschleunigung, wie die Reibungsellipse neben der Seitenkraft lässt
                        val f = gripStatic * 0.9 * mu
                        val tn = tan(min(abs(leanTot), 80 * DEG))
                        aAcc = min(aAcc, sqrt(max(0.0, f * f - tn * tn)) * G)
                    }
                }
                LongMode.BRAKE -> {
                    if (v <= max(5.0, p.vTo)) brakeTargetReached = true
                    if (brakeTargetReached) vBase = min(vBase, v)
                    else aBrake = smooth((t - p.t0) / 0.25) * (p.acc - prevDecel) + prevDecel
                }
                LongMode.COAST -> { coasting = true; vBase = v }
            }
        } else {
            aBrake = if (brakingDone) 0.0 else sc.brakeDecel(t)
            aAcc = sc.accel(t)
            if (aBrake > 0 && v < 4.0) {
                brakingDone = true
                // 1.13 gerade Strecke: wie bei Strecken mit erreichtem Bremsziel das Tempo halten, bei dem die Bremsung
                // endet. Der Sollwert ist dem Motorrad davongelaufen (bei wenig Haftung weit unter null), mit ihm
                // rollte es immer langsamer weiter und erreichte spätere Wellen nicht mehr
                if (sc.holdAfterBrake) { vBase = v; integ = 0.0 }
            }
        }
        lastDecel = aBrake
        vRef = vBase + (-aBrake + aAcc) * dt
        val err = vRef - v
        integ = (integ + err * dt).coerceIn(-2.0, 2.0)
        val engBrake = if (sim.drive <= 0 || aBrake > 0.05 || coasting) engineBrakeTorque(v, sim.reR) else 0.0
        val pitch = sim.q[2] / DEG
        fzFFilt += min(1.0, dt / 0.1) * (sim.fzF - fzFFilt)
        val inCurve = lat != null && abs(leanRef) > 5 * DEG
        var driveTarget: Double
        if (sim.fzF >= 1.0 || sim.fzR >= 1.0) {
            if (aBrake > 0.05) {
                if (tBrakeStart < 0) { tBrakeStart = t; xBrakeStart = sim.q[0] }
                val fb = max(0.0, mTot * aBrake - drag - engBrake / sim.reR - mTot * (3.0 * err + 2.0 * integ))
                // hebt das Hinterrad ab (Nicken über 5° nach vorn), löst der Fahrer die Vorderbremse etwas
                val relief = if (sim.fzR >= 0.05 * staticR || pitch >= -5.0) 1.0 else (1.0 - ((-pitch) - 5.0) / 4.0).coerceIn(0.2, 1.0)
                var front = sc.frontShare * fb * relief
                if (inCurve) front = min(front, sqrt(max(0.0, 0.8464 - sim.latUseF * sim.latUseF)) * mu * sim.gripF * sim.fzF)
                sim.brakeF = front * sim.reF
                // hinten dosiert der Fahrer so, dass das Rad nicht blockiert (die Motorbremse wirkt mit)
                sim.brakeR = min((1 - sc.frontShare) * fb, max(0.0, 0.8 * mu * sim.fzR - engBrake / sim.reR)) * sim.reR
                driveTarget = -engBrake
            } else {
                // Bremsende: unter 4 m/s gelöst oder Rampe ausgelaufen
                if (tBrakeStart >= 0 && tBrakeEnd < 0) { tBrakeEnd = t; xBrakeEnd = sim.q[0] }
                sim.brakeF = 0.0; sim.brakeR = 0.0
                if (coasting) {
                    driveTarget = -engBrake
                } else {
                    val (fMax, gear) = K7.maxDrive(v, sim.reR)
                    sim.gear = gear
                    var fd = (mTot * (3.0 * err + 2.0 * integ) + mTot * aAcc + drag).coerceIn(0.0, fMax * sc.driveScale)
                    if (pitch > sc.wheelieLimit) fd *= (1.0 - (pitch - sc.wheelieLimit) / 4.0).coerceIn(0.0, 1.0)
                    var lim = if (sc.keepFrontDown) ((fzFFilt / staticF - 0.08) / 0.2).coerceIn(0.0, 1.0) else 1.0
                    if (inCurve) {
                        // vorn muss genug Last für die Seitenkraft bleiben
                        val need = tan(min(abs(leanTot), 80 * DEG)) * staticF / (0.92 * mu * sim.gripF)
                        lim = min(lim, ((fzFFilt - need) / (staticF * 0.15)).coerceIn(0.0, 1.0))
                    }
                    if (lim >= launch) lim = min(lim, launch + 1.5 * dt)   // Gas nur langsam wieder auf
                    launch = lim
                    var drv = fd * lim
                    if (inCurve) drv = min(drv, sqrt(max(0.0, 0.8464 - sim.latUseR * sim.latUseR)) * mu * sim.gripR * sim.fzR)
                    driveTarget = sim.reR * drv
                    // steigt das Vorderrad weiter, tritt der Fahrer leicht auf die Hinterradbremse
                    sim.brakeR = if (pitch > 6.0 + sc.wheelieLimit) min(400.0, (pitch - sc.wheelieLimit - 6.0) * 80.0) else 0.0
                }
            }
        } else {
            // in der Luft: kein Antrieb; steht die Front hoch, bremst der Fahrer hinten
            sim.brakeF = 0.0
            sim.brakeR = if (pitch > 3.0) min(300.0, (pitch - 3.0) * 60.0) else 0.0
            driveTarget = 0.0
        }
        sim.drive += min(1.0, dt / 0.05) * (driveTarget - sim.drive)   // Moment baut sich in 50 ms auf
        val throttle = if (sim.drive > 0) sim.drive / max(K7.maxDrive(v, sim.reR).first * sim.reR, 1.0) else 0.0
        val brakeG = aBrake / G
        riderPosture(v, brakeG, abs(leanTot), posture)
        val kp = min(1.0, dt / 0.3)
        tuck += (posture[0] - tuck) * kp; rdx += (posture[1] - rdx) * kp; rdz += (posture[2] - rdz) * kp
        sim.cdA = K7.CDA_UP - (K7.CDA_UP - K7.CDA_TUCK) * tuck
        sim.cpH = K7.CP_H_UP - (K7.CP_H_UP - K7.CP_H_TUCK) * tuck
        sim.riderDx = rdx; sim.riderDz = rdz
        sim.step(dt)

        // Sitzbeschleunigung (senkrecht)
        val c = cos(sim.q[2]); val s = sin(sim.q[2])
        val wx = c * seatBx - s * seatBz
        val seatVz = sim.qd[1] + sim.qd[2] * wx
        val acc = if (i == 0) 0.0 else (seatVz - prevSeatVz) / dt
        prevSeatVz = seatVz
        seatAccAcc += acc; seatCount++

        if (i % rec == 0) {
            val k = tr.size
            if (k < tr.t.size) {
                tr.t[k] = t.toFloat(); tr.sF[k] = sim.sMm.toFloat(); tr.xR[k] = sim.xRint.toFloat()
                tr.fzF[k] = sim.fzF.toFloat(); tr.fzR[k] = sim.fzR.toFloat()
                tr.fxF[k] = sim.fxF.toFloat(); tr.fxR[k] = sim.fxR.toFloat()
                tr.pitch[k] = (sim.q[2] / DEG).toFloat()
                tr.seatAcc[k] = if (i == 0) 0f else (seatAccAcc / seatCount).toFloat()
                tr.speed[k] = (sim.qd[0] * 3.6).toFloat()
                tr.slipF[k] = sim.kapF.toFloat(); tr.slipR[k] = sim.kapR.toFloat()
                tr.qx[k] = sim.q[0].toFloat(); tr.qz[k] = sim.q[1].toFloat(); tr.qth[k] = sim.q[2].toFloat()
                tr.qs[k] = sim.q[3].toFloat(); tr.qphi[k] = sim.q[4].toFloat()
                tr.roadF[k] = sim.roadF.toFloat(); tr.roadR[k] = sim.roadR.toFloat()
                tr.bob[k] = sim.bob.toFloat()
                tr.lean[k] = (phi / DEG).toFloat()
                if (lat != null) {
                    tr.steer[k] = (lat.q[4] / DEG).toFloat(); tr.yawRate[k] = (lat.qd[2] / DEG).toFloat()
                    tr.steerTq[k] = lat.torque.toFloat(); tr.useF[k] = lat.useF.toFloat(); tr.useR[k] = lat.useR.toFloat()
                    tr.slipAngF[k] = (lat.alphaF / DEG).toFloat(); tr.slipAngR[k] = (lat.alphaR / DEG).toFloat()
                    tr.twist[k] = (lat.q[5] / DEG).toFloat(); tr.torso[k] = (lat.q[6] / DEG).toFloat()
                    tr.hip[k] = lat.hipShift.toFloat()
                }
                tr.vF[k] = sim.qd[3].toFloat(); tr.vR[k] = sim.shaftV.toFloat()
                tr.fricF[k] = sim.forkFric.toFloat()
                tr.tempF[k] = sim.tempF.toFloat(); tr.tempR[k] = sim.tempR.toFloat()
                tr.oilF[k] = sim.oilF.toFloat(); tr.oilR[k] = sim.oilR.toFloat()
                tr.bend[k] = (sim.bend * 1000).toFloat()
                tr.throttle[k] = throttle.toFloat()
                tr.brakeG[k] = brakeG.toFloat()
                tr.tuck[k] = tuck.toFloat()
                tr.size = k + 1
            }
            seatAccAcc = 0.0; seatCount = 0
        }
    }
    val front = axleKpi(tr, tr.sF, tr.fzF, K7.TRAVEL_F_MM, staticF, tEnd)
    val rear = axleKpi(tr, tr.xR, tr.fzR, K7.TRAVEL_R_MM, staticR, tEnd)
    val longitudinal = id in LONGITUDINAL
    var vk = vehKpi(tr, staticF, staticR, tBrakeStart, xBrakeStart, tBrakeEnd, xBrakeEnd, sim, longitudinal)
    if (lat != null) {
        var peak = 0.0; var rest = 0.0; var leanMax = 0.0
        for (i in 0 until tr.size) {
            val a = abs(tr.steer[i].toDouble())
            leanMax = max(leanMax, abs(tr.lean[i].toDouble()))
            // nur die freie Antwort (Hände locker); danach lenkt der Fahrer selbst, um das Motorrad zu fangen
            if (tr.t[i] > 0.5f && tr.t[i] < PULSE_FREE.toFloat() && abs(tr.lean[i]) < 59f) peak = max(peak, a)
            if (tr.t[i] in (PULSE_FREE - 0.5).toFloat()..PULSE_FREE.toFloat()) rest = max(rest, a)
        }
        vk = vk.copy(latUseMax = useMax, slideMs = slide, leanDev = leanDev, crash = crashed, steerPeak = peak, steerRest = rest, maxLean = leanMax, leanTarget = abs(lastRef) / DEG)
    }
    val sF = subScores(front, vk, id, true)
    val sR = subScores(rear, vk, id, false)
    val p = st.profile
    fun avg(f: (SubScores) -> Double) = (f(sF) + f(sR)) / 2
    val score = p.wComfort * avg { it.comfort } + p.wGrip * avg { it.grip } + p.wControl * avg { it.control } + p.wReserve * avg { it.reserve }
    return ScenarioResult(id, tr, front, rear, vk, sF, sR, score, tEnd, staticF, staticR, sc.road, sc.lateral)
}

/** Situationen mit Längsdynamik: hier zählen Stoppie und Wheelie. */
/** Situationen mit Längsdynamik (Bremsen, Gas): zeigen Schlupf. */
val ScenarioId.longitudinal: Boolean get() = this in LONGITUDINAL

private val LONGITUDINAL = setOf(ScenarioId.BRAKE, ScenarioId.FULLBRAKE, ScenarioId.ACCEL, ScenarioId.WHEELIE, ScenarioId.TRAILBRAKE, ScenarioId.EXIT)

private fun axleKpi(tr: Trace, x: FloatArray, fz: FloatArray, travel: Double, static: Double, tEnd: Double): AxleKpi {
    val dtr = DT * REC
    val n = tr.size
    val i0 = (0.25 / dtr).toInt()
    val iE = min(n - 1, (tEnd / dtr).toInt())
    val w = (0.15 / dtr).toInt()
    val pre = DoubleArray(n + 1)
    for (i in 0 until n) pre[i + 1] = pre[i] + fz[i]
    var mx = -1e9; var mn = 1e9; var f2 = 0.0; var cnt = 0; var lift = 0.0; var minAfter = 1e9
    for (i in i0 until n) {
        mx = max(mx, x[i].toDouble()); mn = min(mn, x[i].toDouble())
        val a = max(0, i - w); val b = min(n, i + w + 1)
        val ma = (pre[b] - pre[a]) / (b - a)
        f2 += (fz[i] - ma).pow(2); cnt++
        if (fz[i] < 0.05 * static) lift += dtr * 1000
        if (i >= iE) minAfter = min(minAfter, x[i].toDouble())
    }
    val x0 = x[i0].toDouble()
    val fin = x[n - 1].toDouble()
    var settle = 0.0
    for (i in n - 1 downTo iE) if (abs(x[i] - fin) > 1.5) { settle = tr.t[i] - tEnd; break }
    // Ohne Ausschwingfenster (Ereignis bis zum Ende, z. B. Landstraße) gibt es kein Überschwingen; sonst zählte nur der letzte Messwert
    val window = tr.t[n - 1] - tEnd > 0.05
    return AxleKpi(
        usage = mx / travel, maxX = mx, minX = mn, static = static,
        bottom = mx > travel - 3, topout = mn < 1.0, cv = sqrt(f2 / max(cnt, 1)) / static, liftMs = lift,
        settle = max(0.0, settle), over = if (window) max(0.0, x0 - minAfter) else 0.0
    )
}

private fun vehKpi(tr: Trace, sF: Double, sR: Double, tB: Double, xB: Double, tBE: Double, xBE: Double, sim: Sim, longitudinal: Boolean): VehKpi {
    val dtr = DT * REC
    val n = tr.size
    val i0 = (0.25 / dtr).toInt()
    var acc2 = 0.0; var mean = 0.0; var cnt = 0
    for (i in i0 until n) { mean += tr.seatAcc[i]; cnt++ }
    mean /= max(cnt, 1)
    for (i in i0 until n) acc2 += (tr.seatAcc[i] - mean).pow(2)
    var maxP = -1e9; var minP = 1e9; var lockF = 0.0; var lockR = 0.0; var stoppie = 0.0; var wheelie = 0.0; var spin = 0.0
    for (i in i0 until n) {
        maxP = max(maxP, tr.pitch[i].toDouble()); minP = min(minP, tr.pitch[i].toDouble())
        if (tr.slipF[i] < -0.25) lockF += dtr * 1000
        if (tr.slipR[i] < -0.25) lockR += dtr * 1000
        // Stoppie/Wheelie nur bei Längsdynamik; über Wellen ist ein kurzes Abheben „Radlast null“ (siehe Achs-Kennwerte)
        if (longitudinal && tr.fzR[i] < 0.03 * sR) stoppie += dtr * 1000
        if (longitudinal && tr.fzF[i] < 0.03 * sF) wheelie += dtr * 1000
        if (tr.slipR[i] > 0.25) spin += dtr * 1000
    }
    var meanDecel = 0.0
    var dist = 0.0
    if (tB >= 0) {
        // mittlere Verzögerung in der Haltephase (0,4 s nach Bremsbeginn bis 1,4 s danach), höchstens bis zum
        // Bremsende: bei niedrigem Tempo ist die Bremsung vorher vorbei, das Rollen danach zählt nicht mit
        val iStop = if (tBE >= 0) min(n - 1, (tBE / dtr).toInt()) else n - 1
        var iB = min(n - 2, ((tB + 0.4) / dtr).toInt())
        var iE = min(iStop, iB + (1.0 / dtr).toInt())
        if (iE <= iB) { iB = min(n - 2, (tB / dtr).toInt()); iE = max(iB + 1, iStop) }
        meanDecel = (tr.speed[iB] - tr.speed[iE]) / 3.6 / ((iE - iB) * dtr) / G
        dist = (if (tBE >= 0) xBE else sim.q[0]) - xB
    }
    return VehKpi(sqrt(acc2 / max(cnt, 1)), maxP, minP, meanDecel, lockF, lockR, stoppie, wheelie, spin, dist, tr.speed[n - 1].toDouble())
}

private fun subScores(k: AxleKpi, v: VehKpi, id: ScenarioId, front: Boolean): SubScores {
    val comfort = (100 - v.seatRms * 9).coerceIn(0.0, 100.0)
    var grip = 100 - k.cv * 120 - k.liftMs * 0.3
    if (front) grip -= v.frontLockMs * 0.3 else grip -= (v.rearLockMs + v.spinMs) * 0.2
    var control = 100 - k.settle * 60 - k.over * 1.0 - (if (k.topout && id != ScenarioId.BRAKE && id != ScenarioId.FULLBRAKE && id != ScenarioId.ACCEL) 10.0 else 0.0)
    control -= (v.stoppieMs + v.wheelieMs) * 0.1
    if (id.lateral && id != ScenarioId.PULSE) {
        grip -= v.slideMs * 0.3
        control -= v.leanDev * 4
        if (v.crash) { grip = 0.0; control = 0.0 }
    }
    var reserve = 100.0
    if (k.usage > 0.85) reserve = 100 - (k.usage - 0.85) * 400
    if (k.bottom) reserve = min(reserve, 35.0)
    return SubScores(comfort, grip.coerceIn(0.0, 100.0), control.coerceIn(0.0, 100.0), reserve.coerceIn(0.0, 100.0))
}
