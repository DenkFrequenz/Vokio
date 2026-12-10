package de.sascha.voice;
import android.content.Context;
public final class KeyboardPreferences {
    public static boolean autoCorrect(Context c){return c.getSharedPreferences("settings",0).getBoolean("keyboard_autocorrect",true);}
    public static boolean learning(Context c){return c.getSharedPreferences("settings",0).getBoolean("keyboard_learning",true);}
}
