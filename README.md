# GrizzlyLog

**Native Android-App für Powerlifting mit Google Sheets als Trainingsplan-Backend.**

Dein Coach arbeitet weiterhin in Google Sheets; GrizzlyLog macht den Trainingsplan auf dem Smartphone übersichtlich und komfortabel nutzbar.

## Funktionen im Entwicklungsstand

- Trainingspläne importieren, Wochen und Trainingstage anzeigen.
- Sätze mit Wiederholungen, Gewicht und RPE erfassen; Vorwochenwerte anzeigen.
- Training lokal dokumentieren, Pausentimer und Session-RPE nutzen.
- Übungsfeedback und Trainingsvideos für den Coach vorbereiten.
- Statistik, Übungsverlauf, historische Pläne und Wettkampfkalender.
- Google-Sheets-Synchronisierung mit Schutz der Coach-Vorgaben; automatische Synchronisierung des verbundenen Plans standardmäßig aktiv; Tests weiterhin nur mit einer Testkopie.

## Entwicklungsstand / Development status

**Aktiv in Entwicklung. Kein öffentlicher Produktionsrelease.** Die App und ihre Google-OAuth-Konfiguration sind noch nicht für die allgemeine Nutzung freigegeben. Nicht alle Funktionen sind auf realen Geräten und Tabellen vollständig geprüft.

Aktueller dokumentierter Teststand: Build 70 (0.2.2-workout-preview). [Prüfnachweise und offene Tests](docs/HANDOFF.md#verified-build-70).

[Google-Einrichtung](docs/GOOGLE_SETUP.md) · [Roadmap](docs/ROADMAP.md) · [Architektur](docs/ARCHITECTURE.md) · [Design-System](docs/DESIGN_SYSTEM.md) · [Hilfe und Einführung](docs/HELP_AND_ONBOARDING.md) · [Qualitäts- und Release-Audit](docs/AUDIT_PLAYBOOK.md).

Testversionen werden erst nach erfolgreichem Build bereitgestellt. Beiträge und Fehlerberichte sind willkommen; bitte keine echten Trainingsdaten, Tabellenlinks, Tokens oder Signaturschlüssel in Issues oder Pull Requests veröffentlichen.

## Lizenz / License

Copyright © 2026 alagga and GrizzlyLog contributors.

GrizzlyLogs eigener Quellcode steht unter der **GNU General Public License, Version 3 (GPL-3.0-only)**. Der vollständige Lizenztext befindet sich in [LICENSE](LICENSE). Nutzung, Änderungen und Weitergabe (auch kommerziell) sind nach den Bedingungen der GPL erlaubt. Insbesondere müssen bei Weitergabe die vorgeschriebenen Lizenz- und Copyright-Hinweise erhalten bleiben und der entsprechende Quellcode nach Maßgabe der GPL verfügbar sein. Drittanbieterbestandteile behalten ihre jeweiligen Lizenzen.

Der Projektname und das Logo sind keine pauschale Markenlizenz. Unabhängige Forks dürfen keine offizielle Herkunft oder Unterstützung durch das GrizzlyLog-Projekt vortäuschen. Sachliche Bezugnahmen und Rechte aus der GPL bleiben unberührt; eine eingetragene Marke wird nicht behauptet.

GrizzlyLog's original code is licensed under GPL-3.0-only. Third-party components retain their respective licenses. Independent forks must not imply official affiliation or endorsement. See [LICENSE](LICENSE).

AndroidX Media3 video trimming dependency: [third-party notices](THIRD_PARTY_NOTICES.md). Video trimming is a device-test preview, not a production release.
