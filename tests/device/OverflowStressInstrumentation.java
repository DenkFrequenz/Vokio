package de.vokio.fixture;

import android.content.SharedPreferences;
import android.graphics.Rect;
import android.inputmethodservice.InputMethodService;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import java.util.*;

/** Rapid menu touches must not dismiss, replace or detach the input method. No audio is sent. */
public final class OverflowStressInstrumentation extends PersonalizationInstrumentation {
    void touch(Rect r,int pause)throws Exception{
        long time=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent event=MotionEvent.obtain(time,SystemClock.uptimeMillis(),action,r.centerX(),r.centerY(),0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(event,true);event.recycle();
        }
        Thread.sleep(pause);
    }
    boolean attached()throws Exception{
        final boolean[] ok={false};
        runOnMainSync(()->{try{
            InputMethodService ime=(InputMethodService)staticField("de.sascha.voice.SparkyInputMethodService","instance");
            ok[0]=ime!=null&&ime.isInputViewShown()&&ime.getCurrentInputConnection()!=null&&ime.getCurrentInputEditorInfo()!=null&&"de.vokio.fixture".equals(ime.getCurrentInputEditorInfo().packageName);
        }catch(Exception e){throw new RuntimeException(e);}});return ok[0]&&node("a",true)!=null;
    }
    void closeMenu()throws Exception{
        if(node("Leiste anpassen",false)!=null){shell("input keyevent 4");Thread.sleep(450);}
    }
    void chooseLanguage(String language)throws Exception{
        for(int i=0;i<15&&node(language,false)==null;i++){
            for(android.view.accessibility.AccessibilityWindowInfo w:getUiAutomation().getWindows())
                if(find(w.getRoot(),"Sprechen & übersetzen")!=null)scroll(w.getRoot());
            Thread.sleep(200);
        }
        tap(language);await("Du sprichst Deutsch. Dein Text erscheint auf "+language+".");
    }
    @Override public void onStart(){
        Bundle out=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("vokio_toolbar",0);
        Map<String,?> saved=new HashMap<>(prefs.getAll());
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            main();defaults();shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");editor();
            Rect anchor=bounds("Weitere Werkzeuge");boolean slow=true;
            for(int i=0;i<8;i++){touch(anchor,350);try{await("Leiste anpassen");}catch(AssertionError e){throw new AssertionError("Menu did not open on cycle "+(i+1),e);}closeMenu();slow&=attached();}
            check(slow,"eight open/back cycles retain visible keyboard and input connection");
            touch(anchor,350);await("Leiste anpassen");touch(anchor,350);
            check(node("Leiste anpassen",false)==null&&attached(),"second three-dot tap closes the menu without hiding the keyboard");
            closeMenu();
            boolean fast=true;
            for(int batch=0;batch<6;batch++){
                for(int i=0;i<10;i++)touch(anchor,45);
                Thread.sleep(350);closeMenu();fast&=attached();
            }
            check(fast,"sixty rapid three-dot taps retain visible keyboard and input connection");
            closeMenu();layout();press('a');expect("Test a","typing still works after repeated menu taps");
            boolean lifecycle=true;
            for(int i=0;i<3;i++){touch(anchor,350);await("Leiste anpassen");shell("input keyevent 3");Thread.sleep(250);editor();lifecycle&=attached()&&node("Leiste anpassen",false)==null;}
            check(lifecycle,"leaving and reopening editor clears pending menu windows");
            boolean translation=true;
            for(int i=0;i<4;i++){tap("Übersetzen");await("Sprechen & übersetzen");shell("input keyevent 4");Thread.sleep(350);translation&=attached()&&node("Sprechen & übersetzen",false)==null;}
            check(translation,"translation popup back action retains keyboard");
            tap("Übersetzen");await("Sprechen & übersetzen");chooseLanguage("Griechisch");chooseLanguage("Ungarisch");
            tap("Abbrechen");check(attached(),"expanded translation targets are scrollable and selectable without losing the German keyboard");
            shot("49-menu-stable");out.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable failure){out.putString("status","failed");out.putString("failure",failure.toString());out.putString("location",Arrays.toString(failure.getStackTrace()));try{shot("49-menu-failure");}catch(Exception ignored){}}
        finally{restore(prefs,saved);}
        out.putString("passed_checks",String.join("; ",passed));out.putString("failed_checks",String.join("; ",failed));
        finish("passed".equals(out.getString("status"))?-1:0,out);
    }
}
