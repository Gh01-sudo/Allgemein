package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.data.Help
import de.k7labor.fahrwerk.physics.Course
import de.k7labor.fahrwerk.physics.Feature
import de.k7labor.fahrwerk.physics.LongMode
import de.k7labor.fahrwerk.physics.ParamDef
import de.k7labor.fahrwerk.physics.ScenarioId
import de.k7labor.fahrwerk.physics.Segment
import de.k7labor.fahrwerk.physics.fmt
import de.k7labor.fahrwerk.physics.isDefaultParams
import de.k7labor.fahrwerk.physics.scenarioParam
import kotlin.math.abs

/** Auswahl der Fahrsituation in zwei Gruppen (1.5): klassisch (zählt zum Index) und weitere. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScenarioPicker(selected: ScenarioId, onSelect: (ScenarioId) -> Unit) {
    // 1.9: je Gruppe eine waagrecht wischbare Zeile statt vieler Zeilen, damit das Bild im Prüfstand höher rutscht
    Text("Grundsituationen (zählen für den Setup-Index)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
    ChipLine(ScenarioId.CLASSIC, selected, onSelect)
    Text("Weitere Fahrsituationen (wischen)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    ChipLine(ScenarioId.entries.filter { !it.classic }, selected, onSelect)
}

@Composable
private fun ChipLine(ids: List<ScenarioId>, selected: ScenarioId, onSelect: (ScenarioId) -> Unit) {
    val scroll = androidx.compose.foundation.rememberScrollState()
    // Lage und Breite je Chip (px). Wird die Situation woanders gewählt (Cockpit, Änderungsleiste, Tabelle „Alle
    // Situationen“), läge der gewählte Chip sonst außerhalb der Zeile und nichts wäre sichtbar markiert.
    val xs = remember(ids) { IntArray(ids.size) }
    val ws = remember(ids) { IntArray(ids.size) }
    androidx.compose.runtime.LaunchedEffect(selected, ids) {
        val i = ids.indexOf(selected)
        if (i < 0) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }   // erst messen lassen
        val vp = scroll.viewportSize
        val left = xs[i]; val right = left + ws[i]
        if (vp > 0 && ws[i] > 0 && (left < scroll.value || right > scroll.value + vp)) {
            scroll.animateScrollTo((left - (vp - ws[i]) / 2).coerceIn(0, scroll.maxValue))
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ids.forEachIndexed { i, id ->
            FilterChip(
                selected = selected == id, onClick = { onSelect(id) }, label = { Text(id.short, maxLines = 1, softWrap = false) },
                modifier = Modifier
                    .onPlaced { c -> xs[i] = c.positionInParent().x.toInt(); ws[i] = c.size.width }
                    .helpClick(Help.scenarioKey(id)) { onSelect(id) }
            )
        }
    }
}

/** Regler mit Beschriftung, Wert rechts und Hinweis darunter; rastet auf die Schrittweite. */
@Composable
fun LabeledSlider(
    label: String, value: Double, min: Double, max: Double, step: Double, valueText: String,
    hint: String = "", onChange: (Double) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.toFloat().coerceIn(min.toFloat(), max.toFloat()),
            onValueChange = { v -> onChange((min + Math.round((v - min) / step) * step).coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(),
            modifier = Modifier.semantics { contentDescription = label; stateDescription = valueText }
        )
        if (hint.isNotEmpty()) BodyText(hint)
    }
}

/** Eine Einstellung der Fahrsituation: Auswahl als Chips, sonst Regler (1.13). Geänderte Werte zeigen „Standard“ zum Zurücksetzen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParamControl(vm: LabViewModel, id: ScenarioId, d: ParamDef, v: Double) {
    val changed = abs(v - d.def) > 1e-9
    val labels = d.labels
    if (labels != null) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (changed) TextButton(onClick = { vm.setParam(id, d.key, d.def) }) { Text("Standard") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                labels.forEachIndexed { i, l ->
                    val x = d.min + i * d.step
                    FilterChip(selected = abs(v - x) < 1e-9, onClick = { vm.setParam(id, d.key, x) }, label = { Text(l) })
                }
            }
            if (d.hint.isNotEmpty()) BodyText(d.hint)
        }
    } else {
        LabeledSlider(d.label + if (changed) " •" else "", v, d.min, d.max, d.step, d.text(v), d.hint) { vm.setParam(id, d.key, it) }
        if (changed) TextButton(onClick = { vm.setParam(id, d.key, d.def) }, modifier = Modifier.padding(bottom = 2.dp)) { Text("Standard (${d.text(d.def)})") }
    }
}

/** Karte „Situation einstellen“: eigene Werte je Situation, gespeichert auf dem Handy (1.5, 1.13 gegliedert). */
@Composable
fun ScenarioParamsCard(vm: LabViewModel, id: ScenarioId) {
    val all by vm.scenParams.collectAsState()
    val defs = id.params
    if (defs.isEmpty()) return
    val p = all[id] ?: emptyMap()
    val std = isDefaultParams(id, p)
    val nChanged = defs.count { abs(scenarioParam(id, p, it.key) - it.def) > 1e-9 }
    CollapsibleCard("Situation einstellen", if (std) "Standard" else "$nChanged angepasst", initiallyOpen = false, help = Help.scenarioKey(id)) {
        val own = defs.filter { !it.common }
        if (own.isNotEmpty()) {
            Text("Diese Situation", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            for (d in own) ParamControl(vm, id, d, scenarioParam(id, p, d.key))
        }
        Text("Tempo und Fahrbahn", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp))
        for (d in defs.filter { it.common }) ParamControl(vm, id, d, scenarioParam(id, p, d.key))
        BodyText("Wird beim Ansehen gerechnet, aktuelles Setup und Serie mit denselben Werten. Gespeichert auf dem Handy. Angepasste Situationen zählen nicht zum Setup-Index, der bleibt mit Standardwerten vergleichbar.")
        OutlinedButton(onClick = { vm.resetParams(id) }, enabled = !std, modifier = Modifier.padding(top = 6.dp)) { Text("Alles auf Standard") }
    }
}

private fun leanText(l: Double) = when {
    abs(l) < 0.5 -> "aufrecht"
    l > 0 -> "${fmt(l, 0)}° rechts"
    else -> "${fmt(-l, 0)}° links"
}

/** Kurzbeschreibung eines Abschnitts, z. B. „1,5 s · aufrecht · Bremsen 0,60 g · Bremsrippen (7 Stück)“. */
fun segmentSummary(s: Segment): String {
    val long = when (s.long) {
        LongMode.HOLD -> "Tempo halten"
        LongMode.GAS -> "Gas ${fmt(s.g, 2)} g"
        LongMode.BRAKE -> "Bremsen ${fmt(s.g, 2)} g" + if (s.vTo > 0) " bis ${fmt(s.vTo, 0)} km/h" else ""
        LongMode.COAST -> "Gas zu"
    }
    val feat = if (s.feature == Feature.NONE) "" else " · " + s.feature.label
    return "${fmt(s.dur, 1)} s · ${leanText(s.lean)} · $long$feat"
}

/** Baukasten für die eigene Strecke (Situation „Eigene“). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseBuilderCard(vm: LabViewModel) {
    val c by vm.draft.collectAsState()
    var open by rememberSaveable { mutableIntStateOf(-1) }
    fun put(i: Int, s: Segment) = vm.setDraft(c.copy(segments = c.segments.toMutableList().also { it[i] = s.sanitized() }))
    CollapsibleCard("Strecke bauen", "${c.segments.size} Abschnitte · ${fmt(c.duration, 1)} s", initiallyOpen = true) {
        BodyText("Die Strecke besteht aus Abschnitten hintereinander. In jedem legst du Dauer, Schräglage, Gas oder Bremse und ein Hindernis fest. Das Hindernis liegt kurz nach Beginn seines Abschnitts. Hier gibt es keine Grenze für die Schräglage: zu viel für die Reifen führt zum Rutschen oder Sturz.")
        LabeledSlider("Hanging-off", c.hang * 100, 0.0, 100.0, 10.0, "${fmt(c.hang * 100, 0)} %", "0 = Fahrer geht mit, 100 = hängt weit nach innen") {
            vm.setDraft(c.copy(hang = (it / 100).coerceIn(0.0, 1.0)))
        }
        c.segments.forEachIndexed { i, s ->
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = if (open == i) "Zuklappen" else "Bearbeiten") { open = if (open == i) -1 else i }
                ) {
                    Text("Abschnitt ${i + 1}", style = MaterialTheme.typography.titleSmall)
                    BodyText(segmentSummary(s))
                }
                FilledTonalIconButton(
                    onClick = { vm.setDraft(c.copy(segments = c.segments.toMutableList().also { java.util.Collections.swap(it, i, i - 1) })); if (open == i) open = i - 1 },
                    enabled = i > 0, modifier = Modifier.size(40.dp).semantics { contentDescription = "Abschnitt ${i + 1} nach oben" }
                ) { Text("↑") }
                FilledTonalIconButton(
                    onClick = { vm.setDraft(c.copy(segments = c.segments.toMutableList().also { java.util.Collections.swap(it, i, i + 1) })); if (open == i) open = i + 1 },
                    enabled = i < c.segments.size - 1, modifier = Modifier.padding(start = 4.dp).size(40.dp).semantics { contentDescription = "Abschnitt ${i + 1} nach unten" }
                ) { Text("↓") }
                FilledTonalIconButton(
                    onClick = { vm.setDraft(c.copy(segments = c.segments.filterIndexed { k, _ -> k != i })); open = -1 },
                    enabled = c.segments.size > 1, modifier = Modifier.padding(start = 4.dp).size(40.dp).semantics { contentDescription = "Abschnitt ${i + 1} löschen" }
                ) { Text("✕") }
            }
            if (open == i) SegmentEditor(s) { put(i, it) }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                vm.setDraft(c.copy(segments = c.segments + Segment(2.0))); open = c.segments.size
            }, enabled = c.segments.size < Course.MAX_SEGMENTS) { Text("Abschnitt anhängen") }
            OutlinedButton(onClick = { vm.setDraft(Course.DEFAULT); open = -1 }) { Text("Beispielstrecke") }
        }
        BodyText("Höchstens ${Course.MAX_SEGMENTS} Abschnitte und ${fmt(Course.MAX_SEGMENTS * 15.0, 0)} s. Lange Strecken brauchen auf dem Handy einige Sekunden.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SegmentEditor(s: Segment, onChange: (Segment) -> Unit) {
    Column(Modifier.padding(start = 8.dp)) {
        LabeledSlider("Dauer", s.dur, 0.5, 15.0, 0.5, "${fmt(s.dur, 1)} s") { onChange(s.copy(dur = it)) }
        LabeledSlider("Schräglage", s.lean, -55.0, 55.0, 1.0, leanText(s.lean), "links ← 0 → rechts; über rund 45° reicht die Haftung auch trocken nicht mehr") { onChange(s.copy(lean = it)) }
        Text("Fahrer", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in LongMode.entries) FilterChip(selected = s.long == m, onClick = {
                val g = when (m) { LongMode.GAS -> if (s.g > 0) s.g else 0.4; LongMode.BRAKE -> if (s.g > 0) s.g else 0.6; else -> 0.0 }
                onChange(s.copy(long = m, g = g))
            }, label = { Text(m.label) })
        }
        when (s.long) {
            LongMode.GAS -> LabeledSlider("Beschleunigung", s.g, 0.05, 1.2, 0.05, "${fmt(s.g, 2)} g", "Mehr als der Motor im Gang hergibt geht nicht; steigt das Vorderrad, nimmt der Fahrer Gas weg") { onChange(s.copy(g = it)) }
            LongMode.BRAKE -> {
                LabeledSlider("Verzögerung", s.g, 0.05, 1.5, 0.05, "${fmt(s.g, 2)} g", "Ohne ABS: über rund 1,1 g blockiert das Vorderrad oder das Heck hebt ab") { onChange(s.copy(g = it)) }
                LabeledSlider("Bremsen bis", s.vTo, 0.0, 250.0, 10.0, if (s.vTo <= 0) "ganze Dauer" else "${fmt(s.vTo, 0)} km/h", "Ab diesem Tempo hält der Fahrer das Tempo") { onChange(s.copy(vTo = it)) }
            }
            else -> {}
        }
        var menu by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text("Hindernis", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Column {
                OutlinedButton(onClick = { menu = true }) { Text(s.feature.label) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    for (f in Feature.entries) DropdownMenuItem(text = { Text(f.label) }, onClick = {
                        menu = false; onChange(s.copy(feature = f, fH = f.hDef, fL = f.lDef))
                    })
                }
            }
        }
        val f = s.feature
        if (f.hLabel != null) LabeledSlider(f.hLabel, s.fH, f.hMin, f.hMax, if (f.hMax - f.hMin > 200) 10.0 else 1.0, "${fmt(s.fH, 0)} mm") { onChange(s.copy(fH = it)) }
        if (f.lLabel != null) {
            val st = if (f.lMax - f.lMin > 20) 1.0 else 0.05
            LabeledSlider(f.lLabel, s.fL, f.lMin, f.lMax, st, if (f.lLabel.endsWith("(mm)")) "${fmt(s.fL, 0)} mm" else "${fmt(s.fL, if (st < 1) 2 else 0)} m") { onChange(s.copy(fL = it)) }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Gespeicherte Strecken: speichern unter Namen, laden, löschen (höchstens 30). */
@Composable
fun CourseLibraryCard(vm: LabViewModel) {
    val list by vm.courses.collectAsState()
    val draft by vm.draft.collectAsState()
    var name by rememberSaveable(draft.name) { mutableStateOf(draft.name) }
    var del by remember { mutableStateOf<Course?>(null) }
    CollapsibleCard("Strecken speichern", if (list.isEmpty()) "keine" else "${list.size}", initiallyOpen = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { vm.saveCourse(name) }, modifier = Modifier.padding(start = 8.dp)) { Text("Speichern") }
        }
        if (list.isEmpty()) BodyText("Noch keine Strecken gespeichert. Gleicher Name überschreibt.", Modifier.padding(top = 6.dp))
        for (c in list) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.name, style = MaterialTheme.typography.bodyLarge)
                    BodyText("${c.segments.size} Abschnitte · ${fmt(c.duration, 1)} s")
                }
                TextButton(onClick = { vm.loadCourse(c) }) { Text("Laden") }
                TextButton(onClick = { del = c }) { Text("Löschen") }
            }
        }
    }
    del?.let { c ->
        AlertDialog(
            onDismissRequest = { del = null },
            title = { Text("Strecke „${c.name}“ löschen?") },
            confirmButton = { TextButton(onClick = { vm.deleteCourse(c); del = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Abbrechen") } }
        )
    }
}
