package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.Tab
import de.k7labor.fahrwerk.data.Help
import de.k7labor.fahrwerk.physics.Controls
import de.k7labor.fahrwerk.physics.Physics
import de.k7labor.fahrwerk.physics.Profile
import de.k7labor.fahrwerk.physics.ScenarioId
import de.k7labor.fahrwerk.physics.fmt
import kotlin.math.abs

/** Unterschied als „▲ 0,3“, „▼ 1,2“ oder „=“ (unter 0,05 Punkten). */
fun deltaText(d: Double): String = when {
    abs(d) < 0.05 -> "="
    d > 0 -> "▲ ${fmt(d, 1)}"
    else -> "▼ ${fmt(-d, 1)}"
}

/** Übersicht (1.7): Setup-Index, Noten je Fahrsituation, Durchhang, Geometrie, Prüfprotokoll. */
@Composable
fun CockpitScreen(vm: LabViewModel) {
    val st by vm.setup.collectAsState()
    val run by vm.run.collectAsState()
    val stock by vm.stockRun.collectAsState()
    val prev by vm.prevRun.collectAsState()
    val busy by vm.busy.collectAsState()
    val speed by vm.speed.collectAsState()
    val tipSeen by vm.helpTipSeen.collectAsState()
    val recBusy by vm.recBusy.collectAsState()
    val lab = LocalLabColors.current
    val sim = remember(st) { Physics.staticState(st) }
    val stockSim = remember(st) { Physics.staticState(st.toStockKeepLoad()) }
    val pose = remember(sim) { Physics.pose(sim.veh, sim.q[0], sim.q[1], sim.q[2], sim.q[3], sim.q[4]) }
    val stockPose = remember(stockSim) { Physics.pose(stockSim.veh, stockSim.q[0], stockSim.q[1], stockSim.q[2], stockSim.q[3], stockSim.q[4]) }
    val nChanged = Controls.all.count { !it.isLoad && st.isChanged(it.key) }

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
            if (!tipSeen) TipCard(onDismiss = { vm.dismissHelpTip() })
        }
        item { HeroCard(run?.overall, stock?.overall, prev?.overall, st.profile.label, nChanged) }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (p in Profile.entries) FilterChip(
                    selected = st.profile == p, onClick = { vm.setProfile(p) }, label = { Text(p.label) },
                    modifier = Modifier.helpClick("profile") { vm.setProfile(p) }
                )
            }
        }
        item {
            SectionCard("Fahrsituationen", help = "tiles", trailing = {
                Text("bei ${fmt(run?.speedKmh?.takeIf { it > 0 } ?: speed, 0)} km/h", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }) {
                val ids = ScenarioId.CLASSIC
                for (row in ids.chunked(3)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (id in row) {
                            val cur = run?.results?.get(id)?.score
                            val ref = stock?.results?.get(id)?.score
                            val before = prev?.results?.get(id)?.score
                            ScoreTile(
                                title = id.short + if (id.scored) "" else " *",
                                score = cur,
                                delta = if (cur != null && before != null) cur - before else null,
                                sub = ref?.let { "Serie ${fmt(it, 0)}" } ?: "Serie …",
                                helpKey = Help.scenarioKey(id),
                                modifier = Modifier.weight(1f),
                                onClick = { vm.showScenario(id) }
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                BodyText("▲ ▼ Wirkung der letzten Änderung · antippen = im Prüfstand ansehen · lange drücken = Erklärung · * zählt nicht zum Index", Modifier.padding(top = 4.dp))
            }
        }
        item {
            SectionCard("Durchhang und Geometrie", help = "sag") {
                SagBar("Durchhang vorn (Fahrer drauf)", run?.sags?.sagF, st.profile.sagWinF, 60.0)
                SagBar("Durchhang hinten (Fahrer drauf)", run?.sags?.sagR, st.profile.sagWinR, 60.0)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GeoTile("Lenkkopf", "${fmt(pose.rakeDeg, 2)}°", "Serie ${fmt(stockPose.rakeDeg, 2)}°", "rake", Modifier.weight(1f))
                    GeoTile("Nachlauf", "${fmt(pose.trailMm, 1)} mm", "Serie ${fmt(stockPose.trailMm, 1)}", "trail", Modifier.weight(1f))
                    GeoTile("Radstand", "${fmt(pose.wheelbaseMm, 0)} mm", "Serie ${fmt(stockPose.wheelbaseMm, 0)}", "wheelbase", Modifier.weight(1f))
                }
                BodyText("Im Stand mit Fahrer. Werk ohne Fahrer: 23,75° · 98 mm · 1415 mm. Sitzhöhe mit Fahrer ${fmt(pose.seatMm, 0)} mm.", Modifier.padding(top = 6.dp))
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.requestRecommendation() }, enabled = !recBusy, modifier = Modifier.weight(1f)) {
                    Text(if (recBusy) "Rechne…" else "Empfehlung", maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                }
                OutlinedButton(onClick = { vm.tab.value = Tab.SETUP }, modifier = Modifier.weight(1f)) { Text("Einstellen", maxLines = 1, softWrap = false) }
                OutlinedButton(onClick = { vm.loadStock() }, modifier = Modifier.weight(1f)) { Text("Serie laden", maxLines = 1, softWrap = false) }
            }
        }
        item {
            val r = run
            SectionCard("Prüfprotokoll", help = "index") {
                if (r == null) BodyText("Rechnet…") else for (n in Physics.insights(st, r)) NoteCard(n)
                BodyText("Alle Ergebnisse sind Modellrechnungen mit gekennzeichneten Annahmen (Mehr → Daten). Änderungen am echten Motorrad immer in kleinen Schritten und mit Probefahrt prüfen.")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    RecommendationDialog(vm)
}

@Composable
private fun TipCard(onDismiss: () -> Unit) {
    val lab = LocalLabColors.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(22.dp)).background(lab.tip).padding(16.dp)
    ) {
        Row {
            Icon(LabIcons.Bulb, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
            Column(Modifier.padding(start = 12.dp)) {
                Text("Neu: Erklärungen überall", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tippe auf ⓘ oder drücke lange auf einen Wert, eine Kachel oder einen Einsteller, dann erscheint eine Erklärung mit Praxis-Tipp. Das Fragezeichen oben öffnet das Glossar mit Suche.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Verstanden") }
    }
}

@Composable
private fun HeroCard(overall: Double?, stock: Double?, prev: Double?, profile: String, nChanged: Int) {
    val lab = LocalLabColors.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(lab.heroStart, lab.heroEnd))).helpClick("index").padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ScoreGauge(overall, stock, width = 150.dp, onHero = true)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            val dim = Color.White.copy(alpha = 0.75f)
            Text("SETUP-INDEX", style = MaterialTheme.typography.labelMedium, color = dim, fontWeight = FontWeight.SemiBold)
            Text(profile, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 4.dp))
            HeroLine("gegen Serie", if (overall != null && stock != null) signed(overall - stock) else "…")
            if (prev != null && overall != null) HeroLine("letzte Änderung", deltaText(overall - prev))
            HeroLine("geändert", if (nChanged == 0) "Serie" else if (nChanged == 1) "1 Einsteller" else "$nChanged Einsteller")
        }
    }
}

private fun signed(d: Double): String = if (abs(d) < 0.5) "±0" else if (d > 0) "+${fmt(d, 0)}" else "−${fmt(-d, 0)}"

@Composable
private fun HeroLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ScoreTile(title: String, score: Double?, delta: Double?, sub: String, helpKey: String, modifier: Modifier, onClick: () -> Unit) {
    val lab = LocalLabColors.current
    val c = score?.let { when { it >= 80 -> lab.good; it >= 62 -> lab.warn; else -> lab.bad } } ?: MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(lab.tile).helpClick(helpKey, onClick).padding(horizontal = 8.dp, vertical = 8.dp)
            .semantics { contentDescription = "$title: ${score?.let { fmt(it, 0) } ?: "wird gerechnet"}, $sub" }
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(score?.let { fmt(it, 0) } ?: "…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = c)
            if (delta != null && abs(delta) >= 0.05) Text(
                "  " + deltaText(delta), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                color = if (delta > 0) lab.good else lab.bad, maxLines = 1
            )
        }
        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GeoTile(label: String, value: String, sub: String, helpKey: String, modifier: Modifier) {
    val lab = LocalLabColors.current
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(lab.tile).helpClick(helpKey).padding(horizontal = 10.dp, vertical = 6.dp)) {
        KeyValue(label, value, sub = sub)
    }
}

/** Empfehlung für das gewählte Profil (Dialog), aufrufbar aus Cockpit und Einstellen. */
@Composable
fun RecommendationDialog(vm: LabViewModel) {
    val rec by vm.recommendation.collectAsState()
    val st by vm.setup.collectAsState()
    val r = rec ?: return
    val diffs = Controls.all.filter { !it.isLoad && abs(r.setup[it.key] - st[it.key]) > 1e-9 }
    AlertDialog(
        onDismissRequest = { vm.dismissRecommendation() },
        title = { Text("Empfehlung für „${st.profile.label}“") },
        text = {
            LazyColumn {
                if (diffs.isEmpty()) item { BodyText("Dein Setup entspricht bereits der Empfehlung.") }
                items(diffs) { c -> TableRow(listOf(c.label, "${fmt(st[c.key], c.decimals)} → ${fmt(r.setup[c.key], c.decimals)} ${c.unit}"), weights = listOf(1.4f, 1f)) }
                items(r.notes) { NoteCard(it) }
                item { BodyText("Vorspannung wird mit dem vollen Modell auf den Ziel-Durchhang gerechnet. Dämpfung: Profil-Versatz und Gewichtskorrektur gegenüber Serie.") }
            }
        },
        confirmButton = { Button(onClick = { vm.applyRecommendation() }, enabled = diffs.isNotEmpty()) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = { vm.dismissRecommendation() }) { Text("Abbrechen") } }
    )
}
