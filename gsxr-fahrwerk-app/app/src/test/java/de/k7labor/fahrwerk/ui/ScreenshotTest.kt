package de.k7labor.fahrwerk.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import de.k7labor.fahrwerk.MainActivity
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.Tab
import de.k7labor.fahrwerk.MoreTab
import de.k7labor.fahrwerk.physics.ScenarioId
import de.k7labor.fahrwerk.physics.Checks
import org.junit.Rule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Rendert die Bildschirme in einer Android-Umgebung (Robolectric) und legt PNGs ab. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h914dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(System.getProperty("screenshotDir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Hauptthread-Uhr und echte Rechenzeit gemeinsam vorlaufen lassen. */
    private fun pump(times: Int, sleepMs: Long = 250) {
        repeat(times) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(300)
            Thread.sleep(sleepMs)
        }
        rule.waitForIdle()
    }

    private fun waitCompute() {
        // Der Setup-Index ist jetzt ein Canvas ohne Text: fertig, sobald die Beschreibung einen Wert trägt
        val ready = hasContentDescription("Setup-Index", substring = true) and !hasContentDescription("wird gerechnet", substring = true)
        for (i in 0 until 240) {
            pump(1)
            val done = runCatching { rule.onNode(ready).assertExists(); true }.getOrDefault(false)
            if (done) break
        }
        pump(4)
    }

    private val vm get() = androidx.lifecycle.ViewModelProvider(rule.activity)[LabViewModel::class.java]

    /** Register direkt umschalten (Texte wie „Einstellen“ gibt es auch als Knopf im Cockpit). */
    private fun nav(t: Tab, more: MoreTab? = null) {
        rule.runOnUiThread { vm.tab.value = t; if (more != null) vm.moreTab.value = more }
        pump(2)
    }

    @Test fun cockpit() {
        rule.mainClock.autoAdvance = false
        waitCompute()
        shot("1-cockpit")
        rule.runOnUiThread { vm.dismissHelpTip() }; pump(1)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(4); pump(2); shot("1b-cockpit-unten")
        rule.runOnUiThread { vm.set("fLS", 10.0) }
        waitCompute(); pump(8)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0); pump(2); shot("1a-cockpit-aenderung")
        nav(Tab.SETUP); shot("0-aenderung")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(4); pump(2); shot("0b-aenderung-einsteller")
        // 1.12: Richtungs-Beschriftung und aufklappbare Erklärung am Einsteller
        rule.onAllNodesWithText("Was bewirkt das? ⌄").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pump(2)
        rule.onAllNodesWithText("Woran du es merkst").onFirst().assertExists(); shot("0c-erklaerung")
        // 1.12: Ampel unter den sichtbaren Einstellern (rechnet im Hintergrund, sobald die Hauptrechnung fertig ist)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(4); pump(2)
        for (i in 0 until 400) {
            pump(1, 300)
            if (vm.sweeps.value.size >= 2 && vm.sweepBusy.value == null) break
        }
        pump(2)
        shot("0d-ampel")
        org.junit.Assert.assertTrue("Ampel nicht gerechnet", vm.sweeps.value.isNotEmpty())
        println("AMPEL keys=" + vm.sweeps.value.keys)
        rule.onAllNodes(hasContentDescription("Ampel ", substring = true), useUnmergedTree = true).onFirst().assertExists()
        rule.runOnUiThread { vm.setTheme(de.k7labor.fahrwerk.data.ThemeMode.DARK) }; pump(2); shot("17-einstellen-dunkel")
        nav(Tab.COCKPIT); shot("16-cockpit-dunkel")
        rule.runOnUiThread { vm.setTheme(de.k7labor.fahrwerk.data.ThemeMode.AUTO); vm.loadStock() }; pump(2)
        nav(Tab.MORE, MoreTab.GLOSSARY); shot("15-glossar")
        rule.runOnUiThread { vm.helpKey.value = "c:fReb" }; pump(3); shot("14-info")
    }

    private fun waitExtra(id: ScenarioId) {
        for (i in 0 until 400) {
            pump(1, 300)
            if (vm.extra.value?.first?.id == id && !vm.extraBusy.value) break
        }
        pump(4)
    }

    private fun scrollTo(i: Int) { rule.onNode(hasScrollToIndexAction()).performScrollToIndex(i); pump(2) }

    /** Uhr und Rechnung laufen lassen, bis cond() gilt (höchstens rund 100 s). Der Setup-Index von waitCompute() steht nur im Cockpit. */
    private fun waitUntil(cond: () -> Boolean) {
        for (i in 0 until 400) { pump(1); if (cond()) break }
        pump(2)
    }

    /**
     * 1.9: Verstellen im Prüfstand. Ein Bedienvorgang mit Zwischenergebnis (erst 8, dann 3) ergibt genau ein „Vorher“:
     * den Stand vor dem Vorgang, nicht das Zwischenergebnis. Bild zeigt Geisterbild „Vorher“, Deltas und Regler.
     */
    @Test fun rigLiveChange() {
        rule.mainClock.autoAdvance = false
        waitCompute()
        // Im Test dauert das Rechnen samt Warten länger als die Pause zwischen zwei Vorgängen: Pause hochsetzen
        rule.runOnUiThread { vm.dismissHelpTip(); vm.setCalm(true); vm.gestureGapMs = 600_000 }
        nav(Tab.RIG)
        pump(4)
        val before = vm.run.value!!
        rule.runOnUiThread { vm.set("fReb", 8.0) }
        waitUntil { vm.run.value?.setup?.get("fReb") == 8.0 && !vm.busy.value }
        org.junit.Assert.assertSame(before, vm.prevRun.value)
        rule.runOnUiThread { vm.set("fReb", 3.0) }
        waitUntil { vm.run.value?.setup?.get("fReb") == 3.0 && !vm.busy.value }
        pump(4)
        val after = vm.run.value!!
        org.junit.Assert.assertEquals(3.0, after.setup["fReb"], 1e-9)
        // Das Zwischenergebnis (8) wird nicht „Vorher“
        org.junit.Assert.assertSame(before, vm.prevRun.value)
        org.junit.Assert.assertTrue(vm.changes.value.toString(), vm.changes.value.any { it.contains("6 → 3") })
        rule.onNodeWithText("Hier verstellen", substring = true).assertExists()
        rule.onNode(androidx.compose.ui.test.hasText("Note", substring = true) and !androidx.compose.ui.test.hasClickAction()).assertExists()  // Deltaleiste; Ampeltexte sind antippbar
        shot("18-pruefstand-oben")
        scrollTo(4); shot("18a-pruefstand-vorher")
        scrollTo(5); shot("18b-messwerte-delta")
        // 1.11: Vollbild mit Einsteller im Bild
        rule.onNode(hasContentDescription("Vollbild")).performClick(); pump(4)
        rule.onNode(hasContentDescription("Vollbild schließen")).assertExists()
        org.junit.Assert.assertTrue(vm.fullSim.value)
        shot("19-vollbild")
        rule.onNode(hasContentDescription("Vollbild schließen")).performClick(); pump(2)
        org.junit.Assert.assertFalse(vm.fullSim.value)

        // Rückgängig ist ein eigener Vorgang, auch gleich nach dem Verstellen: „Vorher“ wird der Stand mit 3,
        // die Leiste bietet den Weg zurück an (sonst verschwände sie und 3 wäre verloren)
        rule.runOnUiThread { vm.undo() }
        waitUntil { vm.run.value?.setup?.get("fReb") == 6.0 && !vm.busy.value }
        org.junit.Assert.assertEquals(3.0, vm.prevRun.value!!.setup["fReb"], 1e-9)
        org.junit.Assert.assertTrue(vm.changes.value.toString(), vm.changes.value.any { it.contains("3 → 6") })

        // „+“ und gleich wieder zurück, dann weiter verstellen: Der Lauf ohne Änderung darf den Vorgang nicht belegen,
        // „Vorher“ ist der Stand davor (6), nicht der Stand vor dem Rückgängig (3)
        rule.runOnUiThread { vm.set("fReb", 4.0) }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS)
        rule.runOnUiThread { vm.set("fReb", 6.0) }
        waitUntil { !vm.busy.value }
        rule.runOnUiThread { vm.set("fReb", 5.0) }
        waitUntil { vm.run.value?.setup?.get("fReb") == 5.0 && !vm.busy.value }
        org.junit.Assert.assertEquals(6.0, vm.prevRun.value!!.setup["fReb"], 1e-9)
        org.junit.Assert.assertTrue(vm.changes.value.toString(), vm.changes.value.any { it.contains("6 → 5") })
    }

    @Test fun rigScenarios() {
        rule.mainClock.autoAdvance = false
        waitCompute()
        rule.runOnUiThread { vm.dismissHelpTip(); vm.setCalm(true); vm.set("fLS", 10.0) }
        waitCompute(); pump(6)
        nav(Tab.RIG)
        rule.runOnUiThread { vm.scenario.value = ScenarioId.CHICANE }
        waitExtra(ScenarioId.CHICANE)
        shot("11-wechselkurve")
        scrollTo(3); rule.onNodeWithText("Situation einstellen").performClick(); pump(2); shot("11b-regler")
        rule.runOnUiThread { vm.setParam(ScenarioId.CHICANE, "lean", 34.0) }
        waitExtra(ScenarioId.CHICANE)
        scrollTo(4); shot("11a-wechselkurve-bild")
        scrollTo(5); shot("11e-messwerte")
        scrollTo(6); shot("11f-vergleich")
        scrollTo(13); shot("11c-rahmen-fahrer")
        scrollTo(14); shot("11d-gas-bremse")
        // 1.13: neue Einstellungen je Situation (Form als Auswahl, eigenes Tempo)
        rule.runOnUiThread { vm.resetParams(ScenarioId.CHICANE); vm.scenario.value = ScenarioId.BUMP; vm.setParam(ScenarioId.BUMP, "shape", 2.0); vm.setParam(ScenarioId.BUMP, "vk", 120.0) }
        waitExtra(ScenarioId.BUMP)
        scrollTo(3)
        if (rule.onAllNodesWithText("Diese Situation").fetchSemanticsNodes().isEmpty()) { rule.onNodeWithText("Situation einstellen").performClick(); pump(2) }
        rule.onNodeWithText("Schwelle").assertExists()
        shot("11g-bodenwelle-regler")
        // die Karte ist länger als der Bildschirm: bis zu ihrem Ende scrollen statt zum nächsten Eintrag
        // performScrollToNode wartet auf Ruhe, die bei laufender Ampel-Rechnung nie kommt: von Hand wischen
        repeat(2) { rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }; pump(2) }
        shot("11h-tempo-fahrbahn")
        rule.runOnUiThread { vm.resetParams(ScenarioId.BUMP); vm.scenario.value = ScenarioId.CUSTOM }
        waitExtra(ScenarioId.CUSTOM)
        scrollTo(3); shot("13-baukasten")
        rule.onNodeWithText("Abschnitt 2").performClick(); pump(2); shot("13a-abschnitt")
        scrollTo(4); rule.onNodeWithText("Strecken speichern").performClick(); pump(2); shot("13b-strecken-speichern")
        rule.runOnUiThread { vm.scenario.value = ScenarioId.LAP }
        waitExtra(ScenarioId.LAP)
        scrollTo(4); shot("12-runde")
        rule.onNodeWithText("3D").performClick(); pump(4); shot("12a-runde-3d")
    }

    @Test fun allScreens() {
        rule.mainClock.autoAdvance = false
        waitCompute()
        nav(Tab.SETUP)
        shot("1-setup")
        rule.onNodeWithText("Technik").performClick(); pump(2); shot("1c-setup-technik")
        nav(Tab.RIG)
        pump(6)
        shot("2-pruefstand-fahrt")
        // 1.10: Bild oben angeheftet, Ansichtswahl in der Karte „Prüfstand-Ansicht“ (Eintrag 4) darunter
        scrollTo(4); rule.onNodeWithText("Technik").performClick(); pump(2); shot("2a-technik")
        // Chip liegt unterhalb des sichtbaren Bereichs in einer waagerecht scrollenden Zeile: Klick-Aktion direkt auslösen
        rule.onNodeWithText("Gabel vorn").performSemanticsAction(SemanticsActions.OnClick); pump(2); shot("2c-gabel")
        rule.onNodeWithText("Außen").performClick(); pump(2)
        scrollTo(2)
        // Situationen liegen in einer waagrecht wischbaren Zeile (1.9): Chip kann außerhalb des Bildes liegen, Klick-Aktion direkt auslösen
        rule.onNodeWithText("Bremsen").performSemanticsAction(SemanticsActions.OnClick); pump(6)
        org.junit.Assert.assertEquals(ScenarioId.BRAKE, vm.scenario.value)
        shot("2b-bremsen")
        rule.onNodeWithText("Logger").performClick(); pump(4); shot("2d-logger")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(1); pump(2); shot("2e-logger-kanaele")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(2); pump(2); shot("2f-logger-kennzahlen")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(4); pump(2); shot("2g-logger-verteilung")
        rule.onNodeWithText("Dämpfer").performClick(); pump(2); shot("3-daempfer")
        rule.onNodeWithText("Feder").performClick(); pump(2); shot("4-feder")
        rule.onNodeWithText("Rütteln").performClick()
        pump(80, 400)
        shot("5-ruetteln")
        rule.onNodeWithText("Lenkung").performSemanticsAction(SemanticsActions.OnClick)
        pump(40, 400)
        shot("5b-lenkung")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(3); pump(2); shot("5c-lenkung-kennwerte")
        rule.onNodeWithText("Fahrt").performSemanticsAction(SemanticsActions.OnClick); pump(2)
        rule.onAllNodesWithText("Kurve")[0].performSemanticsAction(SemanticsActions.OnClick); pump(10, 400)
        org.junit.Assert.assertEquals(ScenarioId.CORNER, vm.scenario.value)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(4); pump(4); shot("2h-kurve")
        rule.onNodeWithText("3D").performClick(); pump(4); shot("2k-3d")
        rule.onNodeWithText("Hinten").performClick(); pump(3); shot("2l-3d-hinten")
        rule.onNodeWithText("Links").performClick(); pump(3); shot("2m-3d-links")
        rule.onNodeWithText("Durchsichtig").performClick(); pump(3); shot("2n-3d-technik")
        rule.onNodeWithText("Durchsichtig").performClick(); rule.onNodeWithText("Schräg vorn").performClick(); pump(2)
        rule.onNodeWithText("Außen").performClick(); pump(2)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(6); pump(2); shot("2i-kurve-lenkung")
        nav(Tab.WORKSHOP); shot("6-durchhang")
        rule.onNodeWithText("Diagnose").performClick(); pump(2); shot("7a")
        rule.onNodeWithText("Gabel taucht beim Bremsen", substring = true).performClick(); pump(2); shot("7-diagnose")
        nav(Tab.MORE, MoreTab.LIBRARY); shot("8-setups")
        nav(Tab.MORE, MoreTab.DATA); shot("9-daten")
        rule.onNodeWithText("Prüfungen").performClick()
        pump(60, 400)
        shot("10-pruefungen")
        println(Checks.run().joinToString("\n") { "${if (it.ok) "OK " else "XX "} ${it.name}: ${it.value}" })
    }
}
