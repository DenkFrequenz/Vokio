# Offline word prediction

German prediction uses one- and two-word contexts. Longer contexts are considered first; the previous word remains a fallback. Up to eight distinct suggestions can be shown and scrolled. Prefix completion searches beyond the four cached trie entries and ranks candidates using the same phrase context. Personal learning remains local and respects the existing editor privacy settings.

The German model contains 14890 bigram keys and 57793 trigram keys derived from 701970 deduplicated sentences. The English v1 model remains supported.

## Reproduce the German resource

Download the detailed German sentence export from https://downloads.tatoeba.org/exports/per_language/deu_sentences_detailed.tsv.bz2 and run Python 3:

```sh
python3 scripts/build-german-context.py deu_sentences_detailed.tsv.bz2 --holdout context-holdout.json
```

The release input SHA-256 is `4054bbd7415904acde96cce60e2377598c55c8dc9667baa153fb3f84f9f13930`. Tatoeba exports can change; the same input is required for an exact rebuild. The resource retains source, license and contributor attribution. No full sentences are bundled.

Complete sentences whose IDs are divisible by ten are excluded from training. The evaluation uses the first 10,000 eligible contexts from these held-out sentences. This is a fixed corpus comparison, not a population-wide typing accuracy estimate. The previous model may include some of these sentences, which favors the baseline.

In the recorded comparison, top-three next-word matches increased from 2,086 to 2,905 of 10,000. With up to eight suggestions, the new model matched 4,007; after two typed letters it matched 4,799 versus 3,242. Full reports are retained in release validation.

Run `node scripts/check-host.mjs` with JAVA_HOME and ANDROID_HOME set for deterministic correction, preservation, phrase prediction and dictation regressions. Real speech-provider and Android checks are separate. Synthetic speech does not establish accuracy on a particular phone microphone.
