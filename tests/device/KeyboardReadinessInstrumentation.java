package de.vokio.fixture;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.view.accessibility.*;
import android.inputmethodservice.InputMethodService;
import android.provider.Settings;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/** Actual permission dialogs, selected versus displayed IME, and unchanged external editor. */
public final class KeyboardReadinessInstrumentation extends Instrumentation {
    final List<String> passed=new ArrayList<>();boolean fixed;Object app;Class<?> imeClass;
    static final String OWN="de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService";
    void check(boolean ok,String name){if(!ok)throw new AssertionError(name);passed.add(name);}
    String shell(String command)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command))){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);return b.toString("UTF-8");}}
    AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){if(n==null)return null;if(n.isVisibleToUser()&&(label.contentEquals(n.getText()==null?"":n.getText())||label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription())))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo a=find(n.getChild(i),label);if(a!=null)return a;}return null;}
    AccessibilityNodeInfo node(String label){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo a=find(w.getRoot(),label);if(a!=null)return a;}return null;}
    AccessibilityNodeInfo await(String label)throws Exception{for(int i=0;i<100;i++){AccessibilityNodeInfo n=node(label);if(n!=null)return n;Thread.sleep(100);}throw new AssertionError("Missing UI: "+label);}
    void tap(String label)throws Exception{AccessibilityNodeInfo n=await(label);while(n!=null){if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){Thread.sleep(400);return;}n=n.getParent();}throw new AssertionError("No action: "+label);}
    Object field(Object value,String name)throws Exception{Field f=value.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(value);}
    InputMethodService ime()throws Exception{Field f=imeClass.getDeclaredField("instance");f.setAccessible(true);return (InputMethodService)f.get(null);}
    void shownOwn()throws Exception{await("Mikrofon freigeben");final boolean[] valid={false};runOnMainSync(()->{try{InputMethodService s=ime();valid[0]=s!=null&&s.isInputViewShown()&&s.getCurrentInputEditorInfo()!=null&&"de.vokio.fixture".equals(s.getCurrentInputEditorInfo().packageName);}catch(Exception e){throw new RuntimeException(e);}});check(valid[0],"actual Vokio service displays keyboard in external editor");check(OWN.equals(Settings.Secure.getString(getTargetContext().getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)),"Android selected IME matches displayed Vokio");}
    void permission(String id)throws Exception{for(int i=0;i<60;i++){getUiAutomation().clearCache();AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();if(root!=null)for(String pkg:new String[]{"com.android.permissioncontroller","com.google.android.permissioncontroller"})for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId(pkg+":id/"+id))if(n.isVisibleToUser()){check(n.performAction(AccessibilityNodeInfo.ACTION_CLICK),"real system permission action: "+id);Thread.sleep(500);return;}Thread.sleep(100);}throw new AssertionError("Missing Android permission dialog "+id);}
    void unchanged()throws Exception{check(shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op read-typing").contains("data=\"Before \""),"permission flow leaves target text unchanged");check("idle".equals(field(app,"phase")),"permission flow never starts recording automatically");}
    void shot(String name)throws Exception{File dir=getTargetContext().getExternalFilesDir("readiness-tests");dir.mkdirs();android.graphics.Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    public void onCreate(Bundle args){super.onCreate(args);fixed="true".equals(args.getString("fixed"));start();}
    public void onStart(){Bundle result=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);Map<String,?> saved=prefs.getAll();try{
        android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
        app=getTargetContext().getApplicationContext();imeClass=Class.forName("de.sascha.voice.SparkyInputMethodService",true,app.getClass().getClassLoader());
        prefs.edit().putBoolean("setup_complete",true).putBoolean("keyboard_microphone_requested",fixed).commit();
        check(getTargetContext().checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED,"microphone initially not granted");
        shell("ime disable "+OWN);shell("ime enable "+OWN);shell("ime set "+OWN);
        shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(1000);shownOwn();shot("before");
        if(!fixed){
            String other=null;for(String line:shell("ime list -s").split("\\R"))if(line.contains("/")&&!line.trim().equals(OWN)){other=line.trim();break;}check(other!=null,"alternate installed Android keyboard available");
            shell("ime set "+other);shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op reset");Thread.sleep(1200);
            check(!OWN.equals(Settings.Secure.getString(getTargetContext().getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD)),"different keyboard selection not reported as Vokio");check(node("Mikrofon freigeben")==null,"Vokio controls absent on alternate keyboard");
            shell("ime set "+OWN);shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op reset");Thread.sleep(800);shownOwn();
        }
        tap("Mikrofon freigeben");
        if(fixed){await("App-Einstellungen öffnen");unchanged();tap("App-Einstellungen öffnen");Thread.sleep(600);check(getUiAutomation().getRootInActiveWindow().getPackageName().toString().contains("settings"),"permanently denied permission opens real Android app settings");shell("input keyevent 4");tap("Zur Tastatur");shownOwn();unchanged();shot("denied-fixed");}
        else{permission("permission_deny_button");await("Mikrofon erlauben");unchanged();shot("denied");tap("Zur Tastatur");shownOwn();
            tap("Mikrofon freigeben");permission("permission_allow_foreground_only_button");await("Diktieren");check(getTargetContext().checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED,"permission granted through system UI");unchanged();shot("granted");
            tap("Diktieren");check(node("Schreibwerkzeuge")!=null,"missing provider leaves writing tools visible");tap("Hinweis anzeigen");await("Zugang fehlt. In der Einrichtung hinzufügen.");check(node("Vokio öffnen")!=null,"other missing prerequisite has visible recovery action");unchanged();shot("missing-provider");
        }
        result.putString("status","passed");
    }catch(Throwable e){result.putString("status","failed");result.putString("failure",e.toString());try{shot("failure");}catch(Exception ignored){}}
    finally{SharedPreferences.Editor edit=prefs.edit().clear();for(Map.Entry<String,?> e:saved.entrySet()){Object v=e.getValue();if(v instanceof Boolean)edit.putBoolean(e.getKey(),(Boolean)v);else if(v instanceof String)edit.putString(e.getKey(),(String)v);else if(v instanceof Integer)edit.putInt(e.getKey(),(Integer)v);else if(v instanceof Long)edit.putLong(e.getKey(),(Long)v);else if(v instanceof Float)edit.putFloat(e.getKey(),(Float)v);else if(v instanceof Set)edit.putStringSet(e.getKey(),(Set<String>)v);}edit.commit();}
    result.putInt("checks",passed.size());result.putString("passed_checks",String.join("; ",passed));finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
