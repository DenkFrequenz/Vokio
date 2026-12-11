package de.vokio.fixture;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import java.io.*;
import java.net.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;

/** Shipped recorder, real microphone, physical touch injection, controlled HTTPS/WebSocket responses. */
public final class RecorderStopInstrumentation extends Instrumentation {
    Object app; ClassLoader loader; int checks; final List<String> passed=new ArrayList<>();
    interface Action { void run() throws Exception; }
    void main(Action a){Throwable[] error={null};runOnMainSync(()->{try{a.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);}
    Class<?> type(String n)throws Exception{return loader.loadClass("de.sascha.voice."+n);}
    Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    Object call(Object o,String n,Class<?>[] sig,Object... args)throws Exception{Method m=o.getClass().getDeclaredMethod(n,sig);m.setAccessible(true);return m.invoke(o,args);}
    Object stat(String c,String n,Class<?>[] sig,Object... args)throws Exception{Method m=type(c).getDeclaredMethod(n,sig);m.setAccessible(true);return m.invoke(null,args);}
    void yes(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;passed.add(label);Bundle b=new Bundle();b.putString("check",label);sendStatus(1,b);}
    String shell(String cmd)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd));ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}
    void command(String op)throws Exception{shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op "+op);Thread.sleep(350);}
    AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){if(n==null)return null;if(label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription())||label.contentEquals(n.getText()==null?"":n.getText()))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo hit=find(n.getChild(i),label);if(hit!=null)return hit;}return null;}
    AccessibilityNodeInfo node(String label){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo n=find(w.getRoot(),label);if(n!=null)return n;}return null;}
    void tap(String label)throws Exception{
        long end=SystemClock.uptimeMillis()+10000;AccessibilityNodeInfo n=null;
        while(n==null&&SystemClock.uptimeMillis()<end){n=node(label);if(n==null)Thread.sleep(100);}
        if(n==null)throw new AssertionError("Missing button "+label);
        android.graphics.Rect r=new android.graphics.Rect();n.getBoundsInScreen(r);long now=SystemClock.uptimeMillis();
        MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,r.centerX(),r.centerY(),0),up=MotionEvent.obtain(now,now+65,MotionEvent.ACTION_UP,r.centerX(),r.centerY(),0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try{getUiAutomation().injectInputEvent(down,true);getUiAutomation().injectInputEvent(up,true);}finally{down.recycle();up.recycle();}
    }
    String phase()throws Exception{String[] p={""};main(()->p[0]=(String)field(app,"phase"));return p[0];}
    void await(String value)throws Exception{long end=SystemClock.uptimeMillis()+18000;while(SystemClock.uptimeMillis()<end){if(value.equals(phase()))return;Thread.sleep(50);}throw new AssertionError("Expected "+value+"; actual "+phase());}
    String text(String name){AccessibilityNodeInfo n=node(name);return n==null?"<missing>":String.valueOf(n.getText());}
    void shot(String name)throws Exception{File dir=getTargetContext().getExternalFilesDir("stop-tests");dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}}
    void startRecording(boolean pcm)throws Exception{
        getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("background_audio",pcm).commit();
        command("reset");tap("Diktieren");await("recording");Thread.sleep(pcm?1900:1100);
        Field active=type("RecordingService").getDeclaredField("active");active.setAccessible(true);
        Object service=active.get(null);
        android.media.AudioRecordingConfiguration config;
        if(pcm)config=(android.media.AudioRecordingConfiguration)call(field(service,"pcm"),"configuration",new Class<?>[]{});
        else config=((android.media.MediaRecorder)field(service,"recorder")).getActiveRecordingConfiguration();
        yes(config!=null&&config.getClientAudioSource()==android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION,
            "speech-recognition capture profile active: "+(pcm?"PCM":"AAC"));
    }
    void assertFinished(String label,boolean inserted)throws Exception{
        await("idle");Thread.sleep(350);
        yes(!(Boolean)stat("RecordingService","hasOwner",new Class<?>[]{}),label+": service released");
        yes(!(Boolean)stat("RecordingService","microphoneOwned",new Class<?>[]{}),label+": microphone released");
        yes((inserted?"Before Das ist ein Test.":"Before ").equals(text("fixture-first")),label+": correct single editor result");
    }
    void delayedStop(boolean pcm,boolean cancel)throws Exception{
        startRecording(pcm);CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        try{
            stat("BoundedWork","microphone",new Class<?>[]{Runnable.class},(Runnable)()->{entered.countDown();try{release.await(10,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
            yes(entered.await(2,TimeUnit.SECONDS),"controlled native stop delay entered");
            tap("Diktat beenden");yes(phase().equals("stopping"),"first send touch acknowledged while native stop delayed");
            yes(node("Aufnahme wird beendet")!=null&&node("Diktat beenden")==null,"no dead send button during stop");
            main(()->{for(int i=0;i<30;i++)call(app,"command",new Class<?>[]{String.class},"STOP");});
            if(pcm){Field f=type("RecordingService").getDeclaredField("active");f.setAccessible(true);Object capture=field(f.get(null),"pcm");Thread reader=(Thread)field(capture,"reader");reader.join(1000);yes(!reader.isAlive(),"PCM reader ends before delayed native stop");}
            shot(cancel?"stop-cancel":"stop-pending");
            if(cancel){tap("Diktat abbrechen");yes(phase().equals("closing"),"cancel remains responsive during native stop delay");}
        }finally{release.countDown();}
        assertFinished("delayed stop pcm="+pcm+" cancel="+cancel,!cancel);
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle result=new Bundle();Map<String,?> saved=null;Object vault=null,oldFactory=null;String oldProviders=null,oldIme="";CountDownLatch unblockMeter=new CountDownLatch(1);
        try{
            URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new KeyboardInstrumentation.Fake(u);}}:null);
            app=getTargetContext().getApplicationContext();loader=getTargetContext().getClassLoader();
            KeyboardInstrumentation.AccessibilityServiceInfoCompat.configure(getUiAutomation());Thread.sleep(700);
            vault=field(app,"vault");oldProviders=(String)call(vault,"get",new Class<?>[]{String.class},"providers");
            SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);saved=prefs.getAll();
            String ep="{\"provider\":\"OPENAI\",\"key\":\"synthetic-no-network\",\"base\":\"\",\"model\":\"gpt-transcribe\"}";
            Object v=vault;main(()->call(v,"put",new Class<?>[]{String.class,String.class},"providers","{\"version\":1,\"speech\":"+ep+",\"format\":"+ep.replace("gpt-transcribe","gpt-4.1-mini")+"}"));
            prefs.edit().putBoolean("setup_complete",true).putBoolean("cloud_consent",true).putBoolean("cleanup",true).putBoolean("name_lookup",false).putString("setup_input_mode","keyboard").putString("dictation_output_language","Deutsch").commit();
            Field f=type("RealtimeTransport").getDeclaredField("factory");f.setAccessible(true);oldFactory=f.get(null);Class<?> factory=type("RealtimeTransport$Factory"),wire=type("RealtimeSession$Wire");
            f.set(null,java.lang.reflect.Proxy.newProxyInstance(loader,new Class<?>[]{factory},(p,m,a)->{KeyboardInstrumentation.FakeSocket socket=new KeyboardInstrumentation.FakeSocket(a[0]);call(a[0],"attach",new Class<?>[]{wire},java.lang.reflect.Proxy.newProxyInstance(loader,new Class<?>[]{wire},socket));call(a[0],"opened",new Class<?>[]{});return null;}));
            oldIme=shell("settings get secure default_input_method").trim();String id=getTargetContext().getPackageName()+"/de.sascha.voice.SparkyInputMethodService";
            shell("ime enable "+id);shell("ime set "+id);shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(1800);
            // Block optional hardware status for the complete run. The real microphone and send must still work.
            CountDownLatch meterEntered=new CountDownLatch(1);yes((Boolean)stat("BoundedWork","recorderStatus",new Class<?>[]{Runnable.class},(Runnable)()->{meterEntered.countDown();try{unblockMeter.await(300,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}}),"blocked status query installed");
            yes(meterEntered.await(2,TimeUnit.SECONDS),"status query actually blocked");
            for(boolean pcm:new boolean[]{false,true}){
                for(int round=0;round<3;round++){startRecording(pcm);tap("Diktat beenden");assertFinished("repeat "+round+" pcm="+pcm,true);}
                delayedStop(pcm,false);delayedStop(pcm,true);
                startRecording(pcm);command("hide");command("reopen");tap("Diktat beenden");assertFinished("hide/reopen pcm="+pcm,true);
                startRecording(pcm);command("other");tap("Diktat beenden");await("idle");yes(text("fixture-first").equals("Before ")&&text("fixture-second").equals("Other "),"field switch cannot insert into wrong field");
                startRecording(pcm);tap("Diktat abbrechen");assertFinished("normal cancel pcm="+pcm,false);
            }
            shot("ready-after-repeated-recordings");result.putString("status","passed");
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());try{shot("failure");}catch(Exception ignored){}}
        finally{
            unblockMeter.countDown();
            try{if(app!=null)main(()->call(app,"command",new Class<?>[]{String.class},"CANCEL"));if(vault!=null&&oldProviders!=null)call(vault,"put",new Class<?>[]{String.class,String.class},"providers",oldProviders);if(oldFactory!=null){Field f=type("RealtimeTransport").getDeclaredField("factory");f.setAccessible(true);f.set(null,oldFactory);}if(saved!=null){SharedPreferences.Editor edit=getTargetContext().getSharedPreferences("settings",0).edit().clear();for(Map.Entry<String,?> e:saved.entrySet()){Object x=e.getValue();if(x instanceof Boolean)edit.putBoolean(e.getKey(),(Boolean)x);else if(x instanceof Integer)edit.putInt(e.getKey(),(Integer)x);else if(x instanceof Long)edit.putLong(e.getKey(),(Long)x);else if(x instanceof String)edit.putString(e.getKey(),(String)x);else if(x instanceof Float)edit.putFloat(e.getKey(),(Float)x);else if(x instanceof Set)edit.putStringSet(e.getKey(),(Set<String>)x);}edit.commit();}if(!oldIme.isEmpty()&&!oldIme.equals("null"))shell("ime set "+oldIme);}catch(Exception e){result.putString("cleanup","failed");}
        }
        result.putInt("checks",checks);result.putString("passed_checks",String.join("; ",passed));finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
