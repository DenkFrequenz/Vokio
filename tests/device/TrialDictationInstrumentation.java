package de.vokio.fixture;
import android.app.*;import android.os.*;import android.content.*;import android.inputmethodservice.InputMethodService;import android.view.accessibility.*;import android.widget.EditText;import java.io.*;import java.net.*;import java.lang.reflect.*;import java.util.*;
/** Test APK only. Dictation with real recognition into Vokio's OWN try-out field on the "Diktieren" page
 * (not the external fixture editor): production MainActivity, keyboard, RecordingService, provider transport and
 * delivery. As in LiveDictationInstrumentation the emulator has no usable microphone signal, so the real reader is
 * closed and controlled reference PCM is paced into the unchanged production session. Secrets arrive once through
 * the adb-reversed loopback socket, stay in memory and never reach a report. No phone, no acoustic claim. */
public final class TrialDictationInstrumentation extends Instrumentation {
 static final String SENTINEL="vokio-clipboard-sentinel",IME="de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService";
 Object app;Class<?> imeClass;int checks;Activity home;EditText trial;
    interface Action {void run() throws Exception;}
    void main(Action task){final Throwable[] error={null};runOnMainSync(()->{try{task.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object call(Object o,String name,Class<?>[] types,Object... args)throws Exception{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(o,args);}
    Object ime()throws Exception{Field f=imeClass.getDeclaredField("instance");f.setAccessible(true);return f.get(null);}
    void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle progress=new Bundle();progress.putString("check",name);sendStatus(1,progress);}
    String shell(String cmd)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd))){ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)o.write(b,0,n);return o.toString("UTF-8");}}
    AccessibilityNodeInfo find(AccessibilityNodeInfo root,String label){if(root==null)return null;if(label.contentEquals(root.getContentDescription()==null?"":root.getContentDescription())||label.contentEquals(root.getText()==null?"":root.getText()))return root;for(int i=0;i<root.getChildCount();i++){AccessibilityNodeInfo n=find(root.getChild(i),label);if(n!=null)return n;}return null;}
    /** keyboardOnly: the page itself also has a "Diktieren" tab; the microphone is the one in the keyboard window. */
    AccessibilityNodeInfo node(String label,boolean keyboardOnly){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){if(keyboardOnly!=(w.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD))continue;AccessibilityNodeInfo n=find(w.getRoot(),label);if(n!=null)return n;}return null;}
    void tap(String label,boolean keyboardOnly)throws Exception{long end=SystemClock.uptimeMillis()+12000;while(SystemClock.uptimeMillis()<end){AccessibilityNodeInfo n=node(label,keyboardOnly);while(n!=null){if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;n=n.getParent();}Thread.sleep(100);}throw new AssertionError("Button missing: "+label);}
    String phase()throws Exception{return String.valueOf(field(app,"phase"));}
    void awaitPhase(String value)throws Exception{long end=SystemClock.uptimeMillis()+30000;while(SystemClock.uptimeMillis()<end){if(value.equals(phase()))return;Thread.sleep(100);}throw new AssertionError("Phase "+value+" not reached; actual="+phase());}
    String trialText(){final String[] s={""};main(()->s[0]=trial.getText().toString());return s[0];}
    String clipboard(){final String[] s={""};main(()->{ClipData c=getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClip();s[0]=c==null||c.getItemCount()==0?"":String.valueOf(c.getItemAt(0).getText());});return s[0];}
    int count(String log,String needle){int n=0;for(int at=log.indexOf(needle);at>=0;at=log.indexOf(needle,at+1))n++;return n;}
    String timing()throws Exception{return shell("logcat -d -v brief SparkyTiming:I *:S");}
    void shot(String name)throws Exception{File d=getTargetContext().getExternalFilesDir("trial-tests");d.mkdirs();android.graphics.Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream o=new FileOutputStream(new File(d,name+".png"))){b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,o);}b.recycle();}
    /** Opens the real "Diktieren" page freshly (empty try-out field) and the try-out field the way the user does. */
    void openTrial()throws Exception{
        if(home!=null){final Activity old=home;main(old::finish);Thread.sleep(500);}
        home=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));Thread.sleep(900);
        tap("Tastatur ausprobieren",false);
        final int id=getTargetContext().getResources().getIdentifier("home_trial","id",getTargetContext().getPackageName());
        main(()->trial=(EditText)home.findViewById(id));check(trial!=null,"try-out field exists on the dictation page");
        long end=SystemClock.uptimeMillis()+20000;final String[] state={""};
        while(SystemClock.uptimeMillis()<end){
            final boolean[] ready={false};main(()->{InputMethodService i=(InputMethodService)ime();android.view.inputmethod.EditorInfo e=i==null?null:i.getCurrentInputEditorInfo();
                state[0]=i==null?"no keyboard instance":"shown="+i.isInputViewShown()+",package="+(e==null?"none":e.packageName)+",options="+(e==null?"none":e.privateImeOptions);
                ready[0]=i!=null&&i.isInputViewShown()&&i.getCurrentInputConnection()!=null&&e!=null&&getTargetContext().getPackageName().equals(e.packageName)&&"de.sascha.voice.trial".equals(e.privateImeOptions)&&trial.hasFocus();});
            if(ready[0]&&node("Diktieren",true)!=null)return;Thread.sleep(150);
        }
        throw new AssertionError("Keyboard not ready in the try-out field: "+state[0]+",microphone="+(node("Diktieren",true)!=null));
    }
 Class<?> type(String n)throws Exception{return Class.forName("de.sascha.voice."+n,true,app.getClass().getClassLoader());}
 public void onCreate(Bundle b){super.onCreate(b);start();}
 public void onStart(){Bundle out=new Bundle();Object vault=null;boolean seeded=false;ClipData savedClip=null;boolean clipSaved=false;SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);boolean hadCleanup=prefs.contains("cleanup"),oldCleanup=prefs.getBoolean("cleanup",true);try{
  KeyboardInstrumentation.AccessibilityServiceInfoCompat.configure(getUiAutomation());app=getTargetContext().getApplicationContext();imeClass=type("SparkyInputMethodService");
  String payload;try(Socket socket=new Socket("127.0.0.1",18763)){socket.setSoTimeout(10000);payload=new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8")).readLine();}
  org.json.JSONObject data=new org.json.JSONObject(payload);payload=null;
  final Object[] v={null};main(()->v[0]=field(app,"vault"));vault=v[0];final Object configVault=vault;
  check(!(Boolean)call(vault,"hasProviderConfig",new Class<?>[]{}),"isolated test device has no existing credentials");
  prefs.edit().putBoolean("setup_complete",true).putBoolean("cloud_consent",true).putBoolean("background_audio",true).putString("dictation_output_language","Deutsch").commit();
  shell("ime enable "+IME);shell("ime set "+IME);Thread.sleep(800);
  org.json.JSONArray results=new org.json.JSONArray();
  for(String provider:new String[]{"openai","deepgram"})for(int repeat=0;repeat<3;repeat++){
   // Two dictations with formatting (early original, then refinement of the own range) and one without
   // (the live text goes in early as well; further readings of the recording may replace it) per provider.
   final boolean format=repeat<2;prefs.edit().putBoolean("cleanup",format).commit();
   final String config=data.getJSONObject(provider).toString();main(()->call(configVault,"put",new Class<?>[]{String.class,String.class},"providers",config));seeded=true;
   openTrial();check(trialText().isEmpty(),"try-out field starts empty");
   if(!clipSaved){final ClipData[] c={null};main(()->c[0]=getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClip());savedClip=c[0];clipSaved=true;}
   main(()->getTargetContext().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("test",SENTINEL)));check(SENTINEL.equals(clipboard()),"clipboard sentinel in place");
   String before=timing();
   tap("Diktieren",true);awaitPhase("recording");Thread.sleep(800);
   Field active=type("RecordingService").getDeclaredField("active");active.setAccessible(true);Object service=active.get(null);check(service!=null,"real recording service owns capture");
   Object pcm=field(service,"pcm");check(pcm!=null,"native PCM live capture selected");
   check((Boolean)call(pcm,"stop",new Class<?>[]{}),"real microphone reader closed before synthetic feed");
   long readyUntil=SystemClock.elapsedRealtime()+20000;Object live=null;
   while(live==null&&SystemClock.elapsedRealtime()<readyUntil){live=field(service,"realtime");if(live==null)Thread.sleep(30);}
   check(live!=null,"production realtime session connected to capture");
   Method append=null;for(Method m:live.getClass().getDeclaredMethods())if(m.getName().equals("append")){append=m;break;}
   if(append==null)throw new NoSuchMethodException("RealtimeSession.append");append.setAccessible(true);
   byte[] reference=android.util.Base64.decode(data.getString("pcm"),0);long feedStart=SystemClock.elapsedRealtime();
   for(int offset=0;offset<reference.length;offset+=9600){int n=Math.min(9600,reference.length-offset);byte[] chunk=Arrays.copyOfRange(reference,offset,offset+n);
    if(append.getParameterTypes()[0]==int.class)append.invoke(live,n,chunk);else append.invoke(live,chunk,n);
    long delay=(offset+n)/48-(SystemClock.elapsedRealtime()-feedStart);if(delay>0)Thread.sleep(delay);
   }
   File audio=(File)field(service,"audio");try(FileOutputStream f=new FileOutputStream(audio)){f.write(android.util.Base64.decode(data.getString("wav"),0));f.getFD().sync();}
   shot("trial-"+provider+"-"+repeat+"-recording");
   long stop=SystemClock.elapsedRealtime();tap("Diktat beenden",true);
   long firstDeadline=SystemClock.elapsedRealtime()+25000;String firstText=trialText();
   while(firstText.isEmpty()&&SystemClock.elapsedRealtime()<firstDeadline){Thread.sleep(20);firstText=trialText();}
   long firstInserted=SystemClock.elapsedRealtime();
   check(!firstText.isEmpty(),"real "+provider+(format?"":" unformatted")+": first usable text visible in the app's own try-out field");
   awaitPhase("idle");String transcript=String.valueOf(field(app,"result"));
   long end=SystemClock.elapsedRealtime()+5000;while(!trialText().equals(transcript)&&SystemClock.elapsedRealtime()<end)Thread.sleep(30);
   long inserted=SystemClock.elapsedRealtime();Thread.sleep(1200); // anything late (duplicate, second write) would show now
   String shown=trialText();
   check(!transcript.isEmpty()&&shown.equals(transcript),"real "+provider+(format?"":" unformatted")+": recognised text is in the try-out field exactly once: "+shown);
   final boolean[] visible={false};main(()->{android.graphics.Rect r=new android.graphics.Rect();visible[0]=trial.isShown()&&trial.getGlobalVisibleRect(r)&&r.height()>0&&trial.getLayout()!=null;});
   check(visible[0],"try-out field with the text is visible above the keyboard");
   String log=timing();
   int early=count(log,"EARLY_TEXT_DISPATCHED")-count(before,"EARLY_TEXT_DISPATCHED"),accepted=count(log,"FINAL_TEXT_COMMIT outcome=ACCEPTED")-count(before,"FINAL_TEXT_COMMIT outcome=ACCEPTED"),
       finals=count(log,"FINAL_TEXT_COMMIT")-count(before,"FINAL_TEXT_COMMIT"),replaced=count(log,"REFINEMENT outcome=REPLACED")-count(before,"REFINEMENT outcome=REPLACED"),
       held=count(log,"HELD_UNREACHABLE")-count(before,"HELD_UNREACHABLE"),rejected=count(log,"FINAL_TEXT_ROUTE route=REJECT")-count(before,"FINAL_TEXT_ROUTE route=REJECT");
   check(early+accepted==1&&finals==accepted&&held==0&&rejected==0,"exactly one initial write reached the field (early original "+early+", guarded final "+accepted+"), nothing held or rejected");
   // Without formatting OpenAI's text goes in once at the end. Deepgram's live text goes in early because the second
   // reading of the whole recording follows and may replace it (0.20.40).
   if(!format)check(early==1&&accepted==0,"without formatting the live text went in early, once; the further readings of the recording may only replace it");
   check(!(Boolean)field(app,"insertArmed"),"nothing left for manual insertion");
   String message=String.valueOf(field(app,"message"));check(message.contains("übergeben")&&!message.contains("nicht eingefügt")&&!message.contains("kopiert"),"status reports the hand-over, no copy or retention notice");
   check(SENTINEL.equals(clipboard()),"clipboard unchanged");
   shot("trial-"+provider+"-"+repeat+"-inserted");
   results.put(new org.json.JSONObject().put("provider",provider).put("repeat",repeat).put("formatting",format).put("target","Vokio MainActivity home_trial (own try-out field)").put("stop_to_first_text_ms",firstInserted-stop).put("first_text",firstText).put("stop_to_observed_insert_ms",inserted-stop)
       .put("early_original_writes",early).put("guarded_final_writes",accepted).put("refinement_replaced",replaced).put("field_text",shown).put("original",field(app,"original")).put("message",message));
   out.putString("measurements",results.toString());
  }
  out.putString("status","passed");
 }catch(Throwable error){out.putString("status","failed");out.putString("failure_type",error.getClass().getSimpleName());Throwable cause=error;while(cause.getCause()!=null)cause=cause.getCause();out.putString("cause_type",cause.getClass().getSimpleName());if(cause instanceof NoSuchMethodException||cause instanceof NoSuchFieldException||cause instanceof AssertionError)out.putString("safe_failure",String.valueOf(cause.getMessage()));try{shot("trial-failure");}catch(Throwable ignored){}}
 finally{
  try{if(seeded&&vault!=null)call(vault,"removeKey",new Class<?>[]{});}catch(Exception e){out.putString("cleanup","failed");}
  try{if(clipSaved){final ClipData restore=savedClip;main(()->{ClipboardManager cm=getTargetContext().getSystemService(ClipboardManager.class);if(restore==null)cm.clearPrimaryClip();else cm.setPrimaryClip(restore);});}}catch(Throwable e){out.putString("cleanup","failed");}
  SharedPreferences.Editor e=prefs.edit();if(hadCleanup)e.putBoolean("cleanup",oldCleanup);else e.remove("cleanup");e.commit();
  try{if(home!=null){final Activity old=home;main(old::finish);}}catch(Throwable ignored){}
 }
 out.putInt("checks",checks);finish("passed".equals(out.getString("status"))?-1:0,out);
 }
}
