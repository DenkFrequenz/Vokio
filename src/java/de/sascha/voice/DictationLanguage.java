package de.sascha.voice;

import android.content.Context;

/** Output choice persists across keyboard recreation; each recording captures its own value. */
final class DictationLanguage {
    static String selected(Context context) {
        String value=VoiceApp.from(context).prefs().getString("dictation_output_language","Deutsch");
        return TranslationPolicy.allowed(value)?value:"Deutsch";
    }
    static String translationTarget(Context context) {
        String value=VoiceApp.from(context).prefs().getString("translation_target","Englisch");
        return TranslationPolicy.allowed(value)&&!"Deutsch".equals(value)?value:"Englisch";
    }
    static void saveTranslationTarget(Context context,String language) {
        if(TranslationPolicy.allowed(language)&&!"Deutsch".equals(language))
            VoiceApp.from(context).prefs().edit().putString("translation_target",language).apply();
    }
    static void select(Context context,String language) {
        VoiceApp app=VoiceApp.from(context);
        if(app.busy()||!TranslationPolicy.allowed(language))return;
        app.prefs().edit().putString("dictation_output_language",language).apply();app.changed();
    }
}
