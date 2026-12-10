package de.vokio.fixture;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import java.util.*;

/**
 * Taps versus glide typing through real touchscreen events on the installed release keyboard:
 * drifting single taps and rolling two-thumb taps must stay letters, a held key must not turn
 * into a word, and continuous strokes must still produce their words at slow and normal speed.
 */
public final class GlideTouchInstrumentation extends TypingInstrumentation {
    private final List<String> words=new ArrayList<>();
    private void send(long down,long at,int action,float[] xs,float[] ys)throws Exception{
        MotionEvent.PointerProperties[] pp=new MotionEvent.PointerProperties[xs.length];MotionEvent.PointerCoords[] pc=new MotionEvent.PointerCoords[xs.length];
        for(int i=0;i<xs.length;i++){pp[i]=new MotionEvent.PointerProperties();pp[i].id=i;pp[i].toolType=MotionEvent.TOOL_TYPE_FINGER;pc[i]=new MotionEvent.PointerCoords();pc[i].x=xs[i];pc[i].y=ys[i];pc[i].pressure=1;pc[i].size=1;}
        long now=SystemClock.uptimeMillis();if(at>now)Thread.sleep(at-now);
        MotionEvent e=MotionEvent.obtain(down,Math.max(at,SystemClock.uptimeMillis()),action,xs.length,pp,pc,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);getUiAutomation().injectInputEvent(e,true);e.recycle();
    }
    /** Pitch of the letter keys (centre to centre); accessibility bounds of a key need not span the key. */
    private float keyWidth(){return keys.get('g').centerX()-keys.get('f').centerX();}
    /** Moves follow the real clock: the position is computed from the elapsed time, so the finger speed is the stated one however long an injection takes. */
    private int travel(long down,long from,float x0,float y0,float x1,float y1,long ms)throws Exception{
        int events=0;
        while(true){
            long t=SystemClock.uptimeMillis()-from;if(t>=ms)break;
            float f=t/(float)ms;MotionEvent.PointerProperties[] pp={new MotionEvent.PointerProperties()};pp[0].id=0;pp[0].toolType=MotionEvent.TOOL_TYPE_FINGER;
            MotionEvent.PointerCoords[] pc={new MotionEvent.PointerCoords()};pc[0].x=x0+(x1-x0)*f;pc[0].y=y0+(y1-y0)*f;pc[0].pressure=1;pc[0].size=1;
            MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_MOVE,1,pp,pc,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);getUiAutomation().injectInputEvent(e,false);e.recycle();events++;
            SystemClock.sleep(9);
        }
        return events;
    }
    /** One finger: down on a key, straight drift by the given key widths within the duration, up. */
    private void driftTap(char key,float dxKeys,float dyKeys,int ms)throws Exception{
        Rect r=keys.get(key);float x=r.centerX(),y=r.centerY(),w=keyWidth();long down=SystemClock.uptimeMillis();
        send(down,down,MotionEvent.ACTION_DOWN,new float[]{x},new float[]{y});
        travel(down,SystemClock.uptimeMillis(),x,y,x+dxKeys*w,y+dyKeys*w,ms);
        send(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,new float[]{x+dxKeys*w},new float[]{y+dyKeys*w});Thread.sleep(110);
    }
    /** Two thumbs overlapping: second key goes down before the first is released; both drift a little. */
    private void rollingTap(char a,char b)throws Exception{
        Rect ra=keys.get(a),rb=keys.get(b);float w=keyWidth();long down=SystemClock.uptimeMillis();
        float ax=ra.centerX(),ay=ra.centerY(),bx=rb.centerX(),by=rb.centerY();
        send(down,down,MotionEvent.ACTION_DOWN,new float[]{ax},new float[]{ay});
        send(down,down+25,MotionEvent.ACTION_MOVE,new float[]{ax+.15f*w},new float[]{ay});
        send(down,down+45,MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),new float[]{ax+.15f*w,bx},new float[]{ay,by});
        send(down,down+65,MotionEvent.ACTION_MOVE,new float[]{ax+.2f*w,bx-.1f*w},new float[]{ay,by});
        send(down,down+80,MotionEvent.ACTION_POINTER_UP,new float[]{ax+.2f*w,bx-.1f*w},new float[]{ay,by});
        // Only the second finger remains; the injected stream keeps its pointer id 1.
        MotionEvent.PointerProperties[] pp={new MotionEvent.PointerProperties()};pp[0].id=1;pp[0].toolType=MotionEvent.TOOL_TYPE_FINGER;
        for(int i=1;i<=6;i++){MotionEvent.PointerCoords[] pc={new MotionEvent.PointerCoords()};pc[0].x=bx-.1f*w-.04f*w*i;pc[0].y=by;pc[0].pressure=1;pc[0].size=1;
            long at=down+80+15L*i;long now=SystemClock.uptimeMillis();if(at>now)Thread.sleep(at-now);
            MotionEvent e=MotionEvent.obtain(down,Math.max(at,SystemClock.uptimeMillis()),i==6?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE,1,pp,pc,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);getUiAutomation().injectInputEvent(e,true);e.recycle();}
        Thread.sleep(120);
    }
    private final List<String> pace=new ArrayList<>();
    /** Continuous stroke through the key centres of a word; msPerKey is the real travel time per key width. */
    private void glide(String word,float msPerKey,int holdMs,String otherOpMidway)throws Exception{
        float w=keyWidth();List<float[]> path=new ArrayList<>();
        for(char c:word.toCharArray()){Rect r=keys.get(c);float[] p={r.centerX(),r.centerY()};if(path.isEmpty()||path.get(path.size()-1)[0]!=p[0]||path.get(path.size()-1)[1]!=p[1])path.add(p);}
        long down=SystemClock.uptimeMillis();float x=path.get(0)[0],y=path.get(0)[1],total=0;int events=0;
        send(down,down,MotionEvent.ACTION_DOWN,new float[]{x},new float[]{y});
        if(holdMs>0){Thread.sleep(holdMs);}
        long started=SystemClock.uptimeMillis();
        for(int i=1;i<path.size();i++){
            float tx=path.get(i)[0],ty=path.get(i)[1],dist=(float)Math.hypot(tx-x,ty-y);total+=dist/w;
            events+=travel(down,SystemClock.uptimeMillis(),x,y,tx,ty,Math.max(12,Math.round(dist/w*msPerKey)));
            x=tx;y=ty;
            if(otherOpMidway!=null&&i==path.size()/2)shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op "+otherOpMidway);
        }
        long took=SystemClock.uptimeMillis()-started;
        send(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,new float[]{x},new float[]{y});
        pace.add(word+":"+Math.round(took/Math.max(.1f,total))+"ms/key,"+events+"ev");Thread.sleep(700);
    }
    private String typed()throws Exception{String t=text();return t.startsWith("Test ")?t.substring(5):t;}
    private void word(String target,float msPerKey,String speed)throws Exception{
        reset(131073);glide(target,msPerKey,0,null);String got=typed().trim();
        words.add(speed+" "+target+"->"+got);
        check(got.equalsIgnoreCase(target),"glide "+speed+" "+target+" -> "+got);
    }
    @Override public void onStart(){Bundle result=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);boolean had=prefs.contains("keyboard_autocorrect"),old=prefs.getBoolean("keyboard_autocorrect",true),hadLearning=prefs.contains("keyboard_learning"),oldLearning=prefs.getBoolean("keyboard_learning",true);
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            // Autocorrection off: every letter that arrives is exactly what the touches produced.
            prefs.edit().putBoolean("keyboard_autocorrect",false).putBoolean("keyboard_learning",false).commit();isolateLearning();
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(2000);
            // The keyboard process may just have been restarted by a preceding instrumentation: wait for its keys.
            long shownBy=SystemClock.uptimeMillis()+40000;int polls=0;
            while(node("a",true)==null&&node("A",true)==null&&SystemClock.uptimeMillis()<shownBy){if(++polls%20==0)shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op reopen");Thread.sleep(250);}
            // --- Taps must stay taps -------------------------------------------------------
            reset(131073);for(char c:"hallo".toCharArray())driftTap(c,.45f,.1f,60);expect("Test hallo","single taps drifting half a key stay letters");
            reset(131073);for(char c:"gut".toCharArray())driftTap(c,0,.5f,45);expect("Test gut","single taps drifting downwards stay letters");
            reset(131073);for(char c:"danke".toCharArray())driftTap(c,-.3f,-.2f,25);expect("Test danke","very short sloppy taps stay letters");
            reset(131073);driftTap('g',1.1f,0,35);Thread.sleep(300);String sloppy=typed();check(sloppy.length()==1,"fast tap sliding one key further types one letter, not a word: "+sloppy);
            reset(131073);rollingTap('d','a');rollingTap('n','n');Thread.sleep(300);String rolled=typed();
            check(rolled.equals("dann"),"rolling two-thumb taps produce one letter per finger, never a glide word: "+rolled);
            // A finger resting on a key and then moving away is a long press, not a word.
            reset(131073);glide("hgf",120,700,null);pace.clear();String held=typed();check(held.length()<=1,"held key dragged away commits no word: "+held);
            // Strokes from non-letter keys never start a glide.
            reset(131073);Rect space=keys.get(' ');Rect g=keys.get('g');long d=SystemClock.uptimeMillis();
            send(d,d,MotionEvent.ACTION_DOWN,new float[]{space.centerX()},new float[]{space.centerY()});
            for(int i=1;i<=12;i++)send(d,d+12L*i,MotionEvent.ACTION_MOVE,new float[]{space.centerX()+(g.centerX()-space.centerX())*i/12f},new float[]{space.centerY()+(g.centerY()-space.centerY())*i/12f});
            send(d,d+160,MotionEvent.ACTION_UP,new float[]{g.centerX()},new float[]{g.centerY()});Thread.sleep(500);
            String fromSpace=text();check(fromSpace.replace(" ","").length()<="Test".length()+1,"stroke starting on the space bar writes no word (at most the key under the lifted finger): "+fromSpace);
            // --- Glides must still work ---------------------------------------------------
            for(String target:new String[]{"nicht","heute","morgen","danke","bitte","schreiben","vielleicht","und","ist","gut"})word(target,95,"normal");
            for(String target:new String[]{"nicht","morgen","danke","zeit"})word(target,180,"slow");
            for(String target:new String[]{"heute","danke","nicht"})word(target,250,"calm");
            // Sliding to the neighbouring key to correct the aim stays one letter.
            reset(131073);driftTap('f',1.0f,0,200);Thread.sleep(300);String slid=typed();check(slid.equals("g"),"calm slide to the neighbouring key types that key: "+slid);
            for(String target:new String[]{"heute","bitte","aber"})word(target,45,"fast");
            // The field changes while the stroke is under way: nothing may land in the other field.
            reset(131073);glide("morgen",95,0,"other");Thread.sleep(400);
            getUiAutomation().clearCache();android.view.accessibility.AccessibilityNodeInfo second=node("fixture-second",false);
            check(second!=null&&"Other ".contentEquals(second.getText()),"glide finished after a field change writes nothing into the other field: "+(second==null?"<missing>":second.getText()));
            shot("glide-final");
            result.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable e){result.putString("status","failed");result.putString("failure",e.toString());}
        finally{try{if(savedLearning!=null)vault("put",new Class<?>[]{String.class,String.class},"typing_predictions",savedLearning);}catch(Exception e){result.putString("cleanup","failed: "+e);}
            SharedPreferences.Editor edit=prefs.edit();if(had)edit.putBoolean("keyboard_autocorrect",old);else edit.remove("keyboard_autocorrect");if(hadLearning)edit.putBoolean("keyboard_learning",oldLearning);else edit.remove("keyboard_learning");edit.commit();}
        result.putString("glide_words",String.join("; ",words));result.putString("measured_pace",String.join("; ",pace));result.putString("key_pitch_px",String.valueOf(keys.containsKey('g')?keyWidth():-1));result.putString("passed_checks",String.join("; ",passed));result.putString("failed_checks",String.join("; ",failed));result.putInt("checks",passed.size()+failed.size());finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
