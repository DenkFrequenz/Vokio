package de.vokio.fixture;
import android.app.*;
import android.os.*;
import android.content.*;
import android.view.*;
import android.view.accessibility.*;
import java.util.*;

/** Manage expansions through actual app UI, then type using the installed IME. */
public final class ShortcutInstrumentation extends TypingInstrumentation {
    String phase; Activity manager;
    public void onCreate(Bundle args){phase=args.getString("phase","main");super.onCreate(args);}
    String saved(String key)throws Exception{return String.valueOf(vault("get",new Class<?>[]{String.class},key));}
    void saveRaw(String key,String value)throws Exception{vault("put",new Class<?>[]{String.class,String.class},key,value);}
    void attachVault()throws Exception{Object app=getTargetContext().getApplicationContext();java.lang.reflect.Field f=app.getClass().getDeclaredField("vault");f.setAccessible(true);learningVault=f.get(app);}
    void open()throws Exception{manager=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.TextShortcutsActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(800);}
    void openViaSettings()throws Exception{
        SharedPreferences p=getTargetContext().getSharedPreferences("settings",0);boolean had=p.contains("setup_complete"),old=p.getBoolean("setup_complete",false);p.edit().putBoolean("setup_complete",true).commit();
        Activity owner=null;try{owner=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.MainActivity").putExtra("sparky_page","settings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(700);ActivityMonitor monitor=addMonitor("de.sascha.voice.TextShortcutsActivity",null,false);tapSeek("Textkürzel verwalten");manager=waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);check(manager!=null,"reachable through Vokio settings");}finally{if(had)p.edit().putBoolean("setup_complete",old).commit();else p.edit().remove("setup_complete").commit();if(owner!=null){Activity previous=owner;runOnMainSync(()->previous.finish());}}
    }
    void close()throws Exception{if(manager!=null)runOnMainSync(()->manager.finish());manager=null;shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(600);}
    // The fields are named by their visible caption (labelFor), no longer by a content description that would hide the typed text from TalkBack.
    boolean named(AccessibilityNodeInfo n,String label){if(label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription()))return true;AccessibilityNodeInfo caption=n.getLabeledBy();return caption!=null&&label.contentEquals(caption.getText()==null?"":caption.getText());}
    AccessibilityNodeInfo findField(AccessibilityNodeInfo n,String label){if(n==null)return null;if(n.isVisibleToUser()&&n.isEditable()&&named(n,label))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=findField(n.getChild(i),label);if(found!=null)return found;}return null;}
    AccessibilityNodeInfo field(String label)throws Exception{for(int i=0;i<12;i++){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo n=findField(w.getRoot(),label);if(n!=null)return n;}scroll(getUiAutomation().getRootInActiveWindow());Thread.sleep(200);}throw new AssertionError("Missing editable field "+label);}
    @Override AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){if(n==null)return null;if(n.isVisibleToUser()&&(label.equalsIgnoreCase(String.valueOf(n.getText()))||label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription())))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=find(n.getChild(i),label);if(found!=null)return found;}return null;}
    boolean up(AccessibilityNodeInfo n){if(n==null)return false;if(n.isScrollable()&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))return true;for(int i=0;i<n.getChildCount();i++)if(up(n.getChild(i)))return true;return false;}
    @Override AccessibilityNodeInfo seek(String label)throws Exception{AccessibilityNodeInfo n=node(label,false);if(n!=null)return n;for(int i=0;i<10;i++){if(!up(getUiAutomation().getRootInActiveWindow()))break;Thread.sleep(150);n=node(label,false);if(n!=null)return n;}return super.seek(label);}
    void set(String field,String value)throws Exception{AccessibilityNodeInfo n=field(field);Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b))throw new AssertionError("Cannot edit "+field);Thread.sleep(120);}
    void tapSeek(String label)throws Exception{seek(label);tap(label);}
    void add(String trigger,String text)throws Exception{tapSeek("Kürzel hinzufügen");set("Kürzel",trigger);set("Ersatztext",text);tapSeek("Kürzel speichern");check(node("Kürzel speichern",false)==null&&node("Textkürzel automatisch ersetzen",false)!=null,"saved and modal closed: "+trigger);}
    void prefill(String value,int type)throws Exception{shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text "+value+" --ei type "+type);Thread.sleep(500);layout();}
    void prefix(String value)throws Exception{
        // Actual symbol/number key touch, including ## prefixes.
        android.graphics.Rect dot=keys.get('.');keys.put('$',new android.graphics.Rect(40,dot.centerY(),42,dot.centerY()+2));press('$');Thread.sleep(300);
        for(char c:value.toCharArray()){keys.put(c,bounds(String.valueOf(c)));press(c);}Thread.sleep(200);
    }
    void verify()throws Exception{
        check(seek("Bearbeiten: #1")!=null,"#1 survives full process restart");check(saved("text_shortcuts").contains("mail@example.org"),"encrypted vault roundtrip persists text");
        shot("shortcut-tablet-list");tapSeek("Bearbeiten: peng");check("Fertiger Text".contentEquals(field("Ersatztext").getText()),"tablet editor with enlarged font remains usable");shot("shortcut-tablet-edit");tapSeek("Abbrechen");
        close();reset(131073);type("peng ");expect("Test Fertiger Text ","expanded after full process restart");
    }
    public void onStart(){Bundle result=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);boolean had=prefs.contains("keyboard_autocorrect"),old=prefs.getBoolean("keyboard_autocorrect",true),hadLearning=prefs.contains("keyboard_learning"),oldLearning=prefs.getBoolean("keyboard_learning",true);boolean backup=false;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);waitForIdleSync();attachVault();
            shell("ime disable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");prefs.edit().putBoolean("keyboard_learning",false).commit();
            if("verify".equals(phase)){backup=true;open();verify();}
            else{
                saveRaw("shortcuts_test_backup",saved("text_shortcuts"));backup=true;saveRaw("text_shortcuts","{broken");openViaSettings();Thread.sleep(300);check(seek("Erneut versuchen")!=null,"unreadable store offers retry without overwriting data");check(saved("text_shortcuts").equals("{broken"),"unreadable store preserved");saveRaw("text_shortcuts","");tap("Erneut versuchen");shot("shortcut-empty");
                check(node("Deine Kürzel,\ndein Tempo.",false)!=null,"empty state explains shortcuts");
                tapSeek("Kürzel hinzufügen");tapSeek("Kürzel speichern");check(node("Das Kürzel braucht 1 bis 64 Zeichen.",false)!=null,"empty shortcut rejected visibly");
                set("Kürzel","peng");set("Ersatztext","Fertiger Text");check(node("Das Kürzel braucht 1 bis 64 Zeichen.",false)==null,"validation message clears when editing");shot("shortcut-edit");tapSeek("Kürzel speichern");
                check(!getTargetContext().getSharedPreferences("vault",0).getAll().toString().contains("Fertiger Text"),"replacement is encrypted in persisted preferences");
                // Hold the existing serial storage queue to deterministically recreate during an in-flight save.
                tapSeek("Bearbeiten: peng");set("Ersatztext","Nach Rotation");
                java.util.concurrent.CountDownLatch entered=new java.util.concurrent.CountDownLatch(1),releaseSave=new java.util.concurrent.CountDownLatch(1);
                java.lang.reflect.Field ioField=Class.forName("de.sascha.voice.TextShortcuts").getDeclaredField("io");ioField.setAccessible(true);
                ((java.util.concurrent.ExecutorService)ioField.get(null)).execute(()->{entered.countDown();try{releaseSave.await(10,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}});
                entered.await(2,java.util.concurrent.TimeUnit.SECONDS);
                ActivityMonitor recreated=addMonitor("de.sascha.voice.TextShortcutsActivity",null,false);
                try{tapSeek("Kürzel speichern");runOnMainSync(()->manager.recreate());}finally{releaseSave.countDown();}
                manager=waitForMonitorWithTimeout(recreated,5000);removeMonitor(recreated);Thread.sleep(900);
                check(manager!=null&&node("Kürzel speichern",false)==null&&saved("text_shortcuts").contains("Nach Rotation"),"recreation during durable save returns to saved list");
                tapSeek("Bearbeiten: peng");set("Ersatztext","Fertiger Text");tapSeek("Kürzel speichern");
                add("kette","peng");add("lang",String.join("",Collections.nCopies(4000,"x")));add("#1","mail@example.org");add("##2","Guten Tag,\nviele Grüße 😊");shot("shortcut-list");
                tapSeek("Kürzel hinzufügen");set("Kürzel","PENG");set("Ersatztext","Duplikat");tapSeek("Kürzel speichern");check(node("Dieses Kürzel ist bereits vergeben.",false)!=null,"case-insensitive duplicate rejected");tapSeek("Abbrechen");tap("Verwerfen");
                tapSeek("Bearbeiten: peng");set("Ersatztext","\nEntwurf bleibt");tapSeek("Abbrechen");shot("shortcut-discard-dialog");shell("input keyevent 4");Thread.sleep(300);check("\nEntwurf bleibt".contentEquals(field("Ersatztext").getText()),"Back on discard dialog preserves exact draft including leading newline");tapSeek("Abbrechen");shell("input keyevent 111");Thread.sleep(300);check("\nEntwurf bleibt".contentEquals(field("Ersatztext").getText()),"Escape on discard dialog preserves draft");set("Ersatztext","Entwurf bleibt");runOnMainSync(()->manager.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));Thread.sleep(1100);check(field("Ersatztext")!=null,"editor accessible by scrolling in landscape");check("Entwurf bleibt".contentEquals(field("Ersatztext").getText()),"unsaved draft preserved on rotation");shot("shortcut-landscape");
                shell("settings put system accelerometer_rotation 0");shell("settings put system user_rotation 0");
                // Finish recreated activity through its own Back flow; open fresh portrait manager.
                tapSeek("Abbrechen");tap("Verwerfen");tapSeek("Zurück");open();runOnMainSync(()->manager.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));Thread.sleep(800);
                tapSeek("Bearbeiten: peng");set("Ersatztext","Geändert");tapSeek("Kürzel speichern");check(saved("text_shortcuts").contains("Geändert"),"edit durably saved");tapSeek("Bearbeiten: peng");set("Ersatztext","Fertiger Text");tapSeek("Kürzel speichern");
                add("loesch","Weg");tapSeek("Bearbeiten: loesch");tapSeek("Kürzel löschen");shot("shortcut-delete-dialog");tap("Behalten");check(saved("text_shortcuts").contains("loesch"),"cancel delete preserves entry");tapSeek("Kürzel löschen");tap("Löschen");check(!saved("text_shortcuts").contains("loesch"),"confirmed deletion persisted");
                close();prefs.edit().putBoolean("keyboard_autocorrect",true).commit();reset(131073);type("peng");expect("Test peng","no premature replacement");long time=SystemClock.uptimeMillis();press(' ');expect("Test Fertiger Text ","word expands on actual space");latencies.add(SystemClock.uptimeMillis()-time-250);shot("shortcut-expanded");press('\b');expect("Test peng","one backspace restores shortcut");press(' ');expect("Test peng ","undo suppresses immediate reexpansion");
                reset(131073);type("peng.");expect("Test Fertiger Text.","punctuation expands shortcut");press('\b');expect("Test peng","punctuation expansion undo");
                autoSpace(true);reset(131073);type("peng.");expect("Test Fertiger Text. ","shortcut respects punctuation spacing preference");press('\b');expect("Test peng","undo includes generated punctuation space");autoSpace(originalAutoSpace);
                reset(131073);type("peng");command("reject-commit");press(' ');expect("Test peng ","rejected expansion preserves shortcut and ordinary separator");press('\b');expect("Test peng","backspace after rejected expansion deletes only separator");
                reset(131073);type("peng");command("filter-commit");press(' ');expect("Test FERTIGER TEXT ","editor-filtered expansion retains cursor and avoids duplicate separator");press('\b');expect("Test FERTIGER TEXT","unverified filtered expansion has no false undo");
                reset(131073);type("kette ");expect("Test peng ","replacement is not recursively expanded");
                reset(131073);type("lang ");Thread.sleep(200);check(text().equals("Test "+String.join("",Collections.nCopies(4000,"x"))+" "),"4000-character replacement complete");press('\b');expect("Test lang","long replacement undo");
                prefill("PENG",131073);press(' ');expect("Fertiger Text ","uppercase shortcut matches literal replacement");
                reset(131073);type("superpeng ");expect("Test superpeng ","substring not expanded");
                reset(131073);prefix("#1");press(' ');expect("Test mail@example.org ","#1 typed with real symbol keys expands");layout();press('\b');expect("Test #1","symbol shortcut undo");press(' ');expect("Test #1 ","symbol undo respected");
                reset(131073);prefix("##2");press(' ');expect("Test Guten Tag,\nviele Grüße 😊 ","multiline Unicode replacement through actual symbol keys");layout();press('\b');expect("Test ##2","multiline replacement undo");
                reset(131073);prefix("#10");press(' ');expect("Test #10 ","longer prefix collision preserved");
                prefs.edit().putBoolean("keyboard_autocorrect",false).commit();reset(131073);type("peng ");expect("Test Fertiger Text ","works with autocorrection disabled");
                reset(33);type("peng ");expect("Test Fertiger Text ","works in email field");reset(145);type("peng ");expect("Test peng ","visible password excluded");reset(129);type("peng ");expect("Test peng ","hidden password excluded");
                reset(131073);type("peng");shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op cursor");Thread.sleep(300);press(' ');expect(" Test peng","cursor movement never expands unrelated suffix");
                reset(131073);type("peng");shell("input keyevent 66");Thread.sleep(300);expect("Test Fertiger Text\n","Enter completes shortcut");
                open();tapSeek("Textkürzel automatisch ersetzen");close();reset(131073);type("peng ");expect("Test peng ","global switch disables expansion");open();tapSeek("Textkürzel automatisch ersetzen");
                tapSeek("Kürzel hinzufügen");set("Kürzel","peng");AccessibilityNodeInfo edit=field("Kürzel");edit.performAction(AccessibilityNodeInfo.ACTION_FOCUS);edit.performAction(AccessibilityNodeInfo.ACTION_CLICK);Thread.sleep(500);layout();press(' ');check("peng ".contentEquals(field("Kürzel").getText()),"management fields do not expand their own shortcut");shell("input keyevent 4");Thread.sleep(250);tapSeek("Abbrechen");tap("Verwerfen");
                result.putString("status",failed.isEmpty()?"passed":"failed");
            }
            result.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable e){result.putString("status","failed");result.putString("failure",e.toString());try{shot("shortcut-failure");}catch(Exception ignored){}}
        finally{
            if(backup&&("verify".equals(phase)||!"passed".equals(result.getString("status"))))try{saveRaw("text_shortcuts",saved("shortcuts_test_backup"));saveRaw("shortcuts_test_backup","");}catch(Exception e){result.putString("cleanup","failed");}
            try{if(originalAutoSpace!=null)autoSpace(originalAutoSpace);}catch(Exception problem){result.putString("cleanup","failed");}
            SharedPreferences.Editor e=prefs.edit();if(had)e.putBoolean("keyboard_autocorrect",old);else e.remove("keyboard_autocorrect");if(hadLearning)e.putBoolean("keyboard_learning",oldLearning);else e.remove("keyboard_learning");e.commit();
        }
        result.putString("passed_checks",String.join("; ",passed));result.putString("failed_checks",String.join("; ",failed));result.putInt("checks",passed.size()+failed.size());result.putString("separator_touch_to_visible_ms",latencies.toString());finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
