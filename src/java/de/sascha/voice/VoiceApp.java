package de.sascha.voice;

import dev.patrickgold.florisboard.R;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class VoiceApp extends dev.patrickgold.florisboard.FlorisApplication {
    final Handler main=new Handler(Looper.getMainLooper());
    Vault vault;
    HistoryStore history;
    final ExecutorService historyIo=Executors.newSingleThreadExecutor();
    boolean historyReady,legacyPreviewReadable=true;
    boolean setupVisible;
    private boolean recoveryInitialized;
    StartStatus startStatus=new StartStatus(StartStatus.Code.NONE,null);
    long startRevision;
    long captureRequestedAt;
    void reportStart(StartStatus.Code code,Throwable failure){
        startStatus=new StartStatus(code,failure);startRevision++;
        // The technical stage/code belongs in the diagnostics report, not in the visible status line.
        if(startStatus.failed()&&startStatus.stage()!=StartStatus.Stage.PREFLIGHT)noteStart();
        changed();
    }
    private void noteStart(){prefs().edit().putString("diagnostics_start",DiagnosticsReport.noteStart(System.currentTimeMillis(),startStatus.diagnostic())).apply();}
    StartStatus.Recovery recoveryState(){return StartStatus.recovery(recoveryInitialized,recovery!=null&&recovery.loaded(),recovery!=null&&recovery.entry()!=null,recoveryAudio!=null);}
    StartStatus.Code startPrerequisite(boolean test){
        StartStatus.Code code=StartStatus.preflight(busy(),test,historyReady,!historyIssue.isEmpty(),recoveryState(),
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED,test||vault.hasKey(),test||prefs().getBoolean("cloud_consent",false));
        if(code==StartStatus.Code.READY&&!test&&recoveryAudio!=null&&!recovery.references(recoveryAudio.getName()))return StartStatus.Code.RECOVERY_UNREADABLE;
        return code==StartStatus.Code.READY&&!test&&!prefs().getBoolean("setup_complete",false)?StartStatus.Code.SETUP_REQUIRED:code;
    }

    long historyRevision;
    // Main-thread revision: terminal microphone cleanup must not overwrite a newer delivery status.
    long deferredDeliveryRevision;
    String deferredDeliveryStatus="";
    String historyIssue="",armedText="";
    private String legacyOriginal="",legacyText="";
    private TextDelivery.Once armedDelivery=new TextDelivery.Once();
    String phase="idle", message="Bereit. Aufnahme nur nach Tippen.", original="", result="";
    File testAudio,recoveryAudio;
    RecoveryJournal recovery;
    String recoveryNotice="";
    final RecordingGate gate=new RecordingGate();
    boolean insertArmed;
    boolean previewSaveFailed;
    boolean previewOnly, testMode, dictationFailed;
    DeliveryTarget target;
    CaptureAttempt attempt;
    boolean discardRequested;
    private String discardName="";
    private final Set<Runnable> listeners=new HashSet<>();
    static VoiceApp from(Context c){return (VoiceApp)c.getApplicationContext();}
    android.content.SharedPreferences prefs(){return getSharedPreferences("settings",0);}
    boolean busy(){return gate.busy(phase,RecordingService.hasOwner(),RecordingService.microphoneOwned());}
    @Override public void onCreate(){
        super.onCreate();vault=new Vault(this);TextShortcuts.prepare(this);DiagnosticsReport.restoreStart(prefs().getString("diagnostics_start",""));
        if(!"keyboard".equals(prefs().getString("setup_input_mode",""))){
            prefs().edit().putBoolean("setup_complete",false).putBoolean("dot_enabled",false)
                .putBoolean("cloud_consent",false).putInt("setup_step",vault.hasProviderConfig()?2:0).putString("setup_input_mode","keyboard").apply();
        }
        prefs().edit().remove("dot_enabled").remove("hold_to_dictate").apply();
        BoundedWork.configuration(()->{
            try{vault.providers();}
            catch(Exception unavailable){/* No account yet or unavailable key: setup remains available. */}
            main.post(this::changed);
        });
        RecoveryFiles disk=new RecoveryFiles(new File(getNoBackupFilesDir(),"recovery.ref"),getCacheDir());
        boolean migrate=!disk.hasJournal();recovery=new RecoveryJournal(disk);
        try{
            recovery.load();
            // Old settings are used only if no new-format journal exists, even if that journal is empty.
            String legacy=migrate?prefs().getString("recovery_audio",""):"";
            if(RecoveryJournal.validName(legacy)&&new File(getCacheDir(),legacy).isFile()){
                recoveryAudio=new File(getCacheDir(),legacy); // also retain the RAM candidate if migration cannot commit
                recovery.retain(legacy);
            }
            if(recovery.entry()!=null)recoveryAudio=new File(getCacheDir(),recovery.entry().name);
        }catch(RecoveryJournal.Problem e){recoveryNotice=e.getMessage();message=recoveryNotice;}finally{recoveryInitialized=true;}
        // No blanket cache deletion: unreferenced files can include interrupted/uncommitted recovery.
        try {
            String saved=vault.get("preview");
            if(!saved.isEmpty()) {
                Map<String,Object> m=Json.map(Json.parse(saved));original=Json.str(m.get("original"));result=Json.str(m.get("text"));
            }
        }catch(Exception e){legacyPreviewReadable=false;message="Gespeicherte Vorschau nicht lesbar. Sie wird nicht überschrieben.";}
        legacyOriginal=original;legacyText=result;
        history=new HistoryStore(new HistoryFiles(new File(getNoBackupFilesDir(),"history-v1"),new HistoryFiles.Codec(){
            public byte[] seal(String domain,byte[] clear)throws Exception{return vault.seal(domain,clear);}
            public byte[] open(String domain,byte[] sealed)throws Exception{return vault.open(domain,sealed);}
        }));
        initializeHistory();
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("recording","Aufnahme und Verarbeitung",NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel("results","Ergebnisse",NotificationManager.IMPORTANCE_DEFAULT));
        clearLegacyDeliveryNotice();
    }
    void initializeHistory(){
        historyIo.execute(()->{
            try{
                history.migrateLegacy(legacyOriginal,legacyText,legacyPreviewReadable);
                main.post(()->{historyReady=true;historyIssue="";historyRevision++;changed();});
            }catch(HistoryStore.Problem problem){main.post(()->{historyIssue=problem.getMessage();message=historyIssue;changed();});}
        });
    }
    void historyChanged(){main.post(()->{historyRevision++;changed();});}
    static final String FINISH_DICTATION_FIRST="Bitte beende zuerst dein laufendes Diktat.";
    private String emptyPreview(){return Json.encode(Json.obj("original","","text",""));}
    /**
     * Explicit deletions from the history page, never while a dictation could write its record again. They run
     * on the history worker; done receives null on the main thread after success, otherwise the text to show.
     * text is the dictation of that record (null if unreadable): a preview or prepared insertion showing the
     * same dictation goes with it.
     */
    void deleteHistoryEntry(String id,String text,java.util.function.Consumer<String> done){
        if(busy()){done.accept(FINISH_DICTATION_FIRST);return;}
        // The preview goes with the record it shows: by id while known, by identical text after a restart.
        final boolean shown=historyReady&&text!=null&&!text.isEmpty()&&text.equals(result)&&(resultId.isEmpty()||resultId.equals(id));
        historyIo.execute(()->{
            boolean deleted=false,emptied=false;
            try{history.delete(id);deleted=true;if(shown){vault.put("preview",emptyPreview());emptied=true;}}catch(Exception failure){/* reported below; nothing else was changed */}
            final boolean gone=deleted,preview=emptied;
            main.post(()->{
                if(preview&&text.equals(result)){original="";result="";previewSaveFailed=false;}
                if(gone&&insertArmed&&text!=null&&text.equals(armedText)){armedText="";insertArmed=false;}
                historyRevision++;
                done.accept(!gone?"Eintrag konnte nicht gelöscht werden. Bitte erneut versuchen.":shown&&!preview?"Eintrag gelöscht. Die Vorschau auf „Diktieren“ ließ sich nicht leeren; bitte dort „Leeren“ wählen.":null);
                changed();
            });
        });
    }
    /**
     * Empties the history together with what still shows its dictations: the preview of the last result, a
     * prepared or waiting insertion and the result notification. Saved recordings of interrupted dictations
     * have their own journal and their own explicit discard; they stay.
     */
    void clearHistory(java.util.function.Consumer<String> done){
        if(busy()){done.accept(FINISH_DICTATION_FIRST);return;}
        if(!historyReady){done.accept("Der Verlauf wird noch vorbereitet. Bitte gleich erneut versuchen.");return;}
        historyIo.execute(()->{
            boolean emptied=false,preview=false;
            try{history.clear();emptied=true;vault.put("preview",emptyPreview());preview=true;}catch(Exception failure){/* reported below */}
            final boolean gone=emptied,forgotten=preview;
            main.post(()->{
                if(gone){armedText="";insertArmed=false;SparkyInputMethodService.dropPendingDelivery();clearResultNotice();legacyOriginal=legacyText="";}
                if(forgotten){original="";result="";previewSaveFailed=false;}
                historyRevision++;
                done.accept(!gone?"Der Verlauf konnte nicht vollständig gelöscht werden. Bitte erneut versuchen.":!forgotten?"Verlauf gelöscht. Die Vorschau auf „Diktieren“ ließ sich nicht leeren; bitte dort „Leeren“ wählen.":null);
                changed();
            });
        });
    }
    /**
     * A routine status line (delivered, emptied, ...) stops counting as a notice once the user has left the page
     * that showed it. Lines that still need attention stay; every new start, dictation or delivery outcome counts again.
     */
    private String settled="",shown="";
    private String statusKey(){return startRevision+"/"+gate.generation+"/"+deferredDeliveryRevision+"/"+message;}
    /** A page has displayed the current line as a notice. Only a displayed line can be settled by leaving that page. */
    void messageShown(){shown=statusKey();}
    /** Lines that ask the user to look at the field or to act stay until the next dictation replaces them. */
    private boolean needsAttention(){
        return message.contains(UNCONFIRMED)||message.contains(REFINE_UNCONFIRMED)||message.contains(REFINE_REJECTED)||message.contains(KEPT_ORIGINAL)||message.contains(NOT_INSERTED)
            ||message.contains(FIELD_UNREACHABLE)||message.contains(WAITING_FOR_FIELD)||message.contains("fehlgeschlagen")||message.contains("nicht eingefügt");
    }
    void settleMessage(){if(shown.equals(statusKey())&&!needsAttention()&&!busy()&&!dictationFailed&&!startStatus.failed()&&!previewSaveFailed&&!insertArmed&&historyIssue.isEmpty()&&recoveryNotice.isEmpty())settled=statusKey();}
    boolean messageSettled(){return settled.equals(statusKey());}
    boolean copyDictatedText(String text){
        if(text==null||text.isEmpty())return false;
        try{
            ClipData clip=ClipData.newPlainText("Vokio",text);PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);
            getSystemService(ClipboardManager.class).setPrimaryClip(clip);return true;
        }catch(RuntimeException failure){return false;}
    }
    String deliverText(String text,boolean allowTarget,DeliveryTarget to,TextDelivery.Once once){
        return deliverText(text,allowTarget,to,once,false);
    }
    String deliverTextAndNotify(String text,boolean allowTarget,DeliveryTarget to,TextDelivery.Once once){
        return deliverText(text,allowTarget,to,once,true);
    }
    static final String DELIVERED="Text an das Textfeld übergeben.";
    static final String FIELD_UNREACHABLE="Text nicht eingefügt: Das Textfeld hat auf die Tastatur nicht reagiert. Feld kurz verlassen und wieder antippen, dann in der Tastatur „Text einfügen“ wählen. Der Text steht auch im Verlauf.";
    /** Set by the keyboard for exactly one retained delivery whose input session did not answer. */
    boolean fieldUnreachable;
    /** Set by the keyboard for exactly one delivery whose single write follows its session probe within moments. */
    boolean deliveryChecking;
    static final String INSERTING="Text wird eingefügt …";
    static final String NOT_INSERTED="Text noch nicht eingefügt. Zieltextfeld antippen und in der Tastatur „Text einfügen“ wählen.";
    static final String WAITING_FOR_FIELD="Text wird für das ursprüngliche Textfeld bereitgehalten. Falls die Tastatur ausgeblendet ist, öffne sie dort wieder.";
    static final String UNCONFIRMED="Einfügen nicht bestätigt: Die Verbindung zum Textfeld brach beim Übergeben ab. Bitte das Textfeld prüfen; der Text bleibt im Verlauf.";
    private String deliverText(String text,boolean allowTarget,DeliveryTarget to,TextDelivery.Once once,boolean notify){
        TextDelivery.Outcome outcome=once.run(allowTarget,false,new TextDelivery.DetailedPort(){
            public TextDelivery.Attempt attempt(){return to==null?TextDelivery.Attempt.REJECTED:to.deliver(text);}
            public boolean copy(){return copyDictatedText(text);}
        });
        String status;
        switch(outcome){
            case DISPATCHED: status=DELIVERED;break;
            // Waiting for the same field; inserted at most once when it is visible again.
            case DEFERRED: status=deliveryChecking?INSERTING:WAITING_FOR_FIELD;break;
            // Possibly already in the editor: no automatic retry, copy or armed reinsertion.
            case UNCERTAIN: status=UNCONFIRMED;break;
            case RETAINED:
                if(allowTarget){
                    // The user chooses the current target with a fresh, explicit gesture. Never copy
                    // automatically or reuse the failed target/Once coordinator.
                    arm(text);status=fieldUnreachable?FIELD_UNREACHABLE:NOT_INSERTED;
                }else status="Text erhalten. Bitte im Verlauf prüfen und bei Bedarf einfügen oder kopieren.";
                break;
            case COPIED: status="Text kopiert. Im Zieltextfeld einfügen.";break;
            case COPY_FAILED: status="Zwischenablage nicht verfügbar. Bitte Vorschau und Verlauf prüfen und dort erneut kopieren.";break;
            default: status="Bereits verarbeitet. Kein erneutes Einfügen oder Kopieren.";
        }
        // The probed commit reports its real outcome itself; no notice for the moment in between.
        boolean checking=deliveryChecking&&outcome==TextDelivery.Outcome.DEFERRED;
        fieldUnreachable=false;deliveryChecking=false;
        if(notify&&!checking){
            if(outcome==TextDelivery.Outcome.DISPATCHED)clearResultNotice();
            else if(outcome!=TextDelivery.Outcome.ALREADY_HANDLED)notifyResult(status);
        }
        return status;
    }
    // The live text is in the field; formatting and, with Deepgram, the second reading may still replace it.
    static final String EARLY="Text eingefügt · endgültige Fassung folgt …";
    // "Final version", not "formatted": the replacement can also come from the second reading alone, with formatting off or failed.
    static final String FORMATTED="Endgültige Fassung an das Textfeld übergeben.";
    static final String KEPT_ORIGINAL="Keine nachträgliche Änderung im Textfeld: Der eingefügte Bereich wurde verändert oder ließ sich nicht sicher prüfen. Bitte das Textfeld prüfen; die endgültige Fassung steht im Verlauf.";
    static final String REFINE_REJECTED="Endgültige Fassung nicht übernommen: Das Textfeld hat die Ersetzung abgelehnt. Der zuvor eingefügte Text bleibt erhalten; die endgültige Fassung steht im Verlauf.";
    static final String REFINE_UNCONFIRMED="Ersetzen nicht bestätigt: Die Verbindung zum Textfeld brach beim Ersetzen ab. Bitte das Textfeld prüfen; Original und endgültige Fassung stehen im Verlauf.";
    /** The capture attempt that owns this dictation is still the live current one. */
    private java.util.function.BooleanSupplier owner(int generation){
        final CaptureAttempt owner=attempt;
        return ()->owner!=null&&owner==attempt&&owner.generation==generation&&owner.accepts(gate.generation);
    }
    /**
     * Saves time after recognition: the complete original goes into the visible current field as
     * soon as a non-blocking context read (editor lane) confirms the unchanged cursor; formatting
     * later replaces only that untouched range. Called once per dictation from the main thread when
     * the raw transcript is saved; returns immediately. Never for translations, previews, hidden
     * keyboards, other fields, busy/slow/unreadable editors; then nothing is spent and
     * {@link #finishDictation} delivers the final text exactly as before. dispatched runs once on
     * the main thread when the original was handed to the editor (not proof of acceptance).
     */
    void tryEarlyDictation(String original,DeliveryTarget target,ProgressiveDelivery progress,Runnable dispatched){
        if(progress==null||progress.generation!=gate.generation||previewOnly||!(target instanceof DeliveryTarget.Progressive)
            ||original==null||original.isEmpty()||!progress.claimEarly())return;
        java.util.function.BooleanSupplier live=owner(progress.generation);
        ((DeliveryTarget.Progressive)target).early(original,()->!progress.finished()&&live.getAsBoolean(),inserted->{
            progress.record(original,inserted);
            if(progress.early()==ProgressiveDelivery.Early.ACCEPTED&&live.getAsBoolean()){
                message=EARLY;changed();
                if(dispatched!=null)dispatched.run();
            }
        });
    }
    /**
     * Final delivery for a dictation that may have been inserted early. done receives the status
     * exactly once on the main thread: synchronously, or after the bounded off-main verification
     * of a refinement. Without an early dispatch (also while preparation is still running) it is
     * exactly {@link #deliverTextAndNotify}. After an early original it never appends again: an
     * identical result needs no action, a different one only replaces the verified own range.
     */
    void finishDictation(String finalText,boolean allowTarget,DeliveryTarget target,TextDelivery.Once once,ProgressiveDelivery progress,java.util.function.Consumer<String> done){
        ProgressiveDelivery.Final action=progress==null?ProgressiveDelivery.Final.NORMAL:progress.decide(finalText,allowTarget,target instanceof DeliveryTarget.Progressive);
        if(action==ProgressiveDelivery.Final.NORMAL){done.accept(deliverTextAndNotify(finalText,allowTarget,target,once));return;}
        if(action==ProgressiveDelivery.Final.ALREADY_HANDLED||!once.claim()){done.accept("Bereits verarbeitet. Kein erneutes Einfügen oder Kopieren.");return;}
        String status;
        switch(action){
            // The original may already be in the field: no retry, no armed duplicate.
            case EARLY_UNCERTAIN:status=UNCONFIRMED;notifyResult(status);break;
            // Nothing was inserted early; only an explicit fresh gesture may insert now.
            case EXPLICIT_ONLY:arm(finalText);status=NOT_INSERTED;notifyResult(status);break;
            case PREVIEW_ONLY:status="Text erhalten. Bitte im Verlauf prüfen und bei Bedarf einfügen oder kopieren.";notifyResult(status);break;
            case UNCHANGED:progress.refined(ProgressiveInsertion.Refine.UNCHANGED);status=completeRefinement(ProgressiveInsertion.Refine.UNCHANGED,true);break;
            case REFINE:{
                java.util.function.BooleanSupplier live=owner(progress.generation);
                ((DeliveryTarget.Progressive)target).refine(progress.region(),finalText,live,refine->{
                    progress.refined(refine);
                    done.accept(completeRefinement(refine,live.getAsBoolean()));
                });
                return;
            }
            default:progress.refined(ProgressiveInsertion.Refine.SKIPPED_CHANGED);status=completeRefinement(ProgressiveInsertion.Refine.SKIPPED_CHANGED,true);
        }
        done.accept(status);
    }
    /** Shared status/notification policy once the original was already accepted by the editor. */
    String completeRefinement(ProgressiveInsertion.Refine refine,boolean live){
        String result;
        if(refine==ProgressiveInsertion.Refine.REPLACED)result=FORMATTED;
        else if(refine==ProgressiveInsertion.Refine.UNCHANGED)result=DELIVERED;
        else if(refine==ProgressiveInsertion.Refine.UNCERTAIN)result=REFINE_UNCONFIRMED;
        else if(refine==ProgressiveInsertion.Refine.REJECTED)result=REFINE_REJECTED;
        else result=KEPT_ORIGINAL;
        // Late results from a cancelled/ended dictation neither post nor clear any notice.
        if(live){
            // A safely skipped refinement remains an in-app status. Actual rejected/uncertain
            // writes still need attention; the editor guards and insertion decisions stay intact.
            if(refine==ProgressiveInsertion.Refine.REJECTED||refine==ProgressiveInsertion.Refine.UNCERTAIN)notifyResult(result);
            else clearResultNotice();
        }
        return result;
    }
    private void arm(String text){armedText=text;armedDelivery=new TextDelivery.Once();insertArmed=true;}
    /** A deferred dictation result may be inserted only while no newer dictation superseded it. */
    boolean pendingDeliveryAllowed(int generation){return generation==gate.generation;}
    /** Outcome of the single deferred commit after the keyboard reopened in the same field. */
    void pendingDeliveryFinished(String text,TextDelivery.Attempt attempt){
        deferredDeliveryRevision++;
        if(attempt==TextDelivery.Attempt.ACCEPTED){clearResultNotice();message=framed(DELIVERED);}
        else if(attempt==TextDelivery.Attempt.UNCERTAIN){message=framed(UNCONFIRMED);notifyResult(UNCONFIRMED);}
        else{arm(text);message=framed(NOT_INSERTED);notifyResult(NOT_INSERTED);} // nothing was sent
        deferredDeliveryStatus=message;changed();
    }
    /** Notice and recovery remark of the completed dictation whose delivery outcome arrives after its status line. */
    private String outcomePrefix="",outcomeSuffix="";
    private int outcomeGeneration=-1;
    void outcomeFrame(String prefix,String suffix){outcomePrefix=prefix==null?"":prefix;outcomeSuffix=suffix==null?"":suffix;outcomeGeneration=gate.generation;}
    private String framed(String status){return outcomeGeneration==gate.generation?(outcomePrefix+" "+status+outcomeSuffix).trim():status;}
    /** The waiting field ended (other field/app/chat, keyboard closed for good). Offer explicit insertion. */
    void pendingDeliveryLost(int generation,String text){
        if(generation!=gate.generation||text==null||text.isEmpty())return; // superseded; text stays in history
        deferredDeliveryRevision++;arm(text);message=framed(NOT_INSERTED);deferredDeliveryStatus=message;notifyResult(NOT_INSERTED);changed();
    }
    /** The input session stopped answering: nothing was sent; the text is kept for an explicit insertion. */
    void pendingDeliveryUnreachable(int generation,String text){
        if(generation!=gate.generation||text==null||text.isEmpty())return;
        deferredDeliveryRevision++;arm(text);message=framed(FIELD_UNREACHABLE);deferredDeliveryStatus=message;notifyResult(FIELD_UNREACHABLE);changed();
    }
    /** Nothing was sent yet and the same field is still the target: wait for its keyboard. */
    void pendingDeliveryWaiting(int generation,boolean hidden){
        if(generation!=gate.generation)return;
        deferredDeliveryRevision++;message=framed(hidden?WAITING_FOR_FIELD:INSERTING);deferredDeliveryStatus=message;if(hidden)notifyResult(WAITING_FOR_FIELD);changed();
    }
    void clearResultNotice(){getSystemService(NotificationManager.class).cancel(2);}
    void clearLegacyDeliveryNotice(){
        // Remove only the obsolete routine notice after an update; actionable errors remain.
        for(android.service.notification.StatusBarNotification item:getSystemService(NotificationManager.class).getActiveNotifications()){
            CharSequence text=item.getNotification().extras.getCharSequence(Notification.EXTRA_TEXT,"");
            if(item.getId()==2&&("Einfügen angefordert, Annahme nicht bestätigt. Bitte das Ziel prüfen.".contentEquals(text)
                ||KEPT_ORIGINAL.contentEquals(text)))clearResultNotice();
        }
    }

    void observe(Runnable r){listeners.add(r);}
    void unobserve(Runnable r){listeners.remove(r);}
    void changed(){for(Runnable r:new ArrayList<>(listeners))r.run();}
    void state(String p,String m){phase=p;message=m;changed();}
    /** History record of the dictation the preview shows; empty after a restart (then the text decides). */
    String resultId="";
    void retain(OpenAiClient.Result r,String historyId){retain(r);resultId=historyId==null?"":historyId;}
    void retain(OpenAiClient.Result r){
        original=r.original;result=r.text;insertArmed=false;previewSaveFailed=false;resultId="";
        try {vault.put("preview",Json.encode(Json.obj("original",original,"text",result)));}
        catch(Exception e){previewSaveFailed=true;message="Vorschau nur bis zum Prozessende verfügbar: Speichern fehlgeschlagen.";}
    }
    void clearPreview(){
        if(!historyReady){message="Die Vorschau lässt sich erst leeren, wenn der Verlauf bereit ist. "+historyIssue;changed();return;}
        try{vault.put("preview",Json.encode(Json.obj("original","","text","")));original="";result="";armedText="";insertArmed=false;SparkyInputMethodService.dropPendingDelivery();previewSaveFailed=false;message="Vorschau geleert.";}
        catch(Exception e){message="Vorschau konnte nicht geleert werden. Bitte erneut versuchen.";}
        changed();
    }
    void armInsertion(){armInsertion(result);}
    void armInsertion(String selectedText){
        if(!busy()&&!selectedText.isEmpty()){
            SparkyInputMethodService.dropPendingDelivery(); // explicit choice replaces a waiting result
            armedText=selectedText;armedDelivery=new TextDelivery.Once();insertArmed=true;
            message="Zieltextfeld antippen und in der Vokio-Tastatur „Text einfügen“ wählen.";changed();
        }
    }
    void insertFromKeyboard(DeliveryTarget fresh){
        if(!insertArmed||busy())return;
        insertArmed=false;SparkyInputMethodService.dropPendingDelivery();
        String text=armedText;armedText="";
        message=deliverTextAndNotify(text,true,fresh,armedDelivery);changed();
    }
    Intent home(){return new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);}
    PendingIntent homePending(){return PendingIntent.getActivity(this,0,home(),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    void notifyResult(String text){
        Notification n=new Notification.Builder(this,"results").setSmallIcon(R.drawable.ic_notification).setContentTitle(getString(R.string.vokio_display_name))
            .setContentText(text).setContentIntent(homePending()).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
        try{getSystemService(NotificationManager.class).notify(2,n);}catch(SecurityException ignored){}
    }
    void openHome(){try{startActivity(home());}catch(RuntimeException e){notifyResult("Bitte App öffnen.");}}
    void begin(boolean test,boolean fromActivity){begin(test,fromActivity,null,false);}
    int beginFromKeyboard(DeliveryTarget captured){
        int before=gate.generation;begin(false,false,captured,true);
        return gate.generation!=before&&busy()?gate.generation:-1;
    }
    private boolean speechConfigurationReady(){
        try{ProviderConfig cached=vault.cachedProviders();if(cached!=null)ModelSuitability.validate(cached.speech,true);return true;}
        catch(Exception invalid){startStatus=new StartStatus(StartStatus.Code.MODEL_UNSUITABLE,null);message=startStatus.text();startRevision++;changed();return false;}
    }
    private void begin(boolean test,boolean fromActivity,DeliveryTarget captured,boolean capturedTarget){
        captureRequestedAt=SystemClock.elapsedRealtime();
        StartStatus.Code prerequisite=startPrerequisite(test);
        if(prerequisite!=StartStatus.Code.READY){
            startStatus=new StartStatus(prerequisite,null);message=startStatus.text();startRevision++;changed();return;
        }
        if(!test&&!speechConfigurationReady())return;
        clearResultNotice();SparkyInputMethodService.dropPendingDelivery(); // a newer dictation supersedes a waiting one
        gate.begin();attempt=new CaptureAttempt(gate.generation);discardRequested=false;dictationFailed=false;insertArmed=false;testMode=test;previewOnly=test||fromActivity;
        target=previewOnly?null:capturedTarget?captured:SparkyInputMethodService.captureCurrent();
        startStatus=new StartStatus(StartStatus.Code.SERVICE_REQUESTED,null);startRevision++;
        state("starting","Aufnahme wird gestartet …");
        try {startForegroundService(new Intent(this,RecordingService.class).setAction("START").putExtra("session",gate.generation).putExtra("output_language",test||fromActivity?"Deutsch":DictationLanguage.selected(this)));}
        catch(RuntimeException e){target=null;startStatus=new StartStatus(StartStatus.Code.SERVICE_REQUEST_FAILED,e);startRevision++;noteStart();state("idle",startStatus.text());}
    }
    boolean hasRecovery(){StartStatus.Recovery status=recoveryState();return status==StartStatus.Recovery.RETAINED||status==StartStatus.Recovery.UNREADABLE;}
    boolean canRetryRecovery(){
        if(recovery==null||!recoveryInitialized||!recovery.loaded())return false;
        if(recovery.entry()!=null)return recovery.retryAvailable();
        return recoveryAudio!=null&&recoveryAudio.isFile();
    }
    String recoveryStatus(){
        if(recoveryState()==StartStatus.Recovery.LOADING)return "Gespeicherte Aufnahmen werden noch geprüft. Keine automatische Wiederholung.";
        if(!recoveryNotice.isEmpty())return recoveryNotice;
        if(!recovery.loaded())return "Gespeicherte Aufnahmen sind nicht lesbar. Es wurde nichts gelöscht.";
        RecoveryJournal.Entry entry=recovery.entry();
        if(entry!=null){
            if(entry.disposing)return "Das Verwerfen ist noch nicht abgeschlossen. Keine erneute Übertragung; bitte erneut „Aufnahme verwerfen“ wählen.";
            if(!recovery.retryAvailable())return "Die Audiodatei dieser Aufnahme fehlt. Bitte „Aufnahme verwerfen“ wählen.";
            return (recovery.size()==1?"Eine Aufnahme liegt im Verlauf.":recovery.size()+" Aufnahmen liegen im Verlauf; die neueste wird zuerst angeboten.")+" Du kannst direkt neu diktieren. Übertragen wird eine gespeicherte Aufnahme nur auf deinen Wunsch.";
        }
        return recoveryAudio==null?"Keine gespeicherte Fehleraufnahme.":"Aufnahme nicht zuverlässig für einen Neustart gesichert. Speichern erneut versuchen oder löschen.";
    }
    private void syncRecoveryAudio(){recoveryAudio=recovery.entry()==null?null:new File(getCacheDir(),recovery.entry().name);}
    void discardRecovery(){discardRecovery(recoveryName());}
    private void discardRecovery(String name){
        if(busy()){message="Abbruch wird noch abgeschlossen. Verwerfen folgt nach Freigabe des Mikrofons.";changed();return;}
        if(!recovery.loaded()){message=recoveryStatus();changed();return;}
        try{
            if(name.isEmpty()){message="Aufnahme beendet. Gespeicherte Aufnahmen bleiben erhalten.";changed();return;}
            if(recovery.references(name))recovery.dispose(name);
            else recovery.discardUnregistered(name);
            prefs().edit().remove("recovery_language_"+name).apply();
            syncRecoveryAudio();recoveryNotice="";startStatus=new StartStatus(StartStatus.Code.READY,null);startRevision++;message="Aufnahme verworfen. Gespeicherte Texte bleiben erhalten. Neues Diktat möglich.";
        }catch(RecoveryJournal.Problem e){recoveryNotice=e.getMessage();message=recoveryNotice;}
        changed();
    }
    boolean retainRecovery(File file){
        try{
            recovery.retain(file.getName());syncRecoveryAudio();recoveryNotice="";return true;
        }catch(RecoveryJournal.Problem e){
            if(recoveryAudio==null)recoveryAudio=file;
            recoveryNotice=e.getMessage()+" Die Aufnahme ist noch nicht zuverlässig gesichert.";return false;
        }
    }
    boolean retainRecovery(File file,String language){
        // Persist metadata before the journal exposes this file as retryable.
        if(!prefs().edit().putString("recovery_language_"+file.getName(),language).commit()){
            if(recoveryAudio==null)recoveryAudio=file;
            recoveryNotice="Ausgabesprache konnte nicht für eine Wiederholung gespeichert werden.";return false;
        }
        return retainRecovery(file);
    }
    String recoveryLanguage(){
        String legacy=recoveryAudio!=null&&recoveryAudio.getName().equals(prefs().getString("recovery_language_file",""))?prefs().getString("recovery_output_language","Deutsch"):"Deutsch";
        String language=recoveryAudio==null?"Deutsch":prefs().getString("recovery_language_"+recoveryAudio.getName(),legacy);
        return TranslationPolicy.allowed(language)?language:"Deutsch";
    }
    String finishRecovery(File file){
        try{
            recovery.dispose(file.getName());prefs().edit().remove("recovery_language_"+file.getName()).apply();syncRecoveryAudio();recoveryNotice="";return "";
        }catch(RecoveryJournal.Problem e){
            recoveryNotice=e.getMessage();return " Ergebnis vorhanden, aber die gespeicherte Aufnahme konnte nicht entfernt werden: "+recoveryNotice;
        }
    }
    void retryAudio(){
        if(busy()||!canRetryRecovery())return;
        if(!historyReady){message="Verlauf vor der Wiederholung prüfen. "+historyIssue;changed();return;}
        if(!vault.hasProviderConfig()||!prefs().getBoolean("setup_complete",false)||!prefs().getBoolean("cloud_consent",false)){message="Für die Wiederholung zuerst einen Zugang einrichten und die Audioübertragung freigeben.";changed();return;}
        try{
            if(recovery.entry()==null&&!retainRecovery(recoveryAudio)){message=recoveryStatus();changed();return;}
            recoveryAudio=new File(getCacheDir(),recovery.retryName());
        }catch(RecoveryJournal.Problem e){recoveryNotice=e.getMessage();message=recoveryNotice;changed();return;}
        if(!speechConfigurationReady())return;
        clearResultNotice();SparkyInputMethodService.dropPendingDelivery();
        gate.begin();attempt=new CaptureAttempt(gate.generation);discardRequested=false;dictationFailed=false;previewOnly=true;testMode=false;target=null;insertArmed=false;
        state("starting","Gespeicherte Aufnahme wird erneut verarbeitet. Sie bleibt erhalten, bis das Ergebnis vorliegt; es wird nichts neu aufgenommen.");
        try{startForegroundService(new Intent(this,RecordingService.class).setAction("RETRY").putExtra("session",gate.generation).putExtra("output_language",recoveryLanguage()));}
        catch(RuntimeException e){state("idle","Wiederholung konnte nicht gestartet werden. "+recoveryStatus());}
    }
    static final class DiscardSelection {
        final int generation;final String name;final boolean active;
        DiscardSelection(int generation,String name,boolean active){this.generation=generation;this.name=name;this.active=active;}
    }
    private String recoveryName(){return recovery.entry()!=null?recovery.entry().name:recoveryAudio==null?"":recoveryAudio.getName();}
    DiscardSelection discardSelection(){boolean active=busy();return new DiscardSelection(gate.generation,active?RecordingService.currentAudioName():recoveryName(),active);}
    void abortAndDiscard(DiscardSelection selected){
        if(selected.generation!=gate.generation||!selected.active&&!selected.name.equals(recoveryName())){message="Aufnahme hat sich geändert. Bitte erneut auswählen; nichts verworfen.";changed();return;}
        abortAndDiscard(selected.name);
    }
    private void abortAndDiscard(String selectedName){
        // Called only after explicit confirmation. Never blanket-delete cache/history.
        discardName=selectedName;
        discardRequested=true;
        if(attempt!=null)attempt.terminate();target=null;
        command("CANCEL");
        finishRequestedDiscard();
    }
    void finishRequestedDiscard(){
        if(!discardRequested||busy())return;
        discardRequested=false;
        if(!discardName.isEmpty())discardRecovery(discardName);
        else{startStatus=new StartStatus(StartStatus.Code.READY,null);startRevision++;message="Abgebrochen und verworfen. Texte im Verlauf bleiben erhalten.";changed();}
    }
    void command(String action){
        if(!busy()){if("CANCEL".equals(action)){message=hasRecovery()?"Aufnahme ist unterbrochen und erhalten. Zum Löschen ausdrücklich verwerfen.":"Keine laufende Aufnahme. Mikrofon aus.";changed();}return;}
        if("CANCEL".equals(action)&&attempt!=null){attempt.terminate();target=null;SparkyInputMethodService.dropEarlyRegion();}
        if("starting".equals(phase)&&"CANCEL".equals(action)&&!RecordingService.hasOwner()){
            if(gate.revokeUnowned(gate.generation,false,RecordingService.microphoneOwned())){state("idle","Start abgebrochen. Keine Aufnahme übertragen.");finishRequestedDiscard();return;}
        }
        if("CANCEL".equals(action)&&RecordingService.dispatch(gate.generation,action))return;
        if(gate.defer(phase,action)){message=action.equals("CANCEL")?"Start wird abgebrochen …":"Aufnahme wird nach dem Start gestoppt …";changed();return;}
        if(!RecordingService.dispatch(gate.generation,action)){
            // Only reconcile when both real service and microphone ownership are absent.
            if(!RecordingService.hasOwner()&&gate.revokeUnowned(gate.generation,false,RecordingService.microphoneOwned())){
                if(attempt!=null)attempt.terminate();target=null;state("idle","Unterbrochene Aufnahme beendet. Gespeicherte Aufnahme bleibt erhalten.");finishRequestedDiscard();
            }else{message="Die Aufnahme wird noch beendet. Abbrechen oder Verwerfen bleibt vorgemerkt.";changed();}
        }
    }
}
