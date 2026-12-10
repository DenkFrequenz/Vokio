package de.sascha.voice;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Insert-now / refine-later for one dictation. Editor reads never run on the main thread: they run
 * on the bounded editor lane and return through main-thread callbacks that re-validate everything
 * (same connection, field chain, visibility, safety, cursor, region not invalidated, caller still
 * live). The main thread only issues non-blocking writes. Every doubt keeps the original; a slow,
 * busy or unreadable editor falls back to the unchanged one-shot final delivery. Captured context
 * is ephemeral memory only and never logged.
 */
final class ProgressiveInsertion {
    /** Subset of android.view.inputmethod.InputConnection used here. Calls may throw. */
    interface Editor {
        boolean beginBatchEdit();
        boolean endBatchEdit();
        boolean finishComposingText();
        boolean setSelection(int start,int end);
        CharSequence getTextBeforeCursor(int n);
        CharSequence getTextAfterCursor(int n);
        CharSequence getSelectedText();
        boolean commitText(String text);
    }
    /** Main-thread view of the keyboard service plus its two schedulers. */
    interface Host {
        Editor editor();
        Object connection();
        long chain();
        boolean visible();
        boolean safe();
        int selStart();
        int selEnd();
        /** Bounded editor lane; false when busy. Never the main thread. */
        boolean offMain(Runnable task);
        void main(Runnable task);
        void mainDelayed(Runnable task,long ms);
        /** Closed diagnostic vocabulary only (why no early original was sent); never editor content. */
        default void note(String code){}
    }
    static final int CONTEXT=64;
    static final long READ_TIMEOUT_MS=750;
    enum Refine { REPLACED, UNCHANGED, SKIPPED_CHANGED, REJECTED, UNCERTAIN, NOT_PROGRESSIVE }
    private enum Phase { PREPARING, COMMITTED, CONFIRMED, VERIFYING, DONE }

    /** The range this dictation itself inserted. Usable for at most one refinement. */
    static final class Region {
        final long chain;final int start,end;
        private final Object connection;
        private final String original;
        private String before,after;
        private Phase phase=Phase.PREPARING;
        private boolean valid=true;
        private Region(long chain,int start,String original,Object connection){
            this.chain=chain;this.start=start;this.end=start+original.length();this.original=original;this.connection=connection;
        }
        boolean valid(){return valid;}
        String original(){return original;}
        /** Any foreign editor/user event, cancellation or new dictation. */
        void invalidate(){valid=false;before=after=null;phase=Phase.DONE;}
        /** Selection callbacks: only the own cursor keeps the region (start before, end after commit). */
        void selection(int s,int e){
            if(!valid)return;
            if(phase==Phase.PREPARING){if(s!=start||e!=start)invalidate();return;}
            if(s==end&&e==end){if(phase==Phase.COMMITTED)phase=Phase.CONFIRMED;return;}
            // Before our commit is reported, a stale callback may still show the old cursor.
            if(!(phase==Phase.COMMITTED&&s==start&&e==start))invalidate();
        }
    }
    /** attempt==null: the editor was not tried with the dictated text; the target stays unspent. */
    static final class Insert {
        static final Insert NONE=new Insert(null,null);
        /** Like NONE; additionally the editor returned no context at all (unreadable editor or a dead input session). */
        static final Insert UNREADABLE=new Insert(null,null);
        final TextDelivery.Attempt attempt;final Region region;
        Insert(TextDelivery.Attempt attempt,Region region){this.attempt=attempt;this.region=region;}
        boolean attempted(){return attempt!=null;}
    }
    /** Context read result, produced off the main thread. */
    static final class Snapshot {
        final String before,after;
        private Snapshot(String before,String after){this.before=before;this.after=after;}
    }
    private static TextDelivery.Attempt commit(Editor e,String text){
        try{return e.commitText(text)?TextDelivery.Attempt.ACCEPTED:TextDelivery.Attempt.REJECTED;}
        catch(RuntimeException uncertain){return TextDelivery.Attempt.UNCERTAIN;}
    }
    /** Editor lane only. null when unreadable, failing or a selection exists. */
    static Snapshot read(Editor e,int beforeLength){
        try{
            CharSequence before=e.getTextBeforeCursor(beforeLength),after=e.getTextAfterCursor(CONTEXT),selected=e.getSelectedText();
            if(before==null||after==null||selected!=null&&selected.length()>0)return null;
            return new Snapshot(before.toString(),after.toString());
        }catch(RuntimeException unavailable){return null;}
    }
    private static boolean same(Host h,Region r,int cursor){
        return r.valid&&h.connection()==r.connection&&h.chain()==r.chain&&r.chain>=0&&h.visible()&&h.safe()&&h.selStart()==cursor&&h.selEnd()==cursor;
    }
    /**
     * An input session that was cancelled or deactivated on the app side (for example when the app
     * replaced its text right after restarting input) returns nothing on reads, refuses a cursor
     * update request and silently drops writes while reporting success. A merely unreadable but
     * live editor still answers the request and keeps receiving the text as before.
     */
    static boolean holdBack(boolean contextWasUnreadable,boolean answersCursorRequest){return contextWasUnreadable&&!answersCursorRequest;}
    /**
     * Same decision for every final text, with the editor's own history as evidence: cursor updates
     * and readable context are optional for editors, so their absence only identifies a dead session
     * when this very field answered before (cursor request granted or initial text reported).
     */
    static boolean unreachable(boolean fieldAnsweredBefore,boolean contextUnreadable,boolean answersCursorRequest){
        return fieldAnsweredBefore&&holdBack(contextUnreadable,answersCursorRequest);
    }
    /** Liveness of the input session as seen off the main thread right before the final commit. */
    enum Probe { ALIVE, UNREACHABLE, SLOW }
    /** What became of a final text after its guarded commit attempt. */
    enum Final { COMMITTED, HELD_UNREACHABLE, WAIT_AGAIN, LOST }
    interface FinalHost {
        Object connection();
        long chain();
        /** Still this dictation's authorised field (independent of visibility). */
        boolean owned();
        boolean shown();
        boolean offMain(Runnable task);
        void main(Runnable task);
        void mainDelayed(Runnable task,long ms);
        /** Off the main thread, bounded by the caller's timeout; no write. */
        Probe probe(Object connection);
        /** The single write, on the main thread. */
        TextDelivery.Attempt commit(Object connection);
    }
    interface FinalDone { void accept(Final result,TextDelivery.Attempt attempt); }
    /**
     * Final dictation text for a shown, connected field: one liveness probe off the main thread,
     * then every ownership condition again on the main thread, then at most one write.
     * A slow but living editor (probe not back within the limit, lane busy) still gets its text,
     * exactly as a direct commit would; only a session that positively stopped answering holds the
     * text back. If the session object changed or the keyboard hid during the probe, nothing was
     * sent and the caller may wait for the same field again. done runs exactly once on the main thread.
     */
    static void commitFinal(FinalHost h,FinalDone done){
        final Object connection=h.connection();final long owner=h.chain();
        if(connection==null||owner<0){done.accept(h.owned()&&owner>=0?Final.WAIT_AGAIN:Final.LOST,null);return;}
        Once<Probe> once=new Once<>(probe->{
            if(owner!=h.chain()||!h.owned()){done.accept(Final.LOST,null);return;}
            if(h.connection()!=connection||!h.shown()){done.accept(Final.WAIT_AGAIN,null);return;}
            if(probe==Probe.UNREACHABLE){done.accept(Final.HELD_UNREACHABLE,null);return;}
            done.accept(Final.COMMITTED,h.commit(connection));
        });
        if(!h.offMain(()->{Probe probe;try{probe=h.probe(connection);}catch(RuntimeException unknown){probe=Probe.ALIVE;}final Probe result=probe;h.main(()->once.fire(result));}))
            h.main(()->once.fire(Probe.SLOW));
        h.mainDelayed(()->once.fire(Probe.SLOW),READ_TIMEOUT_MS);
    }
    /** Runs a callback once: from the read result or the timeout, whichever comes first. */
    private static final class Once<T> {
        private boolean done;private final Consumer<T> target;
        Once(Consumer<T> target){this.target=target;}
        boolean fire(T value){if(done)return false;done=true;target.accept(value);return true;}
        boolean done(){return done;}
    }

    /**
     * Normal one-shot delivery, unchanged behaviour: commit at the current cursor in one batch,
     * finish this keyboard's own composition and collapse a selection to its end. No context reads
     * except the selected-text check when the cursor is unknown (pre-existing behaviour).
     */
    static TextDelivery.Attempt insert(Editor e,int lastStart,int lastEnd,String text){
        boolean batch=false;
        try{
            try{
                batch=e.beginBatchEdit();
                if(!e.finishComposingText())return TextDelivery.Attempt.REJECTED;
                if(lastStart>=0&&lastEnd>=0){
                    if(lastStart!=lastEnd){int end=Math.max(lastStart,lastEnd);if(!e.setSelection(end,end))return TextDelivery.Attempt.REJECTED;}
                }else{
                    CharSequence selected=e.getSelectedText();
                    if(selected!=null&&selected.length()>0)return TextDelivery.Attempt.REJECTED; // never overwrite
                }
            }catch(RuntimeException beforeCommit){return TextDelivery.Attempt.REJECTED;} // dictated text not sent yet
            return commit(e,text);
        }finally{
            if(batch)try{e.endBatchEdit();}catch(RuntimeException ignored){}
        }
    }

    private static Insert writeEarly(Editor editor,Region r,Snapshot s,String original,Runnable spend){
        boolean batch=false;TextDelivery.Attempt result;
        try{
            try{batch=editor.beginBatchEdit();if(!editor.finishComposingText()){r.invalidate();return Insert.NONE;}}
            catch(RuntimeException beforeCommit){r.invalidate();return Insert.NONE;}
            spend.run(); // dictated text goes to the editor now: never a second automatic commit
            result=commit(editor,original);
        }finally{if(batch)try{editor.endBatchEdit();}catch(RuntimeException ignored){}}
        if(result==TextDelivery.Attempt.ACCEPTED){r.before=s.before;r.after=s.after;r.phase=Phase.COMMITTED;return new Insert(result,r);}
        r.invalidate();return new Insert(result,null);
    }
    private static Refine replace(Editor editor,int start,int end,String finalText){
        boolean batch=false;
        try{
            try{
                batch=editor.beginBatchEdit();
                if(!editor.finishComposingText()||!editor.setSelection(start,end))return Refine.SKIPPED_CHANGED;
            }catch(RuntimeException beforeReplace){return Refine.SKIPPED_CHANGED;}
            TextDelivery.Attempt result=commit(editor,finalText);
            if(result==TextDelivery.Attempt.REJECTED){
                try{editor.setSelection(end,end);}catch(RuntimeException ignored){} // cursor back behind untouched original
                return Refine.REJECTED;
            }
            return result==TextDelivery.Attempt.ACCEPTED?Refine.REPLACED:Refine.UNCERTAIN; // never retried
        }finally{if(batch)try{editor.endBatchEdit();}catch(RuntimeException ignored){}}
    }
    /**
     * Main thread. Prepares the early original without blocking: reads the context off-main, then
     * commits on the main thread only if nothing changed meanwhile and ready still holds (target
     * unspent, caller live, final result not yet handled). done receives exactly one Insert;
     * NONE means nothing was sent and the final delivery remains fully available.
     * Returns the region to track for invalidation, or null when nothing was started.
     */
    static Region early(Host h,String original,BooleanSupplier ready,Runnable spend,Consumer<Insert> done){
        int cursor=h.selStart();Editor editor=h.editor();
        if(original==null||original.isEmpty()||editor==null||cursor<0||h.selEnd()!=cursor||!ready.getAsBoolean()){
            h.note(original==null||original.isEmpty()?"empty_text":editor==null?"no_connection":cursor<0?"cursor_unknown":h.selEnd()!=cursor?"selection_active":"target_not_ready");
            done.accept(Insert.NONE);return null;
        }
        Region r=new Region(h.chain(),cursor,original,h.connection());
        if(!same(h,r,cursor)){h.note("target_changed_before_read");done.accept(Insert.NONE);return null;}
        Once<Insert> once=new Once<>(done);
        boolean submitted=h.offMain(()->{
            Snapshot s=read(editor,CONTEXT);
            h.main(()->{
                if(once.done())return;
                if(s==null||r.phase!=Phase.PREPARING||!same(h,r,cursor)||!ready.getAsBoolean()){
                    h.note(s==null?"context_unreadable":r.phase!=Phase.PREPARING?"editor_event_during_read":!same(h,r,cursor)?"target_changed_during_read":"target_not_ready_after_read");
                    r.invalidate();once.fire(s==null?Insert.UNREADABLE:Insert.NONE);return;
                }
                // Writes only; the prepared context is the proof base for a later refinement.
                Insert outcome=writeEarly(editor,r,s,original,spend);
                once.fire(outcome); // after the batch has ended
            });
        });
        if(!submitted){h.note("editor_lane_busy");r.invalidate();once.fire(Insert.NONE);return null;}
        h.mainDelayed(()->{if(!once.done()){h.note("context_read_timeout");r.invalidate();once.fire(Insert.NONE);}},READ_TIMEOUT_MS);
        return r;
    }

    /**
     * Main thread. Replaces the own region by the finished text at most once. The verification
     * read runs off-main; on return everything is re-checked on the main thread before the
     * non-blocking replacement writes. live: caller still owns this dictation. done exactly once.
     */
    static void refine(Host h,Region r,String finalText,BooleanSupplier live,Consumer<Refine> done){
        if(r==null){done.accept(Refine.NOT_PROGRESSIVE);return;}
        if(finalText==null||finalText.isEmpty()){r.invalidate();done.accept(Refine.SKIPPED_CHANGED);return;}
        if(r.original.equals(finalText)){r.invalidate();done.accept(Refine.UNCHANGED);return;}
        Editor editor=h.editor();
        if(editor==null||r.phase!=Phase.CONFIRMED||!same(h,r,r.end)||!live.getAsBoolean()){r.invalidate();done.accept(Refine.SKIPPED_CHANGED);return;}
        r.phase=Phase.VERIFYING;
        Once<Refine> once=new Once<>(done);
        boolean submitted=h.offMain(()->{
            Snapshot s=read(editor,r.original.length()+CONTEXT);
            h.main(()->{
                if(once.done())return;
                String before=r.before,after=r.after;
                boolean usable=s!=null&&r.phase==Phase.VERIFYING&&same(h,r,r.end)&&live.getAsBoolean()
                    &&s.before.equals(before+r.original)&&s.after.equals(after);
                r.invalidate(); // single decision, before any write
                once.fire(usable?replace(editor,r.start,r.end,finalText):Refine.SKIPPED_CHANGED); // after the batch has ended
            });
        });
        if(!submitted){r.invalidate();once.fire(Refine.SKIPPED_CHANGED);return;}
        h.mainDelayed(()->{if(!once.done()){r.invalidate();once.fire(Refine.SKIPPED_CHANGED);}},READ_TIMEOUT_MS);
    }
}
