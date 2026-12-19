package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.physics.Physics
import de.k7labor.fahrwerk.physics.ScenarioId
import de.k7labor.fahrwerk.physics.ScenarioSpec
import de.k7labor.fahrwerk.physics.ScenarioResult
import de.k7labor.fahrwerk.physics.Telemetry
import de.k7labor.fahrwerk.physics.Vehicle
import de.k7labor.fahrwerk.physics.fmt
import de.k7labor.fahrwerk.physics.runScenario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/** Eine Spur des Datenloggers: mehrere Kurven über derselben Zeitachse, eigene Werteachse. */
class Lane(val label: String, val unit: String, val decimals: Int, val series: List<Series>)

/**
 * Datenlogger wie bei der Auswertung echter Fahrwerksdaten: alle Kanäle untereinander, ein gemeinsamer
 * Cursor (antippen oder waagrecht wischen), Verteilungen und Kennzahlen gegen einen Vergleich.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoggerRig(vm: LabViewModel) {
    val run by vm.run.collectAsState()
    val stock by vm.stockRun.collectAsState()
    val busy by vm.busy.collectAsState()
    val st by vm.setup.collectAsState()
    val lib by vm.library.collectAsState()
    val speed by vm.speed.collectAsState()
    val scen by vm.scenario.collectAsState()
    val lab = LocalLabColors.current
    var refPick by rememberSaveable { mutableStateOf("stock") }
    // gelöschtes Vergleichs-Setup: zurück auf Serie
    val refId = if (refPick != "stock" && refPick != "prev" && lib.none { it.id == refPick }) "stock" else refPick
    var tCur by remember { mutableFloatStateOf(0.5f) }

    val extra by vm.extra.collectAsState()
    val extraBusy by vm.extraBusy.collectAsState()
    val scenParams by vm.scenParams.collectAsState()
    val draft by vm.draft.collectAsState()
    val main = remember(scen, scenParams) { vm.inMainRun(scen) }
    val ex = extra?.takeIf { it.first.id == scen }
    DisposableEffect(Unit) { vm.rigActive.value = true; onDispose { vm.rigActive.value = false } }
    val res = if (main) run?.results?.get(scen) else ex?.first
    val stockRes = if (main) stock?.results?.get(scen) else ex?.second
    // „Vorher“: zuletzt gezeigtes Ergebnis dieser Situation, sobald nach dem Öffnen etwas verstellt wurde
    var prevRes by remember(scen) { mutableStateOf<ScenarioResult?>(null) }
    var lastRes by remember(scen) { mutableStateOf<ScenarioResult?>(null) }
    LaunchedEffect(res) {
        val r = res ?: return@LaunchedEffect
        if (lastRes != null && lastRes !== r) prevRes = lastRes
        lastRes = r
    }
    val runSt = run?.setup ?: st
    val veh = remember(runSt) { Vehicle(runSt, Physics.calibration) }
    // Vergleich: Serie kommt aus dem laufenden Rechenlauf, ein gespeichertes Setup wird hier für diese Situation gerechnet
    val refSetup = remember(refId, runSt, lib, prevRes) {
        when (refId) {
            "stock" -> stock?.setup ?: runSt.toStockKeepLoad()
            "prev" -> runSt
            else -> vm.resolve(refId, runSt, lib)
        }
    }
    val spec = remember(scen, scenParams, draft) { ScenarioSpec(scen, vm.paramsOf(scen), if (scen == ScenarioId.CUSTOM) draft else null) }
    val libRes by produceState<ScenarioResult?>(null, refId, spec, refSetup, speed) {
        value = null
        if (refId == "stock" || refId == "prev") return@produceState
        val s = refSetup ?: return@produceState
        value = withContext(Dispatchers.Default) { runScenario(spec, s, speed, Physics.calibration) }
    }
    val refRes = when (refId) { "stock" -> stockRes; "prev" -> prevRes; else -> libRes }
    val refVeh = remember(refSetup) { refSetup?.let { Vehicle(it, Physics.calibration) } }
    val refName = if (refId == "stock") "Serie" else if (refId == "prev") "Vorher" else lib.firstOrNull { it.id == refId }?.name ?: "Vergleich"

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            if (busy || extraBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            SectionCard("Datenlogger", help = "v:logger") {
                BodyText("Alle Kanäle der Fahrt untereinander mit einem gemeinsamen Cursor, wie bei der Auswertung eines echten Datenloggers. Antippen oder waagrecht wischen setzt den Cursor.")
                ScenarioPicker(scen) { vm.scenario.value = it }
                Text("Vergleich mit", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = refId == "prev", onClick = { refPick = "prev" }, enabled = prevRes != null, label = { Text("Vorher") })
                    FilterChip(selected = refId == "stock", onClick = { refPick = "stock" }, label = { Text("Serie") })
                    for (e in lib) FilterChip(selected = refId == e.id, onClick = { refPick = e.id }, label = { Text(e.name, maxLines = 1) })
                }
                if (prevRes == null) BodyText("„Vorher“ erscheint, sobald du nach dem Öffnen etwas verstellst.")
                BodyText("Regler und Streckenbaukasten der Situation stehen im Register „Fahrt“.")
                if (lib.isEmpty()) BodyText("Gespeicherte Setups (Mehr → Setups) erscheinen hier als weitere Vergleiche. Beladung und Profil kommen immer vom aktuellen Setup.")
            }
        }
        if (res == null) {
            item { SectionCard { BodyText("Rechnet…") } }
            return@LazyColumn
        }
        val ref = refRes
        val tr = res.trace
        val n = tr.size
        val t = tr.t.toD(n)
        val rt = ref?.trace
        val rn = rt?.size ?: 0
        val rT = rt?.t?.toD(rn)
        val refCol = lab.stock
        fun lane(label: String, unit: String, d: Int, a: FloatArray, b: FloatArray?, col: Color, k: Double = 1.0): Lane {
            val list = mutableListOf(Series("Aktuell", t, DoubleArray(n) { a[it] * k }, col))
            if (b != null && rT != null) list += Series(refName, rT, DoubleArray(rn) { b[it] * k }, refCol, dashed = true)
            return Lane(label, unit, d, list)
        }
        val lateral = res.lateral
        val latLanes = if (!lateral) emptyList() else listOf(
            lane("Schräglage", "°", 1, tr.lean, rt?.lean, lab.extra),
            lane("Lenkwinkel", "°", 2, tr.steer, rt?.steer, lab.front),
            lane("Lenkmoment Fahrer", "Nm", 1, tr.steerTq, rt?.steerTq, lab.rear),
            lane("Giergeschwindigkeit", "°/s", 1, tr.yawRate, rt?.yawRate, lab.extra),
            lane("Haftungsausnutzung vorn", "%", 0, tr.useF, rt?.useF, lab.front, 100.0),
            lane("Haftungsausnutzung hinten", "%", 0, tr.useR, rt?.useR, lab.rear, 100.0),
            lane("Rahmenverwindung", "°", 3, tr.twist, rt?.twist, lab.front),
            lane("Oberkörper", "°", 1, tr.torso, rt?.torso, lab.extra),
            lane("Gesäß seitlich", "cm", 1, tr.hip, rt?.hip, lab.rear, 100.0)
        )
        val lanes = latLanes + listOf(
            lane("Gabelweg", "mm", 1, tr.sF, rt?.sF, lab.front),
            lane("Gabel-Geschwindigkeit", "m/s", 2, tr.vF, rt?.vF, lab.front),
            lane("Federbein (Radweg)", "mm", 1, tr.xR, rt?.xR, lab.rear),
            lane("Kolbenstange Federbein", "m/s", 2, tr.vR, rt?.vR, lab.rear),
            lane("Radlast vorn", "kN", 2, tr.fzF, rt?.fzF, lab.front, 1e-3),
            lane("Radlast hinten", "kN", 2, tr.fzR, rt?.fzR, lab.rear, 1e-3),
            lane("Reibkraft Gabel", "N", 0, tr.fricF, rt?.fricF, lab.extra),
            lane("Schlupf vorn", "%", 1, tr.slipF, rt?.slipF, lab.front, 100.0),
            lane("Schlupf hinten", "%", 1, tr.slipR, rt?.slipR, lab.rear, 100.0),
            lane("Reifen vorn", "°C", 1, tr.tempF, rt?.tempF, lab.front),
            lane("Reifen hinten", "°C", 1, tr.tempR, rt?.tempR, lab.rear),
            lane("Öl Gabel", "°C", 1, tr.oilF, rt?.oilF, lab.front),
            lane("Öl Federbein", "°C", 1, tr.oilR, rt?.oilR, lab.rear),
            lane("Gabelbiegung", "mm", 1, tr.bend, rt?.bend, lab.front),
            lane("Gas", "%", 0, tr.throttle, rt?.throttle, lab.rear, 100.0),
            lane("Bremse (Vorgabe)", "%g", 0, tr.brakeG, rt?.brakeG, lab.front, 100.0),
            lane("Geduckt", "%", 0, tr.tuck, rt?.tuck, lab.extra, 100.0),
            lane("Nickwinkel", "°", 2, tr.pitch, rt?.pitch, lab.extra),
            lane("Tempo", "km/h", 0, tr.speed, rt?.speed, lab.extra)
        )
        val tMax = tr.t[n - 1]
        item {
            SectionCard(scen.title, trailing = { Text("${fmt(tCur.toDouble(), 3)} s", style = MaterialTheme.typography.labelLarge) }) {
                if (ref == null) BodyText("Vergleich „$refName“ rechnet…")
                StackedLogger(lanes, tCur.coerceIn(0f, tMax).toDouble(), 0.0, tMax.toDouble()) { tCur = it.toFloat().coerceIn(0f, tMax) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    LegendLine(MaterialTheme.colorScheme.onSurface, false); Text(" Aktuell   ", style = MaterialTheme.typography.labelSmall)
                    LegendLine(refCol, true); Text(" $refName", style = MaterialTheme.typography.labelSmall)
                }
                BodyText("Geschwindigkeit + = Einfedern (Druckstufe), − = Ausfedern (Zugstufe). Reibkraft + bremst das Einfedern. Schlupf − = Bremsen.")
            }
        }
        val cur = Telemetry.stats(res, veh)
        val rs = if (ref != null && refVeh != null) Telemetry.stats(ref, refVeh) else null
        item {
            SectionCard("Kennzahlen") {
                TableRow(listOf("Größe", "Aktuell", refName), header = true)
                fun two(a: Double, b: Double, d: Int, u: String) = "${fmt(a, d)} / ${fmt(b, d)} $u"
                val rows = listOf(
                    Triple("Mittlerer Federweg v / h", two(cur.meanTravelF, cur.meanTravelR, 0, "mm"), rs?.let { two(it.meanTravelF, it.meanTravelR, 0, "mm") }),
                    Triple("Effektive Geschwindigkeit v / h", two(cur.rmsVF, cur.rmsVR, 2, "m/s"), rs?.let { two(it.rmsVF, it.rmsVR, 2, "m/s") }),
                    Triple("High-Speed-Druck v / h", two(cur.splitF.hsComp, cur.splitR.hsComp, 0, "%"), rs?.let { two(it.splitF.hsComp, it.splitR.hsComp, 0, "%") }),
                    Triple("High-Speed-Zug v / h", two(cur.splitF.hsReb, cur.splitR.hsReb, 0, "%"), rs?.let { two(it.splitF.hsReb, it.splitR.hsReb, 0, "%") }),
                    Triple("Größte Reibkraft Gabel", "${fmt(cur.maxFric, 0)} N", rs?.let { "${fmt(it.maxFric, 0)} N" }),
                    Triple("Reifen am Ende v / h", two(cur.tempEndF, cur.tempEndR, 1, "°C"), rs?.let { two(it.tempEndF, it.tempEndR, 1, "°C") })
                )
                for ((a, b, c) in rows) TableRow(listOf(a, b, c ?: "…"))
                BodyText("Knie = Geschwindigkeit, ab der die Shims öffnen: Gabel Druck ${fmt(veh.damperF.comp.kneeV, 2)} / Zug ${fmt(veh.damperF.reb.kneeV, 2)} m/s, Federbein ${fmt(veh.damperR.comp.kneeV, 2)} / ${fmt(veh.damperR.reb.kneeV, 2)} m/s an der Kolbenstange. Darunter arbeitet der Low-Speed-Einsteller, darüber High-Speed bzw. das Shim-Paket.")
            }
        }
        item {
            SectionCard("Federweg-Verteilung") {
                HBarChart("Gabel, % des Federwegs", Telemetry.travelHistogram(tr, true), rt?.let { Telemetry.travelHistogram(it, true) }, lab.front, refCol)
                Spacer(Modifier.height(8.dp))
                HBarChart("Heck, % des Radwegs", Telemetry.travelHistogram(tr, false), rt?.let { Telemetry.travelHistogram(it, false) }, lab.rear, refCol)
                BodyText("Anteil der Messzeit in jedem Zehntel des Federwegs. Auf der Landstraße sollte der Schwerpunkt im ersten Drittel liegen, beim Bremsen darf die Gabel bis etwa 90 % gehen. Viel Zeit im letzten Zehntel heißt: zu weich oder zu wenig Druckstufe.")
            }
        }
        item {
            SectionCard("Geschwindigkeits-Verteilung") {
                HBarChart("Gabel axial, m/s", Telemetry.speedHistogram(tr, true), rt?.let { Telemetry.speedHistogram(it, true) }, lab.front, refCol)
                Spacer(Modifier.height(8.dp))
                HBarChart("Federbein-Kolbenstange, m/s", Telemetry.speedHistogram(tr, false), rt?.let { Telemetry.speedHistogram(it, false) }, lab.rear, refCol)
                BodyText("Typisches Werkzeug beim Abstimmen: Ein ausgewogenes Fahrwerk zeigt eine fast symmetrische Glocke um 0. Positiv = Einfedern, negativ = Ausfedern. Ist die Zugseite deutlich schmaler und höher als die Druckseite, kommt das Rad langsam zurück (Zugstufe eher zu); ist sie breiter, federt es schnell aus (Zugstufe eher offen). Viel Zeit über dem Druck-Knie heißt: harte Stöße im High-Speed-Bereich, dort wirkt nur der HS-Einsteller.")
            }
        }
        item {
            SectionCard("Radlast-Verteilung") {
                HBarChart("Vorn, % der statischen Radlast", Telemetry.loadHistogram(tr, true, res.staticF), rt?.let { Telemetry.loadHistogram(it, true, ref.staticF) }, lab.front, refCol)
                Spacer(Modifier.height(8.dp))
                HBarChart("Hinten, % der statischen Radlast", Telemetry.loadHistogram(tr, false, res.staticR), rt?.let { Telemetry.loadHistogram(it, false, ref.staticR) }, lab.rear, refCol)
                BodyText("Je schmaler die Verteilung um 100 %, desto gleichmäßiger drückt der Reifen auf die Straße und desto mehr Haftung bleibt. Beim Bremsen und Beschleunigen verschiebt sich die Last absichtlich; dann zählt vor allem der Balken „ohne Last“.")
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun LegendLine(c: Color, dashed: Boolean) {
    Canvas(Modifier.width(18.dp).height(10.dp)) {
        drawLine(c, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3f, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null)
    }
}

/** Spuren untereinander, gemeinsamer Zeit-Cursor. */
@Composable
fun StackedLogger(lanes: List<Lane>, cursor: Double, x0: Double, x1: Double, onCursor: (Double) -> Unit) {
    val measurer = rememberTextMeasurer()
    val onSurf = MaterialTheme.colorScheme.onSurfaceVariant
    val text = MaterialTheme.colorScheme.onSurface
    val lab = LocalLabColors.current
    val laneH = 62.dp
    val axisH = 22.dp
    val cb by rememberUpdatedState(onCursor)
    // die Gesten laufen mit pointerInput(Unit) weiter: Zeitbereich immer aktuell lesen (Kurve rechnet länger als 3 s)
    val curX0 by rememberUpdatedState(x0)
    val curX1 by rememberUpdatedState(x1)
    var plotL by remember { mutableFloatStateOf(0f) }
    var plotW by remember { mutableFloatStateOf(1f) }
    fun pick(px: Float) { if (plotW > 0) cb(curX0 + (curX1 - curX0) * ((px - plotL) / plotW).coerceIn(0f, 1f)) }
    val desc = "Datenlogger mit ${lanes.size} Kanälen, Cursor bei ${fmt(cursor, 2)} s: " + lanes.joinToString("; ") { l ->
        "${l.label} ${l.series.firstOrNull()?.let { s -> valueAt(s, cursor)?.let { fmt(it, l.decimals) } } ?: "–"} ${l.unit}"
    }
    Box(Modifier.fillMaxWidth().height(laneH * lanes.size + axisH).semantics { contentDescription = desc }) {
        Canvas(
            Modifier.fillMaxWidth().height(laneH * lanes.size + axisH)
                .pointerInput(Unit) { detectTapGestures(onTap = { pick(it.x) }) }
                .pointerInput(Unit) { detectHorizontalDragGestures { ch, _ -> ch.consume(); pick(ch.position.x) } }
        ) {
            val padL = 4.dp.toPx(); val padR = 4.dp.toPx()
            val w = size.width - padL - padR
            plotL = padL; plotW = w
            val lh = laneH.toPx()
            fun px(v: Double) = padL + ((v - x0) / (x1 - x0) * w).toFloat()
            val small = TextStyle(fontSize = 10.sp, color = onSurf)
            val cx = px(cursor)
            lanes.forEachIndexed { li, lane ->
                val top = li * lh
                val pT = top + 15.dp.toPx(); val pB = top + lh - 4.dp.toPx()
                var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE
                for (s in lane.series) for (v in s.y) if (v.isFinite()) { lo = min(lo, v); hi = max(hi, v) }
                if (lo > hi) { lo = 0.0; hi = 1.0 }
                if (hi - lo < 1e-6) { hi += 0.5; lo -= 0.5 }
                val pad = (hi - lo) * 0.08; lo -= pad; hi += pad
                fun py(v: Double) = pB - ((v - lo) / (hi - lo) * (pB - pT)).toFloat()
                if (li % 2 == 1) drawRect(lab.grid.copy(alpha = lab.grid.alpha * 0.5f), Offset(0f, top), Size(size.width, lh))
                drawLine(lab.grid, Offset(padL, top + lh), Offset(padL + w, top + lh), 1f)
                if (lo < 0 && hi > 0) drawLine(onSurf.copy(alpha = 0.35f), Offset(padL, py(0.0)), Offset(padL + w, py(0.0)), 1f)
                clipRect(padL, pT - 2, padL + w, pB + 2) {
                    for (s in lane.series.asReversed()) {
                        val path = Path()
                        val nn = min(s.x.size, s.y.size)
                        val stride = max(1, nn / 700)
                        var started = false
                        var i = 0
                        while (i < nn) {
                            val X = px(s.x[i]); val Y = py(s.y[i])
                            if (!started) { path.moveTo(X, Y); started = true } else path.lineTo(X, Y)
                            i += stride
                        }
                        drawPath(path, s.color, style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null))
                    }
                }
                // Beschriftung links, Werte am Cursor rechts
                val head = measurer.measure("${lane.label} (${lane.unit})", small.copy(color = text))
                drawText(head, topLeft = Offset(padL + 2, top + 1))
                val rng = measurer.measure("  ${fmt(lo + pad, lane.decimals)} … ${fmt(hi - pad, lane.decimals)}", small.copy(fontSize = 9.sp))
                drawText(rng, topLeft = Offset(padL + 2 + head.size.width, top + 1 + (head.size.height - rng.size.height)))
                var xr = padL + w
                for (s in lane.series.asReversed()) {
                    val v = valueAt(s, cursor) ?: continue
                    val m = measurer.measure(fmt(v, lane.decimals), small.copy(color = s.color))
                    xr -= m.size.width
                    drawText(m, topLeft = Offset(xr, top + 1))
                    xr -= 8.dp.toPx()
                }
            }
            // Zeitachse
            val axTop = lanes.size * lh
            val step = if (x1 - x0 > 2) 0.5 else 0.25
            var tv = 0.0
            while (tv <= x1 + 1e-9) {
                if (tv >= x0) {
                    val p = px(tv)
                    drawLine(lab.grid, Offset(p, 0f), Offset(p, axTop), 1f)
                    val m = measurer.measure(fmt(tv, 1), small)
                    drawText(m, topLeft = Offset((p - m.size.width / 2).coerceIn(0f, size.width - m.size.width), axTop + 3.dp.toPx()))
                }
                tv += step
            }
            drawLine(text, Offset(cx, 0f), Offset(cx, axTop), 1.4f)
        }
    }
}

/** Waagrechte Balken: je Bereich Aktuell (voll) und Vergleich (Umriss). */
@Composable
fun HBarChart(title: String, cur: List<Telemetry.Bin>, ref: List<Telemetry.Bin>?, col: Color, refCol: Color) {
    val measurer = rememberTextMeasurer()
    val onSurf = MaterialTheme.colorScheme.onSurfaceVariant
    val rowH = 20.dp
    val maxV = max(cur.maxOfOrNull { it.share } ?: 1.0, ref?.maxOfOrNull { it.share } ?: 0.0).coerceAtLeast(1.0)
    val desc = "$title: " + cur.joinToString("; ") { "${it.label} ${fmt(it.share, 0)} %" }
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Canvas(Modifier.fillMaxWidth().height(rowH * cur.size).semantics { contentDescription = desc }) {
            val style = TextStyle(fontSize = 10.sp, color = onSurf)
            val labW = 78.dp.toPx()
            val valW = 34.dp.toPx()
            val w = size.width - labW - valW
            val rh = rowH.toPx()
            cur.forEachIndexed { i, b ->
                val top = i * rh
                val lm = measurer.measure(b.label, style)
                drawText(lm, topLeft = Offset(labW - lm.size.width - 6.dp.toPx(), top + (rh - lm.size.height) / 2))
                val bw = (b.share / maxV * w).toFloat()
                drawRect(col, Offset(labW, top + rh * 0.18f), Size(bw, rh * 0.42f))
                ref?.getOrNull(i)?.let { r ->
                    val rw = (r.share / maxV * w).toFloat()
                    drawRect(refCol, Offset(labW, top + rh * 0.66f), Size(rw, rh * 0.2f))
                }
                val vm = measurer.measure("${fmt(b.share, 0)} %", style)
                drawText(vm, topLeft = Offset(labW + bw + 4.dp.toPx(), top + (rh - vm.size.height) / 2 - 2))
            }
        }
    }
}
