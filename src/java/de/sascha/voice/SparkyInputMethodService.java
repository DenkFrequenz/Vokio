package de.sascha.voice;

import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.inputmethod.*;
import dev.patrickgold.florisboard.FlorisImeService;

/** FlorisBoard keyboard with explicitly initiated dictation and one-shot editor ownership. */
public final class SparkyInputMethodService extends FlorisImeService {
    private static SparkyInputMethodService instance;
    private static long editorEpoch;
    private static final GlideCommitGate glideGate=new GlideCommitGate();
    public static long glideGeneration(){return glideGate.token();}
    public static void invalidateGlide(){glideGate.invalidate();}
    public static boolean canCommitGlide(long generation){return glideGate.accepts(generation)&&connected()&&instance.editor!=null&&KeyboardPolicy.voiceAllowed(instance.editorType);}
    private long preparationSequence;
    public static long editorEpoch(){return editorEpoch;}
    private VoiceApp app;
    private final ImeTargetSession session=new ImeTargetSession();
    /** Field continuity for explicitly started dictation; independent of the strict one-shot session. */
    private final ImeTargetSession.FieldChain chain=new ImeTargetSession.FieldChain();
    /** Range inserted early by the current dictation; any foreign event makes it unusable. */
    private ProgressiveInsertion.Region region;
    private void dropRegion(){ProgressiveInsertion.Region r=region;region=null;if(r!=null)r.invalidate();}
    private final Handler main=new Handler(Looper.getMainLooper());
    private EditorInfo editor;
    private String editorPackage;
    private int editorType,editorField,lastStart=-1,lastEnd=-1;
    private boolean bound,visible,preparing;
    private boolean popupBackConsumed;
    /** This field chain has answered text or cursor queries before (granted cursor updates or reported initial text). */
    private boolean fieldAnswers;
    /** Invalidates a final commit that is still probing when the user replaces the waiting result. */
    private long commitSerial;
    /** Re-probes of the current dictation's final text after a session change; reset when its delivery starts. */
    private int commitRounds;
    private final Runnable refresh=()->{if(app!=null)app.changed();};
    static boolean connected(){return instance!=null&&instance.authority()&&instance.visible;}
    public static void invalidateCurrent(){if(instance!=null){instance.session.invalidate();instance.dropRegion();}}
    static DeliveryTarget captureCurrent(){return connected()?instance.capture():null;}
    public static void toggleDictation(){startDictation("Deutsch");}
    public static void startDictation(String language){
        if(instance==null||!TranslationPolicy.allowed(language))return;
        DictationLanguage.select(instance,language);
        instance.dictate(false);
    }
    public static void insertPrepared(){if(instance!=null)instance.dictate(true);}
    /** A newer dictation or explicit insertion supersedes a result waiting for its field. */
    /** Cancelled dictation: its early original stays, but it may never be refined. */
    static void dropEarlyRegion(){if(instance!=null)instance.dropRegion();}
    static void dropPendingDelivery(){if(instance!=null){instance.commitSerial++;instance.chain.drop();instance.dropRegion();}}
    public static boolean voiceAvailable(){return connected()&&instance.safe();}
    public static boolean textToolsAvailable(){return connected()&&instance.editor!=null&&instance.getCurrentInputEditorInfo()==instance.editor&&TextShortcutRules.allowed(instance.editor.inputType,instance.editor.privateImeOptions);}
    private boolean authority(){return instance==this&&bound&&getCurrentInputStarted()&&ImeSetup.state(this)==ImeSetup.State.SELECTED;}
    @Override public void onCreate(){super.onCreate();app=VoiceApp.from(this);instance=this;}
    @Override public boolean onEvaluateFullscreenMode(){return false;}
    @Override public void onBindInput(){super.onBindInput();bound=true;}
    @Override public void onUnbindInput(){KeyboardPopups.dismissAll();editorEpoch++;glideGate.hide();bound=false;visible=false;session.finish();dropRegion();lost(chain.finish());editor=null;super.onUnbindInput();refresh.run();}
    @Override public void onStartInput(EditorInfo info,boolean restarting){
        KeyboardPopups.dismissAll();
        editorEpoch++;glideGate.invalidate();session.finish();dropRegion();super.onStartInput(info,restarting);remember(info);
        // Only restartInput on the already served view continues a dictation field; focus changes do not.
        long previousChain=chain.token();
        lost(restarting?chain.restart(fingerprint(info)):chain.freshStart(fingerprint(info)));
        // Evidence belongs to one field chain: a new field starts without any expectation.
        if(previousChain!=chain.token()){
            fieldAnswers=false;
            // A "restart" that is in fact another field (different id, type or view): held keys end here as well.
            if(restarting)cancelHeldKeys();
            // An emoji search belongs to the field it was opened in. Web forms and single-view apps change
            // fields with a restart; without this the keys would keep writing the search line in the new field.
            EmojiSearch.INSTANCE.reset();
        }
        if(reportsText(info))fieldAnswers=true;
    }
    /** Editors that hand over their surrounding text with the input start (every TextView) answer reads. */
    private static boolean reportsText(EditorInfo info){
        try{return info!=null&&info.getInitialTextBeforeCursor(1,0)!=null;}catch(RuntimeException unknown){return false;}
    }
    private static ImeTargetSession.FieldChain.Fingerprint fingerprint(EditorInfo info){
        if(info==null)return null;
        // EditorInfo exposes this identifier only from Android 16 (API 36).
        // Older versions use the existing package/field/type fingerprint.
        Object view=android.os.Build.VERSION.SDK_INT>=36?info.getAutofillId():null;
        return new ImeTargetSession.FieldChain.Fingerprint(info.packageName,info.fieldId,info.fieldName,info.inputType,view);
    }
    private void lost(ImeTargetSession.FieldChain.Pending pending){if(pending!=null&&app!=null)app.pendingDeliveryLost(pending.generation,pending.text);}
    private void remember(EditorInfo info){
        editor=info;editorPackage=info==null?null:info.packageName;editorType=info==null?0:info.inputType;editorField=info==null?0:info.fieldId;
        lastStart=info==null?-1:info.initialSelStart;lastEnd=info==null?-1:info.initialSelEnd;
        session.start(info,lastStart,lastEnd);
    }
    @Override public void onStartInputView(EditorInfo info,boolean restarting){
        if(info!=editor||restarting)remember(info);
        super.onStartInputView(info,restarting);visible=true;session.show();glideGate.show();chain.show();
        InputConnection connection=getCurrentInputConnection();
        if(connection!=null)try{fieldAnswers|=connection.requestCursorUpdates(InputConnection.CURSOR_UPDATE_IMMEDIATE|InputConnection.CURSOR_UPDATE_MONITOR);}catch(RuntimeException unavailable){/* Optional cursor geometry is not write authority. */}
        refresh.run();
        // After the framework finished showing this input: deliver a result kept for this same field.
        scheduleFlush();
    }
    /** Window became visible (follows onStartInputView in showWindow); second trigger for a waiting result. */
    @Override public void onWindowShown(){super.onWindowShown();scheduleFlush();}
    @Override public void onFinishInputView(boolean finishing){KeyboardPopups.dismissAll();glideGate.hide();visible=false;session.hide();chain.hide();dropRegion();super.onFinishInputView(finishing);refresh.run();}
    @Override public void onFinishInput(){KeyboardPopups.dismissAll();editorEpoch++;glideGate.hide();visible=false;session.finish();dropRegion();lost(chain.finish());editor=null;super.onFinishInput();refresh.run();}
    @Override public void onWindowHidden(){KeyboardPopups.dismissAll();glideGate.hide();visible=false;session.hide();chain.hide();dropRegion();super.onWindowHidden();refresh.run();scheduleFlush();}
    @Override public boolean onKeyDown(int keyCode,KeyEvent event){
        if(keyCode==KeyEvent.KEYCODE_BACK){
            if(event==null||event.getRepeatCount()==0)popupBackConsumed=KeyboardPopups.dismissAll();
            if(popupBackConsumed)return true;
        }
        return super.onKeyDown(keyCode,event);
    }
    @Override public boolean onKeyUp(int keyCode,KeyEvent event){
        if(keyCode==KeyEvent.KEYCODE_BACK&&popupBackConsumed){popupBackConsumed=false;return true;}
        return super.onKeyUp(keyCode,event);
    }
    @Override public void onUpdateSelection(int oldStart,int oldEnd,int start,int end,int composingStart,int composingEnd){
        lastStart=start;lastEnd=end;session.selection(start,end,composingStart,composingEnd);if(region!=null)region.selection(start,end);
        super.onUpdateSelection(oldStart,oldEnd,start,end,composingStart,composingEnd);
        scheduleFlush(); // no-op unless a result waits; delivery still needs the shown same field
    }
    @Override public void onUpdateCursorAnchorInfo(CursorAnchorInfo info){
        if(info!=null){lastStart=info.getSelectionStart();lastEnd=info.getSelectionEnd();session.anchor(lastStart,lastEnd,info.getComposingTextStart());if(region!=null)region.selection(lastStart,lastEnd);}
        super.onUpdateCursorAnchorInfo(info);
        scheduleFlush();
    }
    @Override public void onViewClicked(boolean changed){
        editorEpoch++;glideGate.invalidate();session.invalidate();dropRegion(); // any click: never refine afterwards
        // When provided, a reported focus change is additional evidence of a different field.
        // A plain click in the current field (false) must not discard a running dictation.
        if(changed){lost(chain.freshStart(fingerprint(getCurrentInputEditorInfo())));if(visible)chain.show();}
        super.onViewClicked(changed);
    }
    private boolean safe(){return fieldSafe()&&visible;}
    /** Current editor is ours to write into (bound, selected IME, non-password, not Vokio itself); visibility excluded. */
    private boolean fieldSafe(){
        EditorInfo now=getCurrentInputEditorInfo();
        return authority()&&now!=null&&now==editor&&java.util.Objects.equals(now.packageName,editorPackage)&&now.inputType==editorType&&now.fieldId==editorField
            &&KeyboardPolicy.voiceAllowed(now.inputType)&&EditorEventPolicy.safeEditor(now.packageName,getPackageName(),now.inputType,now.privateImeOptions);
    }
    static final class SelectedText {
        final String text;final DeliveryTarget target;
        SelectedText(String text,DeliveryTarget target){this.text=text;this.target=target;}
    }
    static SelectedText selectedForTranslation(){
        SparkyInputMethodService current=instance;
        if(current==null||!current.safe())return null;
        InputConnection connection=current.getCurrentInputConnection();if(connection==null)return null;
        ImeTargetSession.Target saved=current.session.captureSelected(current.getCurrentInputEditorInfo(),current.safe(),true);
        if(saved==null)return null;
        CharSequence selected=connection.getSelectedText(0);
        if(selected==null||selected.length()==0||selected.length()>8000)return null;
        String original=selected.toString();
        return new SelectedText(original,text->{
            InputConnection now=current.getCurrentInputConnection();
            if(!current.session.consume(saved,current.getCurrentInputEditorInfo(),current.safe(),now!=null))return TextDelivery.Attempt.REJECTED;
            try{
                CharSequence before=now.getSelectedText(0);if(before==null||!original.contentEquals(before))return TextDelivery.Attempt.REJECTED;
            }catch(RuntimeException unreadable){return TextDelivery.Attempt.REJECTED;}
            return commitOnce(now,text);
        });
    }
    private DeliveryTarget capture(){
        ImeTargetSession.Target saved=session.capture(getCurrentInputEditorInfo(),safe(),getCurrentInputConnection()!=null);
        if(saved==null)return null;
        EditorTextSnapshot context=readContext(getCurrentInputConnection());
        return text->{
            InputConnection connection=getCurrentInputConnection();
            if(!session.accepts(saved,getCurrentInputEditorInfo(),safe(),connection!=null))return TextDelivery.Attempt.REJECTED;
            if(!EditorTextSnapshot.compatible(context,readContext(connection)))return TextDelivery.Attempt.REJECTED;
            if(!session.consume(saved,getCurrentInputEditorInfo(),safe(),connection!=null))return TextDelivery.Attempt.REJECTED;
            return commitOnce(connection,text);
        };
    }
    /** Liveness of the input session; only asked when the editor returned no context. Unknown counts as alive. */
    private static boolean answers(InputConnection connection){
        try{return connection.requestCursorUpdates(InputConnection.CURSOR_UPDATE_IMMEDIATE|InputConnection.CURSOR_UPDATE_MONITOR);}
        catch(RuntimeException unknown){return true;}
    }
    /** Single remote commit. A thrown binder/remote error may already have reached the editor. */
    private static TextDelivery.Attempt commitOnce(InputConnection connection,String text){
        try{return connection.commitText(text,1)?TextDelivery.Attempt.ACCEPTED:TextDelivery.Attempt.REJECTED;}
        catch(RuntimeException uncertain){return TextDelivery.Attempt.UNCERTAIN;}
    }
    private static EditorTextSnapshot readContext(InputConnection connection){
        if(connection==null)return null;
        try{return EditorTextSnapshot.capture(connection.getTextBeforeCursor(128,0),connection.getTextAfterCursor(128,0));}
        catch(RuntimeException unavailable){return null;}
    }
    /**
     * Dictation target: the explicitly used field, not a text snapshot. Capturing needs no editor
     * round trip, so a slow editor never delays the microphone. Delivery inserts at the cursor that
     * is current at that time, also after restartInput of the same field, clicks, cursor moves or
     * text edits. A fresh framework field start, different app or unsafe field invalidates it.
     * Virtual fields hidden behind identical host-view metadata cannot be distinguished by Android.
     */
    private DeliveryTarget captureDictation(){
        ImeTargetSession.FieldChain.Ticket ticket=chain.capture(safe(),getCurrentInputConnection()!=null);
        if(ticket==null)return null;
        return new DeliveryTarget.Progressive(){
            @Override public TextDelivery.Attempt deliver(String text){
                InputConnection connection=getCurrentInputConnection();
                ImeTargetSession.FieldChain.Route route=chain.route(ticket,fieldSafe(),connection!=null,text,app.gate.generation);
                // Diagnostic only: which path the final text took (no content, no identifiers).
                android.util.Log.i("SparkyTiming","FINAL_TEXT_ROUTE route="+route.name()+" shown="+isInputViewShown()+" cursor_known="+(lastStart>=0&&lastEnd>=0));
                // The bound on re-probing belongs to this one dictation, whichever route it takes
                // (also a result that first waits for a hidden keyboard and is flushed later).
                commitRounds=0;
                switch(route){
                    case COMMIT:app.deliveryChecking=true;commitFinal(text,app.gate.generation);return TextDelivery.Attempt.DEFERRED;
                    // Our visibility flag may be stale (late onWindowHidden while actually shown):
                    // re-check once after this callback against the framework's own state.
                    // Only then: a genuinely hidden keyboard keeps the normal wait-for-reopen path.
                    case DEFER:if(isInputViewShown())scheduleFlush();return TextDelivery.Attempt.DEFERRED;
                    default:return TextDelivery.Attempt.REJECTED;
                }
            }
            @Override public void early(String original,java.util.function.BooleanSupplier ready,java.util.function.Consumer<ProgressiveInsertion.Insert> done){
                dropRegion();
                java.util.function.BooleanSupplier all=()->ready.getAsBoolean()&&chain.ready(ticket,safe(),getCurrentInputConnection()!=null);
                ProgressiveInsertion.Region started=ProgressiveInsertion.early(host,original,all,
                    ()->{chain.spend(ticket);invalidateGlide();session.invalidate();},
                    inserted->{if(region!=null&&region!=inserted.region&&!region.valid())region=null;done.accept(inserted);});
                region=started; // events invalidate it while the off-main preparation runs and after the commit
            }
            @Override public void refine(ProgressiveInsertion.Region own,String finalText,java.util.function.BooleanSupplier live,java.util.function.Consumer<ProgressiveInsertion.Refine> done){
                if(own==null||own!=region){if(own!=null)own.invalidate();done.accept(own==null?ProgressiveInsertion.Refine.NOT_PROGRESSIVE:ProgressiveInsertion.Refine.SKIPPED_CHANGED);return;}
                ProgressiveInsertion.refine(host,own,finalText,live,result->{
                    if(region==own)region=null;
                    if(result==ProgressiveInsertion.Refine.REPLACED||result==ProgressiveInsertion.Refine.UNCERTAIN){invalidateGlide();session.invalidate();}
                    done.accept(result);
                });
            }
        };
    }
    /**
     * Host for the progressive logic. Reads go to the bounded editor lane; results return to the
     * application main handler (not this service's handler, so onDestroy cannot swallow a final
     * callback; a destroyed service then simply fails every re-check).
     */
    private final ProgressiveInsertion.Host host=new ProgressiveInsertion.Host(){
        public ProgressiveInsertion.Editor editor(){InputConnection c=getCurrentInputConnection();return c==null?null:port(c);}
        public Object connection(){return getCurrentInputConnection();}
        public long chain(){return chain.token();}
        public boolean visible(){return chain.visible()&&visible;}
        public boolean safe(){return fieldSafe();}
        public int selStart(){return lastStart;}
        public int selEnd(){return lastEnd;}
        public boolean offMain(Runnable task){return BoundedWork.editor(task);}
        public void main(Runnable task){app.main.post(task);}
        public void mainDelayed(Runnable task,long ms){app.main.postDelayed(task,ms);}
        public void note(String code){android.util.Log.i("SparkyTiming","EARLY_TEXT_SKIPPED reason="+code);}
    };
    /** Adapter for the pure progressive logic; same calls as the direct InputConnection use. */
    private static ProgressiveInsertion.Editor port(InputConnection c){
        return new ProgressiveInsertion.Editor(){
            public boolean beginBatchEdit(){return c.beginBatchEdit();}
            public boolean endBatchEdit(){return c.endBatchEdit();}
            public boolean finishComposingText(){return c.finishComposingText();}
            public boolean setSelection(int start,int end){return c.setSelection(start,end);}
            public CharSequence getTextBeforeCursor(int n){return c.getTextBeforeCursor(n,0);}
            public CharSequence getTextAfterCursor(int n){return c.getTextAfterCursor(n,0);}
            public CharSequence getSelectedText(){return c.getSelectedText(0);}
            public boolean commitText(String text){return c.commitText(text,1);}
        };
    }
    /**
     * One coalesced main-thread check for a waiting result, posted so it runs after the current
     * framework callback has finished. Triggers: onStartInputView, onWindowShown, cursor/selection
     * callbacks, window callbacks and a fresh DEFER. Nothing is scheduled without a pending result; no polling.
     */
    private boolean flushQueued;
    private void scheduleFlush(){
        if(flushQueued||!chain.hasPending())return;
        flushQueued=true;
        main.post(()->{flushQueued=false;flushPending();});
    }
    /**
     * Visibility callbacks can arrive out of order (e.g. a hide animation cancelled while the same
     * field is shown again, followed by a stale onWindowHidden). If the framework currently requests the
     * input view to be shown for the same authorised, safe editor of the active chain, our hidden flag
     * is stale: restore it exactly as onStartInputView would. Never used to make a hidden window
     * count as visible; foreign fields/passwords stay excluded by fieldSafe and the chain.
     */
    private void reconcileShown(){
        if(visible&&chain.visible()||!isInputViewShown()||!fieldSafe()||chain.token()<0)return;
        visible=true;session.show();glideGate.show();chain.show();
    }
    /** Keyboard shown again for the same field chain: the waiting result is inserted exactly once. */
    private void flushPending(){
        if(app==null||!chain.hasPending()||!isInputViewShown())return;
        reconcileShown();
        InputConnection connection=getCurrentInputConnection();
        ImeTargetSession.FieldChain.Pending pending=chain.takeReady(fieldSafe(),connection!=null);
        if(pending==null)return;
        if(!app.pendingDeliveryAllowed(pending.generation)){app.pendingDeliveryLost(pending.generation,pending.text);return;}
        commitFinal(pending.text,pending.generation);
    }
    /**
     * Every final dictation text takes this one path, with or without formatting and also after a
     * reopen: probe the session off the main thread, re-check field, connection and dictation
     * generation on the main thread, then write at most once. Nothing is ever copied or resent.
     */
    private void commitFinal(String text,int generation){
        final long serial=++commitSerial,owner=chain.token(),started=android.os.SystemClock.elapsedRealtime();
        final boolean answeredBefore=fieldAnswers;
        ProgressiveInsertion.commitFinal(new ProgressiveInsertion.FinalHost(){
            public Object connection(){return getCurrentInputConnection();}
            public long chain(){return chain.token();}
            public boolean owned(){return serial==commitSerial&&app.pendingDeliveryAllowed(generation)&&fieldSafe();}
            public boolean shown(){return chain.visible()&&visible;}
            public boolean offMain(Runnable task){return BoundedWork.editor(task);}
            public void main(Runnable task){app.main.post(task);}
            public void mainDelayed(Runnable task,long ms){app.main.postDelayed(task,ms);}
            public ProgressiveInsertion.Probe probe(Object connection){
                InputConnection c=(InputConnection)connection;
                if(readContext(c)!=null)return ProgressiveInsertion.Probe.ALIVE;
                return ProgressiveInsertion.unreachable(answeredBefore,true,answers(c))?ProgressiveInsertion.Probe.UNREACHABLE:ProgressiveInsertion.Probe.ALIVE;
            }
            public TextDelivery.Attempt commit(Object connection){return commitAtCursor((InputConnection)connection,text);}
        },(result,attempt)->{
            // Diagnostic only: outcome and duration of the guarded commit (no content, no identifiers).
            android.util.Log.i("SparkyTiming","FINAL_TEXT_COMMIT outcome="+(result==ProgressiveInsertion.Final.COMMITTED?String.valueOf(attempt):result.name())+" duration_ms="+(android.os.SystemClock.elapsedRealtime()-started));
            switch(result){
                case COMMITTED:app.pendingDeliveryFinished(text,attempt);break;
                case HELD_UNREACHABLE:app.pendingDeliveryUnreachable(generation,text);break;
                case WAIT_AGAIN:
                    // Nothing was sent. A shown keyboard re-probes its current session at once (bounded);
                    // a hidden one waits for the same field exactly like a result routed as DEFER.
                    boolean shownNow=isInputViewShown();
                    if((!shownNow||++commitRounds<=3)&&serial==commitSerial&&chain.hold(text,generation,owner)){app.pendingDeliveryWaiting(generation,!shownNow);scheduleFlush();}
                    else if(serial==commitSerial)app.pendingDeliveryLost(generation,text);
                    break;
                default:if(serial==commitSerial)app.pendingDeliveryLost(generation,text);
            }
        });
    }
    /**
     * Inserts at the current cursor in one batch: finish this keyboard's own composition (keeping
     * the typed word) and collapse a selection to its end instead of replacing selected text.
     */
    private TextDelivery.Attempt commitAtCursor(InputConnection connection,String text){
        invalidateGlide();session.invalidate();dropRegion();
        return ProgressiveInsertion.insert(port(connection),lastStart,lastEnd,text);
    }
    private void dictate(boolean insert){
        if(!insert&&("recording".equals(app.phase)||"starting".equals(app.phase))){app.command("STOP");return;}
        if(app.busy()||preparing)return;
        if(!safe()){app.reportStart(StartStatus.Code.UNSAFE_EDITOR,null);return;}
        if(!insert&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            app.reportStart(StartStatus.Code.MIC_PERMISSION,null);
            try{startActivity(new android.content.Intent(this,MicrophonePermissionActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}
            catch(RuntimeException denied){app.message="Bitte Vokio öffnen und das Mikrofon freigeben.";app.changed();}
            return;
        }
        // Finish only on an explicit voice/insert gesture, preserving the keyboard's normal composition.
        InputConnection connection=getCurrentInputConnection();EditorInfo requested=editor;
        if(connection==null){app.reportStart(StartStatus.Code.CHANNEL_UNAVAILABLE,null);return;}
        try{if(!connection.finishComposingText()){app.reportStart(StartStatus.Code.CHANNEL_UNAVAILABLE,null);return;}}catch(RuntimeException unavailable){app.reportStart(StartStatus.Code.CHANNEL_UNAVAILABLE,null);return;}
        invalidateGlide();
        session.selection(lastStart,lastEnd,-1,-1);
        if(!insert){
            // Start now; the target is this field's continuity, never a text snapshot. If the field
            // ended before completion, the result remains available for explicit insertion.
            app.beginFromKeyboard(captureDictation());return;
        }
        preparing=true;
        final long preparation=++preparationSequence,requestedEpoch=editorEpoch;
        final int requestedStart=lastStart,requestedEnd=lastEnd;
        // Let the editor's finish-composition callback settle before capturing one-shot ownership.
        main.postDelayed(()->{
            if(preparation!=preparationSequence)return;
            preparing=false;
            if(editor!=requested||requestedEpoch!=editorEpoch||requestedStart!=lastStart||requestedEnd!=lastEnd||!safe()||app.busy())return;
            DeliveryTarget target=capture();
            if(target==null){app.message="Zum Einfügen den Cursor in ein normales Textfeld setzen.";app.changed();return;}
            app.insertFromKeyboard(target);
        },100);
    }
    @Override public void onDestroy(){KeyboardPopups.dismissAll();DiagnosticsSource.noteServiceEnd(this);glideGate.hide();visible=false;bound=false;session.finish();dropRegion();lost(chain.finish());main.removeCallbacksAndMessages(null);if(instance==this)instance=null;super.onDestroy();refresh.run();}
}
