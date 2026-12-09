package de.sascha.voice;

import java.util.ArrayList;
import java.util.List;

/**
 * Production ProgressiveInsertion/ProgressiveDelivery/FieldChain/Once with a synthetic editor that
 * behaves like an Android Editable and explicit schedulers: an editor lane (off-main reads) and a
 * main queue with delayed tasks. Every main-thread read is counted and must be zero for the
 * progressive path. The Ime glue mirrors SparkyInputMethodService.captureDictation.
 */
public final class ProgressiveInsertionChecks {
    private static int checks;
    private static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static final int TEXT=android.text.InputType.TYPE_CLASS_TEXT;
    static boolean onMain;

    static final class Field implements ProgressiveInsertion.Editor {
        final StringBuilder text=new StringBuilder();int selStart,selEnd,compStart=-1,compEnd=-1,depth,commits,mainReads,laneReads;
        boolean readable=true,rejectCommit,throwCommit,upper,changed;Ime ime;
        /** Cancelled/deactivated input session: no reads, no answer, writes accepted but dropped. */
        boolean deadSession;
        boolean answers(){return !deadSession;}
        /** Like Android: callbacks for IME writes arrive later on the main thread. */
        void report(){changed=false;final int a=selStart,b=selEnd;if(ime!=null)ime.mainQ.add(()->ime.selection(a,b));}
        /** Callbacks for user/app edits that already arrived. */
        void reportNow(){changed=false;if(ime!=null)ime.selection(selStart,selEnd);}
        void op(){changed=true;if(depth==0)report();}
        void userSelect(int s,int e){selStart=s;selEnd=e;reportNow();}
        void readCount(){if(onMain)mainReads++;else laneReads++;}
        public boolean beginBatchEdit(){depth++;return true;}
        public boolean endBatchEdit(){if(depth>0&&--depth==0&&changed)report();return true;}
        public boolean finishComposingText(){if(compStart>=0){compStart=compEnd=-1;op();}return true;}
        public boolean setSelection(int s,int e){if(s<0||e>text.length())return false;selStart=s;selEnd=e;op();return true;}
        public CharSequence getTextBeforeCursor(int n){readCount();if(deadSession)return null;return readable?text.substring(Math.max(0,selStart-n),selStart):null;}
        public CharSequence getTextAfterCursor(int n){readCount();if(deadSession)return null;return readable?text.substring(selEnd,Math.min(text.length(),selEnd+n)):null;}
        public CharSequence getSelectedText(){readCount();return selStart==selEnd?null:text.substring(selStart,selEnd);}
        public boolean commitText(String t){
            commits++;if(throwCommit)throw new IllegalStateException("synthetic binder failure");if(rejectCommit)return false;
            if(deadSession){dropped++;return true;}
            if(upper)t=t.toUpperCase(java.util.Locale.ROOT);
            int s=compStart>=0?compStart:selStart,e=compStart>=0?compEnd:selEnd;
            text.replace(s,e,t);selStart=selEnd=s+t.length();compStart=compEnd=-1;op();return true;
        }
        int dropped;
        void type(String t){text.insert(selStart,t);selStart=selEnd=selStart+t.length();reportNow();}
        void keyboardComposesLastWord(int len){compStart=selStart-len;compEnd=selStart;reportNow();}
        String value(){return text.toString();}
    }
    /** Mirrors the SparkyInputMethodService wiring: chain, tracked region, host and invalidations. */
    static final class Ime implements ProgressiveInsertion.Host {
        final ImeTargetSession.FieldChain chain=new ImeTargetSession.FieldChain();final Field field;
        final List<Runnable> lane=new ArrayList<>(),mainQ=new ArrayList<>(),delayed=new ArrayList<>();
        ProgressiveInsertion.Region region;int lastStart,lastEnd;boolean safe=true,laneBusy,visibleView=true;int generation=1;Object connection=new Object();
        Ime(Field f){field=f;f.ime=this;chain.freshStart(new ImeTargetSession.FieldChain.Fingerprint("chat.app",7,null,TEXT,null));chain.show();lastStart=f.selStart;lastEnd=f.selEnd;}
        void selection(int s,int e){lastStart=s;lastEnd=e;if(region!=null)region.selection(s,e);}
        void drop(){if(region!=null)region.invalidate();region=null;}
        void hide(){chain.hide();visibleView=false;drop();}
        void show(){chain.show();visibleView=true;ImeTargetSession.FieldChain.Pending p=chain.takeReady(safe,true);if(p!=null){late++;ProgressiveInsertion.insert(field,lastStart,lastEnd,p.text);}}
        void restart(){drop();connection=new Object();chain.restart(new ImeTargetSession.FieldChain.Fingerprint("chat.app",7,null,TEXT,null));chain.show();}
        void otherField(){drop();connection=new Object();chain.finish();chain.freshStart(new ImeTargetSession.FieldChain.Fingerprint("chat.app",8,null,TEXT,null));chain.show();}
        int late,held;
        // Host
        public ProgressiveInsertion.Editor editor(){return field;}
        public Object connection(){return connection;}
        public long chain(){return chain.token();}
        public boolean visible(){return chain.visible()&&visibleView;}
        public boolean safe(){return safe;}
        public int selStart(){return lastStart;}
        public int selEnd(){return lastEnd;}
        public boolean offMain(Runnable task){if(laneBusy||!lane.isEmpty())return false;lane.add(task);return true;}
        public void main(Runnable task){mainQ.add(task);}
        public void mainDelayed(Runnable task,long ms){delayed.add(task);}
        final List<String> notes=new ArrayList<>();
        public void note(String code){notes.add(code);}
        /** Editor lane completes its read (off-main) and posts the result. */
        void runLane(){List<Runnable> l=new ArrayList<>(lane);lane.clear();onMain=false;for(Runnable r:l)r.run();onMain=true;}
        void runMain(){while(!mainQ.isEmpty()){Runnable r=mainQ.remove(0);r.run();}}
        void runTimeouts(){List<Runnable> d=new ArrayList<>(delayed);delayed.clear();for(Runnable r:d)r.run();}
        void settle(){runLane();runMain();runMain();}
        DeliveryTarget.Progressive capture(){
            ImeTargetSession.FieldChain.Ticket t=chain.capture(safe,true);
            if(t==null)return null;
            return new DeliveryTarget.Progressive(){
                boolean unreadable;
                public TextDelivery.Attempt deliver(String text){
                    if(ProgressiveInsertion.holdBack(unreadable,field.answers())){chain.spend(t);held++;return TextDelivery.Attempt.REJECTED;}
                    switch(chain.route(t,safe,true,text,generation)){
                        case COMMIT:drop();return ProgressiveInsertion.insert(field,lastStart,lastEnd,text);
                        case DEFER:return TextDelivery.Attempt.DEFERRED;default:return TextDelivery.Attempt.REJECTED;}
                }
                public void early(String original,java.util.function.BooleanSupplier ready,java.util.function.Consumer<ProgressiveInsertion.Insert> done){
                    drop();
                    java.util.function.BooleanSupplier all=()->ready.getAsBoolean()&&chain.ready(t,safe&&visibleView,true);
                    ProgressiveInsertion.Region started=ProgressiveInsertion.early(Ime.this,original,all,()->chain.spend(t),
                        inserted->{if(inserted==ProgressiveInsertion.Insert.UNREADABLE)unreadable=true;if(region!=null&&region!=inserted.region&&!region.valid())region=null;done.accept(inserted);});
                    region=started;
                }
                public void refine(ProgressiveInsertion.Region own,String finalText,java.util.function.BooleanSupplier live,java.util.function.Consumer<ProgressiveInsertion.Refine> done){
                    if(own==null||own!=region){if(own!=null)own.invalidate();done.accept(own==null?ProgressiveInsertion.Refine.NOT_PROGRESSIVE:ProgressiveInsertion.Refine.SKIPPED_CHANGED);return;}
                    ProgressiveInsertion.refine(Ime.this,own,finalText,live,r->{if(region==own)region=null;done.accept(r);});
                }
            };
        }
    }
    /** VoiceApp.tryEarlyDictation + finishDictation decision path without Android messages. */
    static final class Run {
        final ProgressiveDelivery progress;final DeliveryTarget target;final TextDelivery.Once once=new TextDelivery.Once();
        TextDelivery.Outcome normal;ProgressiveDelivery.Final action;ProgressiveInsertion.Refine refine;int dispatched,finals;boolean live=true;
        Run(DeliveryTarget target,boolean cleanup,String language,boolean preview){this.target=target;progress=new ProgressiveDelivery(1,cleanup,language,preview);}
        Run raw(String original){
            if(target instanceof DeliveryTarget.Progressive&&progress.claimEarly())
                ((DeliveryTarget.Progressive)target).early(original,()->!progress.finished()&&live,i->{progress.record(original,i);if(progress.early()==ProgressiveDelivery.Early.ACCEPTED&&live)dispatched++;});
            return this;
        }
        Run fin(String finalText){
            action=progress.decide(finalText,true,target instanceof DeliveryTarget.Progressive);
            if(action==ProgressiveDelivery.Final.NORMAL){finals++;normal=once.run(true,false,new TextDelivery.DetailedPort(){
                public TextDelivery.Attempt attempt(){return target==null?TextDelivery.Attempt.REJECTED:target.deliver(finalText);}public boolean copy(){throw new AssertionError("never clipboard");}});return this;}
            if(action==ProgressiveDelivery.Final.ALREADY_HANDLED||!once.claim())return this;
            if(action==ProgressiveDelivery.Final.REFINE)((DeliveryTarget.Progressive)target).refine(progress.region(),finalText,()->live,r->{refine=r;finals++;});
            else finals++;
            return this;
        }
        boolean early(){return progress.early()==ProgressiveDelivery.Early.ACCEPTED;}
    }
    static Field field(String text){Field f=new Field();f.text.append(text);f.selStart=f.selEnd=text.length();return f;}
    static final String RAW="das ist ein test",FMT="Das ist ein Test.";
    /** Early original through the real non-blocking preparation. */
    static Run started(Ime ime,String raw){Run r=new Run(ime.capture(),true,"Deutsch",false).raw(raw);ime.settle();ime.runMain();return r;}

    public static void main(String[] args){
        onMain=true;
        // 1. Original via off-main preparation, formatting via off-main verification; no main-thread reads.
        Field f=field("Hallo ");Ime ime=new Ime(f);Run r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);
        check(f.commits==0&&!r.early()&&ime.lane.size()==1,"raw callback returns at once; read queued on editor lane");
        ime.runLane();check(f.commits==0,"lane only reads, never writes");ime.runMain();
        check(r.early()&&r.dispatched==1&&f.value().equals("Hallo "+RAW)&&f.commits==1,"original dispatched on main after preparation");
        r.fin(FMT);check(r.finals==0&&f.commits==1&&ime.lane.size()==1,"final waits for off-main verification, nothing written yet");
        ime.settle();check(r.refine==ProgressiveInsertion.Refine.REPLACED&&r.finals==1&&f.value().equals("Hallo "+FMT)&&f.commits==2&&f.selStart==f.value().length(),"formatted own range once, cursor behind it");
        check(f.mainReads==0&&f.laneReads==6,"all context reads off-main ("+f.mainReads+" main)");
        r.fin(FMT);ime.settle();check(f.commits==2&&r.finals==1,"late second final cannot apply again");
        // 2. Identical final: no verification read, no second commit.
        f=field("A ");ime=new Ime(f);r=started(ime,FMT);r.fin(FMT);
        check(r.action==ProgressiveDelivery.Final.UNCHANGED&&f.commits==1&&ime.lane.isEmpty(),"identical result: single commit");
        // 3. Keyboard composing mark on the last word is harmless.
        f=field("");ime=new Ime(f);r=started(ime,RAW);f.keyboardComposesLastWord(4);r.fin(FMT);ime.settle();
        check(r.refine==ProgressiveInsertion.Refine.REPLACED&&f.value().equals(FMT),"own composing mark is harmless");
        // 4. Changes after the early commit keep the original, never overwrite foreign text.
        for(String change:new String[]{"typed","key","cursor","click","restart","other-field","hidden","new-dictation","context-before","context-after","unsafe","selection","cancel"}){
            f=field("Hallo ");ime=new Ime(f);r=started(ime,RAW);String expected="Hallo "+RAW;
            switch(change){
                case "typed":f.type("x");expected+="x";break;
                case "key":case "click":case "new-dictation":ime.drop();break;
                case "cursor":f.userSelect(2,2);break;
                case "restart":ime.restart();break;
                case "other-field":ime.otherField();break;
                case "hidden":ime.hide();ime.show();break;
                case "context-before":f.text.setCharAt(0,'h');expected="h"+expected.substring(1);break; // same length, no callback
                case "context-after":f.text.append("!");expected+="!";break;
                case "unsafe":ime.safe=false;break;
                case "selection":f.userSelect(f.selStart-4,f.selStart);break;
                case "cancel":r.live=false;break;
            }
            int commits=f.commits;r.fin(FMT);ime.settle();
            check(r.refine!=ProgressiveInsertion.Refine.REPLACED&&r.refine!=ProgressiveInsertion.Refine.UNCERTAIN&&r.finals==1,"refinement refused after "+change);
            check(f.commits==commits&&f.value().equals(expected),"original and user text untouched after "+change);
        }
        // 5. Changes WHILE the verification read is in flight: re-check on return refuses the write.
        for(String change:new String[]{"key","typed","restart","other-field","cancel","hidden","context"}){
            f=field("Hallo ");ime=new Ime(f);r=started(ime,RAW);r.fin(FMT);String expected="Hallo "+RAW;
            check(ime.lane.size()==1,"verification in flight "+change);
            if(change.equals("context"))ime.runLane(); // read done, then text changes before main applies
            switch(change){
                case "key":ime.drop();break;case "typed":f.type("y");expected+="y";break;case "restart":ime.restart();break;
                case "other-field":ime.otherField();break;case "cancel":r.live=false;break;case "hidden":ime.hide();break;
                case "context":f.type("z");expected+="z";break;
            }
            int commits=f.commits;ime.settle();
            check(r.refine==ProgressiveInsertion.Refine.SKIPPED_CHANGED&&f.commits==commits&&f.value().equals(expected),"no stale off-main proof applied after in-flight "+change);
        }
        // 6. Changes WHILE preparing the early original: nothing written, final one-shot path stays.
        for(String change:new String[]{"key","typed","cursor","restart","other-field","hidden","cancel"}){
            f=field("Hallo ");ime=new Ime(f);DeliveryTarget.Progressive t=ime.capture();r=new Run(t,true,"Deutsch",false).raw(RAW);
            String base="Hallo ";
            switch(change){
                case "key":ime.drop();break;case "typed":f.type("x");base+="x";break;case "cursor":f.userSelect(0,0);break;
                case "restart":ime.restart();break;case "other-field":ime.otherField();break;case "hidden":ime.hide();break;case "cancel":r.live=false;break;
            }
            ime.settle();
            check(!r.early()&&f.commits==0&&r.dispatched==0,"no early commit after in-flight "+change);
            if(change.equals("key")||change.equals("typed")||change.equals("cursor")||change.equals("restart")){
                r.fin(FMT);check(r.action==ProgressiveDelivery.Final.NORMAL&&f.commits==1&&f.value().contains(FMT),"final one-shot formatted text after "+change);
            }
        }
        // 7. Slow reader: final arrives first -> unchanged one-shot final delivery; late read never commits.
        f=field("Hi ");ime=new Ime(f);r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);
        r.fin(FMT);check(r.action==ProgressiveDelivery.Final.NORMAL&&r.normal==TextDelivery.Outcome.DISPATCHED&&f.value().equals("Hi "+FMT)&&f.commits==1,"slow editor: formatted final text once, no wait");
        ime.settle();ime.runTimeouts();check(f.commits==1&&f.value().equals("Hi "+FMT)&&r.dispatched==0,"late preparation result discarded");
        // Slow reader beyond timeout: preparation gives up, final path normal.
        f=field("Hi ");ime=new Ime(f);r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);ime.runTimeouts();ime.settle();
        check(!r.early()&&f.commits==0,"preparation timeout commits nothing");r.fin(FMT);check(f.commits==1&&f.value().equals("Hi "+FMT),"final one-shot after timeout");
        // Slow verification beyond timeout: original kept, done fired once, late read ignored.
        f=field("");ime=new Ime(f);r=started(ime,RAW);r.fin(FMT);ime.runTimeouts();
        check(r.refine==ProgressiveInsertion.Refine.SKIPPED_CHANGED&&r.finals==1,"verification timeout completes final once");
        ime.settle();check(f.commits==1&&f.value().equals(RAW)&&r.finals==1,"late verification never writes");
        // Busy editor lane: no early attempt, no refinement, no blocking.
        f=field("");ime=new Ime(f);ime.laneBusy=true;r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);
        check(!r.early()&&f.commits==0,"busy lane: no early");r.fin(FMT);check(f.value().equals(FMT)&&f.commits==1,"busy lane: final one-shot");
        // 8. Commit failures.
        f=field("");ime=new Ime(f);r=started(ime,RAW);f.rejectCommit=true;r.fin(FMT);ime.settle();
        check(r.refine==ProgressiveInsertion.Refine.REJECTED&&f.value().equals(RAW)&&f.selStart==RAW.length()&&f.selEnd==RAW.length(),"rejected replacement keeps original, cursor restored");
        f=field("");ime=new Ime(f);r=started(ime,RAW);f.throwCommit=true;r.fin(FMT);ime.settle();int c=f.commits;f.throwCommit=false;r.fin(FMT);ime.settle();
        check(r.refine==ProgressiveInsertion.Refine.UNCERTAIN&&f.commits==c,"uncertain replacement is never retried");
        f=field("");f.rejectCommit=true;ime=new Ime(f);DeliveryTarget.Progressive t=ime.capture();r=new Run(t,true,"Deutsch",false).raw(RAW);ime.settle();f.rejectCommit=false;r.fin(FMT);
        check(r.action==ProgressiveDelivery.Final.EXPLICIT_ONLY&&f.commits==1&&f.value().isEmpty(),"rejected early commit: explicit insertion only");
        check(t.deliver(FMT)==TextDelivery.Attempt.REJECTED&&f.commits==1,"spent target cannot auto-commit afterwards");
        f=field("");f.throwCommit=true;ime=new Ime(f);r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);ime.settle();f.throwCommit=false;r.fin(FMT);
        check(r.action==ProgressiveDelivery.Final.EARLY_UNCERTAIN&&f.commits==1,"uncertain early commit: no second commit");
        f=field("");f.upper=true;ime=new Ime(f);r=started(ime,RAW);f.upper=false;r.fin(FMT);ime.settle();
        check(r.refine==ProgressiveInsertion.Refine.SKIPPED_CHANGED&&f.value().equals(RAW.toUpperCase(java.util.Locale.ROOT)),"filtered insertion is not overwritten");
        // 9. Not progressive: hidden, unreadable, unknown/non-collapsed cursor, translation, no cleanup, preview.
        f=field("Hi ");ime=new Ime(f);t=ime.capture();ime.hide();r=new Run(t,true,"Deutsch",false).raw(RAW);ime.settle();
        check(!r.early()&&f.commits==0&&ime.lane.isEmpty(),"hidden keyboard: nothing early, no read");
        check(ime.notes.equals(java.util.Arrays.asList("target_not_ready")),"hidden keyboard reports its closed skip reason: "+ime.notes);
        r.fin(FMT);check(r.normal==TextDelivery.Outcome.DEFERRED&&f.commits==0,"final text waits for the same field");
        ime.show();check(f.value().equals("Hi "+FMT)&&f.commits==1&&ime.late==1,"formatted text inserted once on reopen");ime.hide();ime.show();check(f.commits==1,"never twice");
        f=field("Hi ");f.readable=false;ime=new Ime(f);r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);ime.settle();
        check(!r.early()&&f.commits==0,"unreadable context: no unverifiable early insertion");
        check(ime.notes.equals(java.util.Arrays.asList("context_unreadable")),"unreadable context reports its closed skip reason: "+ime.notes);r.fin(FMT);
        check(r.normal==TextDelivery.Outcome.DISPATCHED&&f.commits==1&&f.value().equals("Hi "+FMT)&&ime.held==0,"unreadable editor still receives the formatted text once");
        // 9b. Dead input session (cancelled on the app side): reads return nothing, the cursor request is refused, writes would be dropped.
        f=field("Hi ");f.deadSession=true;ime=new Ime(f);r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);ime.settle();
        check(!r.early()&&f.commits==0&&ime.notes.equals(java.util.Arrays.asList("context_unreadable")),"dead session: no early write, reason recorded");r.fin(FMT);
        check(r.normal==TextDelivery.Outcome.RETAINED&&f.commits==0&&f.dropped==0&&ime.held==1&&f.value().equals("Hi "),"dead session: final text is held back instead of being dropped while reporting success");
        r.fin(FMT);check(f.commits==0&&ime.held==1,"dead session: held text is never sent automatically later");
        f=field("Hi ");ime=new Ime(f);t=ime.capture();f.deadSession=true;r=new Run(t,true,"Deutsch",false).raw(RAW);ime.settle();f.deadSession=false;r.fin(FMT);
        check(r.normal==TextDelivery.Outcome.DISPATCHED&&f.value().equals("Hi "+FMT)&&ime.held==0,"session answers again before the final text: delivered normally");
        check(!ProgressiveInsertion.holdBack(false,false)&&!ProgressiveInsertion.holdBack(true,true)&&ProgressiveInsertion.holdBack(true,false),"hold back only when unreadable and unanswered");
        f=field("Hi ");ime=new Ime(f);ime.lastStart=ime.lastEnd=-1;r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);
        check(!r.early()&&ime.lane.isEmpty(),"unknown cursor: no early read");
        check(ime.notes.equals(java.util.Arrays.asList("cursor_unknown")),"unknown cursor reports its closed skip reason: "+ime.notes);
        f=field("Hallo Welt");f.selStart=0;f.selEnd=5;ime=new Ime(f);r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW);
        check(!r.early()&&ime.lane.isEmpty(),"selection: no early, never replaced");r.fin(FMT);check(f.value().equals("Hallo"+FMT+" Welt"),"final collapses selection to its end");
        for(String[] v:new String[][]{{"true","Englisch","false"},{"false","Deutsch","false"},{"true","Deutsch","true"}}){
            f=field("");ime=new Ime(f);r=new Run(ime.capture(),Boolean.parseBoolean(v[0]),v[1],Boolean.parseBoolean(v[2])).raw(RAW);ime.settle();
            check(!r.early()&&f.commits==0&&ime.lane.isEmpty(),"final-only for "+String.join("/",v));
        }
        // 10. One early attempt and one final decision per dictation.
        f=field("");ime=new Ime(f);r=new Run(ime.capture(),true,"Deutsch",false).raw(RAW).raw(RAW);ime.settle();
        check(f.commits==1,"second raw callback cannot insert again");
        check(r.progress.decide(FMT,true,true)==ProgressiveDelivery.Final.REFINE&&r.progress.decide(FMT,true,true)==ProgressiveDelivery.Final.ALREADY_HANDLED,"single final decision");
        System.out.println(checks+" progressive insertion checks PASS; off-main reads only, re-validated main writes, synthetic editor, no Android runtime");
    }
}
