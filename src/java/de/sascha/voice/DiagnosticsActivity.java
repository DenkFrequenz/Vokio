package de.sascha.voice;

import dev.patrickgold.florisboard.R;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/**
 * Shows why the keyboard process ended and lets the user pass that record on. It reads; what it changes is the
 * time the report was last opened (for the hint on the dictation page) and, through CrashUtility, the removal of
 * crash traces beyond the newest five. Opening, rotating and reopening show the same traces.
 */
public final class DiagnosticsActivity extends Activity {
    static final String SEEN="diagnostics_seen";
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        SetupUi ui=new SetupUi(this);getWindow().setDecorFitsSystemWindows(false);getWindow().setNavigationBarContrastEnforced(false);
        LinearLayout root=ui.column();root.setBackgroundColor(ui.background);
        root.setOnApplyWindowInsetsListener((v,insets)->{Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});
        TextView brand=ui.brand();brand.setPadding(ui.dp(20),ui.dp(32),ui.dp(26),ui.dp(18));brand.setMinimumHeight(ui.dp(88));root.addView(brand,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout frame=new FrameLayout(this){@Override protected void onMeasure(int w,int h){super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(w),ui.dp(700)),MeasureSpec.EXACTLY),h);}};
        frame.setLayoutParams(new ScrollView.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));scroll.addView(frame);
        LinearLayout body=ui.column();body.setPadding(ui.dp(26),ui.dp(10),ui.dp(26),ui.dp(30));frame.addView(body,new FrameLayout.LayoutParams(-1,-2));

        TextView kicker=ui.text("DIAGNOSE",11,SparkyDesign.AMBER,true);kicker.setLetterSpacing(.2f);body.addView(kicker);ui.gap(body,12);
        TextView heading=ui.text("Diagnosebericht",getResources().getConfiguration().screenWidthDp<380?30:34,ui.ink,false);heading.setLetterSpacing(-.034f);heading.setAccessibilityHeading(true);body.addView(heading);ui.gap(body,14);

        List<DiagnosticsReport.Exit> exits=DiagnosticsSource.exits(this,16);
        DiagnosticsReport.Exit crash=DiagnosticsReport.latest(exits,0,false),stop=DiagnosticsReport.latest(exits,0,true);
        String summary=DiagnosticsReport.summary(crash,stop,ImeSetup.state(this)==ImeSetup.State.SELECTED);
        TextView lead=ui.text(summary,15,ui.ink,false);lead.setLineHeight(Math.round(lead.getTextSize()*1.5f));lead.setId(R.id.diagnostics_summary);body.addView(lead);ui.gap(body,10);
        TextView note=ui.text("Der Bericht nennt, wann und warum die Tastatur beendet wurde. Vokio liest dafür keine getippten oder diktierten Texte und keine Zugangsdaten aus. Fehlermeldungen stammen von Android und der App; Zitate, Adressen und lange Zeichenfolgen darin sind unkenntlich gemacht. Sieh den Bericht vor dem Teilen trotzdem kurz durch.",13,ui.muted,false);
        note.setLineHeight(Math.round(note.getTextSize()*1.6f));body.addView(note);ui.gap(body,18);

        final String report=DiagnosticsSource.collect(this);
        ui.addAction(body,ui.action("Bericht teilen",R.id.diagnostics_share,true,()->{
            try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,"Vokio-Diagnosebericht").putExtra(Intent.EXTRA_TEXT,report),"Bericht teilen"));}
            catch(RuntimeException unavailable){Toast.makeText(this,"Teilen ist auf diesem Gerät nicht möglich. Bitte den Bericht kopieren.",Toast.LENGTH_LONG).show();}
        }));
        ui.addAction(body,ui.action("Bericht kopieren",R.id.diagnostics_copy,false,()->{
            try{getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Vokio-Diagnosebericht",report));Toast.makeText(this,"Bericht kopiert.",Toast.LENGTH_SHORT).show();}
            catch(RuntimeException unavailable){Toast.makeText(this,"Kopieren nicht möglich.",Toast.LENGTH_SHORT).show();}
        }));
        ui.gap(body,22);
        TextView text=ui.text(report,12,ui.ink,false);text.setTypeface(Typeface.MONOSPACE);text.setTextIsSelectable(true);text.setLineHeight(Math.round(text.getTextSize()*1.45f));
        text.setPadding(ui.dp(14),ui.dp(14),ui.dp(14),ui.dp(14));text.setBackground(ui.shape(SparkyDesign.SURFACE,7,0));text.setId(R.id.diagnostics_report);body.addView(text,new LinearLayout.LayoutParams(-1,-2));
        ui.gap(body,18);
        ui.addAction(body,ui.action("Schließen",R.id.diagnostics_close,false,this::finish));
        setContentView(root);
        // The hint on the dictation page refers to ends newer than the last look at this report.
        VoiceApp.from(this).prefs().edit().putLong(SEEN,System.currentTimeMillis()).apply();
    }
}
