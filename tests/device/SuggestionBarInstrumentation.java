package de.vokio.fixture;

import android.content.*;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import java.lang.reflect.*;
import java.util.*;

/** Real release keyboard touches and bounds. Recording layout is synthetic: no microphone or API call. */
public class SuggestionBarInstrumentation extends TypingInstrumentation {
    void blank() throws Exception {
        getContext().sendBroadcast(new Intent("de.vokio.fixture.COMMAND").setPackage("de.vokio.fixture")
            .putExtra("op","typing").putExtra("text","").putExtra("type",131073));
        Thread.sleep(700);layout();
        expect("","fixture opens an actually empty editor");
    }
    void noStarters(String label) {
        check(node("die",true)==null&&node("der",true)==null&&node("und",true)==null&&node("in",true)==null,label);
    }
    Rect touchBounds(String text) throws Exception {
        AccessibilityNodeInfo n=node(text,true);
        if(n==null)throw new AssertionError("Missing suggestion "+text);
        while(n.getParent()!=null&&!n.isClickable())n=n.getParent();
        Rect r=new Rect();n.getBoundsInScreen(r);return r;
    }
    void equalSlots() throws Exception {
        Rect row=bounds("Wortvorschläge");
        List<Rect> cells=Arrays.asList(touchBounds("Hut"),touchBounds("👒"),touchBounds("🎩"));
        cells.sort((a,b)->Integer.compare(a.left,b.left));
        int expected=row.width()/3,tolerance=Math.max(6,expected/15);
        for(int i=0;i<3;i++) {
            Rect r=cells.get(i);
            check(Math.abs(r.width()-expected)<tolerance,"suggestion slot "+i+" uses one third of width: "+r);
            check(Math.abs(r.centerX()-(row.left+expected*(i+.5)))<tolerance,"suggestion slot "+i+" is evenly positioned");
        }
    }
    static Field field(Class<?> owner,String name)throws Exception{Field f=owner.getDeclaredField(name);f.setAccessible(true);return f;}
    void holdAndScroll() throws Exception {
        Rect row=bounds("Wortvorschläge");String before=text();long down=SystemClock.uptimeMillis();
        float start=row.left+row.width()*.88f,end=row.left+row.width()*.12f,y=row.centerY();
        MotionEvent event=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,start,y,0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(event,true);event.recycle();
        Thread.sleep(800);
        for(int i=1;i<=16;i++){
            event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_MOVE,start+(end-start)*i/16,y,0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(event,true);event.recycle();Thread.sleep(24);
        }
        event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,end,y,0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(event,true);event.recycle();Thread.sleep(500);
        expect(before,"holding and scrolling suggestions does not insert a candidate");
        AccessibilityNodeInfo old=node("Hut",true);Rect now=new Rect();if(old!=null)old.getBoundsInScreen(now);
        check(old==null||now.isEmpty()||now.right<=row.left,"holding and swiping reaches suggestions beyond the first three");
        shot("54-more-suggestions");
    }
    void recordingLayout() throws Exception {
        Object app=getTargetContext().getApplicationContext();Class<?> appClass=app.getClass();
        Field phase=field(appClass,"phase");Object oldPhase=phase.get(app);
        Method changed=appClass.getDeclaredMethod("changed");changed.setAccessible(true);
        Class<?> service=Class.forName("de.sascha.voice.RecordingService");Field active=field(service,"active");
        if(active.get(null)!=null)throw new AssertionError("A real recording is active; will not replace it");
        Object meter=service.getDeclaredConstructor().newInstance();
        field(service,"started").setLong(meter,SystemClock.elapsedRealtime()-5999000);
        try {
            runOnMainSync(()->{try{active.set(null,meter);phase.set(app,"recording");changed.invoke(app);}catch(Exception e){throw new RuntimeException(e);}});
            Thread.sleep(600);
            Rect timer=bounds("Aufnahmedauer"),finish=touchBounds("Diktat beenden"),wave=bounds("Aufnahme läuft");
            float density=getTargetContext().getResources().getDisplayMetrics().density;
            check(finish.left-timer.right>=Math.round(15*density),"recording timer has at least 15 dp clearance from finish button");
            check(wave.right<timer.left&&timer.width()>=Math.round(44*density),"long recording time retains its own space beside waveform");
            check(finish.width()>=Math.round(48*density),"finish button keeps a 48 dp touch target");
            shot("54-recording-spacing");
        } finally {
            runOnMainSync(()->{try{active.set(null,null);phase.set(app,oldPhase);changed.invoke(app);}catch(Exception e){throw new RuntimeException(e);}});
        }
    }
    @Override public void onStart() {
        Bundle result=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);
        boolean hadLearning=prefs.contains("keyboard_learning"),learning=prefs.getBoolean("keyboard_learning",true);
        try {
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            prefs.edit().putBoolean("keyboard_learning",false).commit();
            String ime=getTargetContext().getPackageName()+"/de.sascha.voice.SparkyInputMethodService";
            shell("ime enable "+ime);shell("ime set "+ime);shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(1500);
            blank();noStarters("empty editor has no generic starter words");shot("54-empty-editor");
            type("hut");Thread.sleep(1200);
            shot("54-hut-suggestions");
            check(node("Hut",true)!=null,"typed word is offered");
            check(node("🎩",true)!=null&&node("👒",true)!=null,"matching hat emojis appear without a colon");
            equalSlots();shot("54-hut-suggestions");
            holdAndScroll();blank();type("hut");Thread.sleep(700);
            tap("Hut");expect("Hut","word suggestion inserts the word");
            blank();type("hut");Thread.sleep(650);tap("🎩");expect("🎩","emoji suggestion replaces only the typed word");
            blank();type("pizza");Thread.sleep(650);
            check(node("Pizza",true)!=null&&node("🍕",true)!=null,"word and emoji suggestions also work for other vocabulary");
            blank();noStarters("new empty editor clears previous suggestions");
            type("hut");Thread.sleep(500);press('\b');press('\b');press('\b');Thread.sleep(600);
            noStarters("deleting the complete word does not restore corpus starter words");
            check(node("🎩",true)==null,"deleting word clears matching emojis");
            reset(131073);type("guten ");Thread.sleep(600);
            check(node("Morgen",true)!=null,"real sentence context still produces next-word suggestions");
            reset(131073);type("nachrihct");Thread.sleep(650);tap("Nachricht");expect("Test Nachricht","word correction touch still commits the visible candidate");
            blank();recordingLayout();
            result.putString("status",failed.isEmpty()?"passed":"failed");
        } catch(Throwable e) {result.putString("status","failed");result.putString("failure",e.toString());try{shot("54-failure");}catch(Exception ignored){}}
        finally {SharedPreferences.Editor edit=prefs.edit();if(hadLearning)edit.putBoolean("keyboard_learning",learning);else edit.remove("keyboard_learning");edit.commit();}
        result.putString("passed_checks",String.join("; ",passed));result.putString("failed_checks",String.join("; ",failed));
        result.putInt("checks",passed.size()+failed.size());finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
