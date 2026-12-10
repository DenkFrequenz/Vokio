package de.vokio.fixture;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Share target of the device runs: receives a shared plain text (the keyboard's diagnostics report), shows it and
 * stores exactly what arrived, so a run can compare the text that was really sent with the text on the page.
 */
public final class ShareSinkActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent intent = getIntent();
        CharSequence received = intent == null ? null : intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String text = received == null ? "" : received.toString();
        TextView view = new TextView(this); view.setText(text); view.setContentDescription("share-sink"); view.setTextIsSelectable(false);
        ScrollView scroll = new ScrollView(this); scroll.addView(view); setContentView(scroll);
        setTitle("share-sink-received");
        try {
            File dir = getExternalFilesDir("share"); dir.mkdirs();
            try (OutputStream out = new FileOutputStream(new File(dir, "received-" + System.currentTimeMillis() + ".txt"))) { out.write(text.getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception unavailable) { view.setContentDescription("share-sink-unsaved"); }
    }
}
