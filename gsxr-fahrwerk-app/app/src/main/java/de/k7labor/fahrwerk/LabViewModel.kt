package de.k7labor.fahrwerk

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.k7labor.fahrwerk.data.Content
import de.k7labor.fahrwerk.data.ImportResult
import de.k7labor.fahrwerk.data.SagApplied
import de.k7labor.fahrwerk.data.SagInput
import de.k7labor.fahrwerk.data.SavedSetup
import de.k7labor.fahrwerk.data.SetupCodec
import de.k7labor.fahrwerk.data.Store
import de.k7labor.fahrwerk.data.ThemeMode
import de.k7labor.fahrwerk.physics.Course
import de.k7labor.fahrwerk.physics.ScenarioResult
import de.k7labor.fahrwerk.physics.ScenarioSpec
import de.k7labor.fahrwerk.physics.isDefaultParams
import de.k7labor.fahrwerk.physics.runScenario
import de.k7labor.fahrwerk.physics.scenarioParam
import de.k7labor.fahrwerk.physics.Checks
import de.k7labor.fahrwerk.physics.Controls
import de.k7labor.fahrwerk.physics.Frf
import de.k7labor.fahrwerk.physics.Physics
import de.k7labor.fahrwerk.physics.Profile
import de.k7labor.fahrwerk.physics.Rig
import de.k7labor.fahrwerk.physics.RunAll
import de.k7labor.fahrwerk.physics.ScenarioId
import de.k7labor.fahrwerk.physics.Setup
import de.k7labor.fahrwerk.physics.ShakeMode
import de.k7labor.fahrwerk.physics.Stability
import de.k7labor.fahrwerk.physics.StabilityAnalysis
import de.k7labor.fahrwerk.physics.fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs

/** Hauptregister (1.7): Cockpit, Einstellen, Prüfstand, Werkstatt, Mehr. */
enum class Tab(val title: String) {
    COCKPIT("Cockpit"), SETUP("Einstellen"), RIG("Prüfstand"), WORKSHOP("Werkstatt"), MORE("Mehr")
}

/** Unterseiten von „Mehr“. */
enum class MoreTab(val title: String) { LIBRARY("Setups"), GLOSSARY("Glossar"), DATA("Daten") }

/**
 * Zuerst gerechnete Situation (1.9): Der Prüfstand zeigt sie, sobald sie fertig ist, noch bevor alle anderen
 * Situationen durch sind. [setup] und [speedKmh] gehören genau zu diesem Ergebnis, [stock] ist dieselbe Situation
 * mit Serie bei derselben Beladung und demselben Tempo (sonst zeigte „Serie“ bis zum Gesamtergebnis den alten Stand).
 */
data class FocusRun(val res: ScenarioResult, val setup: Setup, val speedKmh: Double, val stock: ScenarioResult? = null)

/** Ein Vergleichspartner: „Aktuell“, „Serie“ oder ein gespeichertes Setup (stabile ID, Review-Punkt 11). */
data class CmpRef(val id: String, val name: String)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LabViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    private val _setup = MutableStateFlow(store.loadSetup())
    val setup = _setup.asStateFlow()
    private val _speed = MutableStateFlow(store.speed)
    val speed = _speed.asStateFlow()
    private val _run = MutableStateFlow<RunAll?>(null)
    val run = _run.asStateFlow()
    private val _stockRun = MutableStateFlow<RunAll?>(null)
    val stockRun = _stockRun.asStateFlow()
    private val _busy = MutableStateFlow(true)
    val busy = _busy.asStateFlow()
    private val _library = MutableStateFlow(store.loadLibrary())
    val library = _library.asStateFlow()
    private val _sag = MutableStateFlow(store.loadSag())
    val sag = _sag.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    /** Ruhige Darstellung (keine selbstlaufende Animation). Folgt anfangs „Animationen entfernen“ des Systems. */
    private val _calm = MutableStateFlow(
        store.loadCalm(
            runCatching { android.provider.Settings.Global.getFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
        )
    )
    val calm = _calm.asStateFlow()
    fun setCalm(v: Boolean) { _calm.value = v; store.saveCalm(v) }

    val tab = MutableStateFlow(Tab.COCKPIT)
    /** Prüfstand im Vollbild (1.11): App-Leisten und Register ausgeblendet. */
    val fullSim = MutableStateFlow(false)
    val moreTab = MutableStateFlow(MoreTab.LIBRARY)
    val scenario = MutableStateFlow(ScenarioId.BUMP)

    // --- Darstellung und Hilfe (1.7) ---
    private val _theme = MutableStateFlow(store.loadTheme())
    val theme = _theme.asStateFlow()
    fun setTheme(t: ThemeMode) { _theme.value = t; store.saveTheme(t) }
    /** Schaltet Wie Handy → Hell → Dunkel → Wie Handy. */
    fun cycleTheme() = setTheme(ThemeMode.entries[(_theme.value.ordinal + 1) % ThemeMode.entries.size])

    private val _helpTipSeen = MutableStateFlow(store.helpTipSeen)
    val helpTipSeen = _helpTipSeen.asStateFlow()
    fun dismissHelpTip() { _helpTipSeen.value = true; store.helpTipSeen = true }

    /** Offene Erklärung (Schlüssel) oder null. */
    val helpKey = MutableStateFlow<String?>(null)
    /** Eintrag, der im Glossar aufgeklappt werden soll. */
    val glossaryFocus = MutableStateFlow<String?>(null)
    fun openGlossary(key: String? = null) { helpKey.value = null; glossaryFocus.value = key; moreTab.value = MoreTab.GLOSSARY; tab.value = Tab.MORE }

    // --- Letzte Änderung (1.6): Ergebnis vorher, Liste der Änderungen, Rückgängig ---
    private val _prevRun = MutableStateFlow<RunAll?>(null)
    val prevRun = _prevRun.asStateFlow()
    private val _changes = MutableStateFlow<List<String>>(emptyList())
    val changes = _changes.asStateFlow()

    /**
     * Zählt Bedienvorgänge (1.9). Alles, was in kurzem Abstand verstellt wird (Regler ziehen, mehrmals „+“),
     * ist ein Vorgang. „Vorher“ ist der Stand vor dem ganzen Vorgang, nicht das letzte Zwischenergebnis beim Ziehen.
     */
    private val _editEpoch = MutableStateFlow(0)
    val editEpoch = _editEpoch.asStateFlow()
    private var lastEditAt = Long.MIN_VALUE / 2
    private var lastEditKind = EDIT_SETUP
    /** Pause, ab der ein neuer Bedienvorgang beginnt (ms); Tests mit langsamer Rechnung setzen sie höher. */
    internal var gestureGapMs = GESTURE_GAP_MS

    /**
     * kind: [EDIT_SETUP] Einsteller, Profil, Tempo; [EDIT_SCENARIO] Regler und Strecke der Fahrsituation;
     * [EDIT_SINGLE] Rückgängig, Laden, Übernehmen: immer ein eigener Vorgang. Wechselt die Art, beginnt ebenfalls
     * ein neuer Vorgang, damit „Vorher“ nie zugleich ein anderes Setup und andere Prüfbedingungen hat.
     */
    private fun markEdit(kind: Int = EDIT_SETUP) {
        val now = System.nanoTime() / 1_000_000
        if (kind == EDIT_SINGLE || kind != lastEditKind || now - lastEditAt > gestureGapMs) _editEpoch.value++
        lastEditAt = now
        lastEditKind = kind
    }
    /** Vorgang, zu dem das zuletzt gezeigte Gesamtergebnis gehört. */
    private var runEpoch = 0

    /** Zuerst gerechnete Situation des laufenden Durchgangs, null sobald das Gesamtergebnis da ist. */
    private val _focus = MutableStateFlow<FocusRun?>(null)
    val focus = _focus.asStateFlow()

    /** Stand vor der letzten Änderung wiederherstellen (Setup und Tempo). */
    fun undo() {
        val p = _prevRun.value ?: return
        // Immer ein eigener Vorgang: sonst bliebe „Vorher“ der Stand vor dem Ziehen, die Leiste verschwände
        // und der Stand vor dem Rückgängig wäre nicht mehr erreichbar
        markEdit(EDIT_SINGLE)
        _speed.value = p.speedKmh; store.speed = p.speedKmh
        update(p.setup, mark = false)
        toast("Letzte Änderung rückgängig gemacht")
    }

    private fun describeChanges(a: RunAll, b: RunAll): List<String> {
        val out = ArrayList<String>()
        if (a.setup.profile != b.setup.profile) out += "Profil ${a.setup.profile.label} → ${b.setup.profile.label}"
        for (c in Controls.all) {
            val x = a.setup[c.key]; val y = b.setup[c.key]
            if (abs(x - y) > 1e-9) out += "${c.label} ${fmt(x, c.decimals)} → ${fmt(y, c.decimals)} ${c.unit}".trim()
        }
        if (a.speedKmh != b.speedKmh) out += "Tempo ${fmt(a.speedKmh, 0)} → ${fmt(b.speedKmh, 0)} km/h"
        return out
    }

    // --- Fahrsituationen mit eigenen Reglern und Strecken (1.5) ---
    private val _scenParams = MutableStateFlow(store.loadScenarioParams())
    val scenParams = _scenParams.asStateFlow()
    fun paramsOf(id: ScenarioId): Map<String, Double> = _scenParams.value[id] ?: emptyMap()
    fun setParam(id: ScenarioId, key: String, v: Double) {
        val d = id.params.firstOrNull { it.key == key } ?: return
        val x = d.sanitize(v)
        // Andere Prüfbedingungen sind ein eigener Vorgang: „Vorher“ im Prüfstand wird der Stand davor (1.9)
        if (scenarioParam(id, paramsOf(id), key) != x) markEdit(EDIT_SCENARIO)
        _scenParams.update { it + (id to ((it[id] ?: emptyMap()) + (key to x))) }
        store.saveScenarioParams(_scenParams.value)
    }
    fun resetParams(id: ScenarioId) {
        if (!_scenParams.value[id].isNullOrEmpty()) markEdit(EDIT_SCENARIO)
        _scenParams.update { it - id }; store.saveScenarioParams(_scenParams.value)
    }

    private val _courses = MutableStateFlow(store.loadCourses())
    val courses = _courses.asStateFlow()
    private val _draft = MutableStateFlow(store.loadDraftCourse())
    val draft = _draft.asStateFlow()
    fun setDraft(c: Course) {
        if (c != _draft.value) markEdit(EDIT_SCENARIO)
        _draft.value = c; store.saveDraftCourse(c)
    }
    fun saveCourse(name: String) {
        val n = name.trim().ifBlank { _draft.value.name }.take(40)
        val c = _draft.value.copy(name = n)
        setDraft(c)
        if (_courses.value.size >= Store.MAX_COURSES && _courses.value.none { it.name == n }) { toast("Höchstens ${Store.MAX_COURSES} Strecken: erst eine löschen"); return }
        _courses.update { l -> l.filterNot { it.name == n } + c }
        store.saveCourses(_courses.value)
        toast("Strecke „$n“ gespeichert")
    }
    fun loadCourse(c: Course) { setDraft(c); toast("Strecke „${c.name}“ geladen") }
    fun deleteCourse(c: Course) { _courses.update { l -> l.filterNot { it.name == c.name } }; store.saveCourses(_courses.value); toast("Strecke „${c.name}“ gelöscht") }

    /** Ergebnis der gewählten Situation, wenn sie nicht zum Standardlauf gehört (eigene Werte, weitere Situationen). */
    private val _extra = MutableStateFlow<Pair<ScenarioResult, ScenarioResult>?>(null)
    val extra = _extra.asStateFlow()
    private val _extraBusy = MutableStateFlow(false)
    val extraBusy = _extraBusy.asStateFlow()
    /** Die Prüfstand-Ansicht ist offen: nur dann weitere Situationen rechnen. */
    val rigActive = MutableStateFlow(false)

    /** Wird die Situation mit Standardwerten im Gesamtlauf gerechnet? */
    fun inMainRun(id: ScenarioId): Boolean = id.classic && isDefaultParams(id, paramsOf(id))

    // Rüttelprüfstand: nur rechnen, wenn er offen ist
    val shakeMode = MutableStateFlow(ShakeMode.FRONT)
    val shakeActive = MutableStateFlow(false)
    val shakeAmp = MutableStateFlow(Rig.AMP_MM)
    private val _frf = MutableStateFlow<Pair<Frf, Frf>?>(null)
    val frf = _frf.asStateFlow()
    private val _frfBusy = MutableStateFlow(false)
    val frfBusy = _frfBusy.asStateFlow()

    // Stabilitätsanalyse (Pendeln, Lenkerschlagen): nur rechnen, wenn die Ansicht offen ist
    val stabActive = MutableStateFlow(false)
    val stabDamper = MutableStateFlow(true)
    private val _stab = MutableStateFlow<Pair<Stability, Stability>?>(null)
    val stab = _stab.asStateFlow()
    private val _stabBusy = MutableStateFlow(false)
    val stabBusy = _stabBusy.asStateFlow()

    // Empfehlung als Vorschau (erst nach Bestätigung übernehmen, Review-Punkt 17)
    private val _recommendation = MutableStateFlow<Physics.Recommendation?>(null)
    val recommendation = _recommendation.asStateFlow()
    private val _recBusy = MutableStateFlow(false)
    val recBusy = _recBusy.asStateFlow()

    // Vergleich
    val cmpA = MutableStateFlow(CmpRef("cur", "Aktuell"))
    val cmpB = MutableStateFlow(CmpRef("stock", "Serie"))
    private val _cmpRuns = MutableStateFlow<Map<String, RunAll>>(emptyMap())
    val cmpRuns = _cmpRuns.asStateFlow()

    private val _checks = MutableStateFlow<List<Checks.Check>>(emptyList())
    val checks = _checks.asStateFlow()

    private var stockKey: String? = null

    /** Serien-Ergebnisse der weiteren Situationen (Situation + Regler + Serie mit Beladung + Tempo), zuletzt benutzte zuerst behalten. */
    private val stockExtra = LinkedHashMap<Triple<ScenarioSpec, String, Double>, ScenarioResult>(16, 0.75f, true)

    /**
     * Ablegen und Speicher begrenzen: höchstens 12 Einträge und [STOCK_CACHE_SAMPLES] Messpunkte. Eine lange eigene
     * Strecke (bis 300 s) hat rund 150 000 Messpunkte je Verlauf, etwa 25 MB; zwölf davon brächten das Handy an die
     * Speichergrenze. Das neueste Ergebnis bleibt immer (es ist ohnehin das gezeigte).
     */
    private fun cacheStock(key: Triple<ScenarioSpec, String, Double>, r: ScenarioResult) = synchronized(stockExtra) {
        stockExtra[key] = r
        var total = stockExtra.values.sumOf { it.trace.t.size.toLong() }
        val eldest = stockExtra.values.iterator()   // zuerst die am längsten nicht benutzten
        while (stockExtra.size > 1 && (stockExtra.size > 12 || total > STOCK_CACHE_SAMPLES)) {
            total -= eldest.next().trace.t.size
            eldest.remove()
        }
    }

    // --- Ampel unter den Einstellern (1.12) ---
    private val _sweeps = MutableStateFlow<Map<String, de.k7labor.fahrwerk.physics.Sweep>>(emptyMap())
    /** Letzte Ampel je Einsteller. Gilt nur, solange [de.k7labor.fahrwerk.physics.Sweep.matches] passt, sonst wird sie neu gerechnet. */
    val sweeps = _sweeps.asStateFlow()
    /** Einsteller, deren Ampel gerade auf dem Bildschirm steht (Zähler, weil ein Einsteller zweimal sichtbar sein kann). */
    private val sweepWanted = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val _sweepBusy = MutableStateFlow<String?>(null)
    /** Einsteller, dessen Ampel gerade rechnet, oder null. */
    val sweepBusy = _sweepBusy.asStateFlow()

    fun wantSweep(key: String) = sweepWanted.update { it + (key to ((it[key] ?: 0) + 1)) }
    fun unwantSweep(key: String) = sweepWanted.update { m ->
        val n = (m[key] ?: 0) - 1
        if (n <= 0) m - key else m + (key to n)
    }

    init {
        // Ampel: rechnet nacheinander die sichtbaren Einsteller, deren Ampel nicht mehr zum Setup passt.
        // Läuft erst, wenn die Hauptrechnung fertig ist, damit das Bild beim Verstellen nicht langsamer wird.
        viewModelScope.launch {
            combine(_setup, _speed, sweepWanted, _busy, _extraBusy) { s, v, w, b, eb -> Triple(s, v, w.keys.toList()) to (b || eb) }
                .debounce(SWEEP_DEBOUNCE_MS)
                .collectLatest { (t, mainBusy) ->
                    val (s, v, keys) = t
                    if (mainBusy) return@collectLatest
                    val job = currentCoroutineContext()[Job]
                    // Sofort aufhören, sobald wieder verstellt wird oder die Hauptrechnung läuft. Auf collectLatest allein
                    // ist hier kein Verlass: debounce reicht den neuen Stand erst nach der Ruhepause weiter, also erst nach
                    // der Hauptrechnung. Bis dahin nähme die Ampel fürs alte Setup der Hauptrechnung die Kerne weg.
                    val cancelled = {
                        job?.isActive == false || _busy.value || _extraBusy.value || _setup.value != s || _speed.value != v
                    }
                    try {
                        for (k in keys) {
                            if (!Controls.byKey.containsKey(k)) continue
                            if (_sweeps.value[k]?.matches(s, v) == true) continue
                            if (cancelled()) return@collectLatest
                            _sweepBusy.value = k
                            val sw = withContext(Dispatchers.Default) { de.k7labor.fahrwerk.physics.Ampel.sweep(s, v, k, cancelled) }
                                ?: return@collectLatest
                            // Fertige Ampel behalten: ob sie zum dann gültigen Setup passt, prüft Sweep.matches
                            _sweeps.update { it + (k to sw) }
                            if (cancelled()) return@collectLatest
                        }
                    } finally {
                        _sweepBusy.value = null
                    }
                }
        }
    }

    init {
        viewModelScope.launch {
            combine(_setup, _speed) { s, v -> s to v }.debounce(MAIN_DEBOUNCE_MS).collectLatest { (s, v) ->
                _busy.value = true
                // currentCoroutineContext(): der Job dieses collectLatest-Durchlaufs. Ein bloßes
                // coroutineContext würde hier den äußeren launch-Job liefern, der nie abgebrochen wird.
                val job = currentCoroutineContext()[Job]
                val cancelled = { job?.isActive == false }
                val epoch = _editEpoch.value
                val stockSt = s.toStockKeepLoad()
                val key = SetupCodec.export(stockSt) + v
                val stockOld = _stockRun.value?.takeIf { key == stockKey }
                // 1.9: Ist der Prüfstand offen, die gezeigte Situation zuerst rechnen und sofort zeigen. Haben sich
                // Beladung oder Tempo geändert, Serie dieser Situation gleichzeitig mitrechnen, damit der Vergleich passt.
                val fid = scenario.value.takeIf { rigActive.value && inMainRun(it) }
                val have = HashMap<ScenarioId, ScenarioResult>()
                val haveStock = HashMap<ScenarioId, ScenarioResult>()
                if (fid != null) {
                    val (r, rs) = withContext(Dispatchers.Default) {
                        val sj = if (stockOld == null && stockSt != s) async { runScenario(fid, stockSt, v, Physics.calibration, cancelled = cancelled) } else null
                        runScenario(fid, s, v, Physics.calibration, cancelled = cancelled) to sj?.await()
                    }
                    if (cancelled()) return@collectLatest
                    have[fid] = r
                    if (rs != null) haveStock[fid] = rs
                    _focus.value = FocusRun(r, s, v, rs ?: stockOld?.results?.get(fid) ?: r.takeIf { stockSt == s })
                }
                val res = withContext(Dispatchers.Default) {
                    if (stockSt == s) {
                        val st = stockOld ?: Physics.runAllParallel(s, v, have = have, cancelled = cancelled)
                        st to st
                    } else {
                        val stock = async { stockOld ?: Physics.runAllParallel(stockSt, v, have = haveStock, cancelled = cancelled) }
                        val cur = Physics.runAllParallel(s, v, have = have, cancelled = cancelled)
                        stock.await() to cur
                    }
                }
                if (cancelled()) return@collectLatest
                if (res.first.results.size == ScenarioId.CLASSIC.size) { _stockRun.value = res.first; stockKey = key }
                if (res.second.results.size == ScenarioId.CLASSIC.size) {
                    val old = _run.value
                    if (old != null && (old.setup != res.second.setup || old.speedKmh != res.second.speedKmh)) {
                        // Neuer Bedienvorgang: das bisher gezeigte Ergebnis wird „Vorher“. Im selben Vorgang bleibt „Vorher“ stehen.
                        if (epoch != runEpoch || _prevRun.value == null) _prevRun.value = old
                        _changes.value = describeChanges(_prevRun.value ?: old, res.second)
                        // Nur ein Ergebnis mit echter Änderung gehört zum Vorgang. Ein Lauf ohne Änderung („+“ und gleich
                        // wieder „−“) darf den Vorgang nicht belegen, sonst bliebe „Vorher“ beim vorigen Vorgang stehen.
                        runEpoch = epoch
                    }
                    _run.value = res.second
                }
                _focus.value = null
                _busy.value = false
            }
        }
        viewModelScope.launch {
            combine(_setup, shakeMode, shakeActive, shakeAmp) { s, m, a, amp -> listOf(s, m, a, amp) }.debounce(250).collectLatest { l ->
                val s = l[0] as Setup; val m = l[1] as ShakeMode; val a = l[2] as Boolean; val amp = l[3] as Double
                if (!a) return@collectLatest
                _frfBusy.value = true
                val job = currentCoroutineContext()[Job]
                val cancelled = { job?.isActive == false }
                val r = withContext(Dispatchers.Default) {
                    Rig.shake(s, m, amp, cancelled = cancelled) to Rig.shake(s.toStockKeepLoad(), m, amp, cancelled = cancelled)
                }
                if (!cancelled()) { _frf.value = r; _frfBusy.value = false }
            }
        }
        viewModelScope.launch {
            combine(_setup, stabDamper, stabActive) { s, d, a -> Triple(s, d, a) }.debounce(250).collectLatest { (s, d, a) ->
                if (!a) return@collectLatest
                _stabBusy.value = true
                val job = currentCoroutineContext()[Job]
                val cancelled = { job?.isActive == false }
                val r = withContext(Dispatchers.Default) {
                    StabilityAnalysis.run(s, d, cancelled = cancelled) to StabilityAnalysis.run(s.toStockKeepLoad(), d, cancelled = cancelled)
                }
                if (!cancelled()) { _stab.value = r; _stabBusy.value = false }
            }
        }
        viewModelScope.launch {
            combine(_setup, cmpA, cmpB, _library, _speed) { s, a, b, lib, v -> listOf(a, b) to Triple(s, lib, v) }.debounce(300).collectLatest { (refs, ctx) ->
                val (s, lib, v) = ctx
                val job = currentCoroutineContext()[Job]
                val map = mutableMapOf<String, RunAll>()
                for (r in refs) {
                    val st = resolve(r.id, s, lib) ?: continue
                    val res = withContext(Dispatchers.Default) { Physics.runAll(st, v, cancelled = { job?.isActive == false }) }
                    if (job?.isActive == false) return@collectLatest
                    map[r.id] = res
                }
                _cmpRuns.value = map
            }
        }
        viewModelScope.launch {
            combine(_setup, _speed, scenario, _scenParams, _draft, rigActive) { a -> a }.debounce(EXTRA_DEBOUNCE_MS).collectLatest { a ->
                val s = a[0] as Setup; val v = a[1] as Double; val id = a[2] as ScenarioId
                val active = a[5] as Boolean
                if (!active || inMainRun(id)) { _extra.value = null; _extraBusy.value = false; return@collectLatest }
                _extraBusy.value = true
                val job = currentCoroutineContext()[Job]
                val cancelled = { job?.isActive == false }
                val spec = ScenarioSpec(id, paramsOf(id), if (id == ScenarioId.CUSTOM) _draft.value else null)
                // Serie hängt nur von Beladung, Profil, Tempo und Situation ab: beim Verstellen eines Einstellers
                // ist sie schon gerechnet (1.9). Sonst Serie und Jetzt gleichzeitig auf zwei Kernen.
                val stockSt = s.toStockKeepLoad()
                val sKey = Triple(spec, SetupCodec.export(stockSt), v)
                val r = withContext(Dispatchers.Default) {
                    // Zugriff sortiert die Liste um (zuletzt benutzt): nur gesperrt lesen
                    val cached = synchronized(stockExtra) { stockExtra[sKey] }
                    val stock = if (cached != null) null else async { runScenario(spec, stockSt, v, Physics.calibration, cancelled) }
                    val cur = runScenario(spec, s, v, Physics.calibration, cancelled)
                    cur to (cached ?: stock!!.await())
                }
                if (!cancelled()) {
                    cacheStock(sKey, r.second)
                    _extra.value = r; _extraBusy.value = false
                }
            }
        }
        viewModelScope.launch {
            _checks.value = withContext(Dispatchers.Default) { Checks.run() }
        }
    }

    /** Vergleichspartner auflösen; Beladung und Profil kommen immer vom aktuellen Setup. */
    fun resolve(id: String, cur: Setup = _setup.value, lib: List<SavedSetup> = _library.value): Setup? = when (id) {
        "cur" -> cur
        "stock" -> cur.toStockKeepLoad()
        else -> lib.firstOrNull { it.id == id }?.setup?.let { saved ->
            saved.withAll(Controls.all.filter { it.isLoad }.associate { it.key to cur[it.key] }).copy(profile = cur.profile)
        }
    }

    /** kind wie bei [markEdit]: Laden und Übernehmen ([EDIT_SINGLE]) verschmelzen nicht mit einem laufenden Ziehen. */
    private fun update(s: Setup, mark: Boolean = true, kind: Int = EDIT_SETUP) {
        if (mark && s != _setup.value) markEdit(kind)
        _setup.value = s
        store.saveSetup(s)
        _recommendation.value = null
    }

    fun set(key: String, v: Double) = update(_setup.value.with(key, v))

    fun step(key: String, dir: Int) {
        val c = Controls.get(key)
        set(key, _setup.value[key] + c.step * dir)
    }

    fun setProfile(p: Profile) = update(_setup.value.copy(profile = p))

    fun setSpeed(v: Double) {
        val x = (Math.round(v / 10) * 10.0).coerceIn(30.0, 250.0)
        if (x != _speed.value) markEdit()
        _speed.value = x; store.speed = x
    }

    fun loadStock() { update(_setup.value.toStockKeepLoad(), kind = EDIT_SINGLE); toast("Serieneinstellung geladen (Beladung und Profil bleiben)") }

    fun requestRecommendation() {
        if (_recBusy.value) return
        _recBusy.value = true
        viewModelScope.launch {
            // Ändert sich das Setup während der Rechnung, neu rechnen: sonst würde „Übernehmen“
            // die inzwischen geänderten Werte (z. B. Fahrergewicht) stillschweigend zurücksetzen.
            var s: Setup
            var v: Double
            var r: Physics.Recommendation
            do {
                s = _setup.value; v = _speed.value
                r = withContext(Dispatchers.Default) { Physics.recommend(s, v) }
            } while (s != _setup.value || v != _speed.value)
            _recommendation.value = r
            _recBusy.value = false
        }
    }

    fun dismissRecommendation() { _recommendation.value = null }

    fun applyRecommendation() {
        val r = _recommendation.value ?: return
        update(r.setup, kind = EDIT_SINGLE)
        toast("Empfehlung übernommen. Mit Serie vergleichen und vorsichtig probefahren.")
    }

    /** Diagnose-Testknopf: meldet ehrlich, wenn der Einsteller schon am Ende ist (Review-Punkt 6). */
    fun applyDiag(a: Content.Action) {
        val c = Controls.get(a.key)
        val before = _setup.value[a.key]
        val after = c.sanitize(before + a.delta)
        if (abs(after - before) < 1e-9) {
            toast("${a.label}: geht nicht, „${c.label}“ steht schon bei ${fmt(before, c.decimals)} ${c.unit} (Grenze).")
            return
        }
        update(_setup.value.with(a.key, after), kind = EDIT_SINGLE)
        val partial = abs(after - before - a.delta) > 1e-9
        toast("${a.label}: jetzt ${fmt(after, c.decimals)} ${c.unit}${if (partial) " (nur bis zur Grenze möglich)" else ""}")
    }

    fun showScenario(id: ScenarioId) { scenario.value = id; tab.value = Tab.RIG }

    // --- Durchhang ---
    fun setSag(s: SagInput) { _sag.value = s; store.saveSag(s) }

    /** Zuletzt übernommene Durchhang-Empfehlung je Achse, gespeichert wie die Messwerte selbst. */
    private val _sagApplied = MutableStateFlow(store.loadSagApplied())
    val sagApplied = _sagApplied.asStateFlow()

    /**
     * Die Messung gehört zur Vorspannung [from]. Nach dem Übernehmen bezieht sich die Empfehlung weiter
     * auf diesen Wert, bis neu gemessen wird; sonst würde dieselbe Messung die Änderung erneut vorschlagen.
     */
    fun applySag(front: Boolean, measured: List<Double>, from: Double, newValue: Double) {
        val key = if (front) "fPre" else "rPre"
        update(_setup.value.with(key, newValue), kind = EDIT_SINGLE)
        _sagApplied.update { it + (front to SagApplied(measured, from, _setup.value[key])) }
        store.saveSagApplied(_sagApplied.value)
        toast("Vorspannung im Modell angepasst")
    }

    // --- Bibliothek ---
    fun saveToLibrary(name: String) {
        val n = name.trim().ifBlank { "Setup ${_library.value.size + 1}" }.take(60)
        val e = SavedSetup(UUID.randomUUID().toString(), n, _setup.value, System.currentTimeMillis())
        _library.update { it + e }
        store.saveLibrary(_library.value)
        toast("„$n“ gespeichert")
    }

    fun loadFromLibrary(id: String) {
        val e = _library.value.firstOrNull { it.id == id } ?: return
        update(e.setup, kind = EDIT_SINGLE)
        toast("„${e.name}“ geladen")
    }

    fun deleteFromLibrary(id: String) {
        val e = _library.value.firstOrNull { it.id == id } ?: return
        _library.update { l -> l.filterNot { it.id == id } }
        store.saveLibrary(_library.value)
        if (cmpA.value.id == id) cmpA.value = CmpRef("cur", "Aktuell")
        if (cmpB.value.id == id) cmpB.value = CmpRef("stock", "Serie")
        toast("„${e.name}“ gelöscht")
    }

    fun exportCurrent(): String = SetupCodec.export(_setup.value, "K7 Setup")

    fun importText(text: String, saveAsNew: Boolean): ImportResult {
        val r = SetupCodec.parse(text, _setup.value)
        val s = r.setup
        if (s != null) {
            update(s, kind = EDIT_SINGLE)
            if (saveAsNew) {
                val e = SavedSetup(UUID.randomUUID().toString(), r.name ?: "Import", s, System.currentTimeMillis())
                _library.update { it + e }
                store.saveLibrary(_library.value)
            }
            toast(if (r.messages.isEmpty()) "Setup importiert" else "Setup importiert, ${r.messages.size} Hinweis(e)")
        }
        return r
    }

    fun summaryText(): String {
        val s = _setup.value
        val r = _run.value
        val sb = StringBuilder("K7 Fahrwerkslabor – Setup\n")
        sb.append("Profil: ${s.profile.label}\n")
        for (c in Controls.all) sb.append("${c.group.title} · ${c.label}: ${fmt(s[c.key], c.decimals)} ${c.unit}${if (!c.isLoad && s.isChanged(c.key)) "  (Serie ${fmt(c.stock, c.decimals)})" else ""}\n")
        if (r != null) {
            sb.append("Durchhang mit Fahrer: vorn ${fmt(r.sags.sagF, 1)} mm, hinten ${fmt(r.sags.sagR, 1)} mm\n")
            sb.append("Setup-Index: ${fmt(r.overall, 0)} / 100\n")
        }
        sb.append("Modellrechnung, kein Ersatz für Probefahrt und Werkstatt.")
        return sb.toString()
    }

    fun toast(m: String) { _messages.tryEmit(m) }

    companion object {
        /** Pause, ab der ein neuer Bedienvorgang beginnt (ms). */
        const val GESTURE_GAP_MS = 1500L
        /** Arten von Bedienung für [markEdit]. */
        const val EDIT_SETUP = 1
        const val EDIT_SCENARIO = 2
        const val EDIT_SINGLE = 3
        /** Höchstens so viele Messpunkte (alle Verläufe zusammen) im Serien-Speicher der weiteren Situationen, rund 33 MB. */
        const val STOCK_CACHE_SAMPLES = 200_000L
        /** Wartezeit nach der letzten Änderung, bevor gerechnet wird (1.8: 180 / 200 ms). */
        const val MAIN_DEBOUNCE_MS = 60L
        /** Ampel erst rechnen, wenn eine Weile nichts verstellt wurde (1.12). */
        const val SWEEP_DEBOUNCE_MS = 400L
        const val EXTRA_DEBOUNCE_MS = 60L
    }
}
