package de.k7labor.fahrwerk.data

import de.k7labor.fahrwerk.physics.Course
import de.k7labor.fahrwerk.physics.Feature
import de.k7labor.fahrwerk.physics.LongMode
import de.k7labor.fahrwerk.physics.Segment
import org.json.JSONArray
import org.json.JSONObject

/** Strecken aus dem Baukasten als JSON speichern und laden. Unbekanntes wird zum Standard, Zahlen werden begrenzt. */
object CourseCodec {
    fun toJson(c: Course): JSONObject {
        val arr = JSONArray()
        for (s in c.segments) {
            arr.put(
                JSONObject().put("dur", s.dur).put("lean", s.lean).put("long", s.long.name).put("g", s.g)
                    .put("feature", s.feature.name).put("h", s.fH).put("l", s.fL).put("vTo", s.vTo)
            )
        }
        return JSONObject().put("name", c.name).put("hang", c.hang).put("segments", arr)
    }

    /** null, wenn kein Abschnitt lesbar ist. Höchstens [Course.MAX_SEGMENTS] Abschnitte, Name höchstens 40 Zeichen. */
    fun fromJson(o: JSONObject?): Course? {
        val arr = o?.optJSONArray("segments") ?: return null
        val segs = ArrayList<Segment>()
        for (i in 0 until minOf(arr.length(), Course.MAX_SEGMENTS)) {
            val s = arr.optJSONObject(i) ?: continue
            val long = LongMode.entries.firstOrNull { it.name == s.optString("long") } ?: LongMode.HOLD
            val f = Feature.entries.firstOrNull { it.name == s.optString("feature") } ?: Feature.NONE
            segs.add(
                Segment(num(s, "dur", 2.0), num(s, "lean", 0.0), long, num(s, "g", 0.0), f, num(s, "h", f.hDef), num(s, "l", f.lDef), num(s, "vTo", 0.0)).sanitized()
            )
        }
        if (segs.isEmpty()) return null
        val name = o.optString("name", "").trim().ifBlank { "Strecke" }.take(40)
        val hang = num(o, "hang", 0.5).coerceIn(0.0, 1.0)
        return Course(name, segs, hang)
    }

    /** Zahl lesen; fehlend, unendlich oder NaN ergibt den Standard. */
    private fun num(o: JSONObject, key: String, def: Double): Double {
        val v = o.optDouble(key, def)
        return if (v.isFinite()) v else def
    }
}
