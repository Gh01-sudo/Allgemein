package de.k7labor.fahrwerk.physics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.tanh
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

const val G = 9.81
const val DEG = PI / 180.0

/**
 * Fahrzeugdaten der Suzuki GSX-R 1000 K7 (2007–2008) und alle Modellannahmen.
 * Einheiten: Längen in mm, wenn der Name auf "Mm" endet, sonst SI (m, kg, N, s).
 * Jede Annahme steht zusätzlich in [assumptions] und wird in der App angezeigt.
 */
object K7 {
    // ---- Geometrie (Werksangaben, siehe Datenblatt) ----
    const val RAKE_DEG = 23.75            // Lenkkopfwinkel
    const val TRAIL_MM = 98.0             // Nachlauf
    const val WHEELBASE_MM = 1415.0       // Radstand
    const val RF_MM = 299.9               // 120/70 ZR17: 215,9 + 0,70 · 120
    const val RR_MM = 310.9               // 190/50 ZR17: 215,9 + 0,50 · 190
    const val TRAVEL_F_MM = 125.0         // Federweg Gabel
    const val TRAVEL_R_MM = 130.0         // Radweg hinten (Quellen 130 / 135 mm, unsicher)
    const val SEAT_H_MM = 810.0           // Sitzhöhe ohne Fahrer

    // ---- Annahmen Geometrie ----
    const val SWINGARM_MM = 575.0         // Schwingenlänge (Annahme)
    const val SWINGARM_DEG = 10.0         // Schwingenneigung in der Bezugslage (Annahme)
    const val REF_SAG_F_MM = 23.0         // Bezugslage = Werksgeometrie, Gabel eingefedert ohne Fahrer (Annahme)
    const val REF_SAG_R_MM = 12.0         // dito hinten (Annahme)
    val SEAT_PT_MM = doubleArrayOf(490.0, 810.0)   // Sitzpunkt (x ab Hinterachse, Höhe) in Bezugslage

    // ---- Massen ----
    const val BIKE_WET = 212.0            // vollgetankt gewogen (MOTORRAD)
    const val FRONT_SHARE = 0.51          // Gewichtsanteil vorn ohne Fahrer (Annahme)
    const val H_BIKE = 0.55               // Schwerpunkthöhe Maschine (Annahme)
    const val FUEL_FULL = 17.5 * 0.745    // 17,5 l Benzin ≈ 13,0 kg
    val TANK_POS = doubleArrayOf(0.78, 0.82)   // Tank-Schwerpunkt x ab Hinterachse, Höhe (Annahme)
    const val M_UNSPRUNG_F = 17.0         // Rad, Reifen, Bremsen, Gleitrohre (Annahme)
    const val M_WHEEL_R = 15.0            // Hinterrad mit Reifen, Scheibe, Kettenrad (Annahme)
    const val M_SWINGARM = 9.0            // Schwinge mit Sattel (Annahme)
    const val K_GYR_BIKE = 0.40           // Trägheitsradius Nicken, gefederte Maschine (Annahme)
    const val RIDER_X_SHARE = 0.40        // Fahrerschwerpunkt: 40 % des Radstands vor der Hinterachse (Annahme)
    const val RIDER_H = 0.92
    /** Fahrer federt auf Sitz und Rasten (1.11): Anteil der Fahrermasse, der mitschwingt, Eigenfrequenz und Dämpfungsmaß. */
    const val RIDER_BOB_SHARE = 0.70
    const val RIDER_BOB_HZ = 5.0
    const val RIDER_BOB_ZETA = 0.40
    const val K_GYR_RIDER = 0.25
    const val PASS_X_SHARE = 0.05
    const val PASS_H = 1.05
    const val LUGGAGE_X = 0.0
    const val LUGGAGE_H = 0.95

    // ---- Federn ----
    const val K_F_STOCK = 9.57            // N/mm je Holm
    const val K_R_STOCK = 99.0            // N/mm
    const val RING_MM = 1.0               // 1 Ring Vorspannung ≈ 1 mm (Annahme)
    const val RINGS_STOCK = 4.0
    const val LR0 = 2.25                  // Hebelübersetzung Rad:Feder bei ausgefedert (Annahme)
    const val LR_PROG = 0.20              // Progression: am Ende 2,25/(1+0,2) ≈ 1,88 (Annahme)
    const val REF_RIDER = 80.0
    const val REF_SAG_RIDER_F = 36.0      // Kalibrierziel Serie mit 80 kg (Forenangaben 35–40 mm)
    const val REF_SAG_RIDER_R = 32.0
    // Luftpolster Gabel (je Holm)
    const val AIR_PISTON = 14.5e-4        // m² wirksame Fläche
    const val AIR_V0 = 260e-6             // m³ Luftvolumen bei Serien-Ölstand (Annahme)
    const val OIL_AREA = 16.6e-4          // m² Querschnitt für Ölstand (Annahme)

    // ---- Dämpfer (Annahmen) ----
    const val ZETA_F_REB = 0.55
    const val ZETA_F_COMP = 0.28
    const val ZETA_R_REB = 0.60
    const val ZETA_R_COMP = 0.30
    const val CLICK_ALPHA = 0.075         // exp(-0,075): 1 Klick auf = −7,2 %, 1 Klick zu = +7,8 %
    const val HS_BETA = 0.30              // je HS-Umdrehung −26 % bzw. +35 % High-Speed-Steigung
    const val HS_RATIO = 0.45             // High-Speed-Steigung / Low-Speed-Steigung in Serie
    const val REB_HS_RATIO = 0.55
    const val VK_F = 0.12                 // Kniegeschwindigkeit Druck vorn (m/s, axial)
    const val VK_R = 0.18                 // Kniegeschwindigkeit Druck hinten (m/s, am Rad)
    const val VK_REB = 0.25

    // Ventilmodell (Annahmen): Bypass = 85 % linear + 15 % quadratisch, Shim-Paket öffnet am Knie
    const val BLEED_LIN = 0.85
    const val SHIM_HS_SHARE = 0.5         // HS-Einsteller: halbe Wirkung auf die Öffnungskraft, volle auf die Steifigkeit
    const val CAV_F_R = 3650.0            // N an der Kolbenstange: Kavitationsgrenze Druckstufe Federbein (10 bar Gas)

    // ---- Reibung und Gasdruck (Annahmen) ----
    const val FORK_F0 = 30.0              // N Dichtungsreibung beider Holme
    const val FORK_MU = 0.04              // Reibwert der Gleitbuchsen (PTFE-beschichtet)
    const val FORK_ARM = 0.10             // m Achse bis untere Buchse
    const val FORK_OVERLAP = 0.16         // m Buchsenabstand ausgefedert (wächst mit dem Federweg)
    const val SHOCK_F0 = 40.0             // N Reibung Federbein an der Kolbenstange
    const val FRICTION_V = 0.01           // m/s Übergang Haften–Gleiten (geglättet)
    const val STRIBECK_V = 0.02           // m/s Lage der Losbrech-Spitze (1,5 × Gleitreibung)
    const val GAS_F = 200.0               // N Gasdruckkraft Federbein ausgefedert bei 40 °C (10 bar auf 16-mm-Kolbenstange)
    const val GAS_ROD = 2.01e-4           // m² Kolbenstangenquerschnitt (16 mm)
    const val GAS_V0 = 50e-6              // m³ Gasvolumen im Ausgleichsbehälter (Annahme)
    const val GAS_N = 1.2                 // Polytropenexponent
    const val GAS_T_REF = 40.0            // °C Bezugstemperatur des Gasdrucks

    // ---- Dämpferöl (Annahmen) ----
    const val T_OIL_STOCK = 40.0          // °C Bezug: SAE 5W, 16 cSt bei 40 °C
    const val OIL_VISC_EXP = 0.25         // Dämpfungskraft ∝ Viskosität^0,25
    const val OIL_CAP_F = 3300.0          // J/K Gabel
    const val OIL_CAP_R = 1300.0          // J/K Federbein

    // ---- Anschläge ----
    const val TOPOUT_K = 300.0            // N/mm Ausfederfeder (gedämpft, Review-Punkt 4)
    const val TOPOUT_C = 2500.0           // Ns/m
    const val BUMP_ZONE_MM = 10.0
    const val BUMP_PROG = 30.0            // N/mm² Ölpolster/Gummi
    const val HARD_STOP = 5000.0          // N/mm

    // ---- Reifen (Annahmen) ----
    const val KT_F = 175.0                // N/mm bei 2,50 bar
    const val KT_R = 210.0                // N/mm bei 2,90 bar
    const val KT_EXP = 0.9
    const val CT_F = 1200.0               // Ns/m Reifendämpfung (Review-Punkt 4: vorher 250)
    const val CT_R = 1600.0
    const val PAC_B = 16.0                // Magic Formula Längskraft
    const val PAC_C = 1.4
    const val PAC_E = 0.1
    const val MU_LOAD_SENS = 0.08         // Reibwertabfall je Lastverdopplung
    const val FZ_NOM = 1500.0
    const val RELAX_LEN = 0.15            // m Einlauflänge
    const val ROLL_RES = 0.015
    const val I_WHEEL_F = 0.65            // kg m²
    const val I_WHEEL_R = 1.0
    const val I_ENGINE = 0.015            // kg m² Kurbeltrieb/Kupplung auf Kurbelwelle (Annahme)
    // Reifentemperatur (Annahmen)
    const val T_STOCK = 60.0              // °C Bezug für Steifigkeit und Haftung (Landstraße, warm gefahren)
    const val T_AMBIENT = 20.0            // °C Luft; zugleich Bezug für den Kaltdruck
    const val T_OPT = 75.0                // °C bestes Haftfenster Straßensportreifen
    const val T_WIDTH = 50.0              // °C: 50 K neben dem Optimum −20 % Haftung
    const val T_HEAT_CAP = 2700.0         // J/K Lauffläche
    const val ROLL_HEAT = 0.6             // Anteil der Rollwiderstands-Leistung, der die Lauffläche heizt
    const val T_GAS_SHARE = 0.7           // Anteil der Luft, der die Laufflächentemperatur annimmt

    // ---- Kurvenfahrt und Lenkung (Annahmen) ----
    const val M_WHEEL_F = 10.0            // Vorderrad mit Reifen und Scheiben (Teil der 17 kg)
    const val M_STEER_UPPER = 9.0         // Gabelbrücken, Standrohre, Lenker, Lenkungsdämpfer
    const val STEER_UPPER_H = 0.45        // m über der Vorderachse entlang der Gabel
    const val I_STEER_AXIS = 0.12         // kg m² Lenkung (ohne Rad) um die Lenkachse
    const val I_STEER_TRANS = 0.9         // kg m² quer dazu
    const val K_ROLL = 0.30               // m Trägheitsradius Rollen (Maschine + Fahrer)
    const val K_YAW = 0.42                // m Trägheitsradius Gieren
    const val K_XZ = 0.10                 // m: Deviationsmoment Ixz = m · 0,10²
    const val CROWN_F = 0.060             // m Kronenradius Reifen vorn (halbe Breite ≈ 60 mm)
    const val CROWN_R = 0.085             // m hinten
    const val LAT_B_F = 10.0              // Magic Formula Seitenkraft: Schräglaufsteifigkeit ≈ B·C·μ ≈ 13 /rad vorn
    const val LAT_B_R = 11.0              // ≈ 14,5 /rad hinten
    const val LAT_C = 1.2
    const val CAMB_B_F = 1.2              // Sturzseitenkraft ≈ 0,9 · Last je rad
    const val CAMB_B_R = 1.1
    const val CAMB_C = 0.7
    const val PNEU_TRAIL = 0.025          // m Reifennachlauf (Rückstellmoment)
    const val RELAX_LAT_F = 0.12          // m Einlauflänge seitlich
    const val RELAX_LAT_R = 0.16
    const val LAT_SPEED_K = 5.0           // 1/s Abgleich des Tempos mit dem ebenen Modell

    // ---- Rahmen und Fahrer seitlich (Sharp, Evangelou, Limebeer 2004, GSX-R 1000) ----
    const val TWIST_K = 100000.0          // Nm/rad Drehsteifigkeit Rahmenverwindung (mit Gabel und Lenkkopf)
    const val TWIST_C = 100.0             // Nms/rad
    const val TWIST_H = 0.749             // m: Achse schneidet die Lenkachse in dieser Höhe über der Straße
    const val TORSO_SHARE = 0.62          // Oberkörper-Anteil der Fahrermasse
    val HIP_PT = doubleArrayOf(0.49, 0.86)    // Hüftgelenk (x ab Hinterachse, Höhe) in Bezugslage
    val TORSO_PT = doubleArrayOf(0.60, 1.03)  // Oberkörper-Schwerpunkt
    const val TORSO_GYR = 0.17            // m Trägheitsradius Oberkörper
    const val TORSO_K = 380.0             // Nm/rad Hüfte bei 80 kg (skaliert mit dem Gewicht)
    const val TORSO_C = 34.0              // Nms/rad
    const val HANG_HIP = 0.13             // m Gesäß nach innen bei vollem Hanging-off
    val HANG_TORSO = 12.0 * PI / 180      // zusätzliche Neigung des Oberkörpers

    /** Lenkungsdämpfer (Serie elektronisch geregelt): weich bei wenig Tempo, fester bei viel (Annahme). */
    fun steerDamping(u: Double): Double = 3.0 + 0.12 * u.coerceIn(0.0, 80.0)
    const val STEER_BLOWOFF = 1.5         // rad/s: darüber öffnet das Überdruckventil
    const val STEER_BLOWOFF_SLOPE = 0.3   // Reststeigung danach
    const val STEER_DAMP = 7.0
    val STEER_LOCK = 30.0 * PI / 180      // Lenkeinschlag je Seite (Annahme)
    const val LOCK_K = 3000.0             // Nm/rad Anschlagpuffer
    const val LOCK_C = 30.0               // Nm·s/rad

    // ---- Antrieb ----
    val GEARS = doubleArrayOf(2.562, 2.052, 1.714, 1.500, 1.360, 1.269)   // moto-data / motorcyclespecs
    const val PRIMARY = 1.553             // Primärübersetzung (Annahme, nicht doppelt geprüft)
    const val SPROCKET_F = 17             // Ritzel (Annahme)
    const val SPROCKET_R = 43             // Kettenrad (Annahme)
    const val CHAIN_PITCH = 0.015875      // 530er Kette
    const val DRIVE_EFF = 0.92
    const val RPM_MAX = 13500.0
    const val RPM_SHIFT = 12500.0
    val COUNTERSHAFT_REL = doubleArrayOf(0.075, 0.005)   // m vor/über dem Schwingendrehpunkt (Annahme)

    // ---- Luft ----
    const val CDA = 0.35                  // m² (Annahme, halb geduckt)
    const val CDA_TUCK = 0.30             // m² geduckt
    const val CDA_UP = 0.43               // m² aufrecht
    const val CP_H_TUCK = 0.78            // m Druckpunkthöhe geduckt
    const val CP_H_UP = 0.95              // m aufrecht
    const val CLA_F = 0.01                // m² Auftrieb vorn
    const val CLA_R = 0.02                // m² Auftrieb hinten
    const val RHO = 1.2
    val AERO_CP = doubleArrayOf(0.70, 0.85)

    // ---- Gabelbiegung längs ----
    const val FORK_BEND_K = 350000.0      // N/m an der Achse
    const val FORK_BEND_TAU = 0.006       // s Antwortzeit

    // ---- abgeleitet ----
    val rake = RAKE_DEG * DEG
    val offsetMm = RF_MM * sin(rake) - TRAIL_MM * cos(rake)
    val finalRatio = SPROCKET_R.toDouble() / SPROCKET_F
    fun sprocketRadius(teeth: Int) = CHAIN_PITCH / (2 * sin(PI / teeth))

    /** Motordrehmoment an der Kurbelwelle (vereinfachte Volllastkurve, Annahme). */
    fun engineTorque(rpm: Double): Double {
        if (rpm > RPM_MAX) return 0.0
        val r = max(rpm, 3000.0)
        val t = 117.0 * (1 - ((r - 10000.0) / 8200.0).pow(2))
        return t.coerceAtLeast(55.0)
    }

    fun overallRatio(gear: Int) = PRIMARY * GEARS[gear] * finalRatio

    /** Größte Antriebskraft am Hinterrad bei Geschwindigkeit v (m/s), bester Gang. */
    fun maxDrive(v: Double, rollRadius: Double): Pair<Double, Int> {
        var best = 0.0
        var bestG = 0
        for (g in GEARS.indices) {
            val rpm = max(v, 0.5) / rollRadius * overallRatio(g) * 60 / (2 * PI)
            if (rpm > RPM_SHIFT && g < GEARS.lastIndex) continue
            val f = engineTorque(rpm) * overallRatio(g) * DRIVE_EFF / rollRadius
            if (f > best) { best = f; bestG = g }
        }
        return best to bestG
    }

    data class Assumption(val name: String, val value: String, val why: String)

    val assumptions = listOf(
        Assumption("Masse vollgetankt", "212 kg, 51 % vorn", "MOTORRAD-Messung; Verteilung geschätzt"),
        Assumption("Ungefederte Massen", "17 kg vorn · 15 kg Hinterrad + 9 kg Schwinge", "Rad, Reifen, Bremse, Gleitrohre bzw. Schwinge"),
        Assumption("Fahrer", "Schwerpunkt bei 40 % Radstand vor der Hinterachse, 0,92 m hoch; geduckt 7,5 cm tiefer und 4 cm weiter vorn, beim Bremsen 4 cm vor", "Im ebenen Modell mit der Maschine verbunden (federt senkrecht, siehe „Fahrer federt“), mit wechselnder Haltung (folgt in 0,3 s)"),
        Assumption("Fahrer seitlich", "Oberkörper 62 % der Fahrermasse, gelenkig an der Hüfte: 380 Nm/rad und 34 Nms/rad bei 80 kg (mit dem Gewicht skaliert)", "Sharp, Evangelou, Limebeer 2004 (Modell einer GSX-R 1000); Beine und Becken bewegen sich mit dem Rahmen"),
        Assumption("Fahrer federt (1.11)", "70 % der Fahrermasse schwingen senkrecht gegen Sitz und Rasten, Eigenfrequenz 5 Hz, Dämpfungsmaß 0,4", "Sitzender Mensch hat seine senkrechte Resonanz bei 4–6 Hz (ISO 2631-1, Griffin 1990); im Durchhang wirkt er wie bisher als feste Last, in den Fahrsituationen und auf dem Rüttelprüfstand federt er mit"),
        Assumption("Hanging-off", "Gesäß bis 13 cm nach innen, Oberkörper bis 12° zusätzlich; Fahrer rutscht 0,6 s vor dem Einlenken", "Stärke je Situation einstellbar (0–100 %); verschiebt den Gesamtschwerpunkt, das Motorrad braucht weniger Schräglage"),
        Assumption("Nickträgheit", "Trägheitsradius 0,40 m (Maschine), 0,25 m (Fahrer)", "Typische Werte für Supersportler"),
        Assumption("Bezugslage", "Gabel 23 mm, Heck 12 mm eingefedert ohne Fahrer", "In dieser Lage gilt die Werksgeometrie 23,75° / 98 mm / 1415 mm"),
        Assumption("Hebelübersetzung hinten", "2,25 : 1 ausgefedert bis 1,88 : 1 eingefedert", "Progressive Umlenkung, typisch für diese Klasse"),
        Assumption("Kalibrierung Vorspannung", "80 kg Fahrer ergeben in Serie 36 mm vorn / 32 mm hinten", "Forenangaben zum Serien-Durchhang der K7"),
        Assumption("Vorspannring Gabel", "1 Ring ≈ 1 mm", "Ringabstand am Einsteller mit Messschieber prüfen"),
        Assumption("Klickbereich", "0–20 Klicks, High-Speed 0–4 Umdrehungen", "Gesamtzahl je Einsteller an deiner Maschine zählen"),
        Assumption("Klickwirkung", "1 Klick auf −7,2 %, 1 Klick zu +7,8 % Bypass-Kraft; 1 HS-Umdrehung auf: Shims öffnen 14 % früher und sind 35 % weicher", "Relativ zur Serie. Nahe „ganz zu“ wirken Klicks in Wirklichkeit oft stärker"),
        Assumption("Dämpfer-Ventil", "Bypass (85 % linear, 15 % quadratisch) parallel zum Shim-Paket, das an der Kniegeschwindigkeit öffnet und mit √Kraft aufgeht", "LS-Klicks ändern den Bypass, HS-Umdrehungen Öffnungskraft und Steifigkeit der Shims, Zugstufen-Klicks nur den Bypass. Echte Kennlinie nur auf dem Dämpferprüfstand messbar"),
        Assumption("Kavitation Federbein", "Druckstufe weich begrenzt ab ≈ 2,6 kN, Grenze ≈ 3,7 kN an der Kolbenstange", "10 bar Gasdruck; darüber reißt die Ölsäule ab und die Dämpfung fällt weg"),
        Assumption("Reibung Gabel", "30 N Dichtungen + 4 % der Buchsenlast; Buchsen tragen Querkraft und Bremsmoment (Hebel 0,10 m, Buchsenabstand 0,16 m + Federweg)", "Darum klemmt die Gabel beim Bremsen stärker. Im Stand (Durchhang) wirkt keine Reibung: Messung von oben und unten mitteln"),
        Assumption("Reibung Federbein", "40 N an der Kolbenstange, Übergang Haften–Gleiten bei 1 cm/s", "Lager der Umlenkung sind nicht enthalten"),
        Assumption("Gasdruck Federbein", "200 N Ausschubkraft ausgefedert bei 40 °C (10 bar, 16-mm-Kolbenstange); 50 cm³ Gas, polytrop 1,2: steigt beim Einfedern und mit der Öltemperatur", "Wird bei der Durchhang-Kalibrierung mit erfasst"),
        Assumption("Losbrechreibung", "Gabel und Federbein: Losbrech-Spitze 1,5 × Gleitreibung bei 2 cm/s (Stribeck-Kurve)", "Geglättet, ohne echten Haft-Sprung; zeigt das „Kleben“ bei kleinen, langsamen Bewegungen"),
        Assumption("Dämpferöl", "SAE 5W (16 cSt bei 40 °C, 6,2 cSt bei 100 °C, Walther-Gleichung); Dämpfungskraft ∝ Viskosität^0,25, Bezug 40 °C", "Erwärmung durch die Dämpferleistung (Gabel 3,3 kJ/K, Federbein 1,3 kJ/K), Kühlung durch Fahrtwind. 0 °C ≈ +28 %, 80 °C ≈ −16 % Dämpfung"),
        Assumption("Luftdruck und Haftung", "Haftung −6 % bei 0,4 bar Warmdruck neben dem Bezug (quadratisch, höchstens −15 %); Schräglaufsteifigkeit ∝ Warmdruck^0,3", "Bezug: Suzuki-Kaltdruck bei 60 °C Reifentemperatur"),
        Assumption("Reifentemperatur", "Haftung bestes Fenster bei 75 °C, 50 K daneben −20 %; Bezug 60 °C", "Erwärmung durch Schlupf und Walkarbeit, Kühlung durch Fahrtwind (2 + 0,35 · v W/K, 2,7 kJ/K)"),
        Assumption("Warmdruck", "Kaltdruck bei 20 °C, 70 % der Luft nimmt die Reifentemperatur an", "Steifigkeit folgt dem Warmdruck; 2,50 bar kalt ≈ 2,84 bar bei 60 °C"),
        Assumption("Dämpfungsmaß Serie", "Zug vorn ζ 0,55 · Druck vorn ζ 0,28 · Zug hinten ζ 0,60 · Druck hinten ζ 0,30", "Übliche Werte für Straßen-Supersportler"),
        Assumption("Luftpolster Gabel", "260 cm³ je Holm, 14,5 cm², Exponent 1,4", "Ölstand +1 mm ≈ −1,7 cm³ Luft"),
        Assumption("Ausfederanschlag", "300 N/mm mit 2500 Ns/m Dämpfung", "Gedämpft, damit das Rad beim Ausfedern nicht ungedämpft schwingt"),
        Assumption("Reifen senkrecht", "175 N/mm vorn bei 2,5 bar · 210 N/mm hinten bei 2,9 bar (kalt, Reifen 60 °C), Dämpfung 1200 / 1600 Ns/m", "Steifigkeit skaliert mit Warmdruck^0,9"),
        Assumption("Reifen über Kanten (1.10)", "Achse folgt der Hüllkurve eines Kreises mit Reifenradius 300 / 311 mm; Aufstandskraft steht an Kanten schräg (bremst beim Auffahren)", "Starrer Ring statt Punktkontakt, vereinfacht nach Zegelaar/Pacejka; kurze Löcher werden überbrückt, Kanten werden zur Rampe"),
        Assumption("Reifen längs", "Magic Formula B 16 · C 1,4 · E 0,1: Haftmaximum bei rund 13 % Schlupf, rutschend etwa 80 % davon, Einlauflänge 0,15 m", "Reibwert je Profil: trocken 1,05–1,25, nass 0,70"),
        Assumption("Antrieb", "Primär 1,553 · Ritzel 17 / Kettenrad 43 · 530er Kette · 92 % Wirkungsgrad", "Getriebestufen aus Datenblatt, Primär und Kettenräder nicht doppelt geprüft"),
        Assumption("Motor", "Volllastkurve mit 117 Nm bei 10.000 /min, Begrenzer 13.500 /min", "Vereinfachte Kurve, keine Elektronik"),
        Assumption("Ritzelposition", "75 mm vor und 5 mm über dem Schwingendrehpunkt", "Bestimmt den Kettenzug-Effekt (Anti-Squat)"),
        Assumption("Luftwiderstand", "cw·A 0,30 m² geduckt bis 0,43 m² aufrecht, Druckpunkt 0,78–0,95 m hoch; Auftrieb cA·A 0,01 m² vorn, 0,02 m² hinten", "Fahrer duckt sich ab etwa 90–150 km/h, richtet sich beim Bremsen auf und bleibt in schnellen Kurven halb geduckt. Der Luftwiderstand entlastet bei hohem Tempo das Vorderrad deutlich"),
        Assumption("Motorbremse", "Schleppmoment bis 28 Nm an der Kurbelwelle, Anti-Hopping-Kupplung begrenzt auf 55 %; Gasannahme 0,05 s", "Wirkt über den unteren Kettenstrang (zieht das Heck anders als beim Gasgeben)"),
        Assumption("Gabelbiegung längs", "350 N/mm an der Achse, Antwortzeit 6 ms", "Gabel biegt sich beim Bremsen nach hinten; verkürzt kurz den Radstand und Nachlauf"),
        Assumption("Rahmenverwindung", "Drehsteifigkeit 100 kNm/rad, 100 Nms/rad, Achse senkrecht zur Lenkachse in 0,75 m Höhe", "Sharp, Evangelou, Limebeer 2004; enthält Gabel und Lenkkopf. Nachgiebigkeit der Schwinge ist nicht getrennt enthalten"),
        Assumption("Fahrer-Regler", "Bremse 85 % vorn / 15 % hinten (einstellbar), kein ABS, keine Traktionskontrolle; in Schräglage höchstens 92 % der Haftung für Bremse und Gas", "Die K7 hat weder ABS noch Traktionskontrolle. Der Fahrer lässt bei Stoppie die Bremse etwas los, nimmt bei steigendem oder leichtem Vorderrad Gas weg (schnell zurück, langsam wieder auf) und richtet bei rutschendem Reifen auf"),
        Assumption("Kurvenmodell", "Räumliches Modell mit Rahmen, Lenkung, zwei Rädern, Rahmenverwindung und beweglichem Oberkörper des Fahrers", "Federung und Nicken kommen aus dem ebenen Modell, Radlasten und Längskräfte werden in beide Richtungen ausgetauscht (Reibungsellipse)"),
        Assumption("Lenkung", "Obere Lenkungsteile 9 kg, 0,45 m über der Achse; Trägheit um die Lenkachse 0,12 kg m²; Vorderrad 10 kg", "Gabelbrücken, Standrohre, Lenker; Lenkanschlag ±30° als gedämpfter Puffer"),
        Assumption("Fahrer in der Kurve", "Ziel-Schräglage 82 % des Haftwinkels (einstellbar; in engen Kehren bei 30 km/h 75 %), höchstens 40°; begrenzt durch das bei hohem Tempo leichte Vorderrad; Einlenken in 1,5 s (2,1 s bei 250 km/h)", "Geregelter Fahrer (LQR mit Integralanteil, je 20 km/h ein eigener), Lenkmoment höchstens ±100 Nm. Vorlagen nutzen höchstens 92 % der möglichen Schräglage, die eigene Strecke hat keine Grenze"),
        Assumption("Trägheit Rollen / Gieren", "Trägheitsradius 0,30 m / 0,42 m, Ixz = m · 0,1²", "Maschine mit Fahrer zusammen"),
        Assumption("Reifen seitlich", "Schräglaufsteifigkeit ≈ 13 (vorn) / 14,5 (hinten) × Radlast je rad, Sturzseitenkraft ≈ 0,9 × Radlast je rad, Haftgrenze μ, Reibungsellipse mit der Längskraft", "Magic Formula für Motorradreifen; Kronenradius 60 / 85 mm; Einlauflänge 0,12 / 0,16 m; Reifennachlauf 25 mm"),
        Assumption("Lenkungsdämpfer", "3 Nms/rad + 0,12 Nms/rad je m/s (≈ 11 Nms/rad bei 250 km/h); über 1,5 rad/s öffnet ein Überdruckventil (danach 30 % Steigung)", "Serie elektronisch geregelt, Kennlinie geschätzt"),
    )
}

/** Luftfederkraft der Gabel (beide Holme) in N bei axialem Weg s (mm). */
fun forkAirForce(sMm: Double, oilMm: Double): Double {
    val v0 = K7.AIR_V0 - oilMm * 1e-3 * K7.OIL_AREA
    val v = max(v0 - K7.AIR_PISTON * max(0.0, sMm) * 1e-3, v0 * 0.08)
    return 2 * K7.AIR_PISTON * 101325.0 * ((v0 / v).pow(1.4) - 1)
}

/** Federweg des Federbeins (mm) bei Radweg x (mm), progressive Umlenkung. */
fun shockStroke(xMm: Double): Double =
    (xMm + K7.LR_PROG * xMm * xMm / (2 * K7.TRAVEL_R_MM)) / K7.LR0

/** Ableitung dy/dx = 1 / Hebelübersetzung. */
fun shockRatio(xMm: Double): Double =
    (1 + K7.LR_PROG * xMm.coerceIn(0.0, K7.TRAVEL_R_MM + 10) / K7.TRAVEL_R_MM) / K7.LR0

/** Warmdruck (bar Überdruck) aus Kaltdruck bei 20 °C und Reifentemperatur (°C), ideales Gas. */
fun hotPressure(coldBar: Double, tempC: Double): Double {
    val abs0 = coldBar + 1.01325
    return coldBar + K7.T_GAS_SHARE * abs0 * (tempC - K7.T_AMBIENT) / (K7.T_AMBIENT + 273.15)
}

/** Reifensteifigkeit in N/m für Kaltdruck und Temperatur. KT_F/KT_R gelten bei 2,5/2,9 bar kalt und 60 °C. */
fun tyreStiffness(front: Boolean, coldBar: Double, tempC: Double = K7.T_STOCK): Double {
    val p = hotPressure(coldBar, tempC)
    return if (front) K7.KT_F * (p / hotPressure(2.5, K7.T_STOCK)).pow(K7.KT_EXP) * 1000
    else K7.KT_R * (p / hotPressure(2.9, K7.T_STOCK)).pow(K7.KT_EXP) * 1000
}

/** Haftungsfaktor der Reifentemperatur, 1 bei 60 °C (Bezug), höchstens bei 75 °C, nie unter 0,6. */
fun tyreGrip(tempC: Double): Double {
    fun raw(t: Double) = (1 - 0.2 * ((t - K7.T_OPT) / K7.T_WIDTH).let { it * it }).coerceAtLeast(0.6)
    return raw(tempC) / raw(K7.T_STOCK)
}

/** Haftungsfaktor des Luftdrucks: −6 % bei 0,4 bar Warmdruck neben dem Bezug (quadratisch), höchstens −15 %. */
fun pressureGrip(front: Boolean, coldBar: Double, tempC: Double): Double {
    val ref = if (front) 2.5 else 2.9
    val d = (hotPressure(coldBar, tempC) - hotPressure(ref, K7.T_STOCK)) / 0.4
    return (1 - 0.06 * d * d).coerceAtLeast(0.85)
}

/** Schräglaufsteifigkeit relativ zum Bezug, ∝ Warmdruck^0,3. */
fun corneringStiffnessFactor(front: Boolean, coldBar: Double, tempC: Double): Double =
    (hotPressure(coldBar, tempC) / hotPressure(if (front) 2.5 else 2.9, K7.T_STOCK)).pow(0.3)

/**
 * Reibkraft mit Losbrech-Spitze (Stribeck-Kurve, geglättet): Gleitreibung f0 · tanh(v / 1 cm/s),
 * dazu eine Spitze von 0,5 · f0 bei 2 cm/s. Rückgabe gegen die Bewegung (Vorzeichen von v).
 */
fun stribeck(f0: Double, v: Double): Double {
    val z = v / K7.STRIBECK_V
    return f0 * (tanh(v / K7.FRICTION_V) + 0.5 * z * exp(0.5 * (1 - z * z)))
}

/** Gasdruckkraft des Federbeins (N) bei Kolbenstangen-Einfederung y (mm) und Öltemperatur (°C), polytrop. */
fun shockGasForce(strokeMm: Double, oilC: Double): Double {
    val p0 = K7.GAS_F / K7.GAS_ROD + 101325.0
    val v = max(K7.GAS_V0 - K7.GAS_ROD * max(strokeMm, 0.0) * 1e-3, 1.5e-5)
    val p = (oilC + 273.15) * (K7.GAS_V0 / v).pow(K7.GAS_N) * p0 / (K7.GAS_T_REF + 273.15)
    return (p - 101325.0) * K7.GAS_ROD
}

/** Kinematische Viskosität des Dämpferöls (cSt) nach Walther, SAE 5W: 16 cSt bei 40 °C, 6,2 cSt bei 100 °C. */
fun oilViscosity(tempC: Double): Double =
    10.0.pow(10.0.pow(5.452 - 2.1495 * log10(tempC.coerceIn(-30.0, 150.0) + 273.15))) - 0.7

/** Faktor der Dämpfungskraft aus der Öltemperatur, 1 bei 40 °C. */
fun oilDampingFactor(tempC: Double): Double = (oilViscosity(tempC) / oilViscosity(K7.T_OIL_STOCK)).pow(K7.OIL_VISC_EXP)
