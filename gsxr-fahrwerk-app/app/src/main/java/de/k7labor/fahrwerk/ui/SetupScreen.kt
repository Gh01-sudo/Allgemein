package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.data.Content
import de.k7labor.fahrwerk.physics.Controls
import de.k7labor.fahrwerk.physics.Group
import de.k7labor.fahrwerk.physics.Physics
import de.k7labor.fahrwerk.physics.Profile
import de.k7labor.fahrwerk.physics.fmt
import de.k7labor.fahrwerk.ui.bike.BikePart
import de.k7labor.fahrwerk.ui.bike.BikeScene
import de.k7labor.fahrwerk.ui.bike.PartChips
import de.k7labor.fahrwerk.ui.bike.PartPanel
import de.k7labor.fahrwerk.ui.bike.SceneHint
import de.k7labor.fahrwerk.ui.bike.SceneState
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SetupScreen(vm: LabViewModel) {
    val st by vm.setup.collectAsState()
    val run by vm.run.collectAsState()
    val busy by vm.busy.collectAsState()
    val recBusy by vm.recBusy.collectAsState()
    val sim = remember(st) { Physics.staticState(st) }
    val stockSt = remember(st) { st.toStockKeepLoad() }
    val stockSim = remember(stockSt) { Physics.staticState(stockSt) }
    val pose = remember(sim) { Physics.pose(sim.veh, sim.q[0], sim.q[1], sim.q[2], sim.q[3], sim.q[4]) }
    val stockPose = remember(stockSim) { Physics.pose(stockSim.veh, stockSim.q[0], stockSim.q[1], stockSim.q[2], stockSim.q[3], stockSim.q[4]) }
    var technical by rememberSaveable { mutableStateOf(false) }
    var selName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = selName?.let { n -> BikePart.entries.firstOrNull { it.name == n } }
    val state = remember(sim) { SceneState.fromSim(sim) }

    LazyColumn(Modifier.fillMaxWidth()) {
        stickyHeader(key = "changebar") {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
            ChangeBar(vm)
        }
        item {
            SectionCard("Dein Motorrad im Stand", help = "geometry", trailing = {
                Text("Index ${run?.overall?.let { fmt(it, 0) } ?: "…"}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.helpClick("index") { vm.tab.value = de.k7labor.fahrwerk.Tab.COCKPIT })
            }) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    SegmentedButton(selected = !technical, onClick = { technical = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Außen") }
                    SegmentedButton(selected = technical, onClick = { technical = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Technik") }
                }
                BikeScene(
                    sim.veh, state, state, { 0.0 }, 1.0, stockSim.veh to SceneState.fromSim(stockSim), technical, selected,
                    { selName = it?.name }, onScrub = null, exaggerated = false, height = 270.dp, showHeader = false,
                    scene = de.k7labor.fahrwerk.ui.bike.Scene.GARAGE
                )
                SceneHint("Bauteil oder weißen Einsteller antippen · zwei Finger = Zoom · gestrichelt = Serie")
                Spacer(Modifier.height(6.dp))
                PartChips(selected) { selName = it?.name }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SagChip("Durchhang v", run?.sags?.sagF, st.profile.sagWinF, Modifier.weight(1f))
                    SagChip("Durchhang h", run?.sags?.sagR, st.profile.sagWinR, Modifier.weight(1f))
                }
            }
        }
        if (selected != null) item {
            PartPanel(selected, sim.veh, state, st, { k, v -> vm.set(k, v) }, { k, d -> vm.step(k, d) }) { c -> AmpelMini(vm, c, st[c.key]) }
        }
        for (g in Group.entries) {
            item(key = g.name) {
                val items = Controls.all.filter { it.group == g }
                val nChanged = items.count { !it.isLoad && st.isChanged(it.key) }
                val tag = if (g == Group.LOAD) "${fmt(st.rider + st.passenger + st.luggage, 0)} kg Zuladung" else if (nChanged == 0) "Serie" else "$nChanged geändert"
                val help = when (g) { Group.LOAD -> "c:rider"; Group.FORK, Group.SHOCK -> "clicks"; Group.TYRE -> "tyrephysics"; Group.SPRING -> "spring" }
                CollapsibleCard(g.title, tag, initiallyOpen = g != Group.SPRING, help = help) {
                    if (g == Group.FORK || g == Group.SHOCK) BodyText("Klicks und Umdrehungen zählst du immer ab „ganz zu“ (im Uhrzeigersinn bis Anschlag, nicht mit Gewalt). Werte mit „unsicher“ sind Serienwerte, bei denen sich die Quellen widersprechen. ⓘ erklärt jeden Einsteller.")
                    if (g == Group.SPRING) BodyText("Nur zum Ausprobieren: andere Federn kosten Geld und Werkstattzeit. Vor dem Kauf Durchhang messen.")
                    for (c in items) ControlRow(c, st[c.key], c.key in Content.UNSURE_STOCK, { vm.set(c.key, it) }, { vm.step(c.key, it) }) { AmpelFor(vm, c, st[c.key]) }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.requestRecommendation() }, enabled = !recBusy, modifier = Modifier.weight(1f)) { Text(if (recBusy) "Rechne…" else "Empfehlung", maxLines = 1, softWrap = false) }
                OutlinedButton(onClick = { vm.loadStock() }, modifier = Modifier.weight(1f)) { Text("Serie laden", maxLines = 1, softWrap = false) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    RecommendationDialog(vm)
}

@Composable
private fun SagChip(label: String, v: Double?, win: Pair<Double, Double>, modifier: Modifier) {
    val lab = LocalLabColors.current
    val ok = v != null && Physics.inSagWindow(v, win)
    Row(
        modifier.background(lab.tile, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).helpClick("sag").padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(v?.let { "${fmt(it, 0)} mm" } ?: "…", style = MaterialTheme.typography.titleMedium, color = if (ok) lab.good else lab.warn)
    }
}
