# Öffentliche Android-Version bauen

Benötigt werden JDK 17 oder neuer, Android SDK Platform 36, Build Tools 35.0.0 und Node.js. Die mitgelieferte Gradle-Version lädt die in den Builddateien festgelegten Abhängigkeiten. `JAVA_HOME` und `ANDROID_HOME` auf die lokalen Installationen setzen.

```sh
cd keyboard
./gradlew --no-daemon :app:assembleRelease verifyComposeUiLinkage
```

Unter Windows `gradlew.bat` verwenden. Ergebnis: `keyboard/app/build/outputs/apk/release/app-release-unsigned.apk`.

Das Quellpaket beim GitHub-Release lässt sich direkt entpacken und bauen. `SOURCE_COMMIT.txt` enthält darin den zugehörigen Quellstand; ein Git-Checkout ist nicht erforderlich. In einem Checkout wird der aktuelle Git-Commit verwendet.

`VOKIO_PRIVATE_CONFIG` darf nicht gesetzt sein; der öffentliche Build bricht andernfalls ab. Er enthält keinen Import privater Anbieterprofile. Schlüssel werden ausschließlich durch den Nutzer in der App eingegeben.

## Prüfungen

### Separate Testausgabe auf dem Handy

Für die ausdrücklich vereinbarte Prüfung vor einer Veröffentlichung:

```sh
cd keyboard
./gradlew --no-daemon -PvokioTestBuild=true -PvokioTestRevision=2 :app:assembleRelease verifyComposeUiLinkage
```

Diese Ausgabe heißt im App-Menü, in der Einrichtung und in der Android-Tastaturauswahl **Vokio Test**. Sie verwendet `de.denkfrequenz.vokio.preview` und die Version `0.20.50-test.2`. Sie kann neben der privaten Vokio und der späteren öffentlichen Ausgabe installiert werden; Android trennt die App-Daten. Der Teststand enthält keine privaten Zugangsdaten. Die Testrevision (1 bis 99) erhöht den VersionCode innerhalb desselben Basisstands.

Ohne diese Parameter bleiben Name, App-Kennung und Version der öffentlichen Ausgabe unverändert. Eine lokale Vorbereitung oder Testfreigabe erlaubt weder das Anlegen eines GitHub-Repositorys noch Uploads oder Veröffentlichungen. Dafür ist eine ausdrückliche Freigabe erforderlich.

### Automatische Prüfungen

```sh
node scripts/check-host.mjs ProviderSetupChecks ProviderFallbackChecks AutomaticProviderChecks TranslationChecks DictationTranslationChecks
```

Geräteprüfungen liegen unter `tests/device`. Die Fixture und die zu prüfende App benötigen dieselbe Testsignatur. `VOKIO_SIGNING_DIR` verweist auf ein Verzeichnis außerhalb des Repositorys mit `vokio.jks` und `password.txt`.

```sh
node scripts/build-device-fixture.mjs
adb install -r outputs/device/fixture.apk
adb shell am instrument -w de.vokio.fixture/.PublicSetupInstrumentation
```

Die öffentliche Setup-Prüfung benötigt einen isolierten Emulator mit frisch installierter Vokio-App. Sie verwendet synthetische Zugangsdaten und verändert dort die aktive Tastatur. Niemals auf einem persönlichen Alltagsgerät ausführen. Sie belegt keine Erkennungsqualität echter Anbieter.

## Signierung

Die offizielle Zertifikatskennung steht in `PUBLIC_SIGNING_SHA256.txt`. Der private Signierschlüssel gehört nicht ins Repository. Eigene Builds müssen mit einer eigenen Identität signiert werden und können die offizielle Ausgabe dadurch nicht als Update ersetzen. `scripts/sign-apk.mjs` dient der offiziellen Ausgabe und prüft deren festgelegte Zertifikatskennung.

Die öffentliche Ausgabe wird ausschließlich über GitHub veröffentlicht. Kein Buildskript kopiert APKs in persönliche Synchronisationsordner.
