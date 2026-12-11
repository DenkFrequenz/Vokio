# Building Vokio

## Requirements

JDK 17 or later, Node.js 22 or later, Android SDK Platform 36 and Build Tools 35.0.0. Set `JAVA_HOME` and `ANDROID_HOME` to your installations. The Gradle wrapper downloads the specified Gradle version and dependencies for an initial build.

```sh
cd keyboard
./gradlew --no-daemon :app:assembleRelease verifyComposeUiLinkage
```

On Windows use `gradlew.bat`. Output: `keyboard/app/build/outputs/apk/release/app-release-unsigned.apk`.

Release source archives build without Git. Their `SOURCE_COMMIT.txt` records the source revision; normal checkouts use their Git revision.

`VOKIO_PRIVATE_CONFIG` must be unset. Public builds reject that variable and do not import private provider profiles. Users enter their own API credentials inside the app.

## Validation

```sh
node scripts/check-host.mjs SinglePassDictationChecks BackgroundStructureChecks NamePipelineChecks ProviderSetupChecks ProviderFallbackChecks AutomaticProviderChecks TranslationChecks DictationTranslationChecks
```

Build-time checks validate keyboard layout and popup assets. The GitHub workflow runs host checks and builds an unsigned public APK.

Device fixtures are in `tests/device`. Use an isolated emulator: tests may reset app state and change the selected keyboard. Do not run them on a daily-use device. App and fixture must use the same signing identity.

Set `VOKIO_SIGNING_DIR` to a directory outside the repository containing `vokio.jks` and `password.txt`.

```sh
node scripts/build-device-fixture.mjs
adb install -r outputs/device/fixture.apk
adb shell am instrument -w de.vokio.fixture/.PublicSetupInstrumentation
```

Setup checks use synthetic credentials and do not measure live provider accuracy. Some other fixtures target the preview package; check their manifest entries before running them.

`RecorderStopInstrumentation` also verifies the active speech-recognition microphone profile in both PCM and AAC modes. Its provider responses are synthetic. Lexical formatting checks reject unsupported edits conservatively; they do not prove semantic equivalence or acoustic accuracy. When a formatting result is rejected, the original recognized text remains usable.

## Optional preview build

```sh
cd keyboard
./gradlew --no-daemon -PvokioTestBuild=true -PvokioTestRevision=1 :app:assembleRelease verifyComposeUiLinkage
```

This creates **Vokio Test**, package `de.denkfrequenz.vokio.preview`, with a version such as `1.0.0-test.1`. It can coexist with the public app and has separate Android data. Preview revision values range from 1 to 99.

## Public versioning

Public releases begin at `1.0.0` and advance independently from internal builds. Set `projectVersionName` in `keyboard/gradle.properties` for the public release. The Android `projectVersionCode` is a separate, strictly increasing update counter; never reset it when changing the displayed version. Version `1.0.0` uses code `76` so it updates earlier public installations without uninstalling them.

Without these options, the build produces `de.denkfrequenz.vokio`.

## Signing

The official certificate fingerprint is in `PUBLIC_SIGNING_SHA256.txt`. Signing keys are not in this repository. Sign your own builds with your own identity; those builds cannot update the official app in place.

`scripts/sign-apk.mjs` is intended for the official release process and checks the expected certificate fingerprint. Build scripts do not copy APKs into personal synchronization folders.
