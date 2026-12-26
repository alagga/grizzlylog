# GrizzlyLog

Powerlifting-Training auf Android mit einem Google-Sheets-Plan. Dein Coach pflegt den Plan in Sheets. Im Training erfasst du Sätze, vergleichst die Vorwoche und bereitest Feedback mit Videos vor.

**[Öffentliche Beta für Android herunterladen](https://github.com/alagga/grizzlylog/releases/tag/v0.3.0-beta.1)** · [Häufige Fragen](docs/FAQ.md) · [Daten und Berechtigungen](docs/PRIVACY.md) · [Änderungen](docs/releases/0.3.0-beta.1.md)

## Erste Schritte

1. Installiere **GrizzlyLog-0.3.0-beta.1.apk** ab Android 8.0. Bei einem Update der offiziell signierten Testversion kannst du die App-Daten behalten. Erstelle vorher eine vollständige Sicherung.
2. Probiere die Einführung mit Beispieldaten aus. Sie benötigt kein Google-Konto. Die Einführung und die durchsuchbare FAQ findest du unter **Einstellungen → Hilfe**.
3. Verwende zuerst eine Kopie deines Plans. **Automatisches Schreiben ist standardmäßig aktiv.** Für lokale Eingaben kannst du es vor dem Verbinden unter **Einstellungen → Training** pausieren. Beim Fortsetzen können bisher gespeicherte passende Einträge übertragen werden.
4. Wähle im Testbuild 92 deinen bisherigen Plan erneut in Drive aus (öffentliche Beta 1 bis Build 91 nutzt den Sheets-Link) und wähle das passende Google-Konto. Prüfe Block, Woche und Importhinweise. Die App erwartet ein [unterstütztes Tabellenlayout](docs/SHEET_CONTRACT.md). Frei aufgebaute Tabellen können unvollständig erkannt werden.
5. Öffne einen Trainingstag, starte die Einheit und bestätige jeden Satz. Vergleiche beim ersten Sync die Zielzellen in Sheets. Vermeide gleichzeitige Änderungen derselben Zelle.

**Google-Zugang**  
Die APK ist öffentlich. Der Zugang zu Sheets hängt zusätzlich vom OAuth-Status des Google-Projekts ab. Bei einer Testnutzer-Sperre kann nur der Anbieter die Freigabe ändern. Für die offizielle APK brauchst du kein eigenes Cloud-Projekt. Für Schreibzugriff benötigst du Bearbeitungsrechte am Plan.

## Was die App kann

| Bereich | Funktionen |
| --- | --- |
| Plan | Blöcke und Wochen, Importprüfung, gespeicherte Pläne und XLSX-Archive |
| Training | Vorwoche, Wiederholungen mit halben oder unsauberen Wiederholungen, Gewicht, RPE, Pausentimer und Session-RPE |
| Feedback | Pflichtvideos, Zuschnitt, Satz- und Übungsfeedback zum manuellen Teilen |
| Statistik | Last, Volumen, Intensität und geschätztes 1RM nach Übungsvariante |
| Kalender | Lokale Trainings und Wettkämpfe mit Versuchen |

Der ausgewählte Block wird automatisch aktualisiert. Gespeicherte ältere Blöcke werden beim Start lokal geladen. Nach nachträglichen Änderungen in alten Wochen nutze **Plan → ⋮ → Alle Blöcke synchronisieren**. Offline gespeicherte Ergebnisse bleiben lokal, bis der Abgleich gelingt.

## Entwicklung und Fehlerberichte

Nutze für Fehlerberichte die [Issues](https://github.com/alagga/grizzlylog/issues) mit Version, Android-Version und anonymisierten Schritten. Bitte keine echten Trainingsdaten, Sicherungen oder Tabellenlinks veröffentlichen.

JDK 17, Gradle 8.9 und Android SDK 35. Für einen lokalen Build im Projektverzeichnis:

```sh
gradle --no-daemon :core:test :app:assembleDebug :app:lintDebug
```

Eigene Builds benötigen einen zum Zertifikat passenden OAuth-Client. [Google-Konfiguration](docs/GOOGLE_SETUP.md) · [Signatur](docs/SIGNING.md) · [Audit und Testgrenzen](docs/audits/2026-12-26-public-beta.md) · [Architektur](docs/ARCHITECTURE.md) · [Roadmap](docs/ROADMAP.md)

## Lizenz / License

Copyright © 2026 alagga and GrizzlyLog contributors.

GrizzlyLogs eigener Quellcode steht unter der **GNU General Public License, Version 3 (GPL-3.0-only)**. Der vollständige Lizenztext befindet sich in [LICENSE](LICENSE). Nutzung, Änderungen und Weitergabe (auch kommerziell) sind nach den Bedingungen der GPL erlaubt. Insbesondere müssen bei Weitergabe die vorgeschriebenen Lizenz- und Copyright-Hinweise erhalten bleiben und der entsprechende Quellcode nach Maßgabe der GPL verfügbar sein. Drittanbieterbestandteile behalten ihre jeweiligen Lizenzen.

Der Projektname und das Logo sind keine pauschale Markenlizenz. Unabhängige Forks dürfen keine offizielle Herkunft oder Unterstützung durch das GrizzlyLog-Projekt vortäuschen. Sachliche Bezugnahmen und Rechte aus der GPL bleiben unberührt; eine eingetragene Marke wird nicht behauptet.

GrizzlyLog's original code is licensed under GPL-3.0-only. Third-party components retain their respective licenses. Independent forks must not imply official affiliation or endorsement. See [LICENSE](LICENSE).

AndroidX Media3 video trimming dependency: [third-party notices](THIRD_PARTY_NOTICES.md).
