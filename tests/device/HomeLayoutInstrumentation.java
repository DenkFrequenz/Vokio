package de.vokio.fixture;

import android.app.*;
import android.os.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.util.*;

/** Actual Android layout/navigation, with explicitly synthetic app/recovery states; no live audio claim. */
public final class HomeLayoutInstrumentation extends TypingInstrumentation {
    @Override android.view.accessibility.AccessibilityNodeInfo find(android.view.accessibility.AccessibilityNodeInfo n,String label){
        if(n==null)return null;
        android.view.accessibility.AccessibilityNodeInfo best=null;
        if(n.isVisibleToUser()&&(label.equalsIgnoreCase(String.valueOf(n.getText()))||label.equalsIgnoreCase(String.valueOf(n.getContentDescription()))))best=n;
        for(int i=0;i<n.getChildCount();i++){
            android.view.accessibility.AccessibilityNodeInfo match=find(n.getChild(i),label);
            if(match==null)continue;
            if(best==null)best=match;
            else if(label.length()==1){
                // A suggestion can have the same one-letter label as a key. Select
                // the actual key farther down the IME, not a candidate above it.
                android.graphics.Rect a=new android.graphics.Rect(),b=new android.graphics.Rect();
                best.getBoundsInScreen(a);match.getBoundsInScreen(b);
                if(b.centerY()>a.centerY())best=match;
            }
        }
        return best;
    }

    Activity home;Object app;String phase;
    /** Synthetic history record of the deletion check; real records are never touched. */
    static final String HISTORY_ID="f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1";
    final Map<String,Object> saved=new LinkedHashMap<>();
    public void onCreate(Bundle b){phase=b.getString("phase","main");super.onCreate(b);}
    Object get(Object target,String name)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    void set(Object target,String name,Object value)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);f.set(target,value);}
    Object call(Object target,String name,Class<?>[] types,Object...args)throws Exception{Method m=target.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(target,args);}
    View view(String id){return home.findViewById(home.getResources().getIdentifier(id,"id",home.getPackageName()));}
    void onMain(Runnable r){runOnMainSync(r);}
    void refresh(String state)throws Exception{onMain(()->{try{set(app,"phase",state);call(app,"changed",new Class<?>[]{});}catch(Exception e){throw new RuntimeException(e);}});Thread.sleep(350);}
    void shotHome(String name)throws Exception{waitForIdleSync();Thread.sleep(450);shot(name);}
    void click(String id)throws Exception{onMain(()->{View v=view(id);v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true);v.performClick();});Thread.sleep(600);}
    void launch()throws Exception{home=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));Thread.sleep(700);}
    public void onStart(){
        Bundle out=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);boolean existed=prefs.contains("setup_complete"),setup=prefs.getBoolean("setup_complete",false);
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            app=getTargetContext().getApplicationContext();for(String key:new String[]{"phase","message","result","original","recovery","recoveryAudio","recoveryInitialized","recoveryNotice","previewSaveFailed"})saved.put(key,get(app,key));
            ClassLoader loader=app.getClass().getClassLoader();Class<?> storage=Class.forName("de.sascha.voice.RecoveryJournal$Storage",true,loader),journal=Class.forName("de.sascha.voice.RecoveryJournal",true,loader);
            Object memory=Proxy.newProxyInstance(loader,new Class<?>[]{storage},(p,m,a)->m.getName().equals("read")?"":m.getName().equals("audioExists")?true:null);
            Constructor<?> constructor=journal.getDeclaredConstructor(storage);constructor.setAccessible(true);Object fixture=constructor.newInstance(memory);call(fixture,"load",new Class<?>[]{});
            onMain(()->{try{set(app,"recovery",fixture);set(app,"recoveryAudio",null);set(app,"recoveryInitialized",true);set(app,"recoveryNotice","");set(app,"result","");set(app,"original","");set(app,"message","Bereit.");set(app,"phase","idle");set(app,"previewSaveFailed",false);}catch(Exception e){throw new RuntimeException(e);}});
            prefs.edit().putBoolean("setup_complete",true).commit();launch();
            check(node(getTargetContext().getPackageManager().getPackageInfo(getTargetContext().getPackageName(),0).versionName,false)!=null,"home displays installed version");
            check(((TextView)view("dictate")).getText().toString().equals("Tastatur ausprobieren"),"selected keyboard offers trial instead of redundant picker");
            check(!view("abort_discard").isShown()&&!view("cancel").isShown(),"idle has no stop/discard actions");check(!view("recovery_card").isShown(),"empty recovery queue occupies no space");check(!view("preview").isShown(),"no empty result panel competes with main action");shotHome("home-ready-"+phase);
            click("dictate");check(view("home_trial").isShown()&&view("home_trial").hasFocus(),"trial action opens real input field");layout();for(char key:"hallo".toCharArray()){keys.put(key,bounds(String.valueOf(key)));press(key);waitForIdleSync();Thread.sleep(120);}Thread.sleep(300);check(((EditText)view("home_trial")).getText().toString().toLowerCase().contains("hallo"),"real Vokio key taps reach home trial field: "+((EditText)view("home_trial")).getText());android.graphics.Rect visible=new android.graphics.Rect();check(view("home_trial").getGlobalVisibleRect(visible)&&visible.height()==view("home_trial").getHeight(),"entire trial field remains visible above IME");shotHome("home-keyboard-"+phase);shell("input keyevent 4");Thread.sleep(400);
            if("main".equals(phase)){
                ActivityMonitor monitor=addMonitor("de.sascha.voice.MainActivity",null,false);shell("settings put system accelerometer_rotation 0");shell("settings put system user_rotation 1");Activity rotated=waitForMonitorWithTimeout(monitor,6000);removeMonitor(monitor);check(rotated!=null,"home recreated in landscape");if(rotated!=null)home=rotated;Thread.sleep(600);check(((EditText)view("home_trial")).getText().toString().toLowerCase().contains("hallo"),"trial draft preserved across rotation");shotHome("home-landscape");
                monitor=addMonitor("de.sascha.voice.MainActivity",null,false);shell("settings put system user_rotation 0");rotated=waitForMonitorWithTimeout(monitor,6000);removeMonitor(monitor);if(rotated!=null)home=rotated;Thread.sleep(500);
            }
            onMain(()->home.finish());launch();
            onMain(()->{try{set(app,"result","Dies ist ein fertiger Testtext.");set(app,"original","dies ist ein testtext");}catch(Exception e){throw new RuntimeException(e);}});refresh("idle");check(view("preview").isShown()&&view("copy_text").isEnabled()&&view("insert_text").isEnabled(),"finished result exposes copy and insertion");click("original_toggle");check(seek("Original")!=null,"original transcript can still be opened");shotHome("home-result-"+phase);onMain(()->{try{set(app,"result","");set(app,"original","");}catch(Exception e){throw new RuntimeException(e);}});refresh("idle");onMain(()->home.finish());launch();
            // History deletion with one synthetic record: cancelling keeps it, confirming removes it and returns to the list. Dated far ahead so it is listed first.
            Object history=get(app,"history");Class<?>[] one={String.class};
            call(history,"complete",new Class<?>[]{String.class,String.class,String.class,boolean.class,long.class,long.class},HISTORY_ID,"synthetisches original","Synthetischer Löschtest.",true,4102444800000L,0L);call(app,"historyChanged",new Class<?>[]{});
            click("nav_history");Thread.sleep(900);check(seek("Synthetischer Löschtest.")!=null,"synthetic record is listed in the history");check(view("history_clear").isShown(),"clearing the whole history is offered while it has records");
            click("history_clear");check(node("Gesamten Verlauf löschen?",false)!=null,"clearing the history requires confirmation");shotHome("history-clear-dialog-"+phase);tap("Behalten");Thread.sleep(400);check(call(history,"read",one,HISTORY_ID)!=null,"cancelled clearing keeps the record");
            seek("Synthetischer Löschtest.");tap("Synthetischer Löschtest.");for(int i=0;i<40&&view("history_delete")==null;i++)Thread.sleep(150);Thread.sleep(400);check(view("history_delete")!=null&&view("history_delete").isShown(),"record page offers deletion");shotHome("history-detail-"+phase);
            click("history_delete");check(node("Eintrag löschen?",false)!=null,"deleting a record requires confirmation");shotHome("history-delete-dialog-"+phase);tap("Behalten");Thread.sleep(400);check(call(history,"read",one,HISTORY_ID)!=null&&view("history_delete").isShown(),"cancelled deletion keeps the record and its page");
            click("history_delete");tap("Eintrag löschen");Thread.sleep(1200);boolean removed=false;try{call(history,"read",one,HISTORY_ID);}catch(InvocationTargetException gone){removed=true;}
            check(removed,"confirmed deletion removes the record from the store");check(get(home,"historyId")==null&&view("history_list")!=null&&node("Synthetischer Löschtest.",false)==null,"after deleting, the list is shown without the record");shotHome("history-after-delete-"+phase);click("nav_dictate");
            for(int i=0;i<5;i++)call(fixture,"retain",new Class<?>[]{String.class},"recording-layout-"+i+".wav");refresh("idle");check(view("recovery_card").isShown(),"saved recordings have separate area");check(!view("abort_discard").isShown(),"saved audio does not falsely expose active cancellation");check(!view("recovery_retry").isShown(),"recovery actions start collapsed");check(((TextView)view("recovery_toggle")).getText().toString().contains("5 Aufnahmen"),"collapsed recovery still shows the queue size");shotHome("home-recovery-"+phase);click("recovery_toggle");check(view("recovery_retry").isShown()&&view("recovery_discard").isShown(),"explicit disclosure exposes retry and discard");shotHome("home-recovery-open-"+phase);click("recovery_discard");check(node("Aufnahme verwerfen?",false)!=null,"discard still requires confirmation");tap("Behalten");check((Integer)call(fixture,"size",new Class<?>[]{})==5,"cancelled deletion preserves all five synthetic references");click("recovery_toggle");
            refresh("recording");check(view("cancel").isShown()&&view("abort_discard").isShown(),"active recording exposes cancellation controls");check(((TextView)view("dictate")).getText().toString().equals("Aufnahme stoppen"),"active recording exposes stop");shotHome("home-recording-"+phase);refresh("processing");check(!view("dictate").isEnabled(),"processing disables irrelevant main action");shotHome("home-processing-"+phase);refresh("idle");onMain(()->{try{set(app,"message","Wiederholung konnte nicht gestartet werden.");}catch(Exception e){throw new RuntimeException(e);}});refresh("idle");check(view("live_status").isShown(),"idle failure feedback remains visible");shotHome("home-error-"+phase);
            click("nav_settings");seek("Diktat & Anbieter");tap("Diktat & Anbieter");seek("Mikrofon lokal testen");tap("Mikrofon lokal testen");check(seek("Mikrofontest starten")!=null,"local microphone disclosure stays on provider settings");shotHome("voice-expanded-"+phase);tap("Zurück zu Einstellungen");check(node("Einstellungen",false)!=null,"provider back returns to common root");
            out.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable t){out.putString("status","failed");out.putString("failure",t.toString());try{shot("home-failure");}catch(Exception ignored){}}
        finally{try{call(get(app,"history"),"delete",new Class<?>[]{String.class},HISTORY_ID);}catch(Throwable ignored){/* already removed or never written */}
            try{onMain(()->{try{for(Map.Entry<String,Object> e:saved.entrySet())set(app,e.getKey(),e.getValue());if(home!=null)home.finish();}catch(Exception e){throw new RuntimeException(e);}});if(existed)prefs.edit().putBoolean("setup_complete",setup).commit();else prefs.edit().remove("setup_complete").commit();shell("settings put system user_rotation 0");}catch(Exception t){out.putString("cleanup","failed");}}
        out.putInt("checks",passed.size()+failed.size());out.putString("passed_checks",String.join("; ",passed));out.putString("failed_checks",String.join("; ",failed));finish("passed".equals(out.getString("status"))?-1:0,out);
    }
}
