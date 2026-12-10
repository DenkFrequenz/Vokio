# Privacy and data processing

Typed input, local suggestions, autocorrection and swipe gestures are processed on the device. Vokio contains no advertising or analytics/tracking SDKs.

API credentials and dictation history are stored encrypted on the device. Android application backup is disabled. Accounts and history can be removed in the app. Clipboard history and local suggestions have their own settings.

## When AI is enabled

After you enable transmission, dictations you start use the providers you configure:

- **Voice recognition** receives recorded audio. With transmission during recording enabled, data may be sent while you speak. Canceling stops further transmission but cannot recall data already sent.
- **Text cleanup and translation** receive recognized text or text explicitly selected for processing. Your personal vocabulary is included as recognition guidance.
- **Fallback accounts** may receive the same data if the previous provider fails.
- **Model discovery** sends your API credential to the chosen provider to load available models. It does not send a dictation.
- **Optional product-name lookup** uses OpenAI web search for short product terms. It is disabled by default.

OpenAI supports both voice recognition and text processing. Deepgram handles recognition; Anthropic and OpenRouter handle text processing. OpenRouter processing also depends on the selected model and routed provider.

Provider terms, retention policies and API charges apply. Vokio does not operate a relay server for these features. The public release contains no shared API credentials.

## Without AI

You can complete setup without an AI account. Offline typing does not require microphone permission or consent to cloud processing. You can add AI later through settings.

Do not post API credentials or private dictations in public bug reports.
