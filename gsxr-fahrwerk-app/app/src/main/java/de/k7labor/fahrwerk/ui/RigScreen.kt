package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.physics.K7
import de.k7labor.fahrwerk.physics.PULSE_FREE
import de.k7labor.fahrwerk.physics.Physics
import de.k7labor.fahrwerk.physics.Rig
import de.k7labor.fahrwerk.physics.ScenarioId
import de.k7labor.fahrwerk.physics.ScenarioResult
import de.k7labor.fahrwerk.physics.longitudinal
import de.k7labor.fahrwerk.physics.ShakeMode
import de.k7labor.fahrwerk.physics.fmt
import de.k7labor.fahrwerk.physics.Vehicle
import de.k7labor.fahrwerk.ui.bike.BikePart
import de.k7labor.fahrwerk.ui.bike.BikeScene
import de.k7labor.fahrwerk.ui.bike.Bike3DScene
import de.k7labor.fahrwerk.ui.bike.View3D
import de.k7labor.fahrwerk.ui.bike.sceneFor
import de.k7labor.fahrwerk.ui.bike.Knob
import de.k7labor.fahrwerk.ui.bike.PartChips
import de.k7labor.fahrwerk.ui.bike.PartPanel
import de.k7labor.fahrwerk.ui.bike.SceneHint
import de.k7labor.fahrwerk.ui.bike.SceneState
import de.k7labor.fahrwerk.data.Content
import de.k7labor.fahrwerk.data.Help
import kotlin.math.abs
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

private val RIG_TABS = listOf("Fahrt", "Logger", "Rütteln", "Dämpfer", "Feder", "Lenkung")

@Composable
fun RigScreen(vm: LabViewModel) {
    var sub by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth()) {
        // Sechs Register passen bei 360 dp nicht nebeneinander: waagrecht wischbare Registerleiste, Beschriftung nie abgeschnitten
        val fullSim by vm.fullSim.collectAsState()
        if (!(fullSim && sub == 0)) PrimaryScrollableTabRow(selectedTabIndex = sub, edgePadding = 8.dp) {
            RIG_TABS.forEachIndexed { i, t ->
                Tab(selected = sub == i, onClick = { sub = i }, text = { Text(t, maxLines = 1, softWrap = false) })
            }
        }
        when (sub) {
            0 -> DriveRig(vm)
            1 -> LoggerRig(vm)
            2 -> ShakeRig(vm)
            3 -> DamperRig(vm)
            4 -> SpringRig(vm)
            else -> StabilityRig(vm)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DriveRig(vm: LabViewModel) {
    val run by vm.run.collectAsState()
    val stock by vm.stockRun.collectAsState()
    val busy by vm.busy.collectAsState()
    val st by vm.setup.collectAsState()
    val speed by vm.speed.collectAsState()
    val scen by vm.scenario.collectAsState()
    val lab = LocalLabColors.current
    val extra by vm.extra.collectAsState()
    val extraBusy by vm.extraBusy.collectAsState()
    val scenParams by vm.scenParams.collectAsState()
    // Klassische Situationen mit Standardwerten kommen aus dem Gesamtlauf, alles andere rechnet das Modell beim Ansehen
    val main = remember(scen, scenParams) { vm.inMainRun(scen) }
    val ex = extra?.takeIf { it.first.id == scen }
    // 1.9: Die gezeigte Situation kommt als Erstes aus der Rechnung, noch bevor alle anderen fertig sind
    val focus by vm.focus.collectAsState()
    val fr = focus?.takeIf { main && it.res.id == scen }
    val res = if (main) fr?.res ?: run?.results?.get(scen) else ex?.first
    // Zur Vorschau gehört die Serie mit derselben Beladung und demselben Tempo, nicht die des vorigen Gesamtlaufs
    val sres = if (main) fr?.stock ?: stock?.results?.get(scen) else ex?.second
    DisposableEffect(Unit) { vm.rigActive.value = true; onDispose { vm.rigActive.value = false } }
    // „Vorher“ (1.6, 1.9): das Ergebnis dieser Situation vor dem letzten Bedienvorgang. Beim Ziehen eines Reglers
    // bleibt es der Stand vor dem Ziehen, nicht das letzte Zwischenergebnis.
    val epoch by vm.editEpoch.collectAsState()
    // Fahrzeug immer zu dem Setup bauen, mit dem der gezeigte Verlauf gerechnet wurde
    val runSt = if (main) fr?.setup ?: run?.setup ?: st else st
    // Beim Öffnen (z. B. über die Änderungsleiste) gleich mit dem Stand vor der letzten Änderung vergleichen
    var prevShot by remember(scen) {
        mutableStateOf(
            vm.prevRun.value?.takeIf { main && vm.changes.value.isNotEmpty() }?.let { p -> p.results[scen]?.let { Shot(it, p.setup, -1) } }
        )
    }
    var lastShot by remember(scen) { mutableStateOf<Shot?>(null) }
    LaunchedEffect(res) {
        val r = res ?: return@LaunchedEffect
        val last = lastShot
        if (last != null && last.res !== r && (last.epoch != epoch || prevShot == null)) prevShot = last
        lastShot = Shot(r, runSt, epoch)
    }
    val prevRes = prevShot?.res
    // 1.9: gestrichelt standardmäßig „Vorher“, sobald es das gibt; sonst Serie
    var refPrev by rememberSaveable { mutableStateOf(true) }
    val usePrev = refPrev && prevRes != null
    val ref = if (usePrev) prevRes else sres
    val refName = if (usePrev) "Vorher" else "Serie"

    val calm by vm.calm.collectAsState()
    var playing by remember { mutableStateOf(!calm) }
    var exaggerate by rememberSaveable { mutableStateOf(false) }
    var rate by rememberSaveable { mutableFloatStateOf(0.25f) }
    var technical by rememberSaveable { mutableStateOf(false) }
    var threeD by rememberSaveable { mutableStateOf(false) }
    var orbit by remember { mutableStateOf(View3D.THREE_Q.orbit) }
    var ghostMode by rememberSaveable { mutableStateOf(GhostMode.PREV) }
    var quickKey by rememberSaveable { mutableStateOf("fReb") }
    var selName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = selName?.let { n -> BikePart.entries.firstOrNull { it.name == n } }
    var tPlay by remember { mutableFloatStateOf(0f) }
    var speedDraft by remember(speed) { mutableFloatStateOf(speed.toFloat()) }
    val stockRunSt = fr?.takeIf { it.stock != null }?.setup?.toStockKeepLoad() ?: stock?.setup ?: st.toStockKeepLoad()
    val veh = remember(runSt) { Vehicle(runSt, Physics.calibration) }
    val prevSt = prevShot?.setup
    val prevVeh = remember(prevSt) { prevSt?.let { Vehicle(it, Physics.calibration) } }
    val stockVeh = remember(stockRunSt) { Vehicle(stockRunSt, Physics.calibration) }
    LaunchedEffect(calm) { if (calm) playing = false }

    // Genau eine Animationsschleife, sie läuft nur solange dieser Bildschirm sichtbar ist (Review-Punkte 14/15)
    LaunchedEffect(playing, res) {
        if (!playing || res == null) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1e9f * rate
                    tPlay += dt
                    val tMax = res.trace.t[res.trace.size - 1]
                    if (tPlay > tMax) tPlay = 0f
                }
                last = now
            }
        }
    }

    // 1.10: Beim Verstellen bleibt die Simulation oben stehen; Einsteller, Messwerte und Diagramme scrollen darunter.
    // Auf niedrigen Bildschirmen (quer gehaltenes Handy) wäre darunter kaum Platz: dort standardmäßig nicht angeheftet.
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    var pinned by rememberSaveable { mutableStateOf(screenH >= 640) }
    // 1.11: Vollbild – Simulation füllt den Bildschirm, Einsteller liegen halbdurchsichtig im Bild.
    // Eine Bedingung für alles (App-Leisten, Register, Zurück, Drehen, Darstellung): vm.fullSim. Fehlt das Ergebnis
    // gerade, zeigt das Vollbild „Rechnet…“ mit Schließen-Knopf, statt die Liste ohne Leisten und ohne Ausweg.
    val full by vm.fullSim.collectAsState()
    fun setFull(v: Boolean) { vm.fullSim.value = v }
    // Vollbild endet, wenn die Fahrt-Ansicht verlassen wird; Zurück schließt es. Vollbild läuft quer (wie ein Video);
    // Drehen baut die Activity nicht neu (configChanges im Manifest), andere Wechsel (z. B. Hell/Dunkel) schon: dabei Vollbild nicht beenden
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    DisposableEffect(Unit) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                vm.fullSim.value = false
                activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
    LaunchedEffect(full) {
        activity?.requestedOrientation =
            if (full) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    androidx.activity.compose.BackHandler(enabled = full) { setFull(false) }
    // Die Liste verlässt im Vollbild die Komposition: Position hier halten, sonst steht sie nach dem Schließen wieder oben
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val sceneH = if (screenH >= 800) 230.dp else 190.dp

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // Angeheftet nur, solange unter dem Bild noch Platz für die Liste bleibt. Die Wahl überlebt das Drehen des Handys:
    // quer oder im geteilten Bildschirm schöbe das Bild sonst Einsteller und den Knopf zum Lösen ganz aus dem Bild.
    val canPin = maxHeight >= sceneH + 190.dp
    val pinNow = pinned && canPin

    // Abspielen, Bild vor/zurück, Zeitleiste; rechts im Vollbild (inFull) „Schließen“, sonst „Vollbild“ und Anheften
    val transport: @Composable (Boolean) -> Unit = { inFull ->
        val r = res
        if (r != null) {
            val tr = r.trace
            val tMax = tr.t[tr.size - 1]
            val dtS = if (tr.size > 1) tr.t[1] - tr.t[0] else 0.01f
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(onClick = { playing = false; tPlay = (tPlay - dtS).coerceAtLeast(0f) }, modifier = Modifier.size(36.dp).semantics { contentDescription = "Ein Bild zurück" }) { Text("⏮") }
                FilledTonalIconButton(onClick = { playing = !playing }, modifier = Modifier.size(36.dp).semantics { contentDescription = if (playing) "Pause" else "Abspielen" }) { Text(if (playing) "⏸" else "▶") }
                FilledTonalIconButton(onClick = { playing = false; tPlay = (tPlay + dtS).coerceAtMost(tMax) }, modifier = Modifier.size(36.dp).semantics { contentDescription = "Ein Bild vor" }) { Text("⏭") }
                Slider(value = tPlay.coerceIn(0f, tMax), onValueChange = { tPlay = it; playing = false }, valueRange = 0f..tMax,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Zeitleiste"; stateDescription = "${fmt(tPlay.toDouble(), 2)} von ${fmt(tMax.toDouble(), 2)} Sekunden" })
                Text("${fmt(tPlay.toDouble(), 2)} s", style = MaterialTheme.typography.labelMedium)
                if (inFull) FilledTonalIconButton(onClick = { setFull(false) }, modifier = Modifier.size(36.dp).semantics { contentDescription = "Vollbild schließen" }) { Text("✕") }
                else {
                    FilledTonalIconButton(onClick = { setFull(true) }, modifier = Modifier.size(36.dp).semantics { contentDescription = "Vollbild" }) { Text("⛶") }
                    if (canPin) FilledTonalIconButton(onClick = { pinned = !pinNow }, modifier = Modifier.size(36.dp).semantics { contentDescription = if (pinNow) "Bild lösen" else "Bild oben anheften" }) { Text(if (pinNow) "⇣" else "📌") }
                }
            }
        }
    }

    // Nur das Bild (2D oder 3D) in der Höhe [h]
    val sceneView: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { h ->
        val r = res
        if (r != null) {
            val tr = r.trace
            val tMax = tr.t[tr.size - 1]
            val frame = frameAt(tr.t, tr.size, tPlay)
            val k = if (exaggerate) 3.0 else 1.0
            val real = SceneState.fromTrace(r, frame)
            val drawn = if (exaggerate) SceneState.fromTrace(r, frame, k) else real
            val pr = prevRes; val pv = prevVeh
            val ghostPrev = ghostMode == GhostMode.PREV && pr != null && pv != null
            val ghost = when {
                ghostPrev -> pv!! to SceneState.fromTrace(pr!!, frameAt(pr.trace.t, pr.trace.size, tPlay), k)
                ghostMode != GhostMode.OFF && sres != null -> stockVeh to SceneState.fromTrace(sres, frameAt(sres.trace.t, sres.trace.size, tPlay), k)
                else -> null
            }
            if (threeD) {
                val roadK = if (r.lateral && r.id != ScenarioId.PULSE) drawn.roadCurvature else 0.0
                Bike3DScene(veh, drawn, { x -> r.road(x) * k }, orbit, { orbit = it }, technical, selected, { selName = it?.name }, exaggerated = exaggerate, roadCurvature = roadK, scene = sceneFor(r.id), height = h)
            } else {
                BikeScene(
                    veh, drawn, real, r.road, k, ghost, technical, selected, { selName = it?.name },
                    onScrub = { d -> tPlay = (tPlay + d * tMax).coerceIn(0f, tMax); playing = false },
                    exaggerated = exaggerate, scene = sceneFor(r.id), ghostLabel = if (ghostPrev) "Vorher" else "Serie", height = h
                )
            }
        }
    }

    // Bild der Simulation (2D oder 3D) samt Zeitleiste; oben angeheftet oder in der Liste
    val sceneBlock: @Composable (Boolean) -> Unit = { compact ->
        if (res == null) {
            // Angeheftet den Platz halten, solange die Situation rechnet: sonst springt die Liste darunter hoch und wieder herunter
            if (compact) Box(Modifier.fillMaxWidth().height(sceneH + 84.dp), contentAlignment = Alignment.Center) { BodyText("Rechnet…") }
            else BodyText("Rechnet…", Modifier.padding(16.dp))
        } else {
            DeltaStrip(res, prevRes, sres, compact)
            sceneView(if (compact) sceneH else 300.dp)
            transport(false)
        }
    }

    if (full) {
        // Vollbild (1.11): Bild über den ganzen Bildschirm, oben die Deltas, unten Einsteller und Zeitleiste halbdurchsichtig
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            if (res == null) {
                // Situation rechnet (noch) – im Vollbild bleiben, aber immer mit Ausweg
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { BodyText("Rechnet…") }
                FilledTonalIconButton(
                    onClick = { setFull(false) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(36.dp).semantics { contentDescription = "Vollbild schließen" }
                ) { Text("✕") }
            } else {
                // Bild zwischen Deltaleiste oben und Bedienleiste unten (halbdurchsichtig), damit nichts Wichtiges verdeckt wird
                val panelH = 112.dp
                val bandH = 44.dp  // Deltas oben; das Bild liegt zwischen Deltas und Bedienleiste, damit Kopfzeile, Radlasten und Hinweise frei bleiben
                val sceneFullH = maxHeight - panelH - bandH
                Box(Modifier.align(Alignment.TopStart).padding(top = bandH)) { sceneView(sceneFullH) }
                Column(
                    Modifier.fillMaxWidth().align(Alignment.TopStart).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    DeltaStrip(res, prevRes, sres, true)
                    if (busy || extraBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Column(
                    Modifier.fillMaxWidth().height(panelH).align(Alignment.BottomStart).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    QuickAdjustBar(vm, st, quickKey) { quickKey = it }
                    transport(true)
                }
            }
        }
        return@BoxWithConstraints
    }

    Column(Modifier.fillMaxSize()) {
        if (busy || extraBusy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
        if (pinNow) Column(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 4.dp)
        ) { sceneBlock(true) }
    LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState) {
        // Nie 0 dp hoch: eine leere erste Zeile überspringt die Liste, sie hinge dann am Eintrag darunter, und die Leiste
        // „Letzte Änderung“ mit Rückgängig erschiene nach dem Verstellen oberhalb des sichtbaren Bereichs
        item(key = "changebar") { Box(Modifier.fillMaxWidth().heightIn(min = 1.dp)) { ChangeBar(vm) } }
        // Auch während eine Situation rechnet: sonst rutscht die Situationswahl darunter beim Umschalten hoch und wieder herunter
        item(key = "quick") {
            SectionCard { QuickAdjust(vm, st, quickKey) { quickKey = it } }
        }
        item {
            SectionCard("Fahrsituation", help = Help.scenarioKey(scen)) {
                ScenarioPicker(scen) { vm.scenario.value = it; tPlay = 0f }
                BodyText(scen.title + ": " + scen.info, Modifier.padding(top = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tempo ${fmt(speedDraft.toDouble(), 0)} km/h", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = speedDraft, onValueChange = { speedDraft = (Math.round(it / 10f) * 10f).coerceIn(30f, 250f) }, onValueChangeFinished = { vm.setSpeed(speedDraft.toDouble()) },
                        valueRange = 30f..250f, modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                }
            }
        }
        if (scen == ScenarioId.CUSTOM) {
            item { CourseBuilderCard(vm) }
            item { CourseLibraryCard(vm) }
        }
        // 1.13: auch die eigene Strecke hat eigenes Tempo und eigene Fahrbahn-Haftung
        item { ScenarioParamsCard(vm, scen) }
        if (extraBusy && !main) item { BodyText("„${scen.short}“ rechnet…", Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        item {
            SectionCard("Prüfstand-Ansicht", help = "v:gestures") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    SegmentedButton(selected = !threeD && !technical, onClick = { threeD = false; technical = false }, shape = SegmentedButtonDefaults.itemShape(0, 3)) { Text("Außen") }
                    SegmentedButton(selected = !threeD && technical, onClick = { threeD = false; technical = true }, shape = SegmentedButtonDefaults.itemShape(1, 3)) { Text("Technik") }
                    SegmentedButton(selected = threeD, onClick = { threeD = true }, shape = SegmentedButtonDefaults.itemShape(2, 3)) { Text("3D") }
                }
                if (!pinNow) sceneBlock(false)
                if (threeD) {
                    SceneHint("Ein Finger dreht · zwei Finger = Abstand · Bauteil antippen · doppelt tippen = zurück")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (v in View3D.entries) FilterChip(selected = orbit == v.orbit, onClick = { orbit = v.orbit }, label = { Text(v.label) })
                        FilterChip(selected = technical, onClick = { technical = !technical }, label = { Text("Durchsichtig") })
                    }
                } else SceneHint("Bauteil oder weißen Einsteller antippen · waagrecht wischen = Zeit · zwei Finger = Zoom")
                if (canPin) Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = pinNow, onCheckedChange = { pinned = it }); Text(" Bild beim Scrollen oben festhalten")
                }
                // Stufenlose Zeitlupe (1.5): Echtzeit bis 1/100, logarithmisch
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Zeitlupe", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = (-kotlin.math.log10(rate)).coerceIn(0f, 2f), onValueChange = { rate = Math.pow(10.0, -it.toDouble()).toFloat() },
                        valueRange = 0f..2f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            .semantics { contentDescription = "Zeitlupe"; stateDescription = rateText(rate) }
                    )
                    Text(rateText(rate), style = MaterialTheme.typography.bodyLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((r, l) in listOf(1f to "Echtzeit", 0.25f to "¼", 0.1f to "⅒", 0.02f to "1/50")) FilterChip(selected = abs(rate - r) < r * 0.02f, onClick = { rate = r }, label = { Text(l) })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                    Text("Geisterbild", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.align(Alignment.CenterVertically))
                    for (g in GhostMode.entries) FilterChip(selected = ghostMode == g, onClick = { ghostMode = g }, label = { Text(g.label) })
                }
                if (ghostMode == GhostMode.PREV && prevRes == null) BodyText("„Vorher“ erscheint, sobald du etwas verstellst. Bis dahin zeigt das Geisterbild die Serie.")
                FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = exaggerate, onCheckedChange = { exaggerate = it }); Text(" Bewegung ×3") }
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = calm, onCheckedChange = { vm.setCalm(it) }); Text(" Ruhige Darstellung") }
                }
                if (calm) BodyText("Ruhige Darstellung: Nichts läuft von selbst. Mit „▶“, der Zeitleiste oder Wischen im Bild weiterschalten.")
                Spacer(Modifier.height(6.dp))
                PartChips(selected) { selName = it?.name }
            }
        }
        if (res != null && selected != null) item {
            val frame = frameAt(res.trace.t, res.trace.size, tPlay)
            PartPanel(selected, veh, SceneState.fromTrace(res, frame), st, { k, v -> vm.set(k, v) }, { k, d -> vm.step(k, d) }) { c -> AmpelMini(vm, c, st[c.key]) }
        }
        if (res != null && sres != null && ref != null) {
            item { KpiTable(res, sres, prevRes) }
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Gestrichelt im Diagramm:", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        FilterChip(selected = usePrev, onClick = { refPrev = true }, enabled = prevRes != null, label = { Text("Vorher") })
                        FilterChip(selected = !usePrev, onClick = { refPrev = false }, label = { Text("Serie") }, modifier = Modifier.padding(start = 6.dp))
                    }
                    if (prevRes == null) BodyText("„Vorher“ gibt es, sobald du nach dem Öffnen dieser Situation etwas verstellst.")
                }
            }
            item {
                SectionCard("Federweg", help = "m:travel") {
                    val n = res.trace.size
                    LineChart(
                        listOf(
                            Series("Gabel", res.trace.t.toD(n), res.trace.sF.toD(n), lab.front),
                            Series("Heck (Rad)", res.trace.t.toD(n), res.trace.xR.toD(n), lab.rear),
                            Series("Gabel $refName", ref.trace.t.toD(ref.trace.size), ref.trace.sF.toD(ref.trace.size), lab.front.copy(alpha = 0.55f), dashed = true),
                            Series("Heck $refName", ref.trace.t.toD(ref.trace.size), ref.trace.xR.toD(ref.trace.size), lab.rear.copy(alpha = 0.55f), dashed = true)
                        ), "Zeit s", "Federweg mm", yMin = -5.0, yMax = 135.0, cursorX = tPlay.toDouble(), onScrub = { tPlay = it.toFloat(); playing = false },
                        hLines = listOf(K7.TRAVEL_F_MM to "Gabel Ende 125", K7.TRAVEL_R_MM to "Heck Ende 130")
                    )
                }
            }
            item {
                SectionCard("Radlast", help = "m:cv") {
                    val n = res.trace.size
                    LineChart(
                        listOf(
                            Series("vorn", res.trace.t.toD(n), DoubleArray(n) { res.trace.fzF[it] / 1000.0 }, lab.front),
                            Series("hinten", res.trace.t.toD(n), DoubleArray(n) { res.trace.fzR[it] / 1000.0 }, lab.rear),
                            Series("vorn $refName", ref.trace.t.toD(ref.trace.size), DoubleArray(ref.trace.size) { ref.trace.fzF[it] / 1000.0 }, lab.front.copy(alpha = 0.5f), dashed = true),
                            Series("hinten $refName", ref.trace.t.toD(ref.trace.size), DoubleArray(ref.trace.size) { ref.trace.fzR[it] / 1000.0 }, lab.rear.copy(alpha = 0.5f), dashed = true)
                        ), "Zeit s", "Radlast kN", yMin = 0.0, cursorX = tPlay.toDouble(), onScrub = { tPlay = it.toFloat(); playing = false }, yDecimals = 1
                    )
                    BodyText("Je ruhiger die Radlast, desto mehr Haftung. Null heißt: Rad ohne Bodenkontakt.")
                }
            }
            item {
                SectionCard("Nicken und Tempo", help = "m:pitch") {
                    val n = res.trace.size
                    LineChart(
                        listOf(
                            Series("Nickwinkel °", res.trace.t.toD(n), res.trace.pitch.toD(n), lab.extra),
                            Series(refName, ref.trace.t.toD(ref.trace.size), ref.trace.pitch.toD(ref.trace.size), lab.stock, dashed = true)
                        ), "Zeit s", "Nicken ° (+ = Front hoch)", cursorX = tPlay.toDouble(), onScrub = { tPlay = it.toFloat(); playing = false }, yDecimals = 1, height = 150.dp
                    )
                    if (res.id.longitudinal || res.id == ScenarioId.LAP || res.id == ScenarioId.CUSTOM) {
                        LineChart(
                            listOf(
                                Series("Schlupf vorn %", res.trace.t.toD(n), DoubleArray(n) { res.trace.slipF[it] * 100.0 }, lab.front),
                                Series("Schlupf hinten %", res.trace.t.toD(n), DoubleArray(n) { res.trace.slipR[it] * 100.0 }, lab.rear)
                            ), "Zeit s", "Reifenschlupf % (− = Bremsen)", cursorX = tPlay.toDouble(), onScrub = { tPlay = it.toFloat(); playing = false }, height = 150.dp
                        )
                        BodyText("Haftmaximum bei rund ±13 % Schlupf. Unter −25 % gilt das Rad als blockierend, über +25 % als durchdrehend.")
                    }
                }
            }
            if (res.lateral) item {
                SectionCard("Schräglage und Lenkung", help = "m:lean") {
                    val n = res.trace.size; val m = ref.trace.size
                    val t = res.trace.t.toD(n); val ts = ref.trace.t.toD(m)
                    val scrub: (Double) -> Unit = { tPlay = it.toFloat(); playing = false }
                    LineChart(
                        listOf(
                            Series("Schräglage °", t, res.trace.lean.toD(n), lab.extra),
                            Series(refName, ts, ref.trace.lean.toD(m), lab.stock, dashed = true)
                        ), "Zeit s", "Schräglage ° (+ = rechts)", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 0, height = 150.dp
                    )
                    LineChart(
                        listOf(
                            Series("Lenkwinkel °", t, res.trace.steer.toD(n), lab.front),
                            Series(refName, ts, ref.trace.steer.toD(m), lab.front.copy(alpha = 0.5f), dashed = true)
                        ), "Zeit s", "Lenkwinkel ° (+ = links)", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 1, height = 150.dp
                    )
                    LineChart(
                        listOf(
                            Series("Lenkmoment Nm", t, res.trace.steerTq.toD(n), lab.rear),
                            Series(refName, ts, ref.trace.steerTq.toD(m), lab.rear.copy(alpha = 0.5f), dashed = true)
                        ), "Zeit s", "Lenkmoment Fahrer Nm", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 0, height = 150.dp
                    )
                    MoreText(
                        if (scen != ScenarioId.PULSE) "Zum Einlenken nach rechts drückt der Fahrer den Lenker erst kurz nach links (Gegenlenken), dann kippt das Motorrad in die Kurve. In der Schräglage steht der Lenker leicht zur Kurve hin."
                        else "Nach dem Schlag bleiben die Hände bis ${fmt(PULSE_FREE, 1)} s locker (Lenkmoment null). Schnelles Hin und Her des Lenkers ist Lenkerschlagen, langsames Schaukeln des ganzen Motorrads ist Pendeln."
                    )
                }
            }
            if (res.lateral) item {
                SectionCard("Seitenhaftung", help = "m:latuse") {
                    val n = res.trace.size
                    val t = res.trace.t.toD(n)
                    val scrub: (Double) -> Unit = { tPlay = it.toFloat(); playing = false }
                    LineChart(
                        listOf(
                            Series("vorn %", t, DoubleArray(n) { res.trace.useF[it] * 100.0 }, lab.front),
                            Series("hinten %", t, DoubleArray(n) { res.trace.useR[it] * 100.0 }, lab.rear)
                        ), "Zeit s", "Haftungsausnutzung %", yMin = 0.0, yMax = 105.0, cursorX = tPlay.toDouble(), onScrub = scrub, height = 150.dp,
                        hLines = listOf(100.0 to "Haftgrenze")
                    )
                    LineChart(
                        listOf(
                            Series("vorn °", t, res.trace.slipAngF.toD(n), lab.front),
                            Series("hinten °", t, res.trace.slipAngR.toD(n), lab.rear)
                        ), "Zeit s", "Schräglaufwinkel °", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 1, height = 150.dp
                    )
                    MoreText("Haftungsausnutzung: wie viel der verfügbaren Reifenhaftung (Längs- und Seitenkraft zusammen) gerade genutzt wird. Schräglaufwinkel: wie weit die Laufrichtung des Reifens von seiner Blickrichtung abweicht, typisch 1–4°. Wellen nehmen kurz Radlast weg, dann steigt die Ausnutzung. Bei 100 % rutscht der Reifen: der Fahrer richtet dann etwas auf, die Linie wird weiter.")
                }
            }
            if (res.lateral) item {
                SectionCard("Rahmen und Fahrer", help = "hangoff") {
                    val n = res.trace.size; val m = ref.trace.size
                    val t = res.trace.t.toD(n)
                    val scrub: (Double) -> Unit = { tPlay = it.toFloat(); playing = false }
                    LineChart(
                        listOf(
                            Series("Oberkörper °", t, res.trace.torso.toD(n), lab.extra),
                            Series("Gesäß seitlich cm", t, DoubleArray(n) { res.trace.hip[it] * 100.0 }, lab.rear)
                        ), "Zeit s", "Fahrer (+ = rechts / links)", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 0, height = 150.dp
                    )
                    LineChart(
                        listOf(
                            Series("Rahmenverwindung °", t, res.trace.twist.toD(n), lab.front),
                            Series(refName, ref.trace.t.toD(m), ref.trace.twist.toD(m), lab.front.copy(alpha = 0.5f), dashed = true)
                        ), "Zeit s", "Verwindung Lenkkopf gegen Heck °", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 2, height = 150.dp
                    )
                    MoreText("Der Fahrer rutscht vor der Kurve mit dem Gesäß nach innen und neigt den Oberkörper mit (Hanging-off); sein Oberkörper federt auf den Bewegungen des Motorrads mit. Rahmen und Gabel verwinden sich unter der Seitenkraft um Bruchteile eines Grads. Das dämpft das Lenkerschlagen und ist ein Grund, warum ein Motorrad über 200 km/h anders reagiert.")
                }
            }
            item {
                SectionCard("Gas, Bremse und Haltung", help = "gas") {
                    val n = res.trace.size; val m = ref.trace.size
                    val t = res.trace.t.toD(n); val ts = ref.trace.t.toD(m)
                    val scrub: (Double) -> Unit = { tPlay = it.toFloat(); playing = false }
                    LineChart(
                        listOf(
                            Series("Gas %", t, DoubleArray(n) { res.trace.throttle[it] * 100.0 }, lab.rear),
                            Series("Bremse (Vorgabe) %g", t, DoubleArray(n) { res.trace.brakeG[it] * 100.0 }, lab.front),
                            Series("geduckt %", t, DoubleArray(n) { res.trace.tuck[it] * 100.0 }, lab.extra)
                        ), "Zeit s", "Gas, Bremse, Haltung %", yMin = 0.0, cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 0, height = 150.dp
                    )
                    LineChart(
                        listOf(
                            Series("Tempo km/h", t, res.trace.speed.toD(n), lab.extra),
                            Series(refName, ts, ref.trace.speed.toD(m), lab.stock, dashed = true)
                        ), "Zeit s", "Tempo km/h", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 0, height = 150.dp
                    )
                    LineChart(
                        listOf(
                            Series("Gabelbiegung mm", t, res.trace.bend.toD(n), lab.front),
                            Series(refName, ts, ref.trace.bend.toD(m), lab.front.copy(alpha = 0.5f), dashed = true)
                        ), "Zeit s", "Gabel biegt sich längs mm (+ = Achse vor)", cursorX = tPlay.toDouble(), onScrub = scrub, yDecimals = 1, height = 150.dp
                    )
                    MoreText("Gas: Anteil der Kraft, die Motor und Gang gerade hergeben. Der Fahrer nimmt Gas zurück, wenn das Vorderrad steigt oder in Schräglage zu leicht wird. Ohne Gas bremst der Motor über die Kette (Anti-Hopping-Kupplung begrenzt das). Geduckt hinter der Scheibe sinkt der Luftwiderstand um rund ein Drittel. Beim Bremsen biegt sich die Gabel nach hinten.")
                }
            }
        }
        item {
            val r = run; val s = stock
            if (r != null && s != null) SectionCard("Alle Situationen") {
                TableRow(listOf("Situation", "Note", "Serie", "Gabel", "Heck"), header = true)
                for (id in ScenarioId.CLASSIC) {
                    val a = r.results[id] ?: continue
                    val b = s.results[id] ?: continue
                    Row(Modifier.clickable(role = Role.Button, onClickLabel = "Situation anzeigen") { vm.scenario.value = id; tPlay = 0f }) {
                        TableRow(
                            listOf(id.short + if (!id.scored) " *" else "", fmt(a.score, 0), fmt(b.score, 0), "${fmt(a.front.usage * 100, 0)} %", "${fmt(a.rear.usage * 100, 0)} %"),
                            colors = listOf(null, scoreColor(a.score), null, null, null)
                        )
                    }
                }
                BodyText("* Vollbremsung zeigt den Grenzbereich, Lenkimpuls das Pendeln und Lenkerschlagen; beide fließen nicht in den Setup-Index ein. Antippen zeigt die Situation. Die weiteren Fahrsituationen rechnet die App beim Ansehen, sie zählen nicht zum Index.")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    }
    }
}

/** „Echtzeit“, „1/4 Echtzeit“ … „1/100 Echtzeit“. */
private fun rateText(r: Float): String = if (r >= 0.995f) "Echtzeit" else "1/${fmt(1.0 / r, 0)} Echtzeit"

/** Index des ersten Bildes mit Zeit ≥ t (binäre Suche). */
private fun frameAt(ts: FloatArray, n: Int, t: Float): Int {
    if (n <= 0) return 0
    if (t <= ts[0]) return 0
    if (t >= ts[n - 1]) return n - 1
    var lo = 0; var hi = n - 1
    while (hi - lo > 1) { val m = (lo + hi) / 2; if (ts[m] < t) lo = m else hi = m }
    return hi
}

@Composable
private fun scoreColor(v: Double) = LocalLabColors.current.let { if (v >= 80) it.good else if (v >= 62) it.warn else it.bad }

/**
 * Zeile der Messwerte-Tabelle: Name, Erklärung (Schlüssel) und Text je Ergebnis.
 * 1.9: [nums] liefert die Zahlen hinter dem Text (eine oder zwei, z. B. vorn / hinten), [better] je Zahl
 * +1 = mehr ist besser, −1 = weniger ist besser, 0 = weder noch; [dec] Nachkommastellen der Anzeige.
 */
private class KpiRow(
    val name: String, val help: String, val dec: Int = 0, val better: IntArray = intArrayOf(0),
    val nums: ((ScenarioResult) -> DoubleArray)? = null, val f: (ScenarioResult) -> String
)

private fun d1(v: Double) = doubleArrayOf(v)
private fun d2(a: Double, b: Double) = doubleArrayOf(a, b)
private val LESS = intArrayOf(-1); private val LESS2 = intArrayOf(-1, -1)
private val MORE = intArrayOf(1); private val MORE2 = intArrayOf(1, 1)
private val NEUTRAL2 = intArrayOf(0, 0)

private fun kpiRows(id: ScenarioId, lateral: Boolean): List<KpiRow> {
    val rows = mutableListOf(
        KpiRow("Gabel genutzt", "m:travel", 0, intArrayOf(0), { d1(it.front.maxX) }) { "${fmt(it.front.maxX, 0)} mm" },
        KpiRow("Heck genutzt (Rad)", "m:travel", 0, intArrayOf(0), { d1(it.rear.maxX) }) { "${fmt(it.rear.maxX, 0)} mm" },
        KpiRow("Radlastschwankung v / h", "m:cv", 0, LESS2, { d2(it.front.cv * 100, it.rear.cv * 100) }) { "${fmt(it.front.cv * 100, 0)} / ${fmt(it.rear.cv * 100, 0)} %" },
        KpiRow("Ohne Bodenkontakt v / h", "m:lift", 0, LESS2, { d2(it.front.liftMs, it.rear.liftMs) }) { "${fmt(it.front.liftMs, 0)} / ${fmt(it.rear.liftMs, 0)} ms" },
        KpiRow("Sitzbeschleunigung", "m:seat", 2, LESS, { d1(it.veh.seatRms) }) { "${fmt(it.veh.seatRms, 2)} m/s²" },
        KpiRow("Nicken min / max", "m:pitch", 1, NEUTRAL2, { d2(it.veh.minPitch, it.veh.maxPitch) }) { "${fmt(it.veh.minPitch, 1)} / ${fmt(it.veh.maxPitch, 1)}°" },
        KpiRow("Beruhigung v / h", "m:settle", 2, LESS2, { d2(it.front.settle, it.rear.settle) }) { "${fmt(it.front.settle, 2)} / ${fmt(it.rear.settle, 2)} s" }
    )
    if (id == ScenarioId.BRAKE || id == ScenarioId.FULLBRAKE || id == ScenarioId.TRAILBRAKE) {
        rows += KpiRow("Mittlere Verzögerung", "m:decel", 2, MORE, { d1(it.veh.meanDecel) }) { "${fmt(it.veh.meanDecel, 2)} g" }
        rows += KpiRow("Bremsweg im Verlauf", "m:decel", 1, LESS, { d1(it.veh.distance) }) { "${fmt(it.veh.distance, 1)} m" }
        rows += KpiRow("Vorderrad blockiert", "m:lock", 0, LESS, { d1(it.veh.frontLockMs) }) { "${fmt(it.veh.frontLockMs, 0)} ms" }
        rows += KpiRow("Hinterrad abgehoben", "m:lock", 0, LESS, { d1(it.veh.stoppieMs) }) { "${fmt(it.veh.stoppieMs, 0)} ms" }
    }
    if (lateral && id != ScenarioId.PULSE) {
        if (id == ScenarioId.CORNER) rows += KpiRow("Schräglage Ziel", "m:lean") { "${fmt(it.veh.leanTarget, 0)}°" }
        rows += KpiRow(if (id == ScenarioId.CORNER) "Schräglage erreicht" else "Größte Schräglage", "m:lean") { if (it.veh.crash) "Sturz" else "${fmt(it.veh.maxLean, 0)}°" }
        rows += KpiRow("Abweichung von der Linie", "m:lean", 1, LESS, { d1(it.veh.leanDev) }) { "${fmt(it.veh.leanDev, 1)}°" }
        rows += KpiRow("Höchste Haftungsausnutzung", "m:latuse", 0, LESS, { d1(it.veh.latUseMax * 100) }) { "${fmt(it.veh.latUseMax * 100, 0)} %" }
        rows += KpiRow("Reifen an der Haftgrenze", "m:latuse", 0, LESS, { d1(it.veh.slideMs) }) { "${fmt(it.veh.slideMs, 0)} ms" }
    }
    if (id == ScenarioId.PULSE) {
        rows += KpiRow("Lenkausschlag nach Schlag", "m:steer", 1, LESS, { d1(it.veh.steerPeak) }) { "${fmt(it.veh.steerPeak, 1)}°" }
        rows += KpiRow("Rest vor Übernahme", "m:steer", 2, LESS, { d1(it.veh.steerRest) }) { "${fmt(it.veh.steerRest, 2)}°" }
        rows += KpiRow("Gestürzt", "m:steer") { if (it.veh.crash) "ja" else "nein" }
    }
    if (id == ScenarioId.ACCEL || id == ScenarioId.WHEELIE || id == ScenarioId.EXIT) {
        rows += KpiRow("Vorderrad abgehoben", "m:wheelie", 0, LESS, { d1(it.veh.wheelieMs) }) { "${fmt(it.veh.wheelieMs, 0)} ms" }
        rows += KpiRow("Hinterrad dreht durch", "m:wheelie", 0, LESS, { d1(it.veh.spinMs) }) { "${fmt(it.veh.spinMs, 0)} ms" }
        rows += KpiRow("Endtempo", "m:wheelie", 0, MORE, { d1(it.veh.vEnd) }) { "${fmt(it.veh.vEnd, 0)} km/h" }
    }
    rows += KpiRow("Komfort", "comfort", 0, MORE, { d1(it.sF.comfort) }) { fmt(it.sF.comfort, 0) }
    rows += KpiRow("Haftung v / h", "grip", 0, MORE2, { d2(it.sF.grip, it.sR.grip) }) { "${fmt(it.sF.grip, 0)} / ${fmt(it.sR.grip, 0)}" }
    rows += KpiRow("Kontrolle v / h", "control", 0, MORE2, { d2(it.sF.control, it.sR.control) }) { "${fmt(it.sF.control, 0)} / ${fmt(it.sR.control, 0)}" }
    rows += KpiRow("Reserve v / h", "reserve", 0, MORE2, { d2(it.sF.reserve, it.sR.reserve) }) { "${fmt(it.sF.reserve, 0)} / ${fmt(it.sR.reserve, 0)}" }
    return rows
}

/** Messwerte (1.6, 1.9): Jetzt, Änderung gegenüber Vorher (grün = besser, rot = schlechter) und Serie. */
@Composable
private fun KpiTable(r: ScenarioResult, s: ScenarioResult, p: ScenarioResult?) {
    SectionCard("Messwerte", help = "v:kpi", trailing = { ScorePill(r.score) }) {
        val w = listOf(1.6f, 1f, 1f, 1f)
        if (p != null) TableRow(listOf("Größe", "Jetzt", "± Vorher", "Serie"), header = true, weights = w)
        else TableRow(listOf("Größe", "Jetzt", "Serie"), header = true, weights = listOf(1.6f, 1f, 1f))
        if (p != null) Row(Modifier.fillMaxWidth().helpClick("v:kpi"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Note", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.6f))
            Text(fmt(r.score, 0), style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(deltaAnnotated(doubleArrayOf(r.score - p.score), MORE, 0), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text(fmt(s.score, 0), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        }
        for (row in kpiRows(r.id, r.lateral)) {
            val now = row.f(r)
            Row(Modifier.fillMaxWidth().helpClick(row.help), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (p != null) {
                    val dn = row.nums?.let { n -> val a = n(r); val b = n(p); DoubleArray(minOf(a.size, b.size)) { a[it] - b[it] } }
                    Text(row.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.6f).padding(vertical = 3.dp))
                    Text(now, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f).padding(vertical = 3.dp))
                    Text(
                        if (dn != null) deltaAnnotated(dn, row.better, row.dec)
                        else androidx.compose.ui.text.AnnotatedString(if (now != row.f(p)) "vorher ${row.f(p)}" else "–"),
                        style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f).padding(vertical = 3.dp)
                    )
                    Text(row.f(s), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f).padding(vertical = 3.dp))
                } else TableRow(listOf(row.name, now, row.f(s)), weights = listOf(1.6f, 1f, 1f))
            }
        }
        if (p != null) BodyText("± Vorher: Änderung durch die letzte Verstellung. Grün = besser, rot = schlechter, grau = weder noch. Zeile lange drücken = Erklärung.", Modifier.padding(top = 4.dp))
        else BodyText("Zeile lange drücken = Erklärung. Sobald du etwas verstellst, zeigt eine Spalte die Änderung gegenüber vorher.", Modifier.padding(top = 4.dp))
    }
}

/** „+3 / −1“, je Zahl grün (besser), rot (schlechter) oder grau; Änderungen unter der Anzeigegenauigkeit als „0“. */
@Composable
private fun deltaAnnotated(d: DoubleArray, better: IntArray, dec: Int): androidx.compose.ui.text.AnnotatedString {
    val lab = LocalLabColors.current
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val half = 0.5 * Math.pow(10.0, -dec.toDouble())
    return androidx.compose.ui.text.buildAnnotatedString {
        d.forEachIndexed { i, v ->
            if (i > 0) append(" / ")
            val b = better.getOrElse(i) { better.lastOrNull() ?: 0 }
            val tiny = abs(v) < half
            val c = when { tiny || b == 0 -> neutral; v * b > 0 -> lab.good; else -> lab.bad }
            pushStyle(androidx.compose.ui.text.SpanStyle(color = c, fontWeight = if (tiny) null else androidx.compose.ui.text.font.FontWeight.SemiBold))
            append(if (tiny) "0" else signed(v, dec))
            pop()
        }
    }
}

/** Zahl mit Vorzeichen und echtem Minuszeichen. */
private fun signed(v: Double, dec: Int): String = (if (v > 0) "+" else "−") + fmt(abs(v), dec)

/**
 * Leiste über dem Bild (1.9): Note der Situation vorher → jetzt und die zwei Messwerte, die sich durch die
 * letzte Änderung am stärksten verändert haben. Ohne „Vorher“ der Vergleich mit Serie.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeltaStrip(r: ScenarioResult, p: ScenarioResult?, s: ScenarioResult?, compact: Boolean = false) {
    val ref = p ?: s ?: return
    val lab = LocalLabColors.current
    val refName = if (p != null) "vorher" else "Serie"
    // Relative Änderung je Zahl: stärkste zwei Messwerte mit Richtung (besser/schlechter). Untergrenze 20 Anzeigeschritte,
    // sonst gewinnt jede kleine Änderung eines Werts nahe null (0 → 1 ms wäre „100 %“).
    data class Hit(val name: String, val now: String, val d: Double, val b: Int, val dec: Int, val rel: Double)
    val hits = ArrayList<Hit>()
    for (row in kpiRows(r.id, r.lateral)) {
        val n = row.nums ?: continue
        val a = n(r); val b = n(ref)
        for (i in 0 until minOf(a.size, b.size)) {
            val d = a[i] - b[i]
            if (abs(d) < 0.5 * Math.pow(10.0, -row.dec.toDouble())) continue
            val sub = if (a.size > 1) (if (i == 0) " vorn" else " hinten") else ""
            val name = row.name.substringBefore(" v / h").substringBefore(" min / max") + sub
            hits += Hit(name, fmt(a[i], row.dec), d, row.better.getOrElse(i) { 0 }, row.dec, abs(d) / maxOf(abs(b[i]), abs(a[i]), 20 * Math.pow(10.0, -row.dec.toDouble())))
        }
    }
    val top = hits.filter { it.b != 0 }.sortedByDescending { it.rel }.take(2)
    val dScore = r.score - ref.score
    val chips: @Composable () -> Unit = {
        DeltaChip("Note ${fmt(ref.score, 0)} → ${fmt(r.score, 0)}", if (abs(dScore) < 0.5) "±0" else signed(dScore, 0), if (abs(dScore) < 0.5) null else if (dScore > 0) lab.good else lab.bad)
        for (h in top) DeltaChip("${h.name} ${h.now}", signed(h.d, h.dec), if (h.d * h.b > 0) lab.good else lab.bad)
        Text(
            if (top.isEmpty() && abs(dScore) < 0.5) "gleich wie $refName" else "gegenüber $refName",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
    // Angeheftet: eine wischbare Zeile, damit das Bild nicht nach unten rutscht
    if (compact) Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
    else FlowRow(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { chips() }
}

@Composable
private fun DeltaChip(label: String, delta: String, color: androidx.compose.ui.graphics.Color?) {
    Row(
        Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text("$label ", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        Text(delta, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = color ?: MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Was das Geisterbild zeigt (1.9). */
private enum class GhostMode(val label: String) { PREV("Vorher"), STOCK("Serie"), OFF("Aus") }

/** Ein gezeigtes Ergebnis mit dem Setup, zu dem es gehört, und dem Bedienvorgang, in dem es entstand. */
private class Shot(val res: ScenarioResult, val setup: de.k7labor.fahrwerk.physics.Setup, val epoch: Int)

/** Kompakte Bedienleiste fürs Vollbild (1.11): Einsteller wählen, Wert mit −/+ verstellen, eine Zeile. */
@Composable
private fun QuickAdjustBar(vm: LabViewModel, st: de.k7labor.fahrwerk.physics.Setup, key: String, onKey: (String) -> Unit) {
    val list = remember { QUICK.filter { (k, _) -> de.k7labor.fahrwerk.physics.Controls.all.any { it.key == k } } }
    if (list.isEmpty()) return
    val k = if (list.any { it.first == key }) key else list.first().first
    val c = de.k7labor.fahrwerk.physics.Controls.get(k)
    val v = st[k]
    val changed = !c.isLoad && abs(v - c.stock) > 1e-9
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalIconButton(onClick = { vm.step(k, -1) }, modifier = Modifier.size(36.dp).semantics { contentDescription = "${c.label} verringern" }) { Text("−") }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmpelDot(vm, c, v)
                Text(
                    "${fmt(v, c.decimals)} ${c.unit}", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
            // Kurz, was −/+ bewirkt (1.12): nur das Stichwort hinter dem „·“, damit es in die Leiste passt
            de.k7labor.fahrwerk.physics.Directions.of(k)?.let { d ->
                Row {
                    Text("− " + d.minus.substringAfterLast("· "), style = MaterialTheme.typography.labelSmall, color = directionColor(d, -1), maxLines = 1, softWrap = false)
                    Text("  ", style = MaterialTheme.typography.labelSmall)
                    Text("+ " + d.plus.substringAfterLast("· "), style = MaterialTheme.typography.labelSmall, color = directionColor(d, 1), maxLines = 1, softWrap = false)
                }
            }
        }
        FilledTonalIconButton(onClick = { vm.step(k, 1) }, modifier = Modifier.size(36.dp).semantics { contentDescription = "${c.label} erhöhen" }) { Text("+") }
        Row(Modifier.weight(1f).horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((ck, label) in list) {
                val ch = !de.k7labor.fahrwerk.physics.Controls.get(ck).isLoad && st.isChanged(ck)
                FilterChip(selected = ck == k, onClick = { onKey(ck) }, label = { Text(if (ch) "$label •" else label, maxLines = 1, softWrap = false) })
            }
        }
    }
}

/** Einsteller, die direkt unter dem Bild verstellt werden können (1.9), mit kurzer Beschriftung. */
private val QUICK = listOf(
    "fReb" to "Zug v", "fLS" to "Druck v langsam", "fHS" to "Druck v schnell", "fPre" to "Vorspannung v",
    "rReb" to "Zug h", "rLS" to "Druck h langsam", "rHS" to "Druck h schnell", "rPre" to "Vorspannung h",
    "rShim" to "Heckhöhe", "fProt" to "Gabel durchgesteckt", "pF" to "Luftdruck v", "pR" to "Luftdruck h", "rider" to "Fahrer"
)

/**
 * Verstellen ohne Wechsel zu „Einstellen“ (1.9): Einsteller wählen, mit −/+ oder Regler verstellen,
 * das Bild darüber rechnet sofort neu. Nur Einsteller, die es im Modell gibt, werden angeboten.
 */
@Composable
private fun QuickAdjust(vm: LabViewModel, st: de.k7labor.fahrwerk.physics.Setup, key: String, onKey: (String) -> Unit) {
    val list = remember { QUICK.filter { (k, _) -> de.k7labor.fahrwerk.physics.Controls.all.any { it.key == k } } }
    if (list.isEmpty()) return
    val k = if (list.any { it.first == key }) key else list.first().first
    val c = de.k7labor.fahrwerk.physics.Controls.get(k)
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text("Hier verstellen, Bild rechnet sofort neu", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((ck, label) in list) {
                // Wie ControlRow: Beladung (Fahrer) ist keine Abweichung von Serie
                val changed = !de.k7labor.fahrwerk.physics.Controls.get(ck).isLoad && st.isChanged(ck)
                FilterChip(selected = ck == k, onClick = { onKey(ck) }, label = { Text(if (changed) "$label •" else label, maxLines = 1, softWrap = false) })
            }
        }
        ControlRow(c, st[k], k in Content.UNSURE_STOCK, { vm.set(k, it) }, { vm.step(k, it) }) { AmpelFor(vm, c, st[k]) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShakeRig(vm: LabViewModel) {
    val mode by vm.shakeMode.collectAsState()
    val amp by vm.shakeAmp.collectAsState()
    val frf by vm.frf.collectAsState()
    val busy by vm.frfBusy.collectAsState()
    val lab = LocalLabColors.current
    // Text und Hinweis beschreiben die gezeigten Kurven: Während ein neuer Hub rechnet, stammen sie noch vom vorigen Lauf
    val shownAmp = frf?.first?.ampMm ?: amp
    DisposableEffect(Unit) { vm.shakeActive.value = true; onDispose { vm.shakeActive.value = false } }
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            SectionCard("Rüttelprüfstand") {
                BodyText("Das Motorrad steht mit beiden Rädern auf Hydraulikstempeln. Die Stempel bewegen sich sinusförmig mit ±${fmt(shownAmp, 0)} mm von 0,5 bis 25 Hz. Gemessen wird, was am Sitz und an den Reifen ankommt, jeweils je mm Anregung.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in ShakeMode.entries) FilterChip(selected = mode == m, onClick = { vm.shakeMode.value = m }, label = { Text(m.title) })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                    Text("Hub", style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.CenterVertically))
                    for (a in Rig.AMPS) FilterChip(selected = amp == a, onClick = { vm.shakeAmp.value = a }, label = { Text("±${fmt(a, 0)} mm") })
                }
                if (shownAmp < 5) BodyText("Kleiner Hub: Die Losbrechkraft in Gabel und Federbein hält das Fahrwerk fast fest. Das Motorrad federt dann vor allem auf den Reifen (Spitze bei 4–6 Hz). So fühlt sich eine schwergängige Gabel auf feinen Unebenheiten an.")
                if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)); BodyText("Prüflauf mit ±${fmt(amp, 0)} mm und 30 Frequenzen läuft…") }
            }
        }
        val pair = frf
        if (pair != null) {
            val (cur, stk) = pair
            item {
                SectionCard("Sitzbeschleunigung (Komfort)") {
                    LineChart(listOf(Series("Aktuell", cur.freq, cur.seat, lab.extra), Series("Serie", stk.freq, stk.seat, lab.stock, dashed = true)), "Frequenz Hz", "m/s² je mm", logX = true, yMin = 0.0, yDecimals = 2)
                    val (fb, vb) = cur.peak(cur.seat, 0.8, 6.0)
                    BodyText("Spitze im Aufbau-Bereich bei ${fmt(fb, 1)} Hz (${fmt(vb, 2)} m/s² je mm). Kleiner ist komfortabler. Menschen sind bei 4–8 Hz senkrecht am empfindlichsten.")
                }
            }
            item {
                SectionCard("Radlastschwankung (Haftung)") {
                    LineChart(
                        listOf(
                            Series("vorn", cur.freq, cur.tyreF, lab.front), Series("hinten", cur.freq, cur.tyreR, lab.rear),
                            Series("vorn Serie", stk.freq, stk.tyreF, lab.front.copy(alpha = 0.5f), dashed = true), Series("hinten Serie", stk.freq, stk.tyreR, lab.rear.copy(alpha = 0.5f), dashed = true)
                        ), "Frequenz Hz", "% der Radlast je mm", logX = true, yMin = 0.0, yDecimals = 1
                    )
                    BodyText("Kleiner ist besser: Der Reifen drückt gleichmäßiger auf die Straße. Ein Anstieg über 10 Hz kommt vom Rad selbst (Radeigenfrequenz); dort hilft weichere High-Speed-Druckstufe oder weniger Luftdruck.")
                }
            }
            item {
                SectionCard("Federweg je mm Anregung") {
                    LineChart(
                        listOf(
                            Series("Gabel", cur.freq, cur.travelF, lab.front), Series("Heck", cur.freq, cur.travelR, lab.rear),
                            Series("Gabel Serie", stk.freq, stk.travelF, lab.front.copy(alpha = 0.5f), dashed = true), Series("Heck Serie", stk.freq, stk.travelR, lab.rear.copy(alpha = 0.5f), dashed = true)
                        ), "Frequenz Hz", "mm je mm", logX = true, yMin = 0.0, yDecimals = 1
                    )
                    val (ff, _) = cur.peak(cur.travelF, 0.8, 5.0)
                    val (fr, _) = cur.peak(cur.travelR, 0.8, 5.0)
                    BodyText("Aufbau-Eigenfrequenz: vorn ${fmt(ff, 2)} Hz, hinten ${fmt(fr, 2)} Hz. Eine hohe, spitze Überhöhung heißt wenig Dämpfung; flach und breit heißt viel Dämpfung.")
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** Drehknöpfe direkt am Prüfstand: Kurve ändert sich beim Drehen sofort. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KnobRow(vm: LabViewModel, st: de.k7labor.fahrwerk.physics.Setup, keys: List<String>) {
    FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        for (k in keys) {
            val c = de.k7labor.fahrwerk.physics.Controls.get(k)
            Knob(c, st[k], k in Content.UNSURE_STOCK, { vm.set(k, it) }, { vm.step(k, it) }) { AmpelMini(vm, c, st[k]) }
        }
    }
}

@Composable
private fun DamperRig(vm: LabViewModel) {
    val st by vm.setup.collectAsState()
    val lab = LocalLabColors.current
    val stock = remember(st) { st.toStockKeepLoad() }
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            SectionCard("Dämpferprüfstand") {
                BodyText("Kraft über Kolbengeschwindigkeit, wie auf einem Dämpferprüfstand. Rechts Druckstufe (Einfedern), links Zugstufe (Ausfedern). Gabel: beide Holme zusammen, entlang der Gabel. Federbein: an der Kolbenstange.")
            }
        }
        for (front in listOf(true, false)) item {
            val cur = remember(st, front) { Rig.damperCurve(st, front) }
            val stk = remember(stock, front) { Rig.damperCurve(stock, front) }
            val loop = remember(st, front) { Rig.damperLoop(st, front, if (front) 40.0 else 20.0, 2.0) }
            val loopS = remember(stock, front) { Rig.damperLoop(stock, front, if (front) 40.0 else 20.0, 2.0) }
            val col = if (front) lab.front else lab.rear
            SectionCard(if (front) "Gabel (beide Holme)" else "Federbein") {
                KnobRow(vm, st, if (front) listOf("fReb", "fLS", "fHS") else listOf("rReb", "rLS", "rHS"))
                LineChart(
                    listOf(Series("Aktuell", cur.first, DoubleArray(cur.second.size) { cur.second[it] / 1000 }, col), Series("Serie", stk.first, DoubleArray(stk.second.size) { stk.second[it] / 1000 }, lab.stock, dashed = true)),
                    "Kolbengeschwindigkeit m/s", "Kraft kN", yDecimals = 1,
                    hLines = if (front) emptyList() else listOf(K7.CAV_F_R / 1000 to "Kavitation")
                )
                val d = remember(st, front) { Vehicle(st, Physics.calibration).let { if (front) it.damperF else it.damperR } }
                BodyText("Knie (Shims öffnen): Druck ${fmt(d.comp.kneeV, 2)} m/s, Zug ${fmt(d.reb.kneeV, 2)} m/s. Darunter fließt das Öl nur durch den Bypass (Low-Speed-Einsteller), darüber zusätzlich durch das Shim-Paket. " +
                    if (front) "Die Gabel hat einen offenen Ölkreislauf ohne Gasdruck; Kavitation ist hier nicht modelliert." else "Ab etwa 2,6 kN Druckkraft an der Kolbenstange reicht der Gasdruck nicht mehr: Die Kurve flacht ab (Kavitation), das Federbein verliert Dämpfung."
                )
                LineChart(
                    listOf(Series("Aktuell", loop.first, DoubleArray(loop.second.size) { loop.second[it] / 1000 }, col), Series("Serie", loopS.first, DoubleArray(loopS.second.size) { loopS.second[it] / 1000 }, lab.stock, dashed = true)),
                    "Hub mm", "Kraft kN", yDecimals = 1, height = 170.dp
                )
                BodyText("Kraft-Weg-Schleife bei ${if (front) "40" else "20"} mm Hub und 2 Hz. Die Fläche der Schleife ist die Energie, die der Dämpfer pro Takt in Wärme umwandelt.")
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SpringRig(vm: LabViewModel) {
    val st by vm.setup.collectAsState()
    val run by vm.run.collectAsState()
    val lab = LocalLabColors.current
    val stock = remember(st) { st.toStockKeepLoad() }
    LazyColumn(Modifier.fillMaxWidth()) {
        item { SectionCard("Federprüfstand") { BodyText("Federkraft über Federweg. Gabel: Stahlfedern beider Holme plus Luftpolster (steigt am Ende stark an, Ölstand verschiebt das). Heck: am Rad gemessen, mit progressiver Umlenkung. Der letzte Bereich ist der Anschlag.") } }
        for (front in listOf(true, false)) item {
            val cur = remember(st, front) { Rig.springCurve(st, front) }
            val stk = remember(stock, front) { Rig.springCurve(stock, front) }
            val col = if (front) lab.front else lab.rear
            SectionCard(if (front) "Gabel" else "Federbein (am Rad)") {
                KnobRow(vm, st, if (front) listOf("fPre", "kF", "fOil") else listOf("rPre", "kR", "rShim"))
                LineChart(
                    listOf(Series("Aktuell", cur.first, DoubleArray(cur.second.size) { cur.second[it] / 1000 }, col), Series("Serie", stk.first, DoubleArray(stk.second.size) { stk.second[it] / 1000 }, lab.stock, dashed = true)),
                    "Federweg mm", "Kraft kN", yMin = 0.0, yDecimals = 1
                )
                run?.let { r ->
                    BodyText(if (front) "Statisch mit Fahrer: ${fmt(r.sags.sagF, 1)} mm, ohne Fahrer ${fmt(r.sags.freeF, 1)} mm." else "Statisch mit Fahrer: ${fmt(r.sags.sagR, 1)} mm, ohne Fahrer ${fmt(r.sags.freeR, 1)} mm.")
                }
                if (front) BodyText("Kalibrierte Grundvorspannung je Feder in Serie: ${fmt(Physics.calibration.p0F, 1)} mm (Annahme aus der Durchhang-Kalibrierung).")
                else BodyText("Kalibrierte Grundvorspannung Federbein in Serie: ${fmt(Physics.calibration.p0R, 1)} mm.")
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
