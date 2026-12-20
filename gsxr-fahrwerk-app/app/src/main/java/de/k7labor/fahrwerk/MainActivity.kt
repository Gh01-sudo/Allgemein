package de.k7labor.fahrwerk

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.k7labor.fahrwerk.data.ThemeMode
import de.k7labor.fahrwerk.ui.CockpitScreen
import de.k7labor.fahrwerk.ui.GlossaryScreen
import de.k7labor.fahrwerk.ui.HelpSheet
import de.k7labor.fahrwerk.ui.LabIcons
import de.k7labor.fahrwerk.ui.LocalHelp
import de.k7labor.fahrwerk.ui.DataScreen
import de.k7labor.fahrwerk.ui.K7Theme
import de.k7labor.fahrwerk.ui.LibraryScreen
import de.k7labor.fahrwerk.ui.RigScreen
import de.k7labor.fahrwerk.ui.SetupScreen
import de.k7labor.fahrwerk.ui.WorkshopScreen
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val vm: LabViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val theme by vm.theme.collectAsState()
            // Symbole der Systemleisten passend zum gewählten Farbschema (nicht nur zum Systemmodus)
            val dark = when (theme) { ThemeMode.AUTO -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(DARK_SCRIM)
                    else SystemBarStyle.light(LIGHT_SCRIM, DARK_SCRIM)
                )
                onDispose {}
            }
            K7Theme(theme) { App(vm) }
        }
    }

    private companion object {
        // Gleiche Abdeckung der Navigationsleiste wie die Vorgaben von enableEdgeToEdge()
        val LIGHT_SCRIM = AndroidColor.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = AndroidColor.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}

fun Tab.icon(): ImageVector = when (this) {
    Tab.COCKPIT -> LabIcons.Gauge
    Tab.SETUP -> LabIcons.Sliders
    Tab.RIG -> LabIcons.Chart
    Tab.WORKSHOP -> LabIcons.Wrench
    Tab.MORE -> LabIcons.Folder
}

@Composable
fun App(vm: LabViewModel) {
    val tab by vm.tab.collectAsState()
    val theme by vm.theme.collectAsState()
    val helpKey by vm.helpKey.collectAsState()
    val fullSim by vm.fullSim.collectAsState()
    val full = fullSim && tab == Tab.RIG
    val snack = remember { SnackbarHostState() }
    // collectLatest bricht die laufende Meldung ab (blendet sie aus), statt neue Meldungen hinten anzustellen
    LaunchedEffect(Unit) { vm.messages.collectLatest { snack.showSnackbar(it) } }
    CompositionLocalProvider(LocalHelp provides { k: String -> vm.helpKey.value = k }) {
        Scaffold(
            topBar = {
                if (!full) Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("K7 FAHRWERKSLABOR", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(tab.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { vm.openGlossary() }) { Icon(LabIcons.Help, "Glossar öffnen", Modifier.size(28.dp)) }
                    IconButton(onClick = { vm.cycleTheme() }) {
                        Icon(
                            when (theme) { ThemeMode.AUTO -> LabIcons.ThemeAuto; ThemeMode.LIGHT -> LabIcons.Sun; ThemeMode.DARK -> LabIcons.Moon },
                            "Farbschema: ${theme.label}, antippen zum Wechseln", Modifier.size(28.dp)
                        )
                    }
                }
            },
            bottomBar = {
                if (!full) NavigationBar {
                    for (t in Tab.entries) NavigationBarItem(
                        selected = tab == t,
                        onClick = { vm.tab.value = t },
                        icon = { Icon(t.icon(), null) },
                        label = { Text(t.title) }
                    )
                }
            },
            snackbarHost = { SnackbarHost(snack) }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when (tab) {
                    Tab.COCKPIT -> CockpitScreen(vm)
                    Tab.SETUP -> SetupScreen(vm)
                    Tab.RIG -> RigScreen(vm)
                    Tab.WORKSHOP -> WorkshopScreen(vm)
                    Tab.MORE -> MoreScreen(vm)
                }
            }
        }
        helpKey?.let { k -> HelpSheet(k, onDismiss = { vm.helpKey.value = null }, onGlossary = { vm.openGlossary(it) }) }
    }
}

@Composable
fun MoreScreen(vm: LabViewModel) {
    val sub by vm.moreTab.collectAsState()
    val focus by vm.glossaryFocus.collectAsState()
    Column(Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            for ((i, t) in MoreTab.entries.withIndex()) {
                SegmentedButton(selected = sub == t, onClick = { vm.moreTab.value = t }, shape = SegmentedButtonDefaults.itemShape(i, MoreTab.entries.size)) { Text(t.title) }
            }
        }
        Box(Modifier.weight(1f)) {
            when (sub) {
                MoreTab.LIBRARY -> LibraryScreen(vm)
                MoreTab.GLOSSARY -> GlossaryScreen(focus)
                MoreTab.DATA -> DataScreen(vm)
            }
        }
    }
}
