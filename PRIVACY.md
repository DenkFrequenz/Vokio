# Datenverarbeitung in Vokio

Getippte Eingaben, Wortvorschläge und Wischgesten werden lokal verarbeitet. Vokio enthält keine Werbung und keine Analyse- oder Tracking-SDKs.

API-Zugänge und Diktatverlauf werden auf dem Gerät verschlüsselt gespeichert. Die Android-Sicherung ist für die App deaktiviert. Verlauf und Zugänge lassen sich in der App entfernen. Zwischenablage und lokale Wortvorschläge haben eigene Einstellungen.

Nach deiner Zustimmung verwenden gestartete Diktate die eingerichteten Anbieter:

* Die Spracherkennung erhält die aufgenommene Sprache. Bei aktivierter Übertragung während der Aufnahme können Daten schon beim Sprechen gesendet werden. Abbrechen beendet weitere Übertragung, holt bereits gesendete Daten jedoch nicht zurück.
* Textaufbereitung und Übersetzung erhalten den erkannten beziehungsweise ausdrücklich ausgewählten Text. Die eigene Wörterliste wird als Erkennungshilfe mitgegeben.
* Aktivierte Ersatzzugänge können dieselben Daten erhalten, wenn der vorherige Anbieter ausfällt.
* Eine Modellabfrage übermittelt den Zugangsschlüssel an den gewählten Anbieter, um verfügbare Modelle zu laden. Sie übermittelt kein Diktat.
* Die optionale Suche nach App-Namen verwendet OpenAI-Websuche für kurze Produktbegriffe. Sie ist standardmäßig ausgeschaltet.

Die Nutzung der KI-Anbieter richtet sich nach deren Bedingungen und API-Tarifen. Vokio betreibt für diese Funktionen keinen eigenen Vermittlungsserver. Ohne KI-Einrichtung kannst du die Tastatur zum Tippen verwenden; dabei wird keine Cloud-Freigabe vorausgewählt.
