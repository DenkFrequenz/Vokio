package de.vokio.fixture;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Rect;
import android.view.*;
import android.view.accessibility.*;
import java.io.*;
import java.util.*;

/** Black-box typing through touchscreen events on the installed release keyboard. */
public class TypingInstrumentation extends Instrumentation {
    final List<String> passed=new ArrayList<>(),failed=new ArrayList<>();
    final Map<Character,Rect> keys=new HashMap<>();
    final List<Long> latencies=new ArrayList<>();
    boolean baseline,quick; Boolean originalAutoSpace, originalSuggestions;
    String savedToolbar;boolean toolbarSaved;
    /** Chooses the shortcuts next to the microphone exactly as the settings editor stores them. */
    void toolbar(String ids){SharedPreferences p=getTargetContext().getSharedPreferences("vokio_toolbar",0);if(!toolbarSaved){savedToolbar=p.getString("actions",null);toolbarSaved=true;}p.edit().putString("actions",ids).commit();}
    void restoreToolbar(){if(!toolbarSaved)return;SharedPreferences.Editor e=getTargetContext().getSharedPreferences("vokio_toolbar",0).edit();if(savedToolbar==null)e.remove("actions");else e.putString("actions",savedToolbar);e.commit();toolbarSaved=false;}
    Object learningVault; String savedLearning;
    Object vault(String method,Class<?>[] types,Object... values)throws Exception{java.lang.reflect.Method m=learningVault.getClass().getDeclaredMethod(method,types);m.setAccessible(true);return m.invoke(learningVault,values);}
    String learned()throws Exception{return String.valueOf(vault("get",new Class<?>[]{String.class},"typing_predictions"));}
    void isolateLearning()throws Exception{waitForIdleSync();Object app=getTargetContext().getApplicationContext();java.lang.reflect.Field f=app.getClass().getDeclaredField("vault");f.setAccessible(true);learningVault=f.get(app);if(learningVault==null)throw new AssertionError("Target application vault not initialized");savedLearning=learned();vault("put",new Class<?>[]{String.class,String.class},"typing_predictions","");}
    void personalLearning()throws Exception{
        SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);prefs.edit().putBoolean("keyboard_learning",true).commit();
        for(int i=0;i<3;i++)correction("nachrihct","Nachricht",' ');
        Thread.sleep(700);String data=learned();check(data.isEmpty()||!new org.json.JSONObject(data).getJSONObject("counts").has("de\tnachricht"),"automatic corrections do not teach themselves as user input");
        prefs.edit().putBoolean("keyboard_autocorrect",false).commit();
        for(int i=0;i<3;i++){reset(131073);type("ich mag pizza ");}
        for(int i=0;i<6;i++){reset(131073);type("sie mag nudeln ");}
        for(int i=0;i<3;i++){reset(131073);type("mit vokio ");}
        Thread.sleep(700);reset(131073);type("ich mag ");Thread.sleep(500);
        check(node("pizza",true)!=null,"personally learned two-word continuation visible");
        Rect pizza=bounds("pizza"),nudeln=bounds("nudeln");check(pizza.centerX()<nudeln.centerX(),"specific context outranks more frequent single-word continuation");
        keys.put('$',pizza);press('$');expect("Test ich mag pizza","learned next-word suggestion inserts the intended continuation");
        prefs.edit().putBoolean("keyboard_autocorrect",true).commit();
        correction("mit vokio","mit vokio",' ');
        reset(131073);type("mit vokip");Thread.sleep(500);check(node("vokio",true)!=null,"personal typo correction displayed before space");press(' ');expect("Test mit vokio ","personal typo corrected automatically without selecting suggestion");
        press('\b');expect("Test mit vokip","personal correction undo");press(' ');expect("Test mit vokip ","personal correction reversal respected");
        reset(33);type("geheimwort ");Thread.sleep(500);
        check(!new org.json.JSONObject(learned()).getJSONObject("counts").has("de\tgeheimwort"),"email field excluded from learning");
        shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --ei type 131073 --ei options 16777216");Thread.sleep(600);layout();type("ich mag ");Thread.sleep(500);
        check(node("pizza",true)==null,"no-personalized-learning editor hides personal suggestions");type("privatwort ");Thread.sleep(500);
        check(!new org.json.JSONObject(learned()).getJSONObject("counts").has("de\tprivatwort"),"no-personalized-learning editor excluded from learning");
        prefs.edit().putBoolean("keyboard_learning",false).commit();
        reset(131073);type("ich mag ");Thread.sleep(500);check(node("pizza",true)==null,"disabled personalization stops learned suggestions");
    }
    void shell(String cmd)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd))){byte[] b=new byte[4096];while(in.read(b)!=-1){}}}
    AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){if(n==null)return null;if(n.isVisibleToUser()&&(label.contentEquals(n.getText()==null?"":n.getText())||label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription())))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo a=find(n.getChild(i),label);if(a!=null)return a;}return null;}
    AccessibilityNodeInfo node(String label,boolean ime){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){if(ime&&w.getType()!=AccessibilityWindowInfo.TYPE_INPUT_METHOD)continue;AccessibilityNodeInfo n=find(w.getRoot(),label);if(n!=null)return n;}return null;}
    String text()throws Exception{
        // Android can hide sensitive fields from accessibility. Read only this
        // separate fixture's synthetic EditText; never inspect another app.
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op read-typing"))){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)bytes.write(b,0,n);
            String reply=bytes.toString("UTF-8");int start=reply.lastIndexOf("data=\"");if(start<0)throw new AssertionError("No fixture editor result");return reply.substring(start+6,reply.lastIndexOf('"'));
        }
    }
    void expect(String expected,String label)throws Exception{Thread.sleep(250);String actual=text();(expected.equals(actual)?passed:failed).add(label+": "+actual);}
    Rect bounds(String label)throws Exception{AccessibilityNodeInfo n=node(label,true);if(n==null)throw new AssertionError("Missing key "+label);Rect r=new Rect();n.getBoundsInScreen(r);return r;}
    void layout()throws Exception{
        long end=SystemClock.uptimeMillis()+15000;String missing="";
        do{
            keys.clear();missing="";getUiAutomation().clearCache();
            AccessibilityNodeInfo root=null;
            for(AccessibilityWindowInfo w:getUiAutomation().getWindows())if(w.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD){root=w.getRoot();break;}
            for(char c:"qwertzuiopasdfghjklyxcvbnm.,".toCharArray()){
                AccessibilityNodeInfo n=find(root,String.valueOf(c));
                if(n==null){missing+=c;continue;}
                Rect r=new Rect();n.getBoundsInScreen(r);keys.put(c,r);
            }
            if(missing.isEmpty())break;Thread.sleep(150);
        }while(SystemClock.uptimeMillis()<end);
        if(!missing.isEmpty())throw new AssertionError("Keyboard layout not ready, missing: "+missing);
        Rect m=keys.get('m'),dot=keys.get('.');int width=getTargetContext().getResources().getDisplayMetrics().widthPixels;
        keys.put(' ',new Rect(width/2,dot.centerY(),width/2+2,dot.centerY()+2));
        keys.put('\b',new Rect((int)(width*.94),m.centerY(),(int)(width*.94)+2,m.centerY()+2));
    }
    void press(char c)throws Exception{
        Rect r=keys.get(c);if(r==null)throw new AssertionError("Unknown test key "+c);
        long t=SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,r.centerX(),r.centerY(),0);down.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(down,true);down.recycle();
        MotionEvent up=MotionEvent.obtain(t,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,r.centerX(),r.centerY(),0);up.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(up,true);up.recycle();
    }
    void type(String word)throws Exception{for(char c:word.toCharArray())press(c);}
    void reset(int type)throws Exception{shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --ei type "+type);if(!"Test ".equals(text()))throw new AssertionError("Fixture editor reset was not acknowledged");Thread.sleep(600);layout();}
    String label(String id){return getTargetContext().getString(getTargetContext().getResources().getIdentifier(id,"string",getTargetContext().getPackageName()));}
    String settingsLabel(String id){android.content.res.Configuration c=new android.content.res.Configuration(getTargetContext().getResources().getConfiguration());c.setLocale(java.util.Locale.GERMAN);android.content.Context localized=getTargetContext().createConfigurationContext(c);return localized.getString(localized.getResources().getIdentifier(id,"string",getTargetContext().getPackageName()));}
    void check(boolean ok,String label){(ok?passed:failed).add(label);}
    void tap(String label)throws Exception{AccessibilityNodeInfo n=node(label,false);while(n!=null){if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){Thread.sleep(500);return;}n=n.getParent();}throw new AssertionError("No clickable control: "+label);}
    boolean scroll(AccessibilityNodeInfo n){if(n==null)return false;if(n.isScrollable()&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i)))return true;return false;}
    AccessibilityNodeInfo seek(String label)throws Exception{for(int i=0;i<20;i++){AccessibilityNodeInfo n=node(label,false);if(n!=null)return n;scroll(getUiAutomation().getRootInActiveWindow());Thread.sleep(350);}throw new AssertionError("Missing setting "+label);}
    void autoSpace(boolean enabled)throws Exception{
        Activity a=startActivitySync(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("ui://florisboard/settings/typing")).addCategory(Intent.CATEGORY_BROWSABLE).setClassName(getTargetContext(),"dev.patrickgold.florisboard.app.FlorisAppActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));Thread.sleep(1200);
        try{String title=settingsLabel("pref__correction__auto_space_punctuation__label");AccessibilityNodeInfo n=seek(title);while(n!=null&&!n.isCheckable())n=n.getParent();if(n==null)throw new AssertionError("No punctuation switch");if(originalAutoSpace==null)originalAutoSpace=n.isChecked();if(n.isChecked()!=enabled)tap(title);}
        finally{runOnMainSync(()->a.finish());}
        shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(700);
    }
    void suggestions(boolean enabled)throws Exception{
        Activity a=startActivitySync(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("ui://florisboard/settings/typing")).addCategory(Intent.CATEGORY_BROWSABLE).setClassName(getTargetContext(),"dev.patrickgold.florisboard.app.FlorisAppActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));Thread.sleep(1200);
        try{String title=settingsLabel("pref__suggestion__enabled__label");AccessibilityNodeInfo n=seek(title);while(n!=null&&!n.isCheckable())n=n.getParent();if(n==null)throw new AssertionError("No suggestion switch");if(originalSuggestions==null)originalSuggestions=n.isChecked();if(n.isChecked()!=enabled)tap(title);}
        finally{runOnMainSync(()->a.finish());}
        shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(700);
    }
    void toggleCorrection(boolean enabled)throws Exception{
        reset(131073);tap("Alle Werkzeuge");tap("Schreibwerkzeuge");Thread.sleep(400);
        AccessibilityNodeInfo toggle=node("Rechtschreibkorrektur",true);if(toggle==null)throw new AssertionError("No correction action in toolbar");
        check((enabled?"Aus":"Ein").contentEquals(toggle.getStateDescription()),"toolbar exposes current correction state");tap("Rechtschreibkorrektur");
        check(getTargetContext().getSharedPreferences("settings",0).getBoolean("keyboard_autocorrect",!enabled)==enabled,"real toolbar toggle persisted "+enabled);
        if(node("Zur Tastatur",true)!=null)tap("Zur Tastatur");
    }
    void command(String op)throws Exception{shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op "+op);Thread.sleep(200);}
    void clipboardUnchanged(String label)throws Exception{
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op check-clipboard"))){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);check(out.toString("UTF-8").contains("data=\"unchanged\""),label);}
    }
    void editorSafety()throws Exception{
        // Copy, cut and paste are tapped where the user has them: directly in the microphone row.
        reset(131073);command("seed-clipboard");tap("Kopieren");tap("Ausschneiden");expect("Test ","copy/cut without selection preserves editor");clipboardUnchanged("copy/cut without selection preserves clipboard");
        for(int kind:new int[]{129,225,18}){
            shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text 12345 --ei type "+kind);Thread.sleep(700);command("select-all");tap("Kopieren");tap("Ausschneiden");expect("12345","password or PIN cannot be cut: "+kind);clipboardUnchanged("password or PIN cannot be copied: "+kind);
        }
        reset(131073);command("select-all");tap("Ausschneiden");expect("","selected text can still be cut");tap("Einfügen");expect("Test ","selected text can still be pasted");
        reset(131073);type("tasatur ");expect("Test Tastatur ","correction before rejected undo");command("reject-commit");press('\b');expect("Test Tastatur ","rejected undo never deletes the corrected word");press('\b');expect("Test Tastatur","ordinary backspace works after rejected undo");
        command("restore-clipboard");
    }
    void correction(String typed,String expected,char separator)throws Exception{
        reset(131073);type(typed);long t=SystemClock.uptimeMillis();press(separator);expect("Test "+expected+separator,typed+" correction on "+separator);latencies.add(SystemClock.uptimeMillis()-t-250);
    }
    void shot(String name)throws Exception{waitForIdleSync();Thread.sleep(350);File d=getTargetContext().getExternalFilesDir("typing-tests");d.mkdirs();android.graphics.Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream out=new FileOutputStream(new File(d,name+".png"))){b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    public void onCreate(Bundle args){super.onCreate(args);baseline=args!=null&&"true".equals(args.getString("baseline"));quick=args!=null&&"true".equals(args.getString("quick"));start();}
    public void onStart(){Bundle result=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);boolean had=prefs.contains("keyboard_autocorrect"),old=prefs.getBoolean("keyboard_autocorrect",true),hadLearning=prefs.contains("keyboard_learning"),oldLearning=prefs.getBoolean("keyboard_learning",true);
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            prefs.edit().putBoolean("keyboard_autocorrect",true).putBoolean("keyboard_learning",false).commit();isolateLearning();toolbar("copy,cut,paste,tools");String ime=getTargetContext().getPackageName()+"/de.sascha.voice.SparkyInputMethodService";shell("ime enable "+ime);shell("ime set "+ime);shell("am start -W -n de.vokio.fixture/.EditorActivity");Thread.sleep(2000);
            correction("tasatur","Tastatur",' ');correction("funktioneirt","funktioniert",' ');correction("nachrihct","Nachricht",' ');
            shot("corrected");
            if(!baseline){
                for(String[] pair:new String[][]{{"atnworetn","antworten"},{"abreietn","arbeiten"},{"afugaebn","Aufgaben"},{"bseteleln","bestellen"},{"etnschuldignug","Entschuldigung"}})correction(pair[0],pair[1],' ');
                correction("bseteleln","bestellen",'.');press('\b');expect("Test bseteleln","two-slip correction can be undone");
                reset(131073);type("bseteleln afugaebn atnworetn ");expect("Test bestellen Aufgaben antworten ","rapid consecutive words with two slips each");
                if(!quick){
                reset(131073);type("nachrihct");Thread.sleep(500);check(node("Nachricht",true)!=null,"current spelling suggestion visible before committing");press(' ');expect("Test Nachricht ","suggestion and automatic commit agree");
                reset(131073);type("nachr");Thread.sleep(400);type("ihct");Thread.sleep(500);
                keys.put('$',bounds("Nachricht"));press('$');expect("Test Nachricht","touch commits visible updated correction, not stale prefix suggestion");
                reset(131073);type("nachr");Thread.sleep(400);type("ihct");Thread.sleep(500);
                tap("Nachricht");expect("Test Nachricht","accessibility action commits current suggestion");
                reset(131073);type("nachrihct");Thread.sleep(500);
                Rect held=bounds("Nachricht");long downTime=SystemClock.uptimeMillis();
                MotionEvent heldDown=MotionEvent.obtain(downTime,downTime,MotionEvent.ACTION_DOWN,held.centerX(),held.centerY(),0);heldDown.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(heldDown,true);heldDown.recycle();
                command("append-letter");Thread.sleep(500);
                MotionEvent heldUp=MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,held.centerX(),held.centerY(),0);heldUp.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(heldUp,true);heldUp.recycle();
                expect("Test nachrihctx","changed suggestion during held touch never commits a different word");
                reset(131073);type("guten");press(' ');Thread.sleep(500);check(node("Morgen",true)!=null,"contextual next-word prediction visible");keys.put('$',bounds("Morgen"));press('$');expect("Test guten Morgen","tap on next-word prediction inserts it");
                correction("morgrn","morgen",' ');correction("tasatur","Tastatur",'.');
                press('\b');expect("Test tasatur","backspace restores original after punctuation");press(' ');expect("Test tasatur ","explicit reversal is respected");
                correction("nachrihct","Nachricht",' ');press('\b');expect("Test nachrihct","backspace restores original after space");
                reset(131073);type("ich morgen");press(' ');expect("Test ich morgen ","valid words preserved");
                reset(131073);type("xqzvokio");press(' ');expect("Test xqzvokio ","unknown name preserved");
                toggleCorrection(false);correction("tasatur","tasatur",' ');toggleCorrection(true);correction("tasatur","Tastatur",' ');
                reset(131073);type("udn nciht dsa");press(' ');expect("Test und nicht das ","consecutive common transpositions in actual editor");
                for(String[] pair:new String[][]{{"einfachh","einfach"},{"falschh","falsch"},{"telefoniern","telefonieren"},{"abschikcen","abschicken"},{"aktualisierne","aktualisieren"},{"entsprechendd","entsprechend"},{"ich kan","ich kann"},{"du has","du hast"},{"ich wei","ich weiß"},{"vielen danl","vielen Dank"}})correction(pair[0],pair[1],' ');
                reset(131073);shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text Besprech --ei type 131073");Thread.sleep(600);layout();type("ugn");press(' ');expect("Besprechung ","capitalized noun transposition corrected in actual editor");
                suggestions(false);reset(131073);type("einfachh");Thread.sleep(400);check(node("einfach",true)==null,"disabled word suggestions remain hidden even when emoji suggestions are enabled");press(' ');expect("Test einfach ","automatic correction with hidden word suggestions");press('\b');expect("Test einfachh","undo with hidden suggestion bar");suggestions(originalSuggestions);
                autoSpace(true);reset(131073);type("tasatur");press('.');expect("Test Tastatur. ","correction with automatic punctuation spacing");press('\b');expect("Test tasatur","undo also removes automatic punctuation space");autoSpace(originalAutoSpace);
                reset(145);type("tasatur");press(' ');expect("Test tasatur ","visible password preserved");
                reset(131073);shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text mail@ --ei type 131073");Thread.sleep(600);layout();type("tasatur.");expect("mail@tasatur.","email token preserved inside ordinary message");
                reset(131073);shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text www. --ei type 131073");Thread.sleep(600);layout();type("tasatur.");expect("www.tasatur.","domain token preserved inside ordinary message");
                reset(33);type("tasatur");press(' ');expect("Test tasatur ","email field preserved");
                reset(17);type("tasatur");press(' ');expect("Test tasatur ","URL field preserved");
                reset(524289);type("tasatur");press(' ');expect("Test tasatur ","no-suggestions editor preserved");
                editorSafety();
                correction("bescheidgben","bescheidgben",' ');
                personalLearning();
                }
            }
            result.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable e){result.putString("status","failed");result.putString("failure",e.toString());}
        finally{restoreToolbar();try{command("restore-clipboard");prefs.edit().putBoolean("keyboard_learning",false).commit();Thread.sleep(1000);if(savedLearning!=null)vault("put",new Class<?>[]{String.class,String.class},"typing_predictions",savedLearning);shot("final");if(originalAutoSpace!=null)autoSpace(originalAutoSpace);if(originalSuggestions!=null)suggestions(originalSuggestions);}catch(Exception e){result.putString("cleanup","failed: "+e);}SharedPreferences.Editor edit=prefs.edit();if(had)edit.putBoolean("keyboard_autocorrect",old);else edit.remove("keyboard_autocorrect");if(hadLearning)edit.putBoolean("keyboard_learning",oldLearning);else edit.remove("keyboard_learning");edit.commit();}
        result.putString("passed_checks",String.join("; ",passed));result.putString("failed_checks",String.join("; ",failed));result.putInt("checks",passed.size()+failed.size());result.putString("separator_touch_to_visible_ms",latencies.toString());finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
