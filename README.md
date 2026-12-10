# Vokio

Eine Android-Tastatur zum Tippen, Diktieren und Übersetzen. Deutsche Diktate werden auf Wunsch bereinigt und formatiert. Das Mikrofon schreibt Deutsch; die separate Übersetzung bietet 31 Zielsprachen.

## Installieren

Die signierte öffentliche APK steht unter [Releases](https://github.com/DenkFrequenz/Vokio/releases). Android 13 oder neuer wird benötigt.

Beim ersten Start hilft der Einrichtungsassistent:

1. Eigenen KI-Zugang einrichten oder „KI später einrichten“ wählen.
2. Für KI-Funktionen der beschriebenen Datenübertragung zustimmen.
3. Vokio in Android aktivieren und als Tastatur auswählen. Für Diktate zusätzlich das Mikrofon freigeben. Benachrichtigungen sind optional.
4. Einrichtung abschließen. Danach öffnet die App direkt die Einstellungen.

Zum normalen Tippen ist kein API-Schlüssel erforderlich. Diktieren, Textaufbereitung und Übersetzen verwenden eigene Anbieterkonten; dabei können API-Kosten beim Anbieter entstehen. Ein ChatGPT-Abonnement ersetzt keinen API-Zugang.

## Anpassen

* **Leiste & Kurzbefehle:** kleine Tasten für Diktieren, Übersetzen, Kopieren, Einfügen und weitere Werkzeuge. Gedrückt halten und ziehen ändert die Reihenfolge. Eigene Beschriftungen sind möglich.
* **Tastaturdesign:** Farbstile, eigene Farben und vier Tastenformen mit Vorschau.
* **Sprache & KI:** eigene Zugänge, getrennte Haupt- und Ersatzzugänge für Sprache und Text sowie eine Wörterliste für Eigennamen.
* **Verlauf:** Diktate auf dem Gerät wiederfinden und löschen.

Die Anbieterwahl bietet **OpenAI, Anthropic, Deepgram und OpenRouter**. Ein OpenAI-API-Zugang kann beide Aufgaben übernehmen: deine Stimme erkennen und das Diktat aufbereiten. Alternativ erkennt Deepgram deine Stimme; OpenAI, Anthropic oder OpenRouter übernehmen anschließend Korrekturen, Formatierung und Übersetzung. Die beiden Schritte werden direkt in der Einrichtung erklärt. OpenRouter ist dort direkt erreichbar; unter „Modelle selbst auswählen“ lassen sich die Modellnamen anpassen. Die gewählten Modelle müssen im eigenen Konto verfügbar sein.

Die öffentliche App enthält keine vorgegebenen privaten Schlüssel. Sie hat die App-Kennung `de.denkfrequenz.vokio` und eine eigene Signatur. Einstellungen und Konten anderer Vokio-Varianten werden nicht übernommen.

## Hinweise

Spracherkennung und KI können Namen, Zahlen und Aussagen falsch erfassen. Vor dem Senden den fertigen Text prüfen. Die Wörterliste kann Eigennamen unterstützen, garantiert aber keine fehlerfreie Erkennung. Die optionale Websuche nach App-Namen ist zunächst ausgeschaltet.

[Änderungen](CHANGELOG.md) · [Datenverarbeitung](PRIVACY.md) · [Selbst bauen](BUILDING.md) · [Drittanbieterhinweise](THIRD_PARTY_NOTICES.md)
