package de.sascha.voice;

/** Completion depends on current grants, not on whether a settings screen was visited. */
final class SetupPolicy {
    static boolean readyForMode(boolean keyboardOnly,boolean credentials,boolean consent,boolean microphone,boolean input){return input&&(keyboardOnly||ready(credentials,consent,microphone,input));}
    static boolean ready(boolean credentials,boolean consent,boolean microphone,boolean input){return credentials&&consent&&microphone&&input;}
}
