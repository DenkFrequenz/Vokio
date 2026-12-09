package de.sascha.voice;

import android.app.Instrumentation;
import android.os.Bundle;
import java.util.concurrent.TimeUnit;

/** Separate signed test APK ONLY. Run on Manager's synthetic test installation, never personal data. */
public final class HistoryFixtureInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            VoiceApp app=(VoiceApp)getTargetContext().getApplicationContext();
            app.historyIo.submit(()->{
                if(!app.historyReady)throw new IllegalStateException();
                String a=HistoryStore.recordingId("recording-fixture039-a.m4a"),b=HistoryStore.recordingId("recording-fixture039-b.m4a"),c=HistoryStore.recordingId("recording-fixture039-c.m4a");
                app.history.raw(a,"Synthetischer Verlaufstest: drei Äpfel.",1700000000000L);
                app.history.complete(a,"Synthetischer Verlaufstest: drei Äpfel.","Synthetischer Verlaufstest: drei Äpfel.",true,1700000000000L);
                app.history.raw(b,"Synthetischer Verlaufstest: drei Äpfel.",1700000001000L);
                app.history.complete(b,"Synthetischer Verlaufstest: drei Äpfel.","Synthetischer Verlaufstest: drei Äpfel.",false,1700000001000L);
                app.history.raw(c,"Synthetischer Rohtext vor Abbruch.",1700000002000L);app.history.interrupted(c);
                if(app.history.read(a).id.equals(app.history.read(b).id))throw new IllegalStateException();app.historyChanged();
            }).get(30,TimeUnit.SECONDS);
            result.putString("fixture_status","three_synthetic_entries_written_no_network_no_clipboard");finish(-1,result);
        }catch(Exception failure){result.putString("fixture_status","failed_no_sensitive_details");finish(0,result);}
    }
}
