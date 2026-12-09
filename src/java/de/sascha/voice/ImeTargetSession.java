package de.sascha.voice;

/** Metadata-only native IME ownership. No editor strings, surrounding text or connection wrapper identity. */
final class ImeTargetSession {
    enum Reason { READY, NOT_STARTED, HIDDEN, EDITOR_CHANGED, UNSAFE_EDITOR, NO_CONNECTION, COMPOSITION_UNKNOWN, SELECTION, COMPOSITION }
    static final class Target {
        private final ImeTargetSession owner;
        private final Object editor;
        private final long epoch,revision;
        private final int cursor,end;
        private final boolean selected;
        Target(ImeTargetSession s){this(s,false);}
        Target(ImeTargetSession s,boolean selection){owner=s;editor=s.editor;epoch=s.epoch;revision=s.revision;cursor=s.start;end=s.end;selected=selection;}
    }
    static boolean cancelRecording(int owned,int current,String phase){
        return owned>=0&&owned==current&&("starting".equals(phase)||"recording".equals(phase));
    }
    private Object editor;
    private long epoch,revision;
    private boolean started,visible,compositionKnown;
    private int start=-1,end=-1,composingStart=-1,composingEnd=-1;
    void start(Object info,int initialStart,int initialEnd){
        epoch++;revision++;editor=info;started=true;visible=false;start=initialStart;end=initialEnd;
        compositionKnown=false;composingStart=composingEnd=-1;
    }
    void show(){revision++;visible=true;}
    void hide(){epoch++;revision++;visible=false;compositionKnown=false;}
    void finish(){hide();started=false;editor=null;start=end=-1;}
    void invalidate(){revision++;}
    void selection(int s,int e,int cs,int ce){
        // Android may repeat unchanged selection/composition after layout or IME UI updates.
        // Same-coordinate text edits are checked against a local context snapshot at dispatch.
        if(!compositionKnown||start!=s||end!=e||composingStart!=cs||composingEnd!=ce)revision++;
        start=s;end=e;composingStart=cs;composingEnd=ce;compositionKnown=true;
    }
    void anchor(int s,int e,int cs){
        // Geometry-only anchor refreshes must not invalidate an otherwise unchanged editor.
        if(!compositionKnown||start!=s||end!=e||composingStart!=cs)selection(s,e,cs,cs);
    }
    Reason reason(Object info,boolean safe,boolean connected){
        if(!started)return Reason.NOT_STARTED;
        if(!visible)return Reason.HIDDEN;
        if(editor==null||editor!=info)return Reason.EDITOR_CHANGED;
        if(!safe)return Reason.UNSAFE_EDITOR;
        if(!connected)return Reason.NO_CONNECTION;
        if(!compositionKnown)return Reason.COMPOSITION_UNKNOWN;
        if(start<0||start!=end)return Reason.SELECTION;
        if(composingStart>=0||composingEnd>=0)return Reason.COMPOSITION;
        return Reason.READY;
    }
    Target capture(Object info,boolean safe,boolean connected){
        return reason(info,safe,connected)==Reason.READY?new Target(this):null;
    }
    Target captureSelected(Object info,boolean safe,boolean connected){
        Reason r=reason(info,safe,connected);
        return r==Reason.SELECTION&&start>=0&&end>=0&&start!=end&&composingStart<0&&composingEnd<0?new Target(this,true):null;
    }
    boolean accepts(Target saved,Object current,boolean safe,boolean connected){
        Target now=saved!=null&&saved.selected?captureSelected(current,safe,connected):capture(current,safe,connected);
        return saved!=null&&now!=null&&saved.owner==this&&saved.editor==now.editor&&saved.epoch==now.epoch&&
            saved.revision==now.revision&&saved.cursor==now.cursor&&saved.end==now.end;
    }
    boolean consume(Target saved,Object current,boolean safe,boolean connected){
        if(!accepts(saved,current,safe,connected))return false;
        invalidate();return true; // Consumed before any remote operation, even if that operation throws.
    }

    /**
     * Field continuity for an explicitly started dictation, separate from the strict one-shot target
     * above (manual insertion and selection translation keep the strict rules).
     *
     * Android exposes no reliable per-field identity: fieldId may be 0/NO_ID, two fields may share
     * it, and a new chat in the same messenger yields identical metadata. The only framework signal
     * that a new start belongs to the SAME served view is onStartInput(restarting=true), which
     * InputMethodManager sends for restartInput() on the already connected view; a focus change
     * always arrives as restarting=false. A chain therefore survives restartInput with compatible
     * metadata, keyboard hide/show, clicks, cursor moves and text edits inside the field, and ends on
     * every fresh start, finish or unbind. No editor text is stored.
     */
    static final class FieldChain {
        static final class Fingerprint {
            private final String pkg,fieldName;
            private final int fieldId,kind;
            private final Object view;
            /** view: optional framework view key (AutofillId, API 34+); only a difference counts. */
            Fingerprint(String pkg,int fieldId,String fieldName,int inputType,Object view){
                this.pkg=pkg;this.fieldId=fieldId;this.fieldName=fieldName;this.view=view;
                kind=inputType&(android.text.InputType.TYPE_MASK_CLASS|android.text.InputType.TYPE_MASK_VARIATION);
            }
            /** Defense in depth on restart; never sufficient on its own to prove identity. */
            boolean compatibleRestart(Fingerprint o){
                return o!=null&&pkg!=null&&pkg.equals(o.pkg)&&fieldId==o.fieldId&&java.util.Objects.equals(fieldName,o.fieldName)
                    &&kind==o.kind&&(view==null||o.view==null||view.equals(o.view));
            }
        }
        static final class Ticket {
            private final FieldChain owner;private final long chain;private boolean used;
            private Ticket(FieldChain owner,long chain){this.owner=owner;this.chain=chain;}
        }
        static final class Pending {
            final String text;final int generation;private final long chain;
            private Pending(String text,int generation,long chain){this.text=text;this.generation=generation;this.chain=chain;}
        }
        enum Route { COMMIT, DEFER, REJECT }
        private long chain;
        private boolean active,visible;
        private Fingerprint field;
        private Pending pending;
        /** Non-restarting onStartInput: always a new chain, even with identical metadata. */
        Pending freshStart(Fingerprint f){Pending lost=end();active=f!=null;visible=false;field=f;return lost;}
        /** onStartInput(restarting=true): continue only for the same active, compatible field. */
        Pending restart(Fingerprint f){
            if(active&&field!=null&&field.compatibleRestart(f)){field=f;return null;}
            return freshStart(f);
        }
        void show(){if(active)visible=true;}
        void hide(){visible=false;}
        /** onFinishInput, onUnbindInput, destroy. Returns an undelivered pending result. */
        Pending finish(){Pending lost=end();active=false;visible=false;field=null;return lost;}
        private Pending end(){chain++;Pending lost=pending;pending=null;return lost;}
        /** Captured at the explicit dictation gesture; needs no editor text or snapshot. */
        Ticket capture(boolean safe,boolean connected){return active&&visible&&safe&&connected?new Ticket(this,chain):null;}
        /**
         * One decision per ticket. COMMIT: caller commits now at the current cursor. DEFER: kept for
         * exactly one later commit when the same chain is visible again. REJECT: nothing will be sent.
         * The ticket is spent in every case, before any remote operation.
         */
        Route route(Ticket t,boolean safe,boolean connected,String text,int generation){
            if(t==null||t.owner!=this||t.used)return Route.REJECT;
            t.used=true;
            if(t.chain!=chain||!active||!safe||text==null||text.isEmpty())return Route.REJECT;
            if(visible&&connected)return Route.COMMIT;
            pending=new Pending(text,generation,chain);return Route.DEFER;
        }
        /** Early original: would this ticket commit now? Does not spend it. */
        boolean ready(Ticket t,boolean safe,boolean connected){
            return t!=null&&t.owner==this&&!t.used&&t.chain==chain&&active&&visible&&safe&&connected;
        }
        /** Spend after the editor was actually tried with dictated text. */
        void spend(Ticket t){if(t!=null&&t.owner==this)t.used=true;}
        /** Current chain identity, or -1 when no field is active. */
        long token(){return active?chain:-1;}
        boolean visible(){return active&&visible;}
        /** Removes the pending result before the caller's single commit attempt. */
        Pending takeReady(boolean safe,boolean connected){
            if(pending==null||pending.chain!=chain||!active||!visible||!safe||!connected)return null;
            Pending p=pending;pending=null;return p;
        }
        /**
         * A result taken for a commit that was provably not sent (the session object changed or the
         * keyboard hid while the editor was probed) waits again for the same chain. Never after a write.
         */
        boolean hold(String text,int generation,long owner){
            if(!active||owner!=chain||pending!=null||text==null||text.isEmpty())return false;
            pending=new Pending(text,generation,chain);return true;
        }
        /** Superseded by a newer dictation or explicit user action; the text stays in history. */
        Pending drop(){Pending p=pending;pending=null;return p;}
        boolean hasPending(){return pending!=null;}
    }
}
