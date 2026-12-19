package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.LabViewModel
import de.k7labor.fahrwerk.physics.fmt
import kotlin.math.abs

/**
 * Leiste „Letzte Änderung“ (1.6): was zuletzt verstellt wurde, Index vorher → jetzt,
 * die am stärksten betroffene Fahrsituation und „Rückgängig“. Unsichtbar ohne Änderung.
 */
@Composable
fun ChangeBar(vm: LabViewModel) {
    val prev by vm.prevRun.collectAsState()
    val run by vm.run.collectAsState()
    val changes by vm.changes.collectAsState()
    val p = prev ?: return
    val r = run ?: return
    if (changes.isEmpty()) return
    val lab = LocalLabColors.current
    val dIdx = r.overall - p.overall
    val top = r.results.mapNotNull { (id, res) -> p.results[id]?.let { id to res.score - it.score } }
        .maxByOrNull { abs(it.second) }?.takeIf { abs(it.second) >= 0.05 }
    Box(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp)).background(lab.tip).padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 10.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Letzte Änderung", style = MaterialTheme.typography.labelLarge)
                InfoButton("changebar")
                Box(Modifier.weight(1f))
                TextButton(onClick = { vm.undo() }) {
                    Icon(LabIcons.Undo, null, modifier = Modifier.size(20.dp))
                    Text(" Rückgängig")
                }
            }
            Text(
                changes.first() + if (changes.size > 1) " (+${changes.size - 1} weitere)" else "",
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Index ${fmt(p.overall, 1)} → ${fmt(r.overall, 1)}", deltaText(dIdx), dIdx)
                // 1.9: Antippen zeigt die am stärksten betroffene Situation im Prüfstand
                top?.let { (id, d) -> Chip(id.short + " ▸", deltaText(d), d, Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Im Prüfstand ansehen") { vm.showScenario(id) }) }
            }
        }
    }
}

@Composable
private fun Chip(label: String, delta: String, d: Double, modifier: Modifier = Modifier) {
    val lab = LocalLabColors.current
    val c = when { abs(d) < 0.05 -> MaterialTheme.colorScheme.onSurface; d > 0 -> lab.good; else -> lab.bad }
    Box(Modifier.clip(RoundedCornerShape(12.dp)).then(modifier).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row {
            Text("$label ", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
            Text(delta, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold, color = c)
        }
    }
}
