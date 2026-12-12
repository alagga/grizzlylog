# GrizzlyLog

Dein Powerlifting-Trainingsplan als native Android-App. Dein Coach arbeitet weiterhin in Google Sheets.

**In Entwicklung – erste schreibgeschützte Importvorschau.** Google-Autorisierung muss für die Testversion eingerichtet werden. Noch keine Bearbeitung von Trainingsdaten.

## Was GrizzlyLog können soll
- Deinen freigegebenen Trainingsplan anzeigen und Sätze komfortabel dokumentieren.
- Sollwerte und Vorwochenwerte anzeigen; passende Gewichte vorschlagen.
- Offline trainieren, Session RPE erfassen und Coach-Feedback mit Videos teilen.
- Deine Eingaben synchronisieren, ohne Coach-Vorgaben zu verändern.

Testversionen werden erst nach erfolgreichem Build bereitgestellt. [Einrichtung der Importvorschau](docs/GOOGLE_SETUP.md). Fortschritt: [Roadmap](docs/ROADMAP.md). Technische Details: [Entwicklungsdokumentation](docs/ARCHITECTURE.md).

Entwicklungsstandards: [Design-System](docs/DESIGN_SYSTEM.md), [Hilfe und Einführung](docs/HELP_AND_ONBOARDING.md), [Qualitäts- und Release-Audit](docs/AUDIT_PLAYBOOK.md). Diese Dokumente definieren die Anforderungen; geplante Funktionen und Audits sind nicht automatisch umgesetzt.

**Integration-Teststand (Build 50):** Training, Feedback, Statistik inklusive Verlauf, Altplanimport und Import-Prüfung in den Einstellungen, Kalender mit lokalen Wettkämpfen und Countdown. Automatische Schreibtests ausschließlich bei explizit aktivierter Testkopie; kein öffentlicher Release. [Prüfnachweise und offene Tests](docs/audits/2026-12-12-build50.md).

## Lizenz / License

Copyright © 2026 GrizzlyLog contributors (maintainer: [alagga](https://github.com/alagga)).

Der eigene Quellcode von GrizzlyLog steht unter der **GNU General Public License, Version 3 (GPL-3.0-only)**. Siehe [LICENSE](LICENSE). Abhängigkeiten und fremde Bestandteile behalten ihre jeweiligen Lizenzen und Hinweise. Weitergabe veränderter oder unveränderter GPL-Software ist nach den Bedingungen der GPL erlaubt, auch kommerziell; bei Weitergabe sind insbesondere die Lizenz-, Copyright- und Quellcodepflichten einzuhalten.

Die GPL ist keine Erlaubnis, eine offizielle Herkunft oder Unterstützung durch das GrizzlyLog-Projekt vorzutäuschen. Die Projektkennzeichen (Name und Logo) sind nicht als Markenlizenz freigegeben; zulässige sachliche Bezugnahmen und Rechte aus der GPL bleiben unberührt. Es wird keine registrierte Marke behauptet.

This project's original code is licensed under GPL-3.0-only. Third-party components retain their own licenses. Do not imply official affiliation or endorsement for independent forks. See [LICENSE](LICENSE) and [public-source readiness](docs/PUBLIC_SOURCE_READINESS.md).

**Entwicklungsprojekt, kein öffentlicher Produktionsrelease.** Die Freigabe des Quellcodes ist nicht gleichbedeutend mit einer Freigabe der App oder der Google-OAuth-Konfiguration für beliebige Nutzer.
