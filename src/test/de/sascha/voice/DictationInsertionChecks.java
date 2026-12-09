package de.sascha.voice;

import java.util.ArrayList;
import java.util.List;

/**
 * Production FieldChain + TextDelivery.Once with a synthetic editor that mirrors the IME callback
 * order (onStartInput(restarting) -> onStartInputView, onFinishInputView, onFinishInput, onUnbindInput).
 * No Android runtime: proves decisions and at-most-once accounting, not real editor behaviour.
 */
public final class DictationInsertionChecks {
    private static int checks;
    private static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static final int TEXT=android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    static final int PASSWORD=android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;

    /** Synthetic IME mirroring SparkyInputMethodService wiring of the chain. */
    static final class Ime {
        final ImeTargetSession.FieldChain chain=new ImeTargetSession.FieldChain();
        boolean safe=true,connected=true,throwCommit,rejectCommit;int generation=1,commits;
        final StringBuilder field=new StringBuilder();int cursor;
        final List<String> lost=new ArrayList<>();final List<TextDelivery.Attempt> late=new ArrayList<>();
        static ImeTargetSession.FieldChain.Fingerprint fp(String pkg,int id,int type){return new ImeTargetSession.FieldChain.Fingerprint(pkg,id,null,type,null);}
        void start(ImeTargetSession.FieldChain.Fingerprint f,boolean restarting){note(restarting?chain.restart(f):chain.freshStart(f));}
        void show(){chain.show();flush();}
        void hide(){chain.hide();}
        void finish(){note(chain.finish());}
        void note(ImeTargetSession.FieldChain.Pending p){if(p!=null&&p.generation==generation)lost.add(p.text);}
        TextDelivery.Attempt commit(String text){
            commits++;if(throwCommit)throw new IllegalStateException("synthetic binder failure");
            if(rejectCommit)return TextDelivery.Attempt.REJECTED;
            field.insert(cursor,text);cursor+=text.length();return TextDelivery.Attempt.ACCEPTED;
        }
        TextDelivery.Attempt guarded(String text){try{return commit(text);}catch(RuntimeException e){return TextDelivery.Attempt.UNCERTAIN;}}
        DeliveryTarget capture(){
            ImeTargetSession.FieldChain.Ticket t=chain.capture(safe,connected);
            if(t==null)return null;
            return text->{switch(chain.route(t,safe,connected,text,generation)){
                case COMMIT:return guarded(text);case DEFER:return TextDelivery.Attempt.DEFERRED;default:return TextDelivery.Attempt.REJECTED;}};
        }
        void flush(){
            ImeTargetSession.FieldChain.Pending p=chain.takeReady(safe,connected);
            if(p==null)return;
            if(p.generation!=generation){lost.add(p.text);return;}
            late.add(guarded(p.text));
        }
    }
    static TextDelivery.Outcome deliver(DeliveryTarget target,String text,TextDelivery.Once once,int[] copies){
        return once.run(true,false,new TextDelivery.DetailedPort(){
            public TextDelivery.Attempt attempt(){return target==null?TextDelivery.Attempt.REJECTED:target.deliver(text);}
            public boolean copy(){copies[0]++;return true;}
        });
    }
    static Ime opened(String pkg,int id){Ime ime=new Ime();ime.start(Ime.fp(pkg,id,TEXT),false);ime.show();return ime;}

    public static void main(String[] args){
        int[] copies={0};
        // 1. Ordinary case: nothing happens in between.
        Ime ime=opened("chat.app",7);ime.field.append("Hallo ");ime.cursor=6;DeliveryTarget t=ime.capture();
        check(t!=null,"explicit dictation captures without any editor text snapshot");
        TextDelivery.Once once=new TextDelivery.Once();
        check(deliver(t,"Welt",once,copies)==TextDelivery.Outcome.DISPATCHED&&"Hallo Welt".equals(ime.field.toString()),"inserted at cursor");
        check(deliver(t,"Welt",once,copies)==TextDelivery.Outcome.ALREADY_HANDLED&&ime.commits==1,"Once: never twice");
        check(deliver(t,"Welt",new TextDelivery.Once(),copies)==TextDelivery.Outcome.RETAINED&&ime.commits==1,"spent ticket cannot insert again via another coordinator");

        // 2. Legitimate same-field changes during processing keep the target; insertion at the CURRENT cursor.
        for(String change:new String[]{"restartInput","restartInput_hidden_visible","typed_text","cursor_moved","click"}){
            ime=opened("chat.app",7);ime.field.append("abc");ime.cursor=3;t=ime.capture();
            switch(change){
                case "restartInput":ime.start(Ime.fp("chat.app",7,TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE),true);ime.show();break;
                case "restartInput_hidden_visible":ime.hide();ime.start(Ime.fp("chat.app",7,TEXT),true);ime.show();break;
                case "typed_text":ime.field.append("def");ime.cursor=6;break;
                case "cursor_moved":ime.cursor=1;break;
                case "click":break; // onViewClicked has no chain effect by design
            }
            check(deliver(t,"X",new TextDelivery.Once(),copies)==TextDelivery.Outcome.DISPATCHED&&ime.commits==1,"same field kept after "+change);
        }
        check("aXbc".equals(insertAfterCursorMove()),"insertion follows the current cursor, not the start cursor");

        // 3. Unclear or different field identity never receives the text automatically.
        String[][] foreign={{"fresh_same_metadata","chat.app","7"},{"fresh_fieldId0","chat.app","0"},{"fresh_noId","chat.app","-1"},
            {"other_app","other.app","7"},{"restart_other_fieldId","chat.app","8"},{"restart_password","chat.app","pw"}};
        for(String[] f:foreign){
            ime=new Ime();int id=f[2].equals("pw")?7:Integer.parseInt(f[2]);
            ime.start(Ime.fp("chat.app",f[0].equals("fresh_fieldId0")?0:f[0].equals("fresh_noId")?-1:7,TEXT),false);ime.show();t=ime.capture();
            boolean restart=f[0].startsWith("restart");
            ime.start(Ime.fp(f[1],id,f[2].equals("pw")?PASSWORD:TEXT),restart);ime.show();
            once=new TextDelivery.Once();
            check(deliver(t,"geheim",once,copies)==TextDelivery.Outcome.RETAINED&&ime.commits==0&&copies[0]==0,"no automatic insertion: "+f[0]);
        }
        // Two fields with the same fieldId (or a new chat with identical metadata): focus change = fresh start.
        ime=opened("chat.app",5);t=ime.capture();ime.finish();ime.start(Ime.fp("chat.app",5,TEXT),false);ime.show();
        check(deliver(t,"x",new TextDelivery.Once(),copies)==TextDelivery.Outcome.RETAINED&&ime.commits==0,"identical metadata after focus change is not identity");
        // Optional view key: a differing AutofillId on restart breaks the chain.
        ImeTargetSession.FieldChain c=new ImeTargetSession.FieldChain();c.freshStart(new ImeTargetSession.FieldChain.Fingerprint("p",3,null,TEXT,"view-a"));c.show();
        ImeTargetSession.FieldChain.Ticket ticket=c.capture(true,true);c.restart(new ImeTargetSession.FieldChain.Fingerprint("p",3,null,TEXT,"view-b"));c.show();
        check(c.route(ticket,true,true,"x",1)==ImeTargetSession.FieldChain.Route.REJECT,"different view key on restart");
        // Unsafe at delivery (e.g. editor became unavailable for voice) and missing start state.
        ime=opened("chat.app",7);t=ime.capture();ime.safe=false;
        check(deliver(t,"x",new TextDelivery.Once(),copies)==TextDelivery.Outcome.RETAINED&&ime.commits==0,"unsafe editor at delivery");
        ime=new Ime();check(ime.capture()==null,"no capture before start");ime.start(Ime.fp("chat.app",7,TEXT),false);check(ime.capture()==null,"no capture while keyboard hidden");
        ime.show();ime.safe=false;check(ime.capture()==null,"password/unsafe editor cannot capture");
        ime=new Ime();ime.start(null,false);ime.show();check(ime.capture()==null,"no editor info");

        // 4. Hidden in the same field: kept and inserted exactly once when the keyboard is visible again.
        ime=opened("chat.app",7);t=ime.capture();ime.hide();
        once=new TextDelivery.Once();
        check(deliver(t,"spaet",once,copies)==TextDelivery.Outcome.DEFERRED&&ime.commits==0,"hidden -> deferred, nothing sent");
        check(deliver(t,"spaet",once,copies)==TextDelivery.Outcome.ALREADY_HANDLED,"deferral is the single outcome");
        ime.show();check(ime.commits==1&&"spaet".equals(ime.field.toString())&&ime.late.size()==1,"reopen inserts once");
        ime.hide();ime.show();ime.start(Ime.fp("chat.app",7,TEXT),true);ime.show();check(ime.commits==1,"further reopen/restart never repeats");
        // Hidden, then restartInput of the same field while hidden, then visible.
        ime=opened("chat.app",7);t=ime.capture();ime.hide();deliver(t,"r",new TextDelivery.Once(),copies);ime.start(Ime.fp("chat.app",7,TEXT),true);ime.show();
        check(ime.commits==1&&ime.lost.isEmpty(),"restart while hidden still same field");
        // Connection temporarily missing while visible -> wait, not loss.
        ime=opened("chat.app",7);t=ime.capture();ime.connected=false;
        check(deliver(t,"c",new TextDelivery.Once(),copies)==TextDelivery.Outcome.DEFERRED,"no connection -> wait");
        ime.connected=true;ime.hide();ime.show();check(ime.commits==1,"delivered on next show with connection");

        // 5. Waiting result whose field ends is handed to explicit insertion, never auto-inserted elsewhere.
        for(String end:new String[]{"finish","fresh_other_field","fresh_same_metadata","unbind"}){
            ime=opened("chat.app",7);t=ime.capture();ime.hide();deliver(t,"weg",new TextDelivery.Once(),copies);
            if(end.equals("finish")||end.equals("unbind"))ime.finish();
            else ime.start(Ime.fp("chat.app",end.equals("fresh_other_field")?9:7,TEXT),false);
            ime.show();
            check(ime.commits==0&&ime.lost.size()==1&&"weg".equals(ime.lost.get(0)),"pending converted to explicit insertion on "+end);
        }

        // 6. Supersession: newer dictation, explicit insertion, cleared preview drop the waiting result.
        ime=opened("chat.app",7);t=ime.capture();ime.hide();deliver(t,"alt",new TextDelivery.Once(),copies);
        check(ime.chain.drop()!=null&&!ime.chain.hasPending(),"drop removes waiting result");ime.show();check(ime.commits==0,"dropped result never inserted later");
        ime=opened("chat.app",7);t=ime.capture();ime.hide();deliver(t,"alt",new TextDelivery.Once(),copies);ime.generation=2;ime.show();
        check(ime.commits==0&&ime.lost.contains("alt"),"older generation not inserted after a newer dictation started");
        ime=opened("chat.app",7);t=ime.capture();ime.hide();deliver(t,"eins",new TextDelivery.Once(),copies);
        DeliveryTarget t2=ime.capture();check(t2==null,"hidden keyboard: no new capture");ime.show();check(ime.commits==1,"one pending, one insertion");

        // 7. Binder failures: unclear commit is reported, never retried, copied or re-armed automatically.
        ime=opened("chat.app",7);t=ime.capture();ime.throwCommit=true;once=new TextDelivery.Once();
        check(deliver(t,"u",once,copies)==TextDelivery.Outcome.UNCERTAIN&&ime.commits==1&&copies[0]==0,"exception during commit -> UNCERTAIN, no clipboard");
        check(deliver(t,"u",once,copies)==TextDelivery.Outcome.ALREADY_HANDLED&&ime.commits==1,"no retry after unclear commit");
        ime.throwCommit=false;ime.hide();ime.show();check(ime.commits==1,"no late reinsertion after unclear commit");
        ime=opened("chat.app",7);t=ime.capture();ime.hide();deliver(t,"u",new TextDelivery.Once(),copies);ime.throwCommit=true;ime.show();
        check(ime.late.size()==1&&ime.late.get(0)==TextDelivery.Attempt.UNCERTAIN&&ime.commits==1,"deferred commit failure is UNCERTAIN");
        ime.throwCommit=false;ime.hide();ime.show();check(ime.commits==1,"deferred unclear commit never repeated");
        ime=opened("chat.app",7);t=ime.capture();ime.rejectCommit=true;
        check(deliver(t,"r",new TextDelivery.Once(),copies)==TextDelivery.Outcome.RETAINED&&copies[0]==0,"commit returned false: nothing sent, explicit insertion offered by caller");
        // A target that throws itself is also unclear.
        check(new TextDelivery.Once().run(true,false,new TextDelivery.DetailedPort(){
            public TextDelivery.Attempt attempt(){throw new IllegalStateException();}public boolean copy(){copies[0]++;return true;}})==TextDelivery.Outcome.UNCERTAIN&&copies[0]==0,"throwing target is unclear, not copied");
        check(new TextDelivery.Once().run(false,false,new TextDelivery.DetailedPort(){
            public TextDelivery.Attempt attempt(){throw new AssertionError("preview must never dispatch");}public boolean copy(){return true;}})==TextDelivery.Outcome.RETAINED,"preview-only result never dispatched");
        // Empty result never routed.
        ime=opened("chat.app",7);t=ime.capture();check(deliver(t,"",new TextDelivery.Once(),copies)==TextDelivery.Outcome.RETAINED&&ime.commits==0,"empty result");

        // 8. Strict session (manual insertion / selection translation) is unchanged by the chain.
        ImeTargetSession strict=new ImeTargetSession();Object editor=new Object();strict.start(editor,3,3);strict.show();strict.selection(3,3,-1,-1);
        ImeTargetSession.Target manual=strict.capture(editor,true,true);strict.selection(4,4,-1,-1);
        check(!strict.consume(manual,editor,true,true),"strict manual target still rejects cursor change");
        strict.selection(2,6,-1,-1);ImeTargetSession.Target sel=strict.captureSelected(editor,true,true);strict.selection(2,5,-1,-1);
        check(!strict.consume(sel,editor,true,true),"selection translation still requires unchanged selection");
        System.out.println(checks+" dictation insertion checks PASS; production FieldChain/Once, synthetic editor only, no Android runtime");
    }
    static String insertAfterCursorMove(){
        Ime ime=opened("chat.app",7);ime.field.append("abc");ime.cursor=3;DeliveryTarget t=ime.capture();ime.cursor=1;
        deliver(t,"X",new TextDelivery.Once(),new int[1]);return ime.field.toString();
    }
}
