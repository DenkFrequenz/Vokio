package de.vokio.fixture;
import android.app.*;import android.os.*;import android.content.*;import android.inputmethodservice.InputMethodService;import android.view.accessibility.*;import java.io.*;import java.net.*;import java.lang.reflect.*;import java.util.*;import java.util.function.Consumer;
/** Test APK only. Real provider, production RecordingService/HTTPS/pipeline/IME and controlled synthetic AAC.
 * Secrets arrive once through adb-reversed loopback socket, remain in memory, never in reports.
 * Measurement starts at real Stop after controlled reference PCM was paced into the production session/native OkHttp during recording. Real microphone is stopped before controlled feed; no physical microphone quality claim. Does not claim real phone microphone/network timing. */
public final class LiveDictationInstrumentation extends Instrumentation {
 Object app;Class<?> imeClass;int checks;List<String> passed=new ArrayList<>();boolean baseline;
    interface Action {void run() throws Exception;}
    void main(Action task){final Throwable[] error={null};runOnMainSync(()->{try{task.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object call(Object o,String name,Class<?>[] types,Object... args)throws Exception{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(o,args);}
    Object ime()throws Exception{Field f=imeClass.getDeclaredField("instance");f.setAccessible(true);return f.get(null);}
    void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;passed.add(name);Bundle progress=new Bundle();progress.putString("check",name);sendStatus(1,progress);}
    void shell(String cmd)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd))){byte[] b=new byte[4096];while(in.read(b)!=-1){}}}
    void command(String op)throws Exception{shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op "+op);Thread.sleep(600);}
    AccessibilityNodeInfo find(AccessibilityNodeInfo root,String label){if(root==null)return null;if(label.contentEquals(root.getContentDescription()==null?"":root.getContentDescription())||label.contentEquals(root.getText()==null?"":root.getText()))return root;for(int i=0;i<root.getChildCount();i++){AccessibilityNodeInfo n=find(root.getChild(i),label);if(n!=null)return n;}return null;}
    AccessibilityNodeInfo node(String label){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo n=find(w.getRoot(),label);if(n!=null)return n;}return null;}
    void tap(String label)throws Exception{long end=SystemClock.uptimeMillis()+12000;while(SystemClock.uptimeMillis()<end){AccessibilityNodeInfo n=node(label);while(n!=null){if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;n=n.getParent();}Thread.sleep(100);}throw new AssertionError("Button missing: "+label);}
    String text(String label){AccessibilityNodeInfo n=node(label);return n==null?"<missing>":String.valueOf(n.getText());}
    String phase()throws Exception{return String.valueOf(field(app,"phase"));}
    void awaitPhase(String value)throws Exception{long end=SystemClock.uptimeMillis()+25000;while(SystemClock.uptimeMillis()<end){if(value.equals(phase()))return;Thread.sleep(100);}throw new AssertionError("Phase "+value+" not reached; actual="+phase());}
    void waitEditor()throws Exception{final int[] stalePolls={0};long end=SystemClock.uptimeMillis()+25000;int polls=0;while(SystemClock.uptimeMillis()<end){if(++polls%20==0)shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op reopen");final boolean[] ready={false};main(()->{Object i=ime();ready[0]=i!=null&&((InputMethodService)i).getCurrentInputConnection()!=null&&((InputMethodService)i).getCurrentInputEditorInfo()!=null&&"de.vokio.fixture".equals(((InputMethodService)i).getCurrentInputEditorInfo().packageName);
            // Precondition, not product behaviour: after the fixture's restartInput+setText Android can leave the keyboard with a
            // cancelled input session (no reads, no cursor updates, writes dropped). Start every case from a session that answers; each recovery is logged.
            if(ready[0]&&!((InputMethodService)i).getCurrentInputConnection().requestCursorUpdates(android.view.inputmethod.InputConnection.CURSOR_UPDATE_MONITOR)){ready[0]=false;stalePolls[0]++;}else stalePolls[0]=0;});
            if(stalePolls[0]>0&&stalePolls[0]%8==0){android.util.Log.i("SparkyTiming","FIXTURE_STALE_SESSION_RESET");shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op reset");}if(ready[0]&&node("Diktieren")!=null)return;Thread.sleep(100);}final String[] state={""};main(()->{InputMethodService i=(InputMethodService)ime();state[0]=i==null?"no instance":"shown="+i.isInputViewShown()+",editor="+(i.getCurrentInputEditorInfo()==null?"none":i.getCurrentInputEditorInfo().packageName)+",connection="+(i.getCurrentInputConnection()!=null);});throw new AssertionError("IME not ready: "+state[0]+",button="+(node("Diktieren")!=null));}

 Class<?> type(String n)throws Exception{return Class.forName("de.sascha.voice."+n,true,app.getClass().getClassLoader());}
 Object make(String n)throws Exception{Constructor<?> c=type(n).getDeclaredConstructor();c.setAccessible(true);return c.newInstance();}
 Object staticCall(String cl,String method,Class<?>[] types,Object... args)throws Exception{Method m=type(cl).getDeclaredMethod(method,types);m.setAccessible(true);return m.invoke(null,args);}
 public void onCreate(Bundle b){super.onCreate(b);baseline="true".equals(b.getString("baseline"));start();}
 public void onStart(){Bundle out=new Bundle();Object vault=null;boolean seeded=false;try{
  KeyboardInstrumentation.AccessibilityServiceInfoCompat.configure(getUiAutomation());app=getTargetContext().getApplicationContext();imeClass=type("SparkyInputMethodService");
  String payload;try(Socket socket=new Socket("127.0.0.1",18763)){socket.setSoTimeout(10000);payload=new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8")).readLine();}
  org.json.JSONObject data=new org.json.JSONObject(payload);payload=null;byte[] audioBytes=android.util.Base64.decode(data.getString("aac"),0);
  final Object[] v={null};main(()->v[0]=field(app,"vault"));vault=v[0];final Object configVault=vault;
  check(!(Boolean)call(vault,"hasProviderConfig",new Class<?>[]{}),"isolated live test has no existing credentials");
  getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("setup_complete",true).putBoolean("cloud_consent",true).putBoolean("background_audio",false).putBoolean("cleanup",true).putString("dictation_output_language","Deutsch").commit();
  shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
  shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(1800);waitEditor();org.json.JSONArray results=new org.json.JSONArray();
  for(String provider:new String[]{"openai","deepgram"})for(int repeat=0;repeat<5;repeat++){
   if(baseline&&provider.equals("deepgram"))continue;
   getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("background_audio",true).commit();
   final String config=data.getJSONObject(provider).toString();main(()->call(configVault,"put",new Class<?>[]{String.class,String.class},"providers",config));seeded=true;
   command("reset");waitEditor();command("seed-clipboard");tap("Diktieren");awaitPhase("recording");Thread.sleep(800);
   Field active=type("RecordingService").getDeclaredField("active");active.setAccessible(true);Object service=active.get(null);check(service!=null,"real recording service owns capture");
   // Test APK only: close the real microphone reader, then feed controlled reference PCM
   // through the unchanged production session and native OkHttp transport at real-time pace.
   Object pcm=field(service,"pcm");check(pcm!=null,"native PCM live capture selected");
   check((Boolean)call(pcm,"stop",new Class<?>[]{}),"real microphone reader closed before synthetic feed");
   long readyUntil=SystemClock.elapsedRealtime()+20000;Object live=null;
   while(live==null&&SystemClock.elapsedRealtime()<readyUntil){live=field(service,"realtime");if(live==null)Thread.sleep(30);}
   check(live!=null,"production realtime session connected to capture");
   Method append=null;for(Method m:live.getClass().getDeclaredMethods())if(m.getName().equals("append")){append=m;break;}
   if(append==null)throw new NoSuchMethodException("RealtimeSession.append");append.setAccessible(true);
   byte[] reference=android.util.Base64.decode(data.getString("pcm"),0);long feedStart=SystemClock.elapsedRealtime();
   for(int offset=0;offset<reference.length;offset+=9600){int n=Math.min(9600,reference.length-offset);byte[] chunk=Arrays.copyOfRange(reference,offset,offset+n);
    // R8 may reorder unexported parameters; inspect the actual signature, never weaken app checks.
    if(append.getParameterTypes()[0]==int.class)append.invoke(live,n,chunk);else append.invoke(live,chunk,n);
    long delay=(offset+n)/48-(SystemClock.elapsedRealtime()-feedStart);if(delay>0)Thread.sleep(delay);
   }
   File audio=(File)field(service,"audio");try(FileOutputStream f=new FileOutputStream(audio)){f.write(android.util.Base64.decode(data.getString("wav"),0));f.getFD().sync();}
   long stop=SystemClock.elapsedRealtime();tap("Diktat beenden");long supplied=stop;
   long firstDeadline=SystemClock.elapsedRealtime()+25000;String firstText=text("fixture-first");
   while((firstText.equals("Before ")||firstText.equals("<missing>"))&&SystemClock.elapsedRealtime()<firstDeadline){Thread.sleep(20);firstText=text("fixture-first");}
   long firstInserted=SystemClock.elapsedRealtime();
   check(!firstText.equals("Before ")&&!firstText.equals("<missing>"),"real "+provider+" first usable text visible");
   awaitPhase("idle");String transcript=String.valueOf(field(app,"result"));
   long end=SystemClock.elapsedRealtime()+4000;while(!text("fixture-first").equals("Before "+transcript)&&SystemClock.elapsedRealtime()<end)Thread.sleep(30);
   long inserted=SystemClock.elapsedRealtime();check(!transcript.isEmpty()&&text("fixture-first").equals("Before "+transcript),"real "+provider+" service result inserted in editor");
   results.put(new org.json.JSONObject().put("provider",provider).put("repeat",repeat).put("streaming",true).put("stop_to_first_text_ms",firstInserted-stop).put("first_text",firstText).put("stop_to_observed_insert_ms",inserted-stop).put("controlled_input_overhead_ms",supplied-stop).put("provider_release_to_insert_ms",inserted-supplied).put("message",String.valueOf(field(app,"message"))).put("original",field(app,"original")).put("text",transcript));
   final String[] clip={""};main(()->{ClipData c=getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClip();clip[0]=c==null?"":String.valueOf(c.getItemAt(0).getText());});check("vokio-clipboard-sentinel".equals(clip[0]),"live clipboard unchanged");out.putString("measurements",results.toString());
  }
  command("restore-clipboard");out.putString("status","passed");
 }catch(Throwable error){out.putString("status","failed");out.putString("failure_type",error.getClass().getSimpleName());Throwable cause=error;while(cause.getCause()!=null)cause=cause.getCause();out.putString("cause_type",cause.getClass().getSimpleName());if(cause instanceof NoSuchMethodException||cause instanceof NoSuchFieldException||cause instanceof AssertionError)out.putString("safe_failure",String.valueOf(cause.getMessage()));}
 finally{try{if(seeded&&vault!=null)call(vault,"removeKey",new Class<?>[]{});}catch(Exception e){out.putString("cleanup","failed");}}
 out.putInt("checks",checks);finish("passed".equals(out.getString("status"))?-1:0,out);
 }
}
