package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.physics.Mode
import de.k7labor.fahrwerk.physics.Stability
import de.k7labor.fahrwerk.physics.fmt

/** Punkte einer Eigenform über dem Tempo; Tempi ohne gefundene Form werden ausgelassen. */
private fun curve(s: Stability, modes: List<Mode?>, f: (Mode) -> Double): Pair<DoubleArray, DoubleArray> {
    val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
    for (i in modes.indices) { val m = modes[i] ?: continue; xs += s.speeds[i]; ys += f(m) }
    return xs.toDoubleArray() to ys.toDoubleArray()
}

/** Kleinste Dämpfung einer Form im Tempobereich, mit Tempo; null wenn nichts gefunden. */
private fun worst(s: Stability, modes: List<Mode?>): Pair<Double, Double>? =
    modes.indices.mapNotNull { i -> modes[i]?.let { it.damping to s.speeds[i] } }.minByOrNull { it.first }

/** Erstes Tempo, ab dem eine Form aufschaukelt (Dämpfung < 0). */
private fun onset(s: Stability, modes: List<Mode?>): Double? =
    modes.indices.firstOrNull { (modes[it]?.damping ?: 1.0) < 0.0 }?.let { s.speeds[it] }

@Composable
fun StabilityRig(vm: LabViewModel) {
    val data by vm.stab.collectAsState()
    val busy by vm.stabBusy.collectAsState()
    val damper by vm.stabDamper.collectAsState()
    val lab = LocalLabColors.current
    DisposableEffect(Unit) { vm.stabActive.value = true; onDispose { vm.stabActive.value = false } }

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            SectionCard("Fahrstabilität geradeaus") {
                BodyText(
                    "Rechnerische Prüfung ohne Fahrerhände: Wie stark neigt das Motorrad bei jedem Tempo zu Pendeln (Weave, das ganze Motorrad schaukelt langsam um Hoch- und Längsachse) " +
                        "und zu Lenkerschlagen (Wobble, nur der Lenker schlägt schnell hin und her)? Gerechnet wird mit Geometrie, Massen, Kreiselkräften der Räder und Reifen aus dem aktuellen Setup."
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = damper, onCheckedChange = { vm.stabDamper.value = it })
                    Text(" Serien-Lenkungsdämpfer aktiv")
                }
            }
        }
        val d = data
        if (d == null) {
            item { SectionCard { BodyText("Rechnet…") } }
        } else {
            val (cur, stock) = d
            item {
                SectionCard("Dämpfung der Eigenformen") {
                    val (wx, wy) = curve(cur, cur.weave) { it.damping * 100 }
                    val (bx, by) = curve(cur, cur.wobble) { it.damping * 100 }
                    val (swx, swy) = curve(stock, stock.weave) { it.damping * 100 }
                    val (sbx, sby) = curve(stock, stock.wobble) { it.damping * 100 }
                    LineChart(
                        listOf(
                            Series("Pendeln", wx, wy, lab.front),
                            Series("Lenkerschlagen", bx, by, lab.rear),
                            Series("Pendeln Serie", swx, swy, lab.front.copy(alpha = 0.5f), dashed = true),
                            Series("Lenkerschl. Serie", sbx, sby, lab.rear.copy(alpha = 0.5f), dashed = true)
                        ), "Tempo km/h", "Dämpfungsgrad %", xDecimals = 0, hLines = listOf(0.0 to "Grenze: darunter schaukelt es sich auf")
                    )
                    BodyText("Dämpfungsgrad: wie schnell eine Schwingung von selbst abklingt. Über 10 % beruhigt sie sich nach wenigen Schwingungen, nahe 0 % kaum noch, unter 0 % wird sie von selbst größer.")
                }
            }
            item {
                SectionCard("Frequenz der Eigenformen") {
                    val (wx, wy) = curve(cur, cur.weave) { it.freqHz }
                    val (bx, by) = curve(cur, cur.wobble) { it.freqHz }
                    LineChart(
                        listOf(Series("Pendeln", wx, wy, lab.front), Series("Lenkerschlagen", bx, by, lab.rear)),
                        "Tempo km/h", "Frequenz Hz", xDecimals = 0, yDecimals = 1, yMin = 0.0, height = 170.dp
                    )
                    BodyText("Pendeln liegt typisch bei 1–4 Hz und wird mit dem Tempo schneller, Lenkerschlagen bei 6–12 Hz.")
                }
            }
            item {
                SectionCard("Kennwerte") {
                    TableRow(listOf("Größe", "Aktuell", "Serie"), header = true)
                    fun w(p: Pair<Double, Double>?) = p?.let { "${fmt(it.first * 100, 0)} % bei ${fmt(it.second, 0)} km/h" } ?: "–"
                    fun o(v: Double?) = v?.let { "ab ${fmt(it, 0)} km/h" } ?: "stabil"
                    TableRow(listOf("Pendeln, schwächste Dämpfung", w(worst(cur, cur.weave)), w(worst(stock, stock.weave))))
                    TableRow(listOf("Pendeln schaukelt auf", o(onset(cur, cur.weave)), o(onset(stock, stock.weave))))
                    TableRow(listOf("Lenkerschlagen, schwächste Dämpfung", w(worst(cur, cur.wobble)), w(worst(stock, stock.wobble))))
                    TableRow(listOf("Lenkerschlagen schaukelt auf", o(onset(cur, cur.wobble)), o(onset(stock, stock.wobble))))
                    Spacer(Modifier.height(6.dp))
                    BodyText(
                        "Weniger Nachlauf (Gabel weiter durchgesteckt, Heck höher) macht die Lenkung handlicher, senkt aber meist die Dämpfung des Lenkerschlagens. " +
                            "Schalte den Lenkungsdämpfer aus, um zu sehen, wie viel Reserve er bringt. Annahme: Rahmen und Gabel sind im Modell seitlich unendlich steif. " +
                            "Echte Motorräder pendeln deshalb bei hohem Tempo eher früher als hier gerechnet, Lenkerschlagen ist bei hohem Tempo eher harmloser als gerechnet."
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
