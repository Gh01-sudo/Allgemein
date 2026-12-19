package de.k7labor.fahrwerk.data

import android.content.Context
import de.k7labor.fahrwerk.physics.Course
import de.k7labor.fahrwerk.physics.ScenarioId
import de.k7labor.fahrwerk.physics.Setup
import org.json.JSONArray
import org.json.JSONObject

/** Lokale Speicherung auf dem Handy (keine Internetverbindung, kein Konto). */
class Store(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("k7lab", Context.MODE_PRIVATE)

    fun loadSetup(): Setup {
        val txt = prefs.getString("current", null) ?: return Setup.STOCK
        return SetupCodec.parse(txt, Setup.STOCK).setup ?: Setup.STOCK
    }

    fun saveSetup(s: Setup) { prefs.edit().putString("current", SetupCodec.export(s)).apply() }

    fun loadLibrary(): List<SavedSetup> = SetupCodec.libraryFromJson(prefs.getString("library", null))

    fun saveLibrary(lib: List<SavedSetup>) { prefs.edit().putString("library", SetupCodec.libraryToJson(lib)).apply() }

    fun loadSag(): SagInput {
        val txt = prefs.getString("sag", null) ?: return SagInput()
        return try {
            val o = JSONObject(txt)
            fun d(k: String, def: Double) = o.optDouble(k, def).takeIf { it.isFinite() } ?: def
            val dflt = SagInput()
            SagInput(d("L1", dflt.l1), d("L2", dflt.l2), d("L3", dflt.l3), d("R1", dflt.r1), d("R2", dflt.r2), d("R3", dflt.r3))
        } catch (e: Exception) { SagInput() }
    }

    fun saveSag(s: SagInput) {
        val o = JSONObject().put("L1", s.l1).put("L2", s.l2).put("L3", s.l3).put("R1", s.r1).put("R2", s.r2).put("R3", s.r3)
        prefs.edit().putString("sag", o.toString()).apply()
    }

    /** Übernommene Durchhang-Empfehlungen überleben einen Neustart, sonst schlüge dieselbe Messung die Änderung erneut vor. */
    fun loadSagApplied(): Map<Boolean, SagApplied> {
        val txt = prefs.getString("sagApplied", null) ?: return emptyMap()
        return try {
            val o = JSONObject(txt)
            val out = mutableMapOf<Boolean, SagApplied>()
            for ((name, front) in listOf("front" to true, "rear" to false)) {
                val e = o.optJSONObject(name) ?: continue
                val arr = e.optJSONArray("measured") ?: continue
                val measured = List(arr.length()) { arr.optDouble(it) }
                val from = e.optDouble("from")
                val to = e.optDouble("to")
                if (measured.size == 3 && measured.all { it.isFinite() } && from.isFinite() && to.isFinite()) out[front] = SagApplied(measured, from, to)
            }
            out
        } catch (e: Exception) { emptyMap() }
    }

    fun saveSagApplied(m: Map<Boolean, SagApplied>) {
        val o = JSONObject()
        for ((front, a) in m) {
            if (!(a.measured.all { it.isFinite() } && a.from.isFinite() && a.to.isFinite())) continue
            o.put(if (front) "front" else "rear", JSONObject().put("measured", JSONArray(a.measured)).put("from", a.from).put("to", a.to))
        }
        prefs.edit().putString("sagApplied", o.toString()).apply()
    }

    var speed: Double
        get() = prefs.getFloat("speed", 80f).toDouble().coerceIn(30.0, 250.0)
        set(v) { prefs.edit().putFloat("speed", v.toFloat()).apply() }

    /** Ruhige Darstellung: keine automatische Animation. Ohne gespeicherten Wert gilt die Systemeinstellung. */
    fun loadCalm(systemDefault: Boolean): Boolean = if (prefs.contains("calm")) prefs.getBoolean("calm", false) else systemDefault
    fun saveCalm(v: Boolean) { prefs.edit().putBoolean("calm", v).apply() }

    /** Farbschema: Wie Handy, Hell oder Dunkel. */
    fun loadTheme(): ThemeMode = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.AUTO
    fun saveTheme(t: ThemeMode) { prefs.edit().putString("theme", t.name).apply() }

    /** Hinweis „Erklärungen überall“ (1.7) schon bestätigt? */
    var helpTipSeen: Boolean
        get() = prefs.getBoolean("tipHelp17", false)
        set(v) { prefs.edit().putBoolean("tipHelp17", v).apply() }

    /** Eingestellte Werte der Fahrsituationen (nur abweichende Situationen, Werte bereinigt). */
    fun loadScenarioParams(): Map<ScenarioId, Map<String, Double>> {
        val txt = prefs.getString("scenParams", null)
        if (txt.isNullOrBlank()) return emptyMap()
        return try {
            val o = JSONObject(txt)
            val out = LinkedHashMap<ScenarioId, Map<String, Double>>()
            for (id in ScenarioId.entries) {
                val e = o.optJSONObject(id.name) ?: continue
                val m = LinkedHashMap<String, Double>()
                for (d in id.params) {
                    val v = e.optDouble(d.key, Double.NaN)
                    if (v.isFinite()) m[d.key] = d.sanitize(v)
                }
                if (m.isNotEmpty()) out[id] = m
            }
            out
        } catch (e: Exception) { emptyMap() }
    }

    fun saveScenarioParams(m: Map<ScenarioId, Map<String, Double>>) {
        val o = JSONObject()
        for ((id, p) in m) {
            if (p.isEmpty()) continue
            val e = JSONObject()
            for ((k, v) in p) if (v.isFinite()) e.put(k, v)
            o.put(id.name, e)
        }
        prefs.edit().putString("scenParams", o.toString()).apply()
    }

    /** Gespeicherte Strecken (höchstens [MAX_COURSES]). */
    fun loadCourses(): List<Course> {
        val txt = prefs.getString("courses", null)
        if (txt.isNullOrBlank()) return emptyList()
        return try {
            val a = JSONArray(txt)
            (0 until minOf(a.length(), MAX_COURSES)).mapNotNull { CourseCodec.fromJson(a.optJSONObject(it)) }
        } catch (e: Exception) { emptyList() }
    }

    fun saveCourses(list: List<Course>) {
        val a = JSONArray()
        for (c in list.take(MAX_COURSES)) a.put(CourseCodec.toJson(c))
        prefs.edit().putString("courses", a.toString()).apply()
    }

    /** Strecke, die gerade im Baukasten bearbeitet wird. */
    fun loadDraftCourse(): Course {
        val txt = prefs.getString("draftCourse", null) ?: return Course.DEFAULT
        return try { CourseCodec.fromJson(JSONObject(txt)) ?: Course.DEFAULT } catch (e: Exception) { Course.DEFAULT }
    }

    fun saveDraftCourse(c: Course) { prefs.edit().putString("draftCourse", CourseCodec.toJson(c).toString()).apply() }

    companion object {
        const val MAX_COURSES = 30
    }
}

/** Farbschema der App. */
enum class ThemeMode(val label: String) { AUTO("Wie Handy"), LIGHT("Hell"), DARK("Dunkel") }

/** Zuletzt übernommene Durchhang-Empfehlung einer Achse: Messwerte und Vorspannung vorher/nachher. */
data class SagApplied(val measured: List<Double>, val from: Double, val to: Double)

/** Durchhang-Messwerte in mm: 1 = ausgefedert, 2 = ohne Fahrer, 3 = mit Fahrer. */
data class SagInput(
    val l1: Double = 180.0, val l2: Double = 157.0, val l3: Double = 144.0,
    val r1: Double = 600.0, val r2: Double = 589.0, val r3: Double = 568.0
)
