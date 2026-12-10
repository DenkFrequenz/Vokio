package de.vokio.fixture;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Full setup and catalogue selection with synthetic HTTPS, restored emulator state. */
public final class SetupInstrumentation extends Instrumentation {
    private Activity activity;private Object vault;private int checks;private String variant;
    private final AtomicInteger unexpected=new AtomicInteger();
    private volatile int catalogStatus=200;private volatile boolean holdCatalog;private final java.util.concurrent.CountDownLatch held=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
    private final List<String> passed=new ArrayList<>();private final AtomicInteger network=new AtomicInteger();
    interface Work {void run()throws Exception;}
    void main(Work work){Throwable[] failure={null};runOnMainSync(()->{try{work.run();}catch(Throwable e){failure[0]=e;}});if(failure[0]!=null)throw new AssertionError(failure[0]);}
    void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;passed.add(name);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object call(Object o,String name)throws Exception{Method m=o.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(o);}
    int id(String name){return getTargetContext().getResources().getIdentifier(name,"id",getTargetContext().getPackageName());}
    View view(String name){View v=activity.findViewById(id(name));if(v==null)throw new AssertionError("Missing "+name);return v;}
    View description(View v,String text){if(text.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View match=description(group.getChildAt(i),text);if(match!=null)return match;}}return null;}
    void tap(View target)throws Exception{
        main(()->{check(target.isEnabled(),"enabled action");target.requestRectangleOnScreen(new Rect(0,0,target.getWidth(),target.getHeight()),true);});waitForIdleSync();Thread.sleep(100);
        int[] xy=new int[2];main(()->{Rect r=new Rect();check(target.getGlobalVisibleRect(r)&&r.height()>20,"action reachable on screen");xy[0]=r.centerX();xy[1]=r.centerY();});
        long t=SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,xy[0],xy[1],0),up=MotionEvent.obtain(t,t+50,MotionEvent.ACTION_UP,xy[0],xy[1],0);
        getUiAutomation().injectInputEvent(down,true);getUiAutomation().injectInputEvent(up,true);down.recycle();up.recycle();waitForIdleSync();Thread.sleep(180);
    }
    void tapId(String name)throws Exception{final View[] v={null};main(()->v[0]=view(name));tap(v[0]);}
    void tapDescription(String name)throws Exception{final View[] v={null};main(()->v[0]=description(activity.getWindow().getDecorView(),name));check(v[0]!=null,"control "+name);tap(v[0]);}
    void fill(String name,String value){main(()->((EditText)view(name)).setText(value));}
    void visible(String name,boolean expected){main(()->check(view(name).isShown()==expected,name+" visibility "+expected));}
    void enabled(String name,boolean expected){main(()->check(view(name).isEnabled()==expected,name+" enabled "+expected));}
    void launch(boolean providers){Intent intent=new Intent().setClassName(getTargetContext(),"de.sascha.voice.SetupActivity").putExtra("providers",providers).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);activity=startActivitySync(intent);waitForIdleSync();}
    void shell(String command)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command))){byte[] b=new byte[4096];while(in.read(b)!=-1){}}}
    void shot(String name)throws Exception{
        main(()->{activity.getCurrentFocus();getTargetContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(activity.getWindow().getDecorView().getWindowToken(),0);});waitForIdleSync();Thread.sleep(200);
        File dir=new File(getTargetContext().getExternalFilesDir("setup-tests"),variant);dir.mkdirs();Bitmap bitmap=getUiAutomation().takeScreenshot();if(bitmap==null)throw new AssertionError("Screenshot unavailable");try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
    }
    boolean containsText(View v,String text){if(v instanceof TextView&&((TextView)v).getText().toString().contains(text))return true;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(containsText(g.getChildAt(i),text))return true;}return false;}
    void tapText(String text)throws Exception{
        android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        // Android's picker repeats the IME label as a non-interactive section heading before its selectable row.
        List<android.view.accessibility.AccessibilityNodeInfo> matches=root.findAccessibilityNodeInfosByText(text);Collections.reverse(matches);
        for(android.view.accessibility.AccessibilityNodeInfo node:matches)if(text.contentEquals(node.getText()==null?"":node.getText())){
            Rect r=new Rect();node.getBoundsInScreen(r);long t=SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,r.centerX(),r.centerY(),0),up=MotionEvent.obtain(t,t+50,MotionEvent.ACTION_UP,r.centerX(),r.centerY(),0);getUiAutomation().injectInputEvent(down,true);getUiAutomation().injectInputEvent(up,true);down.recycle();up.recycle();Thread.sleep(250);waitForIdleSync();return;
        }throw new AssertionError("Missing dialog item "+text);
    }
    void awaitImePicker()throws Exception{
        for(int i=0;i<60;i++){
            getUiAutomation().clearCache();android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null&&"android".contentEquals(root.getPackageName()==null?"":root.getPackageName())&&!root.findAccessibilityNodeInfosByText("Vokio KI Keyboard").isEmpty()){
                check(true,"Android IME picker visible before selection or Back");return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Android IME picker did not open");
    }
    void awaitAction(String name,boolean needed)throws Exception{
        for(int i=0;i<50;i++){final boolean[] matches={false};main(()->{View v=view(name);matches[0]=v.getVisibility()==(needed?View.VISIBLE:View.GONE)&&v.isEnabled()==needed;});
            if(matches[0]){check(true,name+" updates without activity restart: "+(needed?"available":"hidden and disabled"));return;}Thread.sleep(100);
        }throw new AssertionError("Action state not updated: "+name);
    }
    void allowPermission(String buttonId)throws Exception{
        for(int i=0;i<50;i++){
            android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(String pkg:new String[]{"com.android.permissioncontroller","com.google.android.permissioncontroller"})
                for(android.view.accessibility.AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByViewId(pkg+":id/"+buttonId))if(node.isVisibleToUser()){
                    check(node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK),"Android permission dialog accepted through system UI");Thread.sleep(300);waitForIdleSync();return;
                }
            Thread.sleep(100);
        }throw new AssertionError("Android permission dialog unavailable: "+buttonId);
    }
    void awaitText(String value)throws Exception{for(int i=0;i<80;i++){final boolean[] ready={false};main(()->ready[0]=containsText(activity.getWindow().getDecorView(),value));if(ready[0]){check(true,"automatic state: "+value);return;}Thread.sleep(100);}throw new AssertionError("Missing automatic state "+value);}
    void config(String speech,String text,String audioKey,String textKey)throws Exception{
        Method get=vault.getClass().getDeclaredMethod("get",String.class);get.setAccessible(true);
        String saved=(String)get.invoke(vault,"providers");org.json.JSONObject a=SavedProviderConfig.selected(saved,true),t=SavedProviderConfig.selected(saved,false);
        check(a.getString("provider").equals(speech)&&t.getString("provider").equals(text),"saved independent provider routing");
        check(a.getString("key").equals(audioKey)&&t.getString("key").equals(textKey),"saved credentials stay with selected providers");
    }
    final class CatalogConnection extends HttpsURLConnection {
        CatalogConnection(URL url){super(url);}
        public int getResponseCode()throws IOException{
            if(!getRequestMethod().equals("GET")||!url.getPath().endsWith("/models")||getInstanceFollowRedirects()||!(url.getHost().equals("api.openai.com")||url.getHost().equals("api.anthropic.com")||url.getHost().equals("fixture.openai.azure.com"))){unexpected.incrementAndGet();throw new IOException("Unexpected setup request");}
            if(holdCatalog){held.countDown();try{if(!release.await(8,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("fixture timeout");}catch(InterruptedException e){throw new IOException(e);}}
            return catalogStatus;
        }
        public InputStream getInputStream(){return new ByteArrayInputStream((url.getHost().equals("api.anthropic.com")?"{\"data\":[{\"id\":\"claude-sonnet-5-5\"},{\"id\":\"claude-fable-5-1\"},{\"id\":\"claude-opus-5-5\"}]}":"{\"data\":[{\"id\":\"gpt-transcribe\"},{\"id\":\"whisper-1\"},{\"id\":\"gpt-6-astra\"},{\"id\":\"gpt-image-2\"},{\"id\":\"text-embedding-3-small\"},{\"id\":\"gpt-live-transcribe\"},{\"id\":\"future-model\"}]}" ).getBytes(StandardCharsets.UTF_8));}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public String getCipherSuite(){return "TEST";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}public Principal getPeerPrincipal(){return null;}public Principal getLocalPrincipal(){return null;}
    }
    public void onCreate(Bundle args){super.onCreate(args);variant=args.getString("variant","phone");start();}
    public void onStart(){Bundle result=new Bundle();Map<String,?> saved=null;boolean seeded=false;
        try{
            android.accessibilityservice.AccessibilityServiceInfo service=getUiAutomation().getServiceInfo();service.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;getUiAutomation().setServiceInfo(service);
            URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)||"http".equals(protocol)?new URLStreamHandler(){protected URLConnection openConnection(URL url)throws IOException{network.incrementAndGet();if(!"https".equals(protocol)){unexpected.incrementAndGet();throw new IOException("HTTP forbidden");}return new CatalogConnection(url);}}:null);
            launch(false);Object app=activity.getApplication();vault=field(app,"vault");check(!(Boolean)call(vault,"hasProviderConfig"),"isolated device without real provider keys");
            SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);saved=prefs.getAll();prefs.edit().putInt("setup_step",0).putBoolean("setup_complete",false).putBoolean("cloud_consent",false).commit();
            main(()->activity.finish());launch(false);main(()->check(containsText(activity.getWindow().getDecorView(),"Vokio")&&!containsText(activity.getWindow().getDecorView(),"vokio"),"setup uses the same wordmark with a capital V as the app masthead"));shot("01-welcome");tapId("setup_next");shot("02-providers");
            visible("speech_key",false);
            main(()->{check(!containsText(activity.getWindow().getDecorView(),"Zugang gespeichert"),"first use never claims stored credentials");check(activity.findViewById(id("speech_model"))==null&&activity.findViewById(id("format_model"))==null,"no manual model fields");});
            check(network.get()==0,"no metadata request without credentials");tapId("setup_next");visible("setup_error",true);check(prefs.getInt("setup_step",-1)==1,"empty key blocks progression");
            holdCatalog=true;fill("format_key","fixture-openai-key");check(held.await(5,java.util.concurrent.TimeUnit.SECONDS),"automatic metadata lookup starts on key input");
            tapDescription("KI: Anthropic");holdCatalog=false;release.countDown();Thread.sleep(300);
            main(()->check(!containsText(activity.getWindow().getDecorView(),"gpt-6-astra"),"stale OpenAI result discarded after provider change"));
            visible("speech_key",true);fill("format_key","fixture-anthropic-key");awaitText("claude-fable-5-1");
            main(()->check(!containsText(activity.getWindow().getDecorView(),"claude-sonnet-5-5"),"strongest Anthropic model chosen without picker"));
            fill("speech_key","fixture-voice-openai-key");awaitText("Spracherkennung: gpt-transcribe");shot("02-anthropic-openai");
            tapId("provider_same");fill("speech_key","fixture-deepgram-key");awaitText("Automatisch: Nova-3");shot("02-anthropic-deepgram");
            seeded=true;tapId("setup_next");check(prefs.getInt("setup_step",-1)==2,"automatic configuration moves to consent");config("DEEPGRAM","ANTHROPIC","fixture-deepgram-key","fixture-anthropic-key");
            main(()->check(containsText(activity.getWindow().getDecorView(),"Deine Stimme → Deepgram")&&containsText(activity.getWindow().getDecorView(),"Dein Text → Anthropic"),"consent names actual audio and text recipients"));
            tapId("setup_back");awaitText("claude-fable-5-1");main(()->check(((EditText)view("speech_key")).getText().length()==0&&((EditText)view("format_key")).getText().length()==0,"saved secrets not redisplayed"));
            tapDescription("KI: OpenAI");catalogStatus=401;fill("format_key","fixture-invalid-key");awaitText("API-Zugriff abgelehnt");tapId("setup_next");check(prefs.getInt("setup_step",-1)==1,"failed catalogue cannot save guessed model");config("DEEPGRAM","ANTHROPIC","fixture-deepgram-key","fixture-anthropic-key");catalogStatus=200;fill("format_key","fixture-openai-key");awaitText("Formatierung & Übersetzung: gpt-6-astra");
            tapId("provider_same");visible("speech_key",false);awaitText("Spracherkennung: gpt-transcribe");shot("02-openai-automatic");
            main(()->check(((EditText)view("format_key")).getTransformationMethod() instanceof PasswordTransformationMethod,"secret input remains masked"));
            tapId("setup_next");config("OPENAI","OPENAI","fixture-openai-key","fixture-openai-key");check((Boolean)call(vault,"hasProviderConfig"),"automatic config encrypted in app vault");
            enabled("setup_next",false);check(!prefs.getBoolean("cloud_consent",true),"no inherited consent");shot("03-privacy");
            tapId("cloud_consent");enabled("setup_next",true);tapId("setup_next");shot("04-permissions-missing");enabled("setup_next",false);
            awaitAction("permission_microphone",true);awaitAction("setup_input_permission",true);awaitAction("ime_choose",false);awaitAction("permission_notifications",true);
            tapId("permission_microphone");allowPermission("permission_allow_foreground_only_button");awaitAction("permission_microphone",false);enabled("setup_next",false);
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");awaitAction("setup_input_permission",false);awaitAction("ime_choose",true);enabled("setup_next",false);shot("04-keyboard-activated");
            tapId("ime_choose");awaitImePicker();sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);waitForIdleSync();awaitAction("ime_choose",true);enabled("setup_next",false);
            tapId("ime_choose");awaitImePicker();tapText("Vokio KI Keyboard");awaitAction("ime_choose",false);enabled("setup_next",true);awaitAction("permission_notifications",true);
            check(!activity.isFinishing(),"setup remains on same activity after real Android picker");shot("04-notifications-optional");
            tapId("permission_notifications");allowPermission("permission_allow_button");awaitAction("permission_notifications",false);enabled("setup_next",true);
            shell("ime disable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");awaitAction("setup_input_permission",true);awaitAction("ime_choose",false);enabled("setup_next",false);
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");awaitAction("setup_input_permission",false);awaitAction("ime_choose",true);
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");awaitAction("ime_choose",false);enabled("setup_next",true);
            awaitAction("permission_microphone",false);awaitAction("permission_notifications",false);shot("04-permissions-ready");tapId("setup_next");shot("05-ready");tapId("setup_finish");
            check(prefs.getBoolean("setup_complete",false)&&prefs.getBoolean("cloud_consent",false),"setup completes only with consent and permissions");check(prefs.getInt("setup_step",-1)==0,"progress reset after successful completion");
            launch(true);awaitText("Formatierung & Übersetzung: gpt-6-astra");main(()->{check(((EditText)view("format_key")).getText().length()==0,"stored secret stays hidden after reopen");check(containsText(activity.getWindow().getDecorView(),"Zugang gespeichert"),"stored hint only after actual save");});
            // Managing accounts: saving them unchanged keeps consent and the finished setup and returns; a changed access asks for consent again.
            tapId("setup_next");config("OPENAI","OPENAI","fixture-openai-key","fixture-openai-key");check(prefs.getBoolean("cloud_consent",false)&&prefs.getBoolean("setup_complete",false),"saving unchanged accounts keeps consent and the finished setup");check(prefs.getInt("setup_step",-1)==0&&activity.isFinishing(),"managing unchanged accounts returns instead of walking the setup again");
            launch(true);fill("format_key","fixture-openai-key-2");awaitText("Formatierung & Übersetzung: gpt-6-astra");tapId("setup_next");config("OPENAI","OPENAI","fixture-openai-key-2","fixture-openai-key-2");check(prefs.getInt("setup_step",-1)==2,"changed access continues with consent");check(!prefs.getBoolean("cloud_consent",true)&&!prefs.getBoolean("setup_complete",true),"a changed access requires renewed consent");
            check(network.get()>0&&unexpected.get()==0,"only simulated model metadata GETs; no audio/text traffic");result.putString("status","passed");
        }catch(Throwable e){try{shot("failure");}catch(Exception ignored){}result.putString("status","failed");result.putString("failure",e.toString());}
        finally{release.countDown();try{if(activity!=null)main(()->activity.finish());if(seeded)call(vault,"removeKey");if(saved!=null){SharedPreferences.Editor edit=getTargetContext().getSharedPreferences("settings",0).edit().clear();for(Map.Entry<String,?> entry:saved.entrySet()){Object v=entry.getValue();if(v instanceof Boolean)edit.putBoolean(entry.getKey(),(Boolean)v);else if(v instanceof Integer)edit.putInt(entry.getKey(),(Integer)v);else if(v instanceof Long)edit.putLong(entry.getKey(),(Long)v);else if(v instanceof Float)edit.putFloat(entry.getKey(),(Float)v);else if(v instanceof String)edit.putString(entry.getKey(),(String)v);}edit.commit();}}catch(Throwable e){result.putString("cleanup","failed");}}
        result.putInt("checks",checks);result.putString("passed_checks",String.join("; ",passed));result.putInt("network_requests",network.get());finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
