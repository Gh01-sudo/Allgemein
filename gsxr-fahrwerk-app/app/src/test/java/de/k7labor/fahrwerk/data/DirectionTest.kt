package de.k7labor.fahrwerk.data

import de.k7labor.fahrwerk.physics.Controls
import de.k7labor.fahrwerk.physics.Directions
import de.k7labor.fahrwerk.physics.K7
import de.k7labor.fahrwerk.physics.tyreGrip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectionTest {
    @Test fun everyControlHasDirectionAndHelp() {
        for (c in Controls.all) {
            assertNotNull("Richtung fehlt: ${c.key}", Directions.of(c.key))
            assertNotNull("Hilfe fehlt: ${c.key}", Help["c:" + c.key])
        }
    }

    @Test fun dampersGetHarderWhenClosed() {
        // Klicks und Umdrehungen zählen ab ganz zu: weniger = mehr Dämpfung = härter
        for (k in listOf("fReb", "fLS", "fHS", "rReb", "rLS", "rHS")) {
            val d = Directions.of(k)!!
            assertEquals(k, -1, d.firm)
            assertTrue(k, "härter" in d.minus && "weicher" in d.plus)
        }
    }

    @Test fun preloadDoesNotClaimHarder() {
        for (k in listOf("fPre", "rPre")) {
            val d = Directions.of(k)!!
            assertEquals(k, 0, d.firm)
            assertTrue(k, "härter" !in d.minus + d.plus && "weicher" !in d.minus + d.plus)
        }
    }

    @Test fun signsOnlyForExistingEntries() {
        for (k in Help.signs.keys) assertNotNull(k, Help[k])
    }

    @Test fun colourMatchesText() {
        // Orange (firm-Seite) muss „härter“ sagen, Blau „weicher“, Grau keins von beiden (Glossar „firmsoft“)
        for ((k, d) in Directions.byKey) {
            val both = d.minus + d.plus
            when (d.firm) {
                0 -> assertTrue(k, "härter" !in both && "weicher" !in both)
                -1 -> assertTrue(k, "härter" in d.minus && "weicher" in d.plus)
                1 -> assertTrue(k, "härter" in d.plus && "weicher" in d.minus)
                else -> throw AssertionError("firm muss −1, 0 oder 1 sein: $k")
            }
        }
    }

    @Test fun tyreTemperatureLabelRespectsGripWindow() {
        // Über dem Haftfenster kostet mehr Wärme Grip: „+ mehr Grip“ darf nur bis dorthin gelten
        val d = Directions.of("tT")!!
        val opt = "${K7.T_OPT.toInt()} °C"
        assertTrue(d.plus, opt in d.plus)
        assertTrue(d.minus, opt in d.minus)
        assertTrue(tyreGrip(K7.T_OPT) > tyreGrip(K7.T_OPT - 10) && tyreGrip(K7.T_OPT) > tyreGrip(K7.T_OPT + 10))
    }

    @Test fun searchFindsSigns() {
        // „Querfugen“ steht nur bei den Anzeichen der High-Speed-Druckstufe vorn
        assertTrue(Help.search("Querfugen").any { it.key == "c:fHS" })
    }
}
