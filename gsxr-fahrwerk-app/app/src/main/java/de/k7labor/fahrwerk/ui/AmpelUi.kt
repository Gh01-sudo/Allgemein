package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.physics.Ampel
import de.k7labor.fahrwerk.physics.Control
import de.k7labor.fahrwerk.physics.Sweep
import de.k7labor.fahrwerk.physics.fmt

/** Farbe einer Ampelstufe. */
@Composable
fun ampelColor(level: Int): Color = when (level) {
    Ampel.GREEN -> LocalLabColors.current.good
    Ampel.YELLOW -> Color(0xFFE8A800)
    else -> LocalLabColors.current.bad
}

/**
 * Schriftfarbe einer Ampelstufe. Das Ampel-Gelb hat auf hellem Grund als Schrift nur etwa 2:1 Kontrast und ist
 * kaum lesbar; im hellen Farbschema darum ein dunkles Gelb (gut 5:1). Balken und Punkte behalten das helle Gelb.
 */
@Composable
fun ampelTextColor(level: Int): Color =
    if (level == Ampel.YELLOW && !LocalLabColors.current.dark) Color(0xFF7D6200) else ampelColor(level)

fun ampelName(level: Int) = when (level) { Ampel.GREEN -> "Grün"; Ampel.YELLOW -> "Gelb"; else -> "Rot" }

/**
 * Ampel unter einem Einsteller (1.12). Meldet sich beim ViewModel an, solange sie sichtbar ist; das
 * ViewModel rechnet sie im Hintergrund, sobald die Hauptrechnung fertig ist.
 */
@Composable
fun AmpelFor(vm: LabViewModel, c: Control, value: Double) {
    if (!Ampel.eligible(c)) return
    DisposableEffect(c.key) { vm.wantSweep(c.key); onDispose { vm.unwantSweep(c.key) } }
    val sweeps by vm.sweeps.collectAsState()
    val st by vm.setup.collectAsState()
    val speed by vm.speed.collectAsState()
    val busyKey by vm.sweepBusy.collectAsState()
    val sw = sweeps[c.key]
    AmpelBar(c, value, sw, valid = sw?.matches(st, speed) == true, busy = busyKey == c.key)
}

/** Ampel-Balken über den ganzen Bereich des Einstellers mit Marke „jetzt“ und „beste“, darunter ein Satz. */
@Composable
fun AmpelBar(c: Control, value: Double, sw: Sweep?, valid: Boolean, busy: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (sw == null) {
        Text(if (busy) "Ampel rechnet …" else "Ampel wartet auf die Rechnung …", style = MaterialTheme.typography.labelSmall, color = muted,
            modifier = Modifier.padding(start = 42.dp, top = 2.dp))
        return
    }
    val lvl = sw.levelAt(value)
    val unit = c.unit
    fun v(x: Double) = "${fmt(x, c.decimals)} $unit"
    val g = sw.greenRange
    val text = when {
        !valid -> if (busy) "Ampel rechnet neu …" else "Ampel wird gleich neu gerechnet …"
        sw.belowSafe(value) -> "Rot: unter dem Richtwert ${v(sw.minSafe!!)}. Weniger Druck sieht im Modell manchmal besser aus, es kennt aber Überhitzung und Verschleiß nicht. Am besten ${v(sw.bestX)}."
        sw.flat -> "Grün: Dieser Einsteller ändert die Gesamtnote hier kaum (unter 0,15 Punkten). Stell ihn nach Gefühl ein."
        lvl == Ampel.GREEN -> "Grün: gute Einstellung (Note ${fmt(sw.scoreAt(value), 1)}). Am besten ${v(sw.bestX)} (${fmt(sw.best, 1)})."
        else -> "${ampelName(lvl)}: ${fmt(sw.best - sw.scoreAt(value), 1)} Punkte unter dem besten Wert. " +
            (if (g.start < g.endInclusive) "Grün von ${fmt(g.start, c.decimals)} bis ${v(g.endInclusive)}, " else "") +
            "am besten ${v(sw.bestX)} (Note ${fmt(sw.best, 1)})."
    }
    // Ein Knoten für Vorlesen und langes Drücken: Satz und Balken gehören zusammen (sonst läse TalkBack den Satz zweimal)
    Column(Modifier.fillMaxWidth().helpClick("v:ampel").semantics(mergeDescendants = true) { contentDescription = "Ampel ${c.label}. $text" }) {
        AmpelTrack(c, value, sw, valid, Modifier.fillMaxWidth().padding(horizontal = 42.dp).padding(top = 2.dp).height(18.dp))
        Text(
            text, style = MaterialTheme.typography.labelMedium,
            fontWeight = if (valid && !sw.flat) FontWeight.SemiBold else FontWeight.Normal,
            color = if (valid && !sw.flat) ampelTextColor(lvl) else muted,
            modifier = Modifier.padding(start = 42.dp, end = 42.dp, top = 2.dp)
        )
    }
}

/** Ampel-Balken über den ganzen Bereich: Farbe je Stützstelle, Dreieck = beste Einstellung, Kreis = jetzt. Blass, solange veraltet. */
@Composable
private fun AmpelTrack(c: Control, value: Double, sw: Sweep, valid: Boolean, modifier: Modifier) {
    val alpha = if (valid) 1f else 0.35f
    val cols = sw.xs.map { ampelColor(sw.levelAt(it)).copy(alpha = alpha) }
    val outline = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val curCol = ampelColor(sw.levelAt(value)).copy(alpha = alpha)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val barH = h * 0.55f; val top = (h - barH) / 2
        fun px(x: Double) = ((x - c.min) / (c.max - c.min)).toFloat().coerceIn(0f, 1f) * w
        // Abschnitte: jede Stützstelle färbt den Bereich bis zur Mitte der Nachbarn
        for (i in sw.xs.indices) {
            val l = if (i == 0) 0f else (px(sw.xs[i - 1]) + px(sw.xs[i])) / 2
            val r = if (i == sw.xs.size - 1) w else (px(sw.xs[i]) + px(sw.xs[i + 1])) / 2
            drawRect(cols[i], Offset(l, top), Size(r - l + 0.5f, barH))
        }
        drawRoundRect(outline.copy(alpha = 0.25f), Offset(0f, top), Size(w, barH), CornerRadius(barH / 2), style = Stroke(1f))
        if (valid) {
            // Beste Einstellung: kleines Dreieck über dem Balken
            val bx = px(sw.bestX)
            val tw = 5.dp.toPx()
            val p = Path().apply { moveTo(bx - tw, 0f); lineTo(bx + tw, 0f); lineTo(bx, top + 1f); close() }
            drawPath(p, outline)
        }
        // Aktueller Wert: Kreis
        val cx = px(value)
        drawCircle(surface, radius = h * 0.42f, center = Offset(cx, h / 2))
        drawCircle(outline, radius = h * 0.42f, center = Offset(cx, h / 2), style = Stroke(2f))
        drawCircle(curCol, radius = h * 0.26f, center = Offset(cx, h / 2))
    }
}

/**
 * Kleine Ampel unter einem Drehknopf (1.12): Balken in Knopfbreite, darunter Stufe und bester Wert in Kurzform.
 * Meldet sich wie [AmpelFor] beim ViewModel an, solange sie sichtbar ist; lange drücken erklärt die Ampel.
 */
@Composable
fun AmpelMini(vm: LabViewModel, c: Control, value: Double) {
    if (!Ampel.eligible(c)) return
    DisposableEffect(c.key) { vm.wantSweep(c.key); onDispose { vm.unwantSweep(c.key) } }
    val sweeps by vm.sweeps.collectAsState()
    val st by vm.setup.collectAsState()
    val speed by vm.speed.collectAsState()
    val sw = sweeps[c.key]
    val valid = sw?.matches(st, speed) == true
    val lvl = sw?.levelAt(value) ?: Ampel.GREEN
    fun v(x: Double) = "${fmt(x, c.decimals)} ${c.unit}"
    val (text, desc) = when {
        sw == null || !valid -> "Ampel rechnet …" to "wird gerechnet"
        sw.belowSafe(value) -> "Rot · unter Richtwert" to "Rot, unter dem Richtwert ${v(sw.minSafe!!)}, am besten ${v(sw.bestX)}"
        sw.flat -> "Grün · kaum Einfluss" to "Grün, ändert die Gesamtnote kaum"
        else -> "${ampelName(lvl)} · am besten ${fmt(sw.bestX, c.decimals)}" to "${ampelName(lvl)}, am besten ${v(sw.bestX)}"
    }
    val strong = sw != null && valid && !sw.flat
    Column(
        Modifier.fillMaxWidth().helpClick("v:ampel").semantics(mergeDescendants = true) { contentDescription = "Ampel ${c.label}: $desc" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (sw != null) AmpelTrack(c, value, sw, valid, Modifier.fillMaxWidth().padding(top = 2.dp).height(14.dp))
        Text(
            text, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
            color = if (strong) ampelTextColor(lvl) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Kleiner Ampelpunkt für die Leiste im Vollbild (1.12): Farbe der aktuellen Einstellung, grau solange gerechnet wird. */
@Composable
fun AmpelDot(vm: LabViewModel, c: Control, value: Double) {
    if (!Ampel.eligible(c)) return
    DisposableEffect(c.key) { vm.wantSweep(c.key); onDispose { vm.unwantSweep(c.key) } }
    val sweeps by vm.sweeps.collectAsState()
    val st by vm.setup.collectAsState()
    val speed by vm.speed.collectAsState()
    val sw = sweeps[c.key]?.takeIf { it.matches(st, speed) }
    val lvl = sw?.levelAt(value)
    val col = if (lvl == null) MaterialTheme.colorScheme.outlineVariant else ampelColor(lvl)
    val desc = if (sw == null || lvl == null) "Ampel rechnet" else "Ampel ${ampelName(lvl)}, am besten ${fmt(sw.bestX, c.decimals)} ${c.unit}"
    Text("●", color = col, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { contentDescription = desc })
}
