package de.sascha.voice;
/** Speech-oriented AAC configuration; runtime codec quality and actual file sizes require measurement. */
final class SpeechEncoding {
    // Both recording paths use Android's speech-recognition capture profile.
    static final int AUDIO_SOURCE=android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION;
    static final int CHANNELS=1, SAMPLE_RATE=24000, BIT_RATE=48000;
}
