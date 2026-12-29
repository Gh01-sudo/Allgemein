# PC-Werkbank

Interaktiver PC-Konfigurator: Du wählst die Teile, die dir wichtig sind, und die Werkbank ergänzt den Rest passend dazu.

**Öffnen:** `index.html` im Browser öffnen. Keine Installation, keine externen Verbindungen (außer den „Preis prüfen“-Links zu Geizhals).

## Funktionen
- **8 Steckplätze:** Prozessor, CPU-Kühler, Mainboard, Arbeitsspeicher, Grafikkarte, SSD, Netzteil, Gehäuse
- **Zubehör und Software (optional):** Monitor, Zusatzlüfter, Betriebssystem (Windows 11 Home/Pro als System-Builder-Lizenz, Linux) und Tastatur & Maus. Werden nie automatisch ergänzt, zählen aber zu Gesamtpreis und Budget; der Monitor wird gegen Auflösung und Bildrate geprüft.
- **Automatisch ergänzen:** fehlende Teile werden passend zu Einsatz (Gaming, Büro, Kreativ/Workstation),
  Budget und der Leistungsklasse deiner gewählten Teile gewählt. „Behalten“ hält ein ergänztes Teil fest.
- **Budget ist bindend:** Die Summe aller Teile (auch Zubehör) bleibt im Budget. Die Automatik prüft dafür alle sinnvollen
  Paare aus Prozessor und Grafikkarte, ergänzt jedes mit passenden Restteilen und nimmt die Kombination mit dem höchsten
  Nutzen (Bildrate bis zum Ziel, Kreativleistung) ohne Konflikte und ohne neue Warnungen. Übriges Budget fließt in das
  Upgrade mit dem größten Nutzen je Euro. Reicht das Budget nicht, werden zuerst SSD, dann RAM und zuletzt die eigene
  Grafikkarte zurückgenommen, jeweils mit Hinweis. Nur wenn behaltene Teile oder die Baugröße es unmöglich machen,
  wird die günstigste passende Zusammenstellung mit der nötigen Mindestsumme gezeigt. Beim Büro-Profil ist das Budget
  eine Obergrenze, kein Ausgabeziel.
- **Budget gilt für:** „Bestpreise“ (je Teil der günstigste Händler, meist mehrere Shops) oder „Einkauf bei Alternate“
  (alles in einem Shop; Teile mit Alternate-Angebot haben Vorrang). Dazu eine wählbare **Reserve** von 3 oder 5 % für
  Versand und Preisschwankungen. Liegt der Alternate-Einkauf bei Bestpreis-Planung über dem Budget, erscheint ein Hinweis.
- **Behalten und Freigeben:** Jedes Teil ist entweder „🔒 Behalten“ (eigene Wahl, wird nie automatisch geändert,
  auch nicht durch Budget oder Regler) oder „Automatisch“. Selbst ausgewählte Teile werden behalten; „Freigeben“ gibt
  ein Teil wieder an die Automatik. Eine Leiste über den Teilen zeigt, wie viele Kernteile behalten sind, mit
  „Alle behalten“ und „Alle freigeben“.
- **Kompatibilitätsprüfung:** Sockel, RAM-Typ und Steckplätze, Formfaktor, GPU-Länge, Kühlerhöhe und Radiator,
  Kühlleistung, Netzteil-Leistung und Bauform (SFX/ATX), 12V-2x6, iGPU-Pflicht ohne Grafikkarte,
  CPU-Flaschenhals, VRAM- und RAM-Empfehlungen
- **Leistungsbild** (Gaming-Klasse, Multi-Core) und **Strombilanz** mit empfohlener Netzteilgröße
- **Start:** beim ersten Öffnen deine Konfiguration (4K-Gaming + Kreativ); eigene Stände über „Speichern / Laden“
- Teileliste zum Kopieren; die Konfiguration bleibt im Browser gespeichert

## Sparen & Upgrade (eigener Reiter)
- **Engpass-Analyse:** Messzeilen mit Statuslampe für Bildrate gegen Ziel, Balance Prozessor/Grafikkarte, Grafikspeicher, Arbeitsspeicher, Netzteil-Last, Kühlreserve, Speicherplatz und Platz im Gehäuse. Zu jedem Engpass gibt es die günstigste Lösung ohne neue Konflikte, zum Testen oder direkt zum Übernehmen.
- **Spar-Planer:** Ziel-Ersparnis per Regler. Die Werkbank stellt die Tausche mit dem geringsten Leistungsverlust pro Euro zusammen (je Teil höchstens einer, ohne neue Warnungen) und zeigt neuen Preis, Bildrate und Multi-Core vorher/nachher. Gleichwertige Tausche ohne Verlust stehen extra und sind mit einem Klick übernommen.
- **Upgrade-Roadmap:** bis zu fünf Schritte nach Leistungsgewinn pro Euro. Netzteil und Kühler werden mitgekauft, wenn sie sonst nicht reichen. Dazu ein Diagramm aus Mehrkosten und Leistungsindex (jetzt = 100) sowie „Bis hier übernehmen“.
- **Was wäre, wenn:** ein Teil live tauschen und vorher/nachher vergleichen (Preis, Bildrate, Multi-Core, Volllast, Netzteil-Last, Kühlreserve, Lautstärke, Konflikte), mit Blättern ◀ ▶. „Testen“-Knöpfe in Engpass-Analyse, Spar-Planer, Prüfstand und bei den Besser-Vorschlägen springen hierher.

## Prüfstand (eigener Reiter)
- **Alle offenen und kritischen Punkte** deines PCs an einer Stelle: Konflikte, Warnungen, Hinweise, fehlende Teile, Budget, auslaufende Teile, geschätzte Preise, Chip-Platzhalter, Teile ohne Alternate-Angebot und Preisalter.
- Filter nach kritisch, Warnungen und Hinweisen. Zu jedem Punkt gibt es „Zum Teil“ und, wo möglich, „Lösen“ mit dem passenden Tausch.
- Der Reiter zeigt die Zahl der kritischen bzw. offenen Punkte als Abzeichen.
- **Bekannte Grenzen der Werkbank:** Leistungsmodell, Preise, Alternate, Kompatibilitätsprüfung, Kühlung/Lautstärke, Strom, Aufrüst-Berater und Automatik, dazu Kennzahlen zum Datenstand.

## Design
- **Technisches Cockpit:** feines Messraster im Hintergrund, Karten mit Eckmarken, nummerierte Reiter und Abschnitte, Monospace-Kennzahlen, Statuslampen (grün/gelb/rot, kritisch pulsierend), segmentierte Messbalken. Die Chips im Hero führen zu Prüfstand und Engpass-Analyse.
- **Dunkles Premium-Design** als Standard (Glas-Karten, weiche Farbverläufe, Akzent-Verlauf), oben rechts auf Hell umschaltbar; die Wahl wird gemerkt.
- **Hero-Bereich:** große, maßstabsgetreue Seitenansicht deines PCs, daneben CPU + Grafikkarte, Gesamtpreis mit Budgetbalken, sechs Kennzahlen und Status-Chips (Kompatibilität, geprüfte Preise, Budget, Kühler-Lautstärke).
- **Bauteil-Kacheln** im Raster statt einer Liste, jede mit Symbol, Farbstreifen, großem Kernwert (z. B. „12 Kerne“, „93 Index · 16 GB“, „850 W“) und Preis.
- **Animationen:** zählende Preise und FPS, einfahrende Balken beim Ansichtswechsel, kurzes Aufleuchten getauschter Teile; abgeschaltet, wenn das System reduzierte Bewegung wünscht.

## Mehr auf einen Blick
- **Dein PC als Seitenansicht:** maßstabsgetreue Zeichnung durch die Glasseite mit echten Gehäusemaßen, Mainboard-Formfaktor, Sockel, RAM-Riegeln, M.2, Turmkühler oder AiO-Radiator (oben oder vorne), Grafikkarte in echter Länge und Slot-Höhe mit Maßlinie gegen den Gehäuseplatz, Netzteil unter der Abdeckung und Lüftern. Jedes Bauteil ist anklickbar, Konflikte sind rot gestrichelt.
- **Bauteil-Symbole** in Steckplätzen, Vergleich, Auswahlfenster und Dashboard; Kategorie-Farben durchgehend.
- **Infobereich im Konfigurator** (statt der früheren Vorlagen):
  - **Kennzahlen:** Leistungsklasse, Spiele-CPU, Multi-Core, Preis je FPS, Stromkosten pro Jahr, Aufrüst-Reserve, Lautstärke, Speicher.
  - **Spiele und Anwendungen:** geschätzte FPS (eSports, AAA, Raytracing, Upscaling, Frame Generation) in allen Auflösungen und Anwendungs-Indizes.
  - **Stärken und Schwächen** des Systems mit Kauf- und Einbautipps.
  - **Sparen & Upgrade:** Kurzfassung mit Sprung zum gleichnamigen Reiter; dort stehen alle Tipps an einer Stelle.
- **Kopfleiste**, die beim Scrollen oben bleibt: Gesamtpreis mit Budgetbalken, Bildrate gegen Ziel, Grafikkarte/Prozessor, Strom und Netzteil-Last, Lautstärke und Prüfstatus. Ein Klick springt in die passende Ansicht.
- **Konkrete Grafikkarten:** 80 Partnerkarten (z. B. MSI Gaming Trio, Gigabyte Windforce SFF, Sapphire Nitro+, PowerColor Reaper) mit eigenem Preis, Länge, Slot-Höhe und Kühler-Lautstärke. Der Chip-Eintrag bleibt als „Modell offen“ wählbar; „Modell wählen“ zeigt die passenden Karten. Bei hohem Leise-Wunsch nimmt die Automatik bis 10 % Aufpreis für einen leiseren Kühler in Kauf.
- **Steckbrief** an jedem Bauteil (aufklappbar): alle technischen Daten, Stärken, Schwächen, Hinweise und Preisstand.
- **Reiter „Übersicht“:** Kennzahlen, Schema des PCs (inkl. Radiator-Position), gesammelte Stärken und Schwachstellen, Kaufstatus, Einkauf, Teileliste mit Preisstand.
- **Reiter „Vergleich“:** alle Teile einer Kategorie als sortierbare Tabelle mit Bestwerten, Passt-Prüfung und Übernahme per Klick; Preis-Leistungs-Diagramm für Grafikkarten, Prozessoren, RAM und SSDs.
  Bis zu drei Teile ankreuzen und Seite an Seite vergleichen (Bestwerte grün, Passt-Prüfung, Übernehmen).
  Filter nach Preisspanne, Hersteller (bei Grafikkarten auch Chip) und Suchbegriff; Spalte „P/L“ (100 = bestes passendes Teil) mit Markierung von Preis-Leistungs-Sieger und -Tipps sowie Kacheln „Stärkste“, „Günstigste“ und „Leiseste starke Karte“.
- Auslaufmodelle sind markiert und werden nicht mehr automatisch gewählt.

- **Mobil:** Auf dem Handy stehen die Bauteile direkt unter den Einstellungen, der Infobereich folgt danach in gekürzter Form.

## Neu: Spiele, Aufrüsten, Bauen, Kaufen
- **Bildraten je Spiel:** 12 Spiele (CS2, Fortnite, Battlefield 6, Baldur's Gate 3, Assassin's Creed Shadows, Monster Hunter Wilds, Indiana Jones, Black Myth: Wukong, Cyberpunk 2077 mit und ohne Raytracing, Alan Wake 2, Flight Simulator 2024) in vier Auflösungen. Upscaling Qualität/Leistung (DLSS 4, FSR 4, FSR 3, XeSS) und Frame Generation zuschaltbar; markiert, wenn der Prozessor begrenzt oder der Grafikspeicher knapp ist.
- **Reiter „Aufrüsten“:** jetzigen Prozessor, Grafikkarte, RAM, Netzteil und Auflösung eingeben; der Berater sortiert Grafikkarten-, Prozessor- und kombinierte Upgrades nach FPS pro 100 € und rechnet neues Netzteil, Mainboard und DDR5-RAM ein, wenn nötig.
- **Bauanleitung** (Übersicht): 12 Schritte passend zu deinen Teilen, z. B. AM5-Speichertraining, Radiator-Position, 12V-2x6, HDD-Käfig, EXPO/XMP; die Seitenansicht hebt das jeweilige Bauteil hervor.
- **Einkauf** (Übersicht): alle Teile mit Geizhals- und PCGH-Links, Einkaufsliste zum Kopieren, Hinweis auf Wunschliste und Preisalarm.
- **Teilen per Link:** „Link teilen“ erzeugt eine Adresse mit der ganzen Konfiguration. Beim Öffnen wird die vorige Konfiguration automatisch gesichert. Im eingebetteten Artifact-Fenster wird stattdessen der Konfigurations-Code kopiert.
- **Zweite SSD** als optionales Laufwerk, mit Prüfung der M.2-Plätze.
- **Konsolen** (PS5 Slim Digital, Xbox Series X, PS5 Pro) im Preis-FPS-Diagramm, im Ranking und als eigene Tabelle.
- **Mehr Prüfungen:** RAM-Höhe unter Doppelturm-Kühlern, kurze SFX-Kabel in großen Gehäusen, Zahl der Lüfteranschlüsse, USB-C-Front bei Einsteiger-Boards, Radiator im Deckel bei hohem RAM.
- **Preisalter:** Hero und Steckbriefe zeigen, wie alt die Preise sind, und warnen ab 7 bzw. 21 Tagen.

## Teile-Vergleich und PDF
- **„Für dich“-Score (0–100)** je Teil aus Leistung, Preis-Leistung und Laufruhe, gewichtet nach Profil und Leise-Regler; Konflikte 0, Warnungen −20 %, über Budget −15 %. Die Begründung erscheint beim Darüberfahren, die Tabelle ist standardmäßig danach sortiert; eigene Kachel „Für dich am besten“.
- **Unterschied zu deinem Teil:** Spalten „Δ Preis“ und „Δ FPS“ bzw. „Δ Leistung/GB/Watt“, farbig.
- **Balken** in allen Zahlenspalten und im Seite-an-Seite-Vergleich (länger = besser, Bestwert grün).
- **Mehr Kennwerte:** Grafikkarte „Platz im Gehäuse“, RAM-Höhe, Netzteil-Reserve, Kühler-Reserve; Filter „nur leise“ und „bei Alternate sofort lieferbar“.
- **PDF speichern** (Hero und Zusammenfassung): 15 Abschnitte frei wählbar – Übersicht, Seitenansicht, Teileliste, Alternate-Preise, Kompatibilität, Spiele-FPS, Anwendungen, Stärken/Schwächen, Spar- und Upgrade-Tipps, Fertig-PCs, Laptops und Konsolen, Ranking, Bauanleitung, Einkaufsliste mit anklickbaren Links, Konfigurations-Code. Dunkles Design wie die Seite; die Auswahl wird gemerkt. Im eingebetteten Artifact-Viewer läuft das Speichern über dessen Download-Bestätigung (ebenso der JSON-Download).

## Alternate
- **Zweiter Preis je Teil:** Neben dem Bestpreis (Geizhals-Daten) zeigt jedes Teil den Preis bei **alternate.de** mit Lieferstatus (grüner Punkt = sofort lieferbar) und direktem Produktlink, ebenso im Auswahlfenster, als Spalte im Vergleich und in der Einkaufsliste.
- **„Alles bei Alternate“:** Zusammenfassung und Einkaufsliste rechnen die Summe bei einem Shop aus und zeigen den Aufpreis gegenüber den Bestpreisen. Teile, die es dort nicht gibt, gehen mit dem Bestpreis ein und werden genannt.
- **Alternate-Fertig-PCs:** 10 Systeme von 1.199 € bis 4.999 € (Alternate-eigene Gaming-PCs, Gigabyte Aorus, MSI, Thermaltake, ASUS ROG) im Fertig-PC-Vergleich, im Diagramm und im Ranking.
- Die Zuordnung zu den Teilen läuft automatisch über Modellnummer, Kapazität, Kit und Latenz; generalüberholte Ware und abweichende Varianten werden ausgeschlossen. Stand der Alternate-Preise: 25.12.2026 (236 Zuordnungen).

## Tests
`node pc-konfigurator/tests/run.js` prüft mit Playwright (Chromium):
- Start ohne JavaScript-Fehler, alle Ansichten
- 54 Regler-Kombinationen ohne Konflikt oder Warnung
- Budget bindend (900–4.000 €), behaltene Teile bleiben bei Budget- und Regleränderungen, Freigeben, Budget für Alternate mit Reserve
- Sparen & Upgrade (Engpass, Spar-Planer übernehmen, Roadmap, Was-wäre-wenn) und Prüfstand (Filter, Sprung zum Teil)
- alle Vergleiche, Aufrüst-Berater, Bauanleitung, Einkauf, zweite SSD, Speichern
- Handy-Breite 390 px ohne horizontales Scrollen

## Speichern und Drucken
- **Speichern / Laden:** beliebig viele benannte Konfigurationen im Browser speichern, laden, löschen (mit Rückfrage) und im Dashboard vergleichen.
- **Konfigurations-Code** (beginnt mit `PCW1:`) zum Kopieren und auf einem anderen Gerät Einfügen; außerdem als JSON-Datei herunterladen und wieder öffnen.
- **Drucken:** Druckansicht als A4-Datenblatt mit Teileliste zum Abhaken, Preisen, Bildraten, Prüfung, Kauf- und Einbauhinweisen und Code; im Druckdialog auch als PDF speicherbar. Im eingebetteten Artifact-Viewer blockiert der Browser das Drucken und Herunterladen, dort bleibt „Als Text kopieren“.

## Interaktiv
- **Tooltips** an Instrumenten, Balken, Diagrammpunkten und Schema (Maus, Touch und Tastatur).
- **Schema anklickbar:** Bauteil im PC-Schema anklicken, um es zu tauschen; Konflikte sind rot markiert.
- **Diagramme zum Anfassen:** Punkt im Preis-Leistungs-Diagramm übernimmt das Teil, Kosten-Balken öffnen die Auswahl.
- **Live-Vorschau im Auswahlfenster:** jedes Teil zeigt die Wirkung auf Preis, FPS, Multi-Core, Netzteil-Last oder Kühlreserve.

## Bessere Komponenten
- **„Besser“-Tipp an jedem Bauteil:** das günstigste passende Upgrade mit Aufpreis und Vorteil (z. B. „+9 FPS in 4K“, „80 PLUS Titanium“, „+32 GB“), per Klick übernehmbar.
- **„Bessere Wahl“ im Auswahlfenster:** bis zu drei Stufen nach Aufpreis, jede besser als die günstigere davor; nur Teile, die ohne Konflikt zum eigenen System passen.
- „Besser“ je Bauteil: Grafikkarte/Prozessor mehr Leistung, Kühler mehr Reserve, Gehäuse leiser/mehr Platz, Netzteil effizienter/mehr Reserve, Mainboard Ausstattung, RAM/SSD Kapazität und Tempo.
- Neue Premium-Teile: MSI MPG X870E Carbon WiFi, ASUS ROG Crosshair X870E Hero, Trident Z5 Neo 6000 CL28, Liquid Freezer III Pro 420, WD_Black SN8100 2 TB, Corsair RM1000x, be quiet! Dark Power 14 1000 W, Fractal Define 7.

## Dashboard (Cockpit)
- **Instrumente:** Rundinstrumente für Bildrate gegen Ziel, Netzteil-Last, Kühlreserve, Budget, Lautstärke und Preis pro FPS, darunter Kennzahlen (Preis, Leistungsklasse, Multi-Core, Leistungsaufnahme, Stromkosten pro Jahr, Kompatibilität).
- **8 Schieberegler** für Budget, Gaming/Kreativ, Auflösung, Ziel-FPS, RAM, SSD, Lautstärke und Gehäusegröße; die freigegebenen Bauteile werden live neu gewählt (behaltene bleiben), mit „Rückgängig“.
- **Leistungsprofil (Netzdiagramm):** Gaming, Kreativ, Leise, Effizienz, Zukunft, Preis-Leistung, mit Vergleichs-Konfiguration als zweiter Fläche.
- **Spiele und Anwendungen:** geschätzte FPS für eSports, AAA, Raytracing, Upscaling und Frame Generation in vier Auflösungen; Leistungsindizes für Blender, Video-Export, Kompilieren, Foto und lokale KI (Modellgröße nach Grafikspeicher).
- **Zwei Konfigurationen nebeneinander:** gegen gespeicherte Konfigurationen oder Varianten A/B, mit allen Kennzahlen, Profilwerten und Bauteilen.
- **Kostenverteilung als Ringdiagramm**, Preis-Leistungs-Diagramm mit gestrichelter Preis-Leistungs-Grenze.
- **Gegen Fertig-PCs** (43 Systeme von 999 € bis 11.499 €: Komplettsysteme aus Geizhals-Sammelkategorien (als „Preis nicht belegt“ markiert, Ausstattung schwankt je Shop), MSI MAG Infinite S3, MPG Infinite X3 und Trident, Lenovo LOQ Tower, Legion T5/T7/Tower 5i, HP Omen 16L/35L, Acer Nitro und Predator Orion, ASUS ROG G700 und ROG NUC, Zotac Magnus One, Medion Erazer Hunter X30, Captiva bis RTX 5090, Dubaro; Fazit nur mit belegten Preisen)
- **Detailvergleich mit einem Fertig-PC:** Zeile anklicken oder auswählen; Bauteil für Bauteil mit Preis, FPS, Prozessor, RAM, SSD, Mainboard, Netzteil, Kühlung, Garantie und Aufbau, dazu Ersparnis bzw. Mehrpreis.
- **Preis gegen Leistung:** ein Diagramm mit deinem PC, allen Fertig-PCs und Laptops sowie der Grenze „meiste FPS je Preis“.
- **Ranking aller Systeme:** Punkte aus Leistung, Preis-Leistung, Multi-Core, Ausstattung und Aufrüstbarkeit, gewichtet nach dem Gaming/Kreativ-Regler. und **gegen Laptops** (11 Geräte vom Lenovo LOQ 15 bis zum ROG Strix Scar 18 und MacBook Pro), jeweils mit Preis je FPS und Filter „ähnliche Leistung“, „günstiger als deiner“, „alle“. Windows wird mit dem echten Preis der System-Builder-Lizenz eingerechnet, sofern kein Betriebssystem gewählt ist.
- **Preisentwicklung:** Preisindex seit 2024 für RAM, SSD, Grafikkarte und Prozessor, Tabelle „damals – heute“ und Kauftipp.
- Bildrate je Auflösung, Kostenverteilung und Strom.
- Reihenfolge: Wichtigstes zuerst; jeder Abschnitt lässt sich einklappen, der Zustand wird gemerkt.

## Plattform, Löschen, Daten und Fakten
- **AMD oder Intel:** Schalter „Plattform“ (Egal, AMD, Intel) für Prozessor und Mainboard; die Grafikkarte bleibt unberührt. Ein behaltenes Teil der anderen Marke wird ersetzt, mit Hinweis und „Rückgängig“. Wählst du von Hand einen Prozessor der anderen Marke, folgt der Schalter.
- **Karte „AMD oder Intel?“:** rechnet beide Plattformen mit denselben Vorgaben durch und vergleicht Preis, Bildrate, Leistung, Verbrauch und Zukunft des Sockels.
- **Alles löschen:** Bauteile, Einstellungen und gespeicherte Konfigurationen einzeln ankreuzbar, danach einmal rückgängig zu machen. Die leere Werkbank bleibt auch nach dem Neuladen leer.
- **Daten und Fakten:** Engpass, Prozessor-Reserve, RAM-Bandbreite und Latenz, nutzbarer SSD-Platz, Verbrauch und Kosten über 5 Jahre, stärkster passender Prozessor und stärkste passende Grafikkarte.

Tests dazu: `node pc-konfigurator/tests/plattform-loeschen.js`.

## Besser und günstiger
Jedes gewählte Teil zeigt eine bessere und eine günstigere Alternative mit Preisunterschied und Wirkung, übernehmbar mit einem Klick. In der Teileauswahl stehen bis zu drei je Richtung.
- Vorgeschlagen wird nur, was ohne Konflikt passt. Teile mit bestätigtem Preis gehen vor.
- Gibt es keine Alternative, steht der Grund da.
- Mit Budget steht am Vorschlag, um wie viel er es überschreitet.

Tests dazu: `node pc-konfigurator/tests/alternativen.js`.

## Einstieg, Kaufstatus, eigene Spiele, Preisverlauf
- **In drei Fragen zum PC:** Zweck, Monitor, Budget. Behaltene Teile werden auf Wunsch neu gewählt, gekaufte nie; danach „Rückgängig“.
- **Kaufstatus:** Jedes Teil steht auf geplant, bestellt, geliefert oder eingebaut. In der Übersicht kommen gezahlter Preis, Shop, Bestell- und Lieferdatum, Rückgabefrist und Garantie dazu, oben die Summen und das Restbudget. Gekaufte Teile bleiben fest, zählen mit dem gezahlten Preis und bekommen keine Tauschvorschläge. Der Prüfstand meldet auslaufende Rückgabefristen und Preisrutsche innerhalb der Frist. Die Angaben bleiben im Browser und stehen nicht im geteilten Link.
- **Deine Spiele:** Auswahl aus den 12 Spielen, auf Wunsch dreifach gewichtet. Bildraten, Automatik und der Vergleich mit Fertig-PCs, Laptops und Konsolen rechnen dann damit.
- **Leistungswerte:** Grafikkarten- und Prozessor-Index, Auflösungsfaktoren und sechs Spiele (mit ✓) sind an die Tests von [ComputerBase (Grafikkarten 2026)](https://www.computerbase.de/artikel/grafikkarten/nvidia-geforce-amd-radeon-benchmark-test-2026.97097/), die [ComputerBase-Prozessor-Rangliste](https://www.computerbase.de/artikel/prozessoren/rangliste.89909/) und die [Rangliste von Tom's Hardware](https://www.tomshardware.com/reviews/gpu-hierarchy,4388.html) angeglichen. Nicht getestete Modelle sind abgeleitet.
- **Preisverlauf** im Steckbrief. „Jetzt günstig“ oder „gerade teurer“ erscheint erst ab vier Abfragetagen über mindestens 14 Tage. Die Novemberpreise stammen aus einer anderen Quelle und zählen dafür nicht.
- **Stromstecker:** Zahl der PCIe-Stecker an Netzteil und Grafikkarte laut Datenblatt.

Tests dazu: `node pc-konfigurator/tests/kauf-spiele-einstieg.js`.

## Preise
Stand 29.12.2026, 461 Teile, 384 mit geprüftem Preis. Es zählen nur geprüfte Quellen: automatischer Abruf erlaubt, Seite erreichbar, Modell über Artikel- oder Herstellernummer bestätigt.
- **Preis geprüft:** echtes Angebot vom 29.12.2026 ohne Versand, aus hardwaredealz.com, Alternate, Office-Partner oder Reichelt. Am Teil steht, woher der Preis kommt.
- **Nicht bestätigt:** in keiner dieser Quellen lieferbar. Der Preis ist eine Hochrechnung vom November oder der letzte geprüfte Preis. Die Automatik meidet solche Teile, solange es ein vergleichbares geprüftes gibt.

Fertig-PCs und Laptops kommen von Alternate, Dubaro, Memory PC, Megaport, Medion, Office-Partner und Bestware (XMG). Geräte ohne bestätigten Preis sind ausgeblendet und lassen sich einblenden. Konsolen: Sony, Microsoft und Office-Partner. Die Liste aller Quellen samt abgelehnter Shops steht in der App unter „Prüfstand“.

Ist ein Teil bei Alternate sofort lieferbar und billiger, gilt dieser Preis als Bestpreis. Liegt er mehr als 15 % darunter, zählt er als Ausreißer.

Tests dazu: `node pc-konfigurator/tests/preise-vergleich.js`.

**Preise erneuern:** `python3 pc-konfigurator/preise/aktualisieren.py` fragt alle Quellen ab und zeigt einen Bericht; mit `--schreiben` trägt es unauffällige Preise ein und schreibt den Verlauf fort. Sprünge über 20 % (bei nur einem Angebot 12 %) legt es vor, statt sie einzutragen; das Teil gilt so lange als „nicht bestätigt“; geprüfte übernimmt `--annehmen id,id`. Dauert wegen der Pausen rund 20 Minuten.

**Einzelne Preise ansehen:** `python3 pc-konfigurator/preise/abfrage.py` holt für alle Einträge in `preise/quellen.json` (Teil → hardwaredealz-Produkt) das günstigste Angebot, etwa eine Seite pro Sekunde, und gibt Teil, Preis und Shop aus. `preise/haendler.py "Suchbegriff"` zeigt Angebote von Office-Partner und Reichelt mit Herstellernummer und Lagerstand.

RAM und SSDs sind seit
Ende 2025 wegen knapper Speicherproduktion deutlich teurer und schwanken stark. Vor dem Kauf aktuelle Preise prüfen.
Die Teiledatenbank steht oben im `<script>` von `index.html` (Objekt `DB`) und lässt sich dort anpassen.


Red-Team-Prüfung aller Preise, Specs und Regeln: `reports/Red Team PC-Werkbank.md` (Korrekturen sind eingearbeitet).
