# Vokio

An Android keyboard for offline typing, German voice dictation and translation using your own AI provider accounts.

**[Download the latest release](https://github.com/DenkFrequenz/Vokio/releases/latest)** · [Changelog](CHANGELOG.md) · [Privacy](PRIVACY.md) · [Build from source](BUILDING.md)

## Features

- Local word suggestions, autocorrection and swipe typing without an API key or internet connection. German next-word and prefix suggestions use phrase context and can be scrolled; see [prediction model](docs/prediction-model.md).
- German dictation with optional cleanup: contextual word corrections, spoken corrections, punctuation, paragraphs, lists and numeric formatting.
- A separate translation action with 31 target languages.
- Personal vocabulary for names and specialist terms, plus optional contextual public-name verification with sources.
- A compact toolbar with drag-and-drop ordering, selectable actions and custom labels.
- Keyboard colors, key shapes and sizing with a preview.
- Local dictation history and configurable clipboard tools.
- Primary and fallback provider accounts for voice recognition and text processing.

The current app interface is in German. Documentation and release notes are in English. Speech recognition and AI can make mistakes; review names, numbers and meaning before sending text.

## Install

The public release series starts at **1.0.0** and is versioned independently. Existing public installations can update in place; the Android package and signing certificate are unchanged.

Requires **Android 13 or later**. Download the signed APK from the release page and open it on your device. If Android asks, allow installation from the app used to open the APK.

The first-run assistant lets you connect an AI account or choose **KI später einrichten** to start with offline typing. Enable Vokio in Android, select it as your keyboard and finish setup. Later launches open the settings directly.

Dictation requires microphone permission and consent to provider data transmission. Notifications are optional. Tap the microphone for German dictation, or select a target language with the separate translation shortcut and speak German.

Small, similar sounding word corrections receive an independent context check before insertion. Ambiguous changes, invented additions and changes to quantities or negations are rejected. This check uses the configured text provider and does not upload the audio again. It cannot resolve words that remain ambiguous without the recording.

If optional cleanup fails or proposes an unsupported change, Vokio uses the recognized text instead, retaining independently verified name corrections. The original and recording remain available for review or retry. Insertion still requires the original text field; failed translations are kept for retry rather than replaced with German text.

## AI providers

There are two steps: recognize your voice, then clean up or translate the text. One OpenAI account can do both.

| Provider | Voice recognition | Text cleanup and translation |
| --- | --- | --- |
| OpenAI | Yes | Yes |
| Deepgram | Yes | No |
| Anthropic | No | Yes |
| OpenRouter | No | Yes |

For example, combine Deepgram for recognition with OpenRouter for text processing. Choose supported models available in your account. Fallback accounts receive data when the previous configured account fails. Provider API charges may apply; a ChatGPT subscription is not an API account.

The public app contains **no bundled API keys**. Its package ID is `de.denkfrequenz.vokio`, with separate data from other Vokio editions.

## Privacy and support

Typed input and local suggestions stay on the device. AI dictation sends audio and text to configured providers after you enable transmission. Optional contextual name and term checking is off by default and uses OpenAI. See [PRIVACY.md](PRIVACY.md).

[Report a problem](https://github.com/DenkFrequenz/Vokio/issues) with your Vokio version, Android version and reproduction steps. Do not include API keys, private dictations or credentials.

In the app, open **Einstellungen → Info & Kontakt → Fehler melden** to prepare a GitHub issue with the app and Android versions already filled in. The repository link is on the same page.

## Source and licenses

This repository contains the public application's source, build scripts and tests. Release source archives also build without Git; see [BUILDING.md](BUILDING.md).

Vokio builds on FlorisBoard and is distributed under [Apache-2.0](LICENSE), with separately licensed third-party resources. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). It is not an official product of FlorisBoard, CleverType, Typeless or Wispr Flow.
