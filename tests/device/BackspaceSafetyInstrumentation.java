package de.vokio.fixture;

import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Real touch sequences against the installed keyboard and a separate, synthetic editor. */
public final class BackspaceSafetyInstrumentation extends TypingInstrumentation {
    long downTime;
    Rect held;
    final String sample = new String(new char[8]).replace("\0", "abcdefghijklmnopqrstuvwxyz");

    void seed() throws Exception {
        command("reset");
        shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text " + sample);
        Thread.sleep(500); layout();
    }
    void one(int action) {
        MotionEvent e=MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),action,held.centerX(),held.centerY(),0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { getUiAutomation().injectInputEvent(e,true); } finally { e.recycle(); }
    }
    void hold(Rect bounds) { held=bounds;downTime=SystemClock.uptimeMillis();one(MotionEvent.ACTION_DOWN); }
    void second(int action,Rect other) {
        MotionEvent.PointerProperties[] properties=new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[2];
        for(int i=0;i<2;i++) {
            properties[i]=new MotionEvent.PointerProperties();properties[i].id=i;properties[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords();Rect r=i==0?held:other;
            coords[i].x=r.centerX();coords[i].y=r.centerY();coords[i].pressure=1;coords[i].size=1;
        }
        MotionEvent e=MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),action|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),2,properties,coords,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        try { getUiAutomation().injectInputEvent(e,true); } finally { e.recycle(); }
    }
    void stable(String label) throws Exception {
        Thread.sleep(300);String before=text();Thread.sleep(1000);
        check(before.equals(text()),label+" (length "+before.length()+" -> "+text().length()+")");
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            getUiAutomation().setServiceInfo(info);
            shell("ime set "+getTargetContext().getPackageName()+"/de.sascha.voice.SparkyInputMethodService");
            shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(1000);
            toolbar("emoji,clipboard,undo,dictate");
            seed();
            for(int i=0;i<60;i++)press('\b');
            Thread.sleep(500);
            check(text().equals(sample.substring(0,sample.length()-60)),"60 quick taps delete exactly 60 characters");
            stable("Rapid tapping never leaves a repeat running");
            for(int duration:new int[]{50,150,240}) {
                seed();hold(keys.get('\b'));Thread.sleep(duration);one(MotionEvent.ACTION_UP);held=null;
                Thread.sleep(300);check(text().equals(sample.substring(0,sample.length()-1)),"Short hold "+duration+" ms deletes once");
                stable("Short hold releases "+duration);
            }
            seed();hold(keys.get('\b'));Thread.sleep(1000);
            check(text().length()<sample.length()-1,"An intentional hold still repeats");
            one(MotionEvent.ACTION_UP);held=null;stable("Intentional repeat stops at UP");
            seed();hold(keys.get('\b'));Thread.sleep(650);one(MotionEvent.ACTION_CANCEL);held=null;
            stable("Repeat stops at CANCEL");
            int before=text().length();press('\b');Thread.sleep(300);check(text().length()==before-1,"A new tap after CANCEL works once");

            // The held backspace belongs to a composable which disappears when the second finger selects ABC.
            // Before the fix its cancelled pointer coroutine never called sendCancel, so deletion survived UP.
            seed();tap("Emojis");Thread.sleep(700);
            AccessibilityNodeInfo abc=node("ABC",true);if(abc==null)throw new AssertionError("Emoji ABC button missing");
            Rect abcBounds=new Rect();abc.getBoundsInScreen(abcBounds);
            int width=getTargetContext().getResources().getDisplayMetrics().widthPixels;
            hold(new Rect((int)(width*.95),abcBounds.centerY(),(int)(width*.95)+2,abcBounds.centerY()+2));
            Thread.sleep(650);
            check(text().length()<sample.length(),"Emoji backspace repeats before switching views");
            second(MotionEvent.ACTION_POINTER_DOWN,abcBounds);Thread.sleep(65);
            second(MotionEvent.ACTION_POINTER_UP,abcBounds);Thread.sleep(400);
            one(MotionEvent.ACTION_UP);held=null;
            stable("Removing the held emoji button stops deletion");
            layout();before=text().length();press('\b');Thread.sleep(300);
            check(text().length()==before-1,"Backspace works normally after changing views");

            seed();hold(keys.get('\b'));Thread.sleep(650);command("hide");Thread.sleep(300);
            one(MotionEvent.ACTION_CANCEL);held=null;stable("Hidden keyboard stops deletion");
            command("reopen");Thread.sleep(500);layout();press('q');
            check(text().endsWith("q"),"Typing resumes after hiding a held key");
            result.putString("status",failed.isEmpty()?"passed":"failed");
        } catch(Throwable t) { result.putString("status","failed");result.putString("failure",t.toString()); }
        finally {
            if(held!=null)one(MotionEvent.ACTION_CANCEL);
            try {command("hide");restoreToolbar();}catch(Exception e){result.putString("cleanup","failed");}
        }
        result.putInt("checks",passed.size()+failed.size());
        result.putString("passed_checks",String.join("; ",passed));
        result.putString("failed_checks",String.join("; ",failed));
        finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
