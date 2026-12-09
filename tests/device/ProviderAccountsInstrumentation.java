package de.vokio.fixture;
import android.app.*;
import android.os.*;
import android.content.*;
import android.widget.*;
import java.lang.reflect.*;

/** Exercises account editing using a synthetic extra key; restores the actual private configuration. */
public final class ProviderAccountsInstrumentation extends TypingInstrumentation {
    boolean accountsOnly;
    @Override public void onCreate(Bundle args){accountsOnly=args!=null&&"true".equals(args.getString("accountsOnly"));super.onCreate(args);}
    void awaitVisible(String label)throws Exception{long deadline=SystemClock.uptimeMillis()+10000;while(node(label,false)==null&&SystemClock.uptimeMillis()<deadline)Thread.sleep(100);if(node(label,false)==null)throw new AssertionError("Screen did not become visible: "+label);waitForIdleSync();}
    android.view.accessibility.AccessibilityNodeInfo namedButton(android.view.accessibility.AccessibilityNodeInfo n,String label){if(n==null)return null;if(n.isVisibleToUser()&&n.isClickable()&&label.contentEquals(n.getText()==null?"":n.getText()))return n;for(int i=0;i<n.getChildCount();i++){android.view.accessibility.AccessibilityNodeInfo found=namedButton(n.getChild(i),label);if(found!=null)return found;}return null;}
    void nav(String label)throws Exception{getUiAutomation().clearCache();android.view.accessibility.AccessibilityNodeInfo button=namedButton(getUiAutomation().getRootInActiveWindow(),label);if(button==null||!button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Missing navigation button: "+label);Thread.sleep(500);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object call(Object o,String name,Class<?>[] types,Object...args)throws Exception{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(o,args);}
    void set(Activity a,String field,String value){runOnMainSync(()->{try{((EditText)field(a,field)).setText(value);}catch(Exception e){throw new RuntimeException(e);}});}
    void action(Activity a,String name){runOnMainSync(()->{try{call(a,name,new Class<?>[]{});}catch(Exception e){throw new RuntimeException(e);}});}
    void setupAndLayout()throws Exception{
        SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);int oldStep=prefs.getInt("setup_step",0);boolean oldConsent=prefs.getBoolean("cloud_consent",false),oldComplete=prefs.getBoolean("setup_complete",false);Activity current=null;
        try{
            shell("pm grant de.denkfrequenz.vokio android.permission.RECORD_AUDIO");shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            prefs.edit().putInt("setup_step",0).putBoolean("cloud_consent",true).commit();
            current=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.SetupActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(500);shot("setup-welcome");check(node("Diktat-Beispiel: Bin in 10 Minuten da. Bereit für dein Textfeld.",false)!=null,"welcome example uses digits");final Activity welcome=current;runOnMainSync(welcome::finish);
            current=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.SetupActivity").putExtra("step",3).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(500);shot("setup-permissions");
            tap("Weiter zum Start");shot("setup-finish");prefs.edit().putBoolean("cloud_consent",false).commit();tap("Einrichtung abschließen");
            check(!current.isFinishing()&&node("Die Zustimmung zur Datenübertragung fehlt noch.",false)!=null,"missing prerequisite stays on final step and identifies the cause");shot("setup-finish-blocked");
            prefs.edit().putBoolean("cloud_consent",true).commit();ActivityMonitor monitor=addMonitor("de.sascha.voice.MainActivity",null,false);tap("Einrichtung abschließen");Activity settings=waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);check(settings!=null&&prefs.getBoolean("setup_complete",false),"setup completes and opens settings");awaitVisible("Sprache & KI");check(node("Einstellungen",false)!=null,"completion returns to settings instead of the previous setup step");shot("setup-completed");current=settings;
            tap("Sprache & KI");shot("voice-settings");seek("In Android verwalten");shot("voice-settings-permissions");seek("Mikrofontest starten");shot("voice-settings-microphone");
            shell("input keyevent 4");Thread.sleep(400);nav("Diktieren");shot("dictation-home");tap("Tastatur ausprobieren");Thread.sleep(700);shot("dictation-trial");shell("input keyevent 4");Thread.sleep(400);nav("Verlauf");Thread.sleep(700);shot("history");
        }finally{prefs.edit().putInt("setup_step",oldStep).putBoolean("cloud_consent",oldConsent).putBoolean("setup_complete",oldComplete).commit();if(current!=null){final Activity end=current;runOnMainSync(end::finish);}}
    }
    @Override public void onStart(){Bundle result=new Bundle();Object vault=null;String saved=null;Activity a=null;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            a=startActivitySync(getTargetContext().getPackageManager().getLaunchIntentForPackage(getTargetContext().getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));Thread.sleep(500);
            waitForIdleSync();vault=field(a.getApplication(),"vault");
            for(int i=0;i<60;i++){saved=(String)call(vault,"get",new Class<?>[]{String.class},"providers");if(saved!=null&&!saved.isEmpty())break;Thread.sleep(100);}
            org.json.JSONObject initial=new org.json.JSONObject(saved);boolean preset=false;for(int i=0;i<initial.getJSONArray("accounts").length();i++)preset|=initial.getJSONArray("accounts").getJSONObject(i).optBoolean("preset");check(preset,"fixed private account installed");
            check(a.getClass().getName().equals("de.sascha.voice.MainActivity"),"launcher directly opens main activity without intro");check(node("Einstellungen",false)!=null,"launcher shows settings");shot("direct-settings");final Activity launched=a;runOnMainSync(launched::finish);
            if(!accountsOnly)setupAndLayout();
            a=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.ProviderAccountsActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(600);
            check(seek("OpenAI · Schlüssel fest hinterlegt")!=null&&node("Mein OpenAI",false)!=null,"fixed account visible without exposing key");shot("providers-overview");
            seek("Zugang hinzufügen");tap("Zugang hinzufügen");set(a,"name","Fixture Ersatz");set(a,"key","synthetic-fixture-key");shot("providers-add");action(a,"save");Thread.sleep(500);
            org.json.JSONObject added=new org.json.JSONObject((String)call(vault,"get",new Class<?>[]{String.class},"providers"));check(added.getJSONArray("accounts").length()==initial.getJSONArray("accounts").length()+1,"additional access saved alongside fixed account");check(added.getJSONArray("speechOrder").length()==initial.getJSONArray("speechOrder").length()+1&&added.getJSONArray("textOrder").length()==initial.getJSONArray("textOrder").length()+1,"new access defaults to backup for both roles");
            seek("Bearbeiten: Fixture Ersatz");tap("Bearbeiten: Fixture Ersatz");final Activity editor=a;runOnMainSync(()->{try{RadioGroup role=(RadioGroup)field(editor,"textRole");role.check(role.getChildAt(0).getId());}catch(Exception e){throw new RuntimeException(e);}});action(a,"save");Thread.sleep(400);
            org.json.JSONObject selected=new org.json.JSONObject((String)call(vault,"get",new Class<?>[]{String.class},"providers"));check(!selected.getJSONArray("textOrder").getString(0).equals(selected.getJSONArray("speechOrder").getString(0)),"text primary changes independently of speech");
            seek("Eigennamen & Fachwörter");tap("Eigennamen & Fachwörter");shot("providers-vocabulary");
            result.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.getClass().getSimpleName());result.putString("failure_location",java.util.Arrays.toString(failure.getStackTrace()));try{shot("providers-failure");}catch(Exception ignored){}}
        finally{try{if(vault!=null&&saved!=null)call(vault,"put",new Class<?>[]{String.class,String.class},"providers",saved);}catch(Exception ignored){result.putString("restore","failed");}if(a!=null){final Activity end=a;runOnMainSync(end::finish);}}
        result.putString("passed_checks",String.join("; ",passed));result.putString("failed_checks",String.join("; ",failed));finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
