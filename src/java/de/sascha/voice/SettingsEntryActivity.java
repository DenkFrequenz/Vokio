package de.sascha.voice;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Android's IME settings entry opens the same settings root as the app and keyboard. */
public final class SettingsEntryActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        startActivity(new Intent(this,MainActivity.class).putExtra("sparky_page","settings")
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
