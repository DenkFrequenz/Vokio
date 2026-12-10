package de.vokio.fixture;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.accessibility.*;
import java.lang.reflect.*;
import java.util.*;

/** Real controls, real input connection, no uploaded audio. Records are cancelled before processing. */
public class PersonalizationInstrumentation extends TypingInstrumentation {
    Activity activity;
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object staticField(String type,String name)throws Exception{Field f=Class.forName(type).getDeclaredField(name);f.setAccessible(true);return f.get(null);}
    AccessibilityNodeInfo actionable(AccessibilityNodeInfo n,String label){
        if(n==null)return null;
        if(n.isVisibleToUser()&&(label.contentEquals(n.getText()==null?"":n.getText())||label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription()))){
            AccessibilityNodeInfo a=n;while(a!=null){if(a.isClickable())return a;a=a.getParent();}
        }
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo a=actionable(n.getChild(i),label);if(a!=null)return a;}return null;
    }
    @Override void tap(String label)throws Exception{for(int attempt=0;attempt<10;attempt++){
        getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo a=actionable(w.getRoot(),label);if(a!=null&&a.performAction(AccessibilityNodeInfo.ACTION_CLICK)){Thread.sleep(500);return;}}
        scroll(getUiAutomation().getRootInActiveWindow());Thread.sleep(250);
    }throw new AssertionError("No actionable control: "+label);}
    void await(String text)throws Exception{long end=SystemClock.uptimeMillis()+12000;while(node(text,false)==null&&SystemClock.uptimeMillis()<end)Thread.sleep(100);if(node(text,false)==null)throw new AssertionError("Not visible: "+text);}
    void main()throws Exception{
        if(activity!=null){final Activity old=activity;runOnMainSync(old::finish);}
        activity=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.MainActivity").putExtra("sparky_page","settings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        await("Sprache & KI");
    }
    void resume()throws Exception{shell("input keyevent 3");Thread.sleep(200);shell("am start -n de.denkfrequenz.vokio/de.sascha.voice.MainActivity");Thread.sleep(800);}
    void editor()throws Exception{
        shell("am start -W -n de.vokio.fixture/.EditorActivity");
        long end=SystemClock.uptimeMillis()+12000;boolean ready=false;
        while(SystemClock.uptimeMillis()<end){
            shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --ei type 131073");
            Thread.sleep(400);
            try{if("Test ".equals(text())){ready=true;break;}}catch(AssertionError ignored){}
        }
        if(!ready)throw new AssertionError("Fixture editor not ready");
        Thread.sleep(400);layout();
    }
    void defaults(){getTargetContext().getSharedPreferences("vokio_toolbar",0).edit().putInt("version",2).putString("actions","undo,copy,paste,translate,dictate").putBoolean("show_labels",false).commit();}
    void cancel()throws Exception{await("Diktat abbrechen");tap("Diktat abbrechen");long end=SystemClock.uptimeMillis()+10000;while(!"idle".equals(field(getTargetContext().getApplicationContext(),"phase"))&&SystemClock.uptimeMillis()<end)Thread.sleep(100);}
    void recording(String language)throws Exception{
        await("Diktat beenden");Object service=staticField("de.sascha.voice.RecordingService","active");
        check(service!=null&&language.equals(field(service,"outputLanguage")),"recording captures "+language);
        cancel();
    }
    AccessibilityNodeInfo editable(AccessibilityNodeInfo n){if(n==null)return null;if(n.isEditable()&&n.isVisibleToUser())return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo a=editable(n.getChild(i));if(a!=null)return a;}return null;}
    void restore(SharedPreferences p,Map<String,?> values){SharedPreferences.Editor e=p.edit().clear();for(Map.Entry<String,?> x:values.entrySet()){Object v=x.getValue();if(v instanceof Boolean)e.putBoolean(x.getKey(),(Boolean)v);else if(v instanceof Integer)e.putInt(x.getKey(),(Integer)v);else if(v instanceof Long)e.putLong(x.getKey(),(Long)v);else if(v instanceof String)e.putString(x.getKey(),(String)v);}e.commit();}
    @Override public void onStart(){Bundle out=new Bundle();SharedPreferences toolbar=getTargetContext().getSharedPreferences("vokio_toolbar",0),appearance=getTargetContext().getSharedPreferences("vokio_appearance",0),prefs=getTargetContext().getSharedPreferences("settings",0);
        Map<String,?> savedToolbar=new HashMap<>(toolbar.getAll()),savedAppearance=new HashMap<>(appearance.getAll());boolean background=prefs.getBoolean("background_audio",true),consent=prefs.getBoolean("cloud_consent",false);
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            shell("pm grant de.denkfrequenz.vokio android.permission.RECORD_AUDIO");prefs.edit().putBoolean("background_audio",false).putBoolean("cloud_consent",true).commit();defaults();
            main();shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            tap("Tastaturstatus");await("Aktiviert und als Standard ausgewählt");
            check(node("In Android aktivieren",false)==null&&node("Vokio auswählen",false)==null,"ready state has no setup actions");shot("48-status-ready");
            shell("ime disable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");resume();await("In Android aktivieren");
            check(node("Vokio auswählen",false)==null,"disabled state offers activation only");
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");resume();await("Vokio auswählen");check(node("In Android aktivieren",false)==null,"enabled state offers selection only");
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");resume();await("Aktiviert und als Standard ausgewählt");check(node("Vokio auswählen",false)==null,"selection refresh removes completed action");
            main();tap("Sprachen & Layouts");await("Sprache hinzufügen");shot("48-languages");tap("Sprache hinzufügen");await("Englisch hinzufügen");
            check(node("Deutsch bereits hinzugefügt",false)!=null,"German default is in the list");check(node("Japanisch",false)==null&&node("Default language pack",false)==null,"ordinary picker has no technical package list");shot("48-language-picker");
            tap("Englisch hinzufügen");Thread.sleep(600);editor();check(bounds("y").centerY()<bounds("z").centerY(),"English selection applies QWERTY to real keys");shot("48-keyboard-english");
            main();tap("Sprachen & Layouts");await("Deutsch");tap("Deutsch");tap("Englisch entfernen");tap("Entfernen");Thread.sleep(500);
            main();tap("Tastaturdesign");await("Nacht");tap("Nacht");seek("Sehr rund");tap("Sehr rund");check(appearance.getInt("radius",0)==24&&appearance.getInt("keys",0)==0xff242832,"color and shape controls persist");shot("48-design-controls");
            editor();android.graphics.Bitmap image=getUiAutomation().takeScreenshot();android.graphics.Rect key=bounds("a");int actual=image.getPixel(key.centerX(),key.top+key.height()/5);image.recycle();check((actual&0xffffff)==0x242832,"real keyboard renders chosen key color");shot("48-keyboard-night-round");
            main();tap("Tastaturdesign");await("Vokio");tap("Vokio");seek("Rund");tap("Rund");
            main();seek("Leiste & Kurzbefehle");tap("Leiste & Kurzbefehle");await("Einfügen nach vorn");tap("Einfügen nach vorn");check(toolbar.getString("actions","").startsWith("undo,paste,copy"),"visible shortcut order persists");
            tap("Kopieren entfernen");check(!toolbar.getString("actions","").contains("copy"),"shortcut can be removed");seek("Kopieren hinzufügen");tap("Kopieren hinzufügen");check(toolbar.getString("actions","").endsWith("copy"),"shortcut can be added");
            main();seek("Leiste & Kurzbefehle");tap("Leiste & Kurzbefehle");await("Deine Werkzeugleiste");shot("48-toolbar-settings");
            tap("Diktieren");await("Diktieren beschriften");AccessibilityNodeInfo input=editable(getUiAutomation().getRootInActiveWindow());
            if(input==null)throw new AssertionError("No shortcut label input");Bundle name=new Bundle();name.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Sprechen");input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,name);tap("Speichern");
            check("Sprechen".equals(toolbar.getString("label_dictate","")),"custom label saved through settings dialog");
            defaults();toolbar.edit().putBoolean("show_labels",true).commit();editor();await("Sprechen");check(node("Diktieren",true)!=null,"custom label retains accessible dictation action");shot("48-keyboard-labels");
            command("select-all");tap("Kopieren");reset(131073);tap("Einfügen");expect("Test Test ","copy and paste shortcuts edit the actual field");tap("Rückgängig");expect("Test ","undo shortcut reverses pasted text");
            tap("Übersetzen");await("Sprechen & übersetzen");tap("Spanisch");tap("Weiter · Sprechen");recording("Spanisch");
            check("Spanisch".equals(prefs.getString("translation_target","")),"translation target remembered independently");
            tap("Diktieren");recording("Deutsch");
            tap("Übersetzen");await("Sprechen & übersetzen");shot("48-translate");tap("Abbrechen");check("idle".equals(field(getTargetContext().getApplicationContext(),"phase")),"closing target picker never starts recording");
            defaults();editor();shot("48-keyboard-final");check(bounds("z").centerY()<bounds("y").centerY(),"German QWERTZ remains after restoring language");
            out.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable failure){out.putString("status","failed");out.putString("failure",failure.toString());out.putString("location",Arrays.toString(failure.getStackTrace()));try{shot("48-failure");}catch(Exception ignored){}}
        finally{restore(toolbar,savedToolbar);restore(appearance,savedAppearance);prefs.edit().putBoolean("background_audio",background).putBoolean("cloud_consent",consent).commit();if(activity!=null){final Activity a=activity;runOnMainSync(a::finish);}}
        out.putString("passed_checks",String.join("; ",passed));out.putString("failed_checks",String.join("; ",failed));finish("passed".equals(out.getString("status"))?-1:0,out);
    }
}
