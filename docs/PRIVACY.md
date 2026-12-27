# Daten und Berechtigungen in GrizzlyLog

Stand 27. Dezember 2026 · Android 0.3.0 Beta 2

## Welche Daten verarbeitet die App?

- Auf dem Gerät liegen unter anderem Planlink, Tabelleninhalte, Trainingswerte, Notizen, Feedback, Wettkämpfe, Videoverweise, vorbereitete Clips und Einstellungen. Wer dein Gerät entsperren kann, kann unter Umständen darauf zugreifen.
- Die offizielle App verwendet Google Play-Dienste zur Autorisierung. GrizzlyLog ruft die Google-APIs vom Gerät aus auf. Es gibt keinen GrizzlyLog-Server für deine Trainingsdaten. Die Einführung funktioniert mit Beispieldaten.
- Beta 2 fordert nur `drive.file` an. Breitere Freigaben aus Beta 1 werden beim Update nicht automatisch widerrufen. Wähle die Tabelle in Google Drive. Bereits freigegebene Dateien bleiben zugänglich, bis du die Berechtigung bei Google widerrufst. Die App kann ausgewählte Dateien lesen, bearbeiten und exportieren. Das Pausieren des Schreibens ist eine App-Einstellung und ändert die Google-Rechte nicht.
- Automatisches Schreiben ist standardmäßig aktiv. Bestätigte Ergebnisse, Markierungen, persönliche Übungsnotizen und Session-RPE können für alle mit Zugriff auf die Tabelle sichtbar werden. Unter **Einstellungen → Training** kannst du den Upload pausieren. Beim Fortsetzen können ältere passende Einträge folgen.
- Coach-Feedback und Videos übergibst du selbst über Android an andere Apps. Die gewählte App erhält die freigegebenen Inhalte. Ein Haken bestätigt keine Zustellung. Externe Links öffnen einen Browser.
- Benachrichtigungen zeigen das laufende Training. Für die Auswahl einzelner Videos nutzt die App Android-Dateifreigaben. Die optionalen Entwicklerwerkzeuge zur Änderung des systemweiten Log-Puffers sind für das Training nicht erforderlich.

## Aufbewahrung und Kontrolle

Vorbereitete Clips werden standardmäßig drei Tage nach dem Teilen zur Bereinigung freigegeben. Du kannst diese Frist ändern und vorbereitete Dateien in den Videoeinstellungen löschen. Originale bleiben separat. Lokale Daten bleiben bis zum Entfernen der betreffenden Einträge oder Löschen der App-Daten erhalten. Das Löschen eines Archivplans entfernt keine davon unabhängigen Trainingsprotokolle.

Sichere vor dem Löschen deine Daten. Exporte, Originalvideos, geteilte Nachrichten und Tabelleninhalte bleiben beim jeweiligen Empfänger oder Speicherort bestehen. Lösche sie dort gesondert. Den Google-Zugriff kannst du in den [Kontoverbindungen](https://myaccount.google.com/connections) widerrufen. Dafür gelten auch die [Datenschutzhinweise von Google](https://policies.google.com/privacy).

Diagnoseprotokolle und Sicherungen können persönliche Informationen enthalten. Prüfe sie vor einer Weitergabe. Stelle im [öffentlichen Projekt](https://github.com/alagga/grizzlylog) nur allgemeine Fragen ohne persönliche Daten, Videos, Tabellenlinks oder Anmeldedaten.
