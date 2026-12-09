package de.sascha.voice;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;

/** Permission recovery from an explicit keyboard tap. Never records or retains an editor target. */
public final class MicrophonePermissionActivity extends Activity {
    private VoiceApp app;
    private boolean requested;
    private static final String ASKED="keyboard_microphone_requested";
    @Override public void onCreate(Bundle state){
        super.onCreate(state);app=VoiceApp.from(this);requested=state!=null&&state.getBoolean("requested");
        setTitle("Mikrofon für Vokio");show();
        if(state==null&&!granted()&&(!app.prefs().getBoolean(ASKED,false)||shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)))getWindow().getDecorView().post(this::request);
    }
    private boolean granted(){return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
    private void request(){requested=true;app.prefs().edit().putBoolean(ASKED,true).apply();requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},10);}
    private void show(){
        SetupUi ui=new SetupUi(this);LinearLayout body=ui.column();body.setPadding(ui.dp(24),ui.dp(20),ui.dp(24),ui.dp(20));body.setBackgroundColor(ui.background);
        body.addView(ui.text("Deine Stimme. Deine Freigabe.",22,ui.ink,true));ui.gap(body,12);
        body.addView(ui.text("Vokio braucht das Mikrofon nur zum Diktieren. Tippen funktioniert auch ohne Freigabe. Nach dem Erlauben kehrst du zur Tastatur zurück und startest dein Diktat selbst.",15,ui.muted,false));
        boolean settings=app.prefs().getBoolean(ASKED,false)&&!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
        ui.addAction(body,ui.action(settings?"App-Einstellungen öffnen":"Mikrofon erlauben",android.view.View.NO_ID,true,()->{
            if(settings)startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));else request();
        }));
        ui.addAction(body,ui.action("Zur Tastatur",android.view.View.NO_ID,false,this::finishAndRemoveTask));setContentView(body);
    }
    @Override protected void onResume(){super.onResume();if(granted()){app.message="Mikrofon freigegeben. Zum Diktieren erneut tippen.";app.startStatus=new StartStatus(StartStatus.Code.NONE,null);app.changed();finishAndRemoveTask();}else if(requested)show();}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(granted()){app.message="Mikrofon freigegeben. Zum Diktieren erneut tippen.";app.startStatus=new StartStatus(StartStatus.Code.NONE,null);app.changed();finishAndRemoveTask();}else{app.reportStart(StartStatus.Code.MIC_PERMISSION,null);show();}}
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean("requested",requested);super.onSaveInstanceState(state);}
}
