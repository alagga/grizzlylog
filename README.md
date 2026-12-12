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

**Integration-Teststand (Build 49):** Training, Feedback, Statistik inklusive Verlauf, Altplanimport und Import-Prüfung in den Einstellungen, Kalender mit lokalen Wettkämpfen und Countdown. Automatische Schreibtests ausschließlich bei explizit aktivierter Testkopie; kein öffentlicher Release. [Prüfnachweise und offene Tests](docs/audits/2026-12-12-build49.md).
