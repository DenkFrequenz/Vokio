package de.vokio.fixture;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

/** Real long-press/move/up/cancel events, including the native page's scroll container. */
public final class ShortcutDragInstrumentation extends PersonalizationInstrumentation {
    static final String DEFAULT="undo,copy,paste,translate,dictate";
    static final String ALL=DEFAULT+",clipboard,emoji,snippets,redo,select,cut,left,right,settings,tools";
    SharedPreferences toolbar;
    long downTime;
    float fingerX,fingerY;

    String order(){return toolbar.getString("actions","");}
    void prepare(String ids)throws Exception{
        toolbar.edit().putInt("version",2).putString("actions",ids).putBoolean("show_labels",false).commit();
        main();tap("Leiste & Kurzbefehle");await("Vorschau der Werkzeugleiste");Thread.sleep(300);
    }
    Rect box(String label)throws Exception{
        await(label);
        AccessibilityNodeInfo n=node(label,false);if(n==null)throw new AssertionError("Missing "+label);
        Rect r=new Rect();n.getBoundsInScreen(r);if(r.isEmpty())throw new AssertionError("Empty "+label);return r;
    }
    void event(int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),action,x,y,0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        if(!getUiAutomation().injectInputEvent(e,true))throw new AssertionError("Input rejected: "+action);
        e.recycle();fingerX=x;fingerY=y;
    }
    void hold(float x,float y)throws Exception{
        downTime=SystemClock.uptimeMillis();event(MotionEvent.ACTION_DOWN,x,y);
        Thread.sleep(ViewConfiguration.getLongPressTimeout()+200);
    }
    void moveTo(float x,float y)throws Exception{
        float sx=fingerX,sy=fingerY;
        for(int i=1;i<=24;i++){event(MotionEvent.ACTION_MOVE,sx+(x-sx)*i/24f,sy+(y-sy)*i/24f);Thread.sleep(25);}
        Thread.sleep(150);
    }
    void release(boolean cancel)throws Exception{event(cancel?MotionEvent.ACTION_CANCEL:MotionEvent.ACTION_UP,fingerX,fingerY);Thread.sleep(600);}
    Rect viewport(){
        Rect r=new Rect();runOnMainSync(()->{
            View scroll=activity.findViewById(getTargetContext().getResources().getIdentifier("page_scroll","id",getTargetContext().getPackageName()));
            scroll.getGlobalVisibleRect(r);
        });return r;
    }
    @Override public void onStart(){
        Bundle out=new Bundle();toolbar=getTargetContext().getSharedPreferences("vokio_toolbar",0);
        Map<String,?> saved=new HashMap<>(toolbar.getAll());
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            getUiAutomation().setServiceInfo(info);
            prepare(DEFAULT);
            Rect first=box("Vorschau: Rückgängig"),last=box("Vorschau: Diktieren");
            hold(first.centerX(),first.centerY());moveTo(last.centerX()+8,last.centerY());
            check(DEFAULT.equals(order()),"preview drag does not persist before release");
            shot("49-preview-drag");release(false);
            String moved="copy,paste,translate,dictate,undo";
            check(moved.equals(order()),"preview long press reorders multiple positions");
            check(box("Reihenfolge: Kopieren").centerY()<box("Reihenfolge: Rückgängig").centerY(),"preview drag updates the list");
            first=box("Vorschau: Kopieren");last=box("Vorschau: Rückgängig");
            hold(first.centerX(),first.centerY());moveTo(last.centerX()+8,last.centerY());release(true);
            check(moved.equals(order()),"cancelled preview drag keeps persisted order");
            check(box("Vorschau: Kopieren").centerX()<box("Vorschau: Einfügen").centerX(),"cancelled drag restores preview order");

            first=box("Reihenfolge: Rückgängig");last=box("Reihenfolge: Kopieren");
            hold(first.left+100,first.centerY());moveTo(first.left+100,last.centerY()-8);
            check(moved.equals(order()),"list drag does not persist before release");
            shot("49-list-drag");release(false);
            check(DEFAULT.equals(order()),"list long press moves last row to first: "+order());
            shot("49-list-released");
            check(box("Vorschau: Rückgängig").centerX()<box("Vorschau: Kopieren").centerX(),"list drag updates the preview");
            tap("Kopieren");await("Kopieren beschriften");check(true,"short tap still opens rename dialog");tap("Abbrechen");
            prepare(DEFAULT);tap("Rückgängig nach hinten");check("copy,undo,paste,translate,dictate".equals(order()),"accessible arrow action remains available");

            prepare(ALL);first=box("Vorschau: Rückgängig");Rect preview=box("Vorschau der Werkzeugleiste");
            hold(first.centerX(),first.centerY());moveTo(preview.right-8,first.centerY());Thread.sleep(2600);
            shot("49-preview-edge-drag");release(false);
            check(order().endsWith(",undo")&&order().split(",").length==15,"preview edge scroll reaches offscreen last shortcut");
            check(new HashSet<>(Arrays.asList(order().split(","))).size()==15,"preview drag keeps every shortcut exactly once");

            prepare(ALL);first=box("Reihenfolge: Rückgängig");Rect viewport=viewport();
            hold(first.left+100,first.centerY());moveTo(first.left+100,viewport.bottom-10);Thread.sleep(3500);
            shot("49-list-edge-drag");release(false);
            String persisted=order();
            check(persisted.endsWith(",undo")&&persisted.split(",").length==15,"list edge scroll reaches offscreen last shortcut");
            check(new HashSet<>(Arrays.asList(persisted.split(","))).size()==15,"list drag keeps every shortcut exactly once");
            main();tap("Leiste & Kurzbefehle");await("Vorschau: Kopieren");
            check(persisted.equals(order()),"reordered shortcuts survive reopening settings");
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");editor();
            check(bounds("Kopieren").centerX()<bounds("Einfügen").centerX(),"real keyboard uses the dragged order");
            shot("49-keyboard-reordered");out.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable failure){out.putString("status","failed");out.putString("failure",failure.toString());out.putString("location",Arrays.toString(failure.getStackTrace()));try{event(MotionEvent.ACTION_CANCEL,fingerX,fingerY);}catch(Throwable ignored){}try{shot("49-failure");}catch(Exception ignored){}}
        finally{restore(toolbar,saved);if(activity!=null){final Activity a=activity;runOnMainSync(a::finish);}}
        out.putString("passed_checks",String.join("; ",passed));out.putString("failed_checks",String.join("; ",failed));
        finish("passed".equals(out.getString("status"))?-1:0,out);
    }
}
