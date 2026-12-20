package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.data.Help
import de.k7labor.fahrwerk.data.HelpEntry

/** Öffnet die Erklärung zu einem Schlüssel (c:fReb, s:BUMP, m:travel …). Leere Funktion = keine Hilfe verfügbar. */
val LocalHelp = compositionLocalOf<(String) -> Unit> { {} }

/** Kleines ⓘ, das die Erklärung zum Schlüssel öffnet. */
@Composable
fun InfoButton(key: String, modifier: Modifier = Modifier) {
    val open = LocalHelp.current
    val e = Help[key] ?: return
    IconButton(onClick = { open(key) }, modifier = modifier.size(36.dp).semantics { contentDescription = "Erklärung: ${e.title}" }) {
        Icon(LabIcons.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
    }
}

/** Antippen löst onClick aus, lange Drücken öffnet die Erklärung zum Schlüssel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.helpClick(key: String?, onClick: (() -> Unit)? = null): Modifier {
    val open = LocalHelp.current
    if (key == null || Help[key] == null) return if (onClick != null) this.clickable(onClick = onClick) else this
    return this.combinedClickable(onClick = { onClick?.invoke() }, onLongClickLabel = "Erklärung", onLongClick = { open(key) })
}

/** Erklärung als Blatt von unten: was es ist, Wirkung, Praxis-Tipp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpSheet(key: String, onDismiss: () -> Unit, onGlossary: (String) -> Unit) {
    val e = Help[key] ?: run { onDismiss(); return }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp).navigationBarsPadding()
        ) {
            Text(e.cat.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(e.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            HelpBody(e)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onGlossary(key) }) { Text("Im Glossar zeigen") }
                TextButton(onClick = onDismiss) { Text("Schließen") }
            }
        }
    }
}

@Composable
private fun HelpBody(e: HelpEntry) {
    if (e.what.isNotBlank()) Text(e.what, style = MaterialTheme.typography.bodyLarge)
    if (e.effect.isNotBlank()) HelpBox("Wirkung", e.effect, MaterialTheme.colorScheme.primaryContainer)
    directionText(e.key)?.let { HelpBox("Richtung", it, MaterialTheme.colorScheme.surfaceContainerHigh) }
    // Nicht „drehen“: auch Luftdruck, Federn, Ölstand und Temperaturen haben Anzeichen
    Help.signs[e.key]?.let { HelpBox("Woran du es merkst", it, LocalLabColors.current.warn.copy(alpha = 0.12f)) }
    if (e.tip.isNotBlank()) HelpBox("Praxis-Tipp", e.tip, LocalLabColors.current.good.copy(alpha = 0.14f))
}

/** „−“ und „+“ eines Einstellers als Satz (1.12), null für Begriffe ohne Einsteller. */
fun directionText(helpKey: String): String? {
    if (!helpKey.startsWith("c:")) return null
    val d = de.k7labor.fahrwerk.physics.Directions.of(helpKey.removePrefix("c:")) ?: return null
    return "− : ${d.minus}\n+ : ${d.plus}"
}

/**
 * Aufklappbare Kurz-Erklärung unter einem Einsteller (1.12): Wirkung und Anzeichen direkt am Regler,
 * ohne das Erklärblatt zu öffnen.
 */
@Composable
fun ControlExplain(key: String) {
    val hk = "c:$key"
    val e = Help[hk] ?: return
    var open by rememberSaveable(key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        // Wie CollapsibleCard: als Knopf mit Zustand ansagen, ohne das Pfeilzeichen vorzulesen
        Text(
            if (open) "Erklärung ausblenden ⌃" else "Was bewirkt das? ⌄",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(role = Role.Button, onClickLabel = if (open) "zuklappen" else "aufklappen") { open = !open }
                .semantics {
                    contentDescription = if (open) "Erklärung ausblenden" else "Was bewirkt das?"
                    stateDescription = if (open) "offen" else "zu"
                }
                .padding(vertical = 6.dp)
        )
        if (open) {
            if (e.effect.isNotBlank()) Text(e.effect, style = MaterialTheme.typography.bodyMedium)
            Help.signs[hk]?.let {
                Text("Woran du es merkst", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            if (e.tip.isNotBlank()) {
                Text("Praxis-Tipp", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                Text(e.tip, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun HelpBox(title: String, text: String, bg: Color) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).background(bg, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Glossar mit Suche; focusKey klappt einen Eintrag auf und scrollt hin. */
@Composable
fun GlossaryScreen(focusKey: String?) {
    var q by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(focusKey) }
    val list = remember(q) { Help.search(q) }
    val state = rememberLazyListState()
    // Zeilen: Kopf (Suche) + je Bereich eine Überschrift + Einträge
    val rows = remember(list) {
        val out = ArrayList<Any>()
        var cat: Any? = null
        for (e in list) { if (e.cat != cat) { out.add(e.cat); cat = e.cat }; out.add(e) }
        out
    }
    LaunchedEffect(focusKey) {
        if (focusKey != null) {
            open = focusKey
            val i = rows.indexOfFirst { it is HelpEntry && it.key == focusKey }
            if (i >= 0) state.scrollToItem(i + 1)
        }
    }
    LazyColumn(Modifier.fillMaxWidth(), state = state) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = q, onValueChange = { q = it.take(60) }, singleLine = true,
                    leadingIcon = { Icon(LabIcons.Search, null) },
                    placeholder = { Text("Begriff suchen, z. B. Zugstufe") },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (list.isEmpty()) "Nichts gefunden. Versuch ein anderes Wort." else "${list.size} Begriffe · antippen zum Aufklappen",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                )
            }
        }
        items(rows, key = { if (it is HelpEntry) it.key else "cat:$it" }) { r ->
            if (r is HelpEntry) {
                val expanded = open == r.key
                Card(
                    onClick = { open = if (expanded) null else r.key },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(if (expanded) "⌄" else "›", style = MaterialTheme.typography.titleLarge)
                        }
                        if (expanded) {
                            Spacer(Modifier.height(4.dp))
                            HelpBody(r)
                        } else if (r.what.isNotBlank()) {
                            Text(r.what, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                Text(
                    (r as de.k7labor.fahrwerk.data.HelpCat).label, style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp)
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
