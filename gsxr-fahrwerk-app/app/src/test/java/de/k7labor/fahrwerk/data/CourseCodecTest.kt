package de.k7labor.fahrwerk.data

import de.k7labor.fahrwerk.physics.Controls
import de.k7labor.fahrwerk.physics.Course
import de.k7labor.fahrwerk.physics.Feature
import de.k7labor.fahrwerk.physics.ScenarioId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CourseCodecTest {
    @Test fun roundTrip() {
        val c = Course.DEFAULT
        assertEquals(c, CourseCodec.fromJson(JSONObject(CourseCodec.toJson(c).toString())))
    }

    @Test fun badValuesBecomeDefaultsOrLimits() {
        val o = JSONObject("""{"name":"   ","hang":7,"segments":[{"dur":"NaN","lean":99,"long":"FLY","feature":"POTHOLE","h":500}]}""")
        val c = CourseCodec.fromJson(o)!!
        assertEquals("Strecke", c.name)
        assertEquals(1.0, c.hang, 1e-12)
        val s = c.segments.single()
        assertEquals(2.0, s.dur, 1e-12)           // NaN → Standard
        assertEquals(55.0, s.lean, 1e-12)
        assertEquals(Feature.POTHOLE, s.feature)
        assertEquals(80.0, s.fH, 1e-12)
        assertEquals(Feature.POTHOLE.lDef, s.fL, 1e-12)
    }

    @Test fun emptyOrTooLong() {
        assertNull(CourseCodec.fromJson(JSONObject("""{"segments":[]}""")))
        val many = (1..30).joinToString(",") { """{"dur":1}""" }
        val c = CourseCodec.fromJson(JSONObject("""{"name":"${"x".repeat(60)}","segments":[$many]}"""))!!
        assertEquals(Course.MAX_SEGMENTS, c.segments.size)
        assertEquals(40, c.name.length)
    }

    @Test fun helpCoversControlsAndScenarios() {
        for (ctl in Controls.all) assertNotNull("Hilfe fehlt für ${ctl.key}", Help["c:" + ctl.key])
        for (id in ScenarioId.entries) assertNotNull(Help[Help.scenarioKey(id)])
        assertTrue(Help.search("Durchhang").isNotEmpty())
        assertEquals(Help.all.size, Help.all.map { it.key }.toSet().size)
    }
}
