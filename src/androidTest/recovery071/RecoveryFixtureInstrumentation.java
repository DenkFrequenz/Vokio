package de.sascha.voice;
import android.app.Instrumentation;import android.os.Bundle;import java.io.*;import java.util.concurrent.*;
/** Separate manager-signed APK only. No network, keys, grants, microphone or automatic UI action. */
public final class RecoveryFixtureInstrumentation extends Instrumentation {
 private Bundle args;
 private static final String NAME="recording-fixture071-only.m4a",TEXT="Synthetischer erhaltener Verlaufstext071.";
 @Override public void onCreate(Bundle arguments){super.onCreate(arguments);args=arguments;start();}
 @Override public void onStart(){Bundle result=new Bundle();try{
  if(args==null||!"071".equals(args.getString("synthetic_fixture")))throw new IllegalStateException();
  VoiceApp app=(VoiceApp)getTargetContext().getApplicationContext();String mode=args.getString("mode","check");File audio=new File(app.getCacheDir(),NAME);
  if("seed".equals(mode)){
   runOnMainSync(()->{if(app.busy()||app.hasRecovery()||audio.exists())throw new IllegalStateException();});
   try(FileOutputStream out=new FileOutputStream(audio)){out.write(new byte[]{0,0,0,0});out.flush();out.getFD().sync();}
   app.historyIo.submit(()->app.history.complete(HistoryStore.recordingId(NAME),TEXT,TEXT,true,1700000000071L)).get(15,TimeUnit.SECONDS);
   runOnMainSync(()->{if(!app.retainRecovery(audio))throw new IllegalStateException();app.historyChanged();app.message="Synthetische unterbrochene Aufnahme. Nur Verwerfen testen, nicht übertragen.";app.changed();});
  }
  boolean cleared="cleared".equals(args.getString("expected"));final boolean[] state={false};
  runOnMainSync(()->{String n=app.recovery.entry()==null?"":app.recovery.entry().name;
   state[0]=cleared?!app.hasRecovery()&&!audio.exists():NAME.equals(n)&&audio.exists();});
  if(!state[0])throw new IllegalStateException();
  boolean preserved=app.historyIo.submit(()->TEXT.equals(app.history.read(HistoryStore.recordingId(NAME)).effective())).get(15,TimeUnit.SECONDS);
  if(!preserved)throw new IllegalStateException();result.putString("fixture_status",cleared?"synthetic_recovery_cleared_history_preserved":"synthetic_recovery_retained_history_preserved");finish(-1,result);
 }catch(Exception error){result.putString("fixture_status","failed_no_sensitive_details");finish(0,result);}}
}
