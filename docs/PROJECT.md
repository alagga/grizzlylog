# GrizzlyLog

JDK 17, Gradle 8.9 und Android SDK 35. Für einen lokalen Build im Projektverzeichnis:

```sh
gradle --no-daemon :core:test :app:assembleDebug :app:lintDebug
```

Eigene Builds benötigen einen zum Zertifikat passenden OAuth-Client. [Google-Konfiguration](GOOGLE_SETUP.md) · [Signatur](SIGNING.md) · [Audit und Testgrenzen](audits/2026-12-27-beta-2.md) · [Architektur](ARCHITECTURE.md) · [Roadmap](ROADMAP.md)

## Lizenz / License

Copyright © 2026 alagga and GrizzlyLog contributors.

GrizzlyLogs eigener Quellcode steht unter der **GNU General Public License, Version 3 (GPL-3.0-only)**. Der vollständige Lizenztext befindet sich in [LICENSE](../LICENSE). Nutzung, Änderungen und Weitergabe (auch kommerziell) sind nach den Bedingungen der GPL erlaubt. Insbesondere müssen bei Weitergabe die vorgeschriebenen Lizenz- und Copyright-Hinweise erhalten bleiben und der entsprechende Quellcode nach Maßgabe der GPL verfügbar sein. Drittanbieterbestandteile behalten ihre jeweiligen Lizenzen.

Der Projektname und das Logo sind keine pauschale Markenlizenz. Unabhängige Forks dürfen keine offizielle Herkunft oder Unterstützung durch das GrizzlyLog-Projekt vortäuschen. Sachliche Bezugnahmen und Rechte aus der GPL bleiben unberührt; eine eingetragene Marke wird nicht behauptet.

GrizzlyLog's original code is licensed under GPL-3.0-only. Third-party components retain their respective licenses. Independent forks must not imply official affiliation or endorsement. See [LICENSE](../LICENSE).

AndroidX Media3 video trimming dependency: [third-party notices](../THIRD_PARTY_NOTICES.md).
