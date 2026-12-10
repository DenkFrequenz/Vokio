# Änderungen

## 0.20.50-test.3 · lokale Testausgabe

* Die lokale Wortkorrektur erkennt mehrere Tippfehler pro Wort auch bei schnellem Tippen. Sie berücksichtigt benachbarte Tasten in allen Reihen und setzt bei mehrdeutigen Treffern strengere Grenzen.
* Vorschlagsleiste und Korrektur beim Leerzeichen verwenden dieselbe Suche. Bekannte Fehlschreibungen werden nicht als Ersatzwort angeboten.

* Die Anbieterwahl konzentriert sich auf OpenAI, Anthropic, Deepgram und OpenRouter. Azure und Snowflake werden für neue Einrichtungen und Zugänge nicht mehr angeboten.
* Direkt auf der Einrichtungsseite wird erklärt: erst die Stimme erkennen, dann das Diktat aufbereiten. Ein OpenAI-Zugang kann beide Schritte übernehmen.
* OpenRouter ist direkt auf der Einrichtungsseite erreichbar. Bestehende Eingaben bleiben beim Wechsel zur Modellauswahl erhalten.
* Die Zugangsverwaltung benennt die Aufgaben verständlich als „Stimme erkennen“ und „Diktat aufbereiten“.

## 0.20.50-test.2 · lokale Testausgabe

* Die fehlende zweite Sonderzeichenseite ist wieder vollständig enthalten. Weitere fehlende Dateien des mitgelieferten Layoutkatalogs wurden ergänzt.
* Interne Diagnoseanzeigen erscheinen nicht mehr über anderen Apps. Sie sind ausschließlich in Debug-Builds mit eingeschalteten Entwicklerwerkzeugen verfügbar.
* Jeder Build prüft jetzt automatisch, ob alle eingetragenen Tastaturlayouts und Zeichen-Popups vorhanden und lesbar sind.

## 0.20.50-test.1 · lokale Testausgabe

* Eigener Name „Vokio Test“ im App-Menü, Einrichtungsassistenten, in Benachrichtigungen und in der Tastaturauswahl.
* Eigene App-Kennung für eine parallele Installation mit getrennten App-Daten; die private Vokio wird nicht ersetzt.
* Einrichtung mit eigenen KI-Zugängen wie in der vorbereiteten öffentlichen Ausgabe. Keine privaten Schlüssel enthalten.
* Keine GitHub-Veröffentlichung; diese Testausgabe dient der Prüfung auf dem Handy.

## 0.20.50

Erste öffentliche Ausgabe dieses überarbeiteten Vokio-Stands.

* Einrichtungsassistent beim ersten Start mit eigenen KI-Zugängen, Datenfreigabe und Android-Tastaturaktivierung. Danach startet die App direkt in den Einstellungen.
* Wahlweise nur die Tastatur einrichten und KI später ergänzen. Dafür werden weder Mikrofonfreigabe noch Cloud-Zustimmung verlangt.
* Automatische Einrichtung für OpenAI sowie Anthropic mit OpenAI oder Deepgram. Weitere Anbieter und eigene Modelle einschließlich Azure, OpenRouter und Snowflake sind direkt im Assistenten erreichbar.
* Fehlende Voraussetzungen werden im Abschluss angezeigt, ohne automatisch zum vorherigen Schritt zurückzuspringen.
* Kleine, anpassbare Kurzbefehle mit optionalen eigenen Namen. Reihenfolge durch Gedrückthalten und Ziehen in Vorschau und Liste ändern.
* Getrennte Tasten für deutsche Diktate und Übersetzung in 31 Zielsprachen.
* Stabilisiertes Drei-Punkte-Menü und übersichtliche Sprach-, Design- und Tastatureinstellungen.
* Eigene öffentliche App-Kennung und Signatur. Keine mitgelieferten privaten Zugangsdaten.
