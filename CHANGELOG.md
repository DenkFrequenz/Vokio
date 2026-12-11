# Changelog

## 1.0.7 — 2026-12-11

- Improve offline German next-word prediction with two-word phrase context and an expanded, attributed corpus. Offer up to eight contextual and personal suggestions.
- Expand prefix completion beyond the four cached candidates; use sentence context to rank completions and handle two typing slips in more medium-length words. Preserve known colloquial forms.
- Remove contextually redundant dictation fillers such as hm, ja and ne through independent semantic review, while preserving meaningful answers, negations and quoted words.
- Permit several small, independently reviewed recognition repairs in longer dictations without reverting the entire text prematurely.
- Drain queued microphone samples when stopping PCM recording so buffered final speech is retained.

## 1.0.6 — 2026-12-11

- Allow independently reviewed repairs of misrecognized or merged word groups, including formal greetings. Previously the name-matching threshold could reject a correct repair before review and restore the erroneous transcript.
- Give recognition and text processing explicit context for messages, letters and greetings.
- Preserve the independent review, personal vocabulary, quantities, negations and cancellation checks.

## 1.0.5 — 2026-12-11

- Stop held-key timers at the Android touch boundary, on cancellation, when the keyboard hides and when its view detaches.
- Cancel an old held key before a new touch sequence starts. Preserve ordinary single-tap deletion and intentional held-key repetition.
- Stop deletion when an emoji, clipboard or shortcut control leaves the composition while pressed.
- Retain the contextual dictation corrections introduced in the previous source revision.

## 1.0.4 — 2026-12-11

- Allow small, contextually justified speech recognition corrections instead of forbidding every word replacement.
- Independently review proposed word corrections before insertion. Keep quantities, negations, personal vocabulary and the original transcript protected.
- Retain the original when a correction is ambiguous, unsupported, interrupted or unavailable. No additional audio upload is required.

## 1.0.3 — 2026-12-11

- Reject unsupported word additions and substitutions even in short dictations. Preserve unrelated sentences and personal vocabulary when resolving a spoken self-correction.
- Keep ordinary grammar changes, compound-word spelling, lists and independently verified names; rejected formatting still falls back to the recognized text for normal insertion.
- Use Android's speech-recognition microphone profile for both live PCM and file recordings.
- Add regression coverage for invented phrases, changed numbers, negations, meanings and scoped self-corrections.

## 1.0.2 — 2026-12-10

- Keep recorder level and configuration queries off the keyboard UI thread and separate from microphone stop/cleanup work. A delayed status query no longer blocks the send or cancel controls.
- Acknowledge Send immediately with a stopping state. Repeated taps do not queue another stop, and cancellation remains available.
- Use nonblocking PCM reads and stop the reader before native microphone teardown, including when teardown is delayed.
- Add delayed-worker and repeated recording regression checks for both audio modes, cancellation and editor changes.

## 1.0.1 — 2026-12-10

- Fix dictations being withheld when optional formatting is rejected, incomplete or unavailable. The recognized text now follows normal insertion, with any independently verified name spellings preserved.
- Keep rejected rewrites out of the editor. Preserve the original transcript and retain the recording for an optional retry without marking a usable dictation as failed.
- Keep the existing protections for changed text fields, cancellation, duplicate insertion and failed translations. A failed translation never inserts German text in place of the requested language.
- Add regression coverage for short greetings, formatting failures and guarded delivery into an Android editor.

## 1.0.0 — 2026-12-10

First release in Vokio's independent public version series. Existing public installations can update without uninstalling; the package and signing certificate are unchanged and the Android update counter has increased.

### Dictation and names

- Analyze the full dictation context for possible public names and specialist terms before verifying short candidates with OpenAI web search. This includes joined or split person names.
- Require a source returned by the search and a close spelling or pronunciation match. Preserve ambiguous names and explicit personal vocabulary.
- Carry verified spellings into text cleanup and translation, with a guard against later replacement. Keep the original transcript in history.
- Show the last name-check result, including unavailable or inconclusive checks, in **Namen & Begriffe prüfen**. The optional public feature remains off by default and requires OpenAI as the text provider.

### Suggestions and recording

- Distribute suggestions across three equal-width slots with centered, larger labels and clear separators. Scrollable mode keeps additional matches available.
- Stop showing generic corpus words in empty text fields. Contextual next-word suggestions remain available after typing.
- Suggest matching emojis alongside the typed word by default, without requiring a colon. Prefer the keyboard language and avoid substring-only matches.
- Keep a fixed gap between recording duration and the finish button, including longer recording times.

### Support

- Added **Info & Kontakt** in public app settings with direct links to the Vokio repository and GitHub bug reports.
- Bug reports open an English form with the app and Android versions filled in. Users review and submit their own report; no dictations or credentials are attached.
- Updated the GitHub build workflow to use the current Android platform tools package.


### Features

- First-run assistant with optional AI setup. Start typing offline and add your accounts later.
- OpenAI, Anthropic, Deepgram and OpenRouter, with explanations of voice recognition and text processing.
- Primary and fallback accounts, editable model choices and personal vocabulary.
- German dictation, optional text cleanup and translation into 31 target languages.
- Compact toolbar with drag-and-drop ordering and custom labels.
- Keyboard colors, key shapes, sizing, local history and clipboard settings.

### Fixes

- Improved local autocorrection for fast typing, including multiple errors per word and neighboring keys across rows.
- Suggestions and correction at word boundaries use the same search. Ambiguous corrections are handled more conservatively.
- Restored missing layouts, including the second symbol page. Builds validate all bundled layouts and character popups.
- Removed internal diagnostic overlays from release builds.
- Stabilized repeated opening of the overflow menu.
- Fixed setup completion: missing prerequisites are shown instead of repeatedly returning to the previous step.
- Activation controls reflect the keyboard's current Android state.

### Distribution

- Separate public package and signing identity; no bundled private credentials.
- English documentation, build instructions, privacy information and release notes.
- Signed APK, buildable source and SHA-256 checksums.
