package de.sascha.voice;

import dev.patrickgold.florisboard.R;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.media.MediaRecorder;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

public final class RecordingService extends Service {
    private static RecordingService active,pendingCleanup;
    private VoiceApp app;
    private volatile MediaRecorder recorder;
    private volatile PcmCapture pcm;
    private volatile RealtimeSession realtime;
    private volatile ProviderConfig captureProviders;
    private CompletableFuture<ProviderConfig> configuration;
    private RealtimeSession pendingRealtime;
    private volatile String configurationFailure="";
    private static volatile int micOwner=-1;
    private CaptureAttempt attempt;
    private volatile boolean stopping;
    private volatile float cachedLevel;
    private boolean cleanupDone,cleanupScheduled;
    private String cleanupMessage;
    private long cleanupDeliveryRevision;
    private boolean cleanupKeep;
    private long historyAttempt;
    private String historyId;
    private volatile File audio;
    private volatile String audioName="";
    private int id=-1;
    private long started;
    private long stopRequestedAt=-1;
    private volatile boolean finished;
    private boolean preserveAudio;
    private OpenAiClient client;
    private String outputLanguage="Deutsch";
    private final TextDelivery.Once delivery=new TextDelivery.Once();
    private final AudioManager.AudioRecordingCallback recordingMonitor=new AudioManager.AudioRecordingCallback(){
        @Override public void onRecordingConfigChanged(java.util.List<AudioRecordingConfiguration> configs){
            queryRecorderStatus();
        }
    };
    static long recordingSeconds(){RecordingService s=active;return s==null||s.started==0?0:Math.max(0,(SystemClock.elapsedRealtime()-s.started)/1000);}
    static float audioLevel(){
        RecordingService s=active;if(s==null||s.stopping||s.finished)return 0;
        PcmCapture p=s.pcm;if(p!=null)return p.level;
        return s.cachedLevel;
    }
    private void queryRecorderStatus(){
        if(finished||stopping||started==0)return;
        final PcmCapture p=pcm;final MediaRecorder r=recorder;
        if(p==null&&r==null)return;
        BoundedWork.recorderStatus(()->{
            if(finished||stopping||p!=pcm||r!=recorder)return;
            boolean interrupted=false;
            try{
                AudioRecordingConfiguration own=p!=null?p.configuration():r.getActiveRecordingConfiguration();
                interrupted=own!=null&&own.isClientSilenced();
                if(r!=null&&!interrupted&&!stopping&&!finished)cachedLevel=Math.min(1f,r.getMaxAmplitude()/12000f);
            }catch(RuntimeException unavailable){interrupted=true;}
            if(interrupted)app.main.post(()->{if(current()&&!stopping&&p==pcm&&r==recorder)interruptRecording();});
        });
    }
    private final Runnable statusPoll=new Runnable(){public void run(){
        if(!current()||stopping)return;
        queryRecorderStatus();app.main.postDelayed(this,100);
    }};
    static String currentAudioName(){RecordingService s=active!=null?active:pendingCleanup;return s==null?"":s.audioName;}
    static boolean hasOwner(){return active!=null||pendingCleanup!=null;}
    static boolean microphoneOwned(){return micOwner>=0;}
    private boolean current(){return !finished&&attempt!=null&&attempt.accepts(app.gate.generation);}
    private void reconcile(){
        if(id>=0&&app.gate.reconcile(id,hasOwner(),microphoneOwned())){
            app.phase="idle";app.changed();app.finishRequestedDiscard();
        }
    }
    private final Runnable limit=()->stopRecording();
    private final Runnable deadline=()->failProcessing("Verarbeitung nach 120 Sekunden abgebrochen. Keine automatische Wiederholung.");
    private final Runnable ticker=new Runnable(){public void run(){if(recorder!=null||pcm!=null){app.message=(realtime==null?"Aufnahme läuft":realtime.failed()?"Aufnahme läuft · Verbindung fehlgeschlagen, Audio bleibt lokal":"Aufnahme und Übertragung laufen")+" · "+((SystemClock.elapsedRealtime()-started)/1000)+" s · Tippen zum Stoppen";app.changed();if(realtime!=null)getSystemService(NotificationManager.class).notify(1,notification(app.message,true));app.main.postDelayed(this,1000);}}};
    @Override public void onCreate(){super.onCreate();app=VoiceApp.from(this);active=this;}
    private PendingIntent action(String command,int request){
        Intent i=new Intent(this,RecordingService.class).setAction(command).putExtra("session",id);
        return PendingIntent.getService(this,request,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notification(String text,boolean recording){
        Notification.Builder b=new Notification.Builder(this,"recording").setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Vokio").setContentText(text).setContentIntent(app.homePending())
            .setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true);
        if(recording)b.addAction(new Notification.Action.Builder(null,"Stoppen",action("STOP",10)).build());
        b.addAction(new Notification.Action.Builder(null,"Abbrechen",action("CANCEL",11)).build());return b.build();
    }
    /** This service has entered the foreground since it was created. */
    private boolean foreground;
    /**
     * START and RETRY arrive through startForegroundService(). Android ends the whole app, keyboard included,
     * when such a service stops without having entered the foreground. Whenever a start is abandoned before
     * the microphone notice (cancelled early, superseded, refused by Android), enter the foreground once with a
     * notice that needs no microphone access; Android shows a notice this short-lived only if it stays.
     */
    private void keepForegroundPromise(){
        if(foreground)return;
        try{
            Notification notice=new Notification.Builder(this,"recording").setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Vokio").setContentText("Aufnahme nicht gestartet").setContentIntent(app.homePending())
                .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED).build();
            startForeground(1,notice,Build.VERSION.SDK_INT>=34?ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE:0);
            foreground=true;
        }catch(RuntimeException refused){/* Android accepts no foreground state here; nothing further can keep the promise. */}
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        int requested=intent.getIntExtra("session",-2);String command=intent.getAction();
        if("START".equals(command)||"RETRY".equals(command)){
            if(id!=-1||!app.phase.equals("starting")||requested!=app.gate.generation){
                // A start that was cancelled or superseded before it arrived still carries the foreground promise.
                keepForegroundPromise();
                if(id==-1){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(startId);}
                return START_NOT_STICKY;
            }
            id=requested;attempt=app.attempt;
            String selected=intent.getStringExtra("output_language");outputLanguage=TranslationPolicy.allowed(selected)?selected:"Deutsch";
            if(attempt==null||!attempt.active()){cancel("Start abgebrochen.");return START_NOT_STICKY;}
            if("RETRY".equals(command)){
                audio=app.recoveryAudio;audioName=audio==null?"":audio.getName();preserveAudio=true;
                if(audio==null||!audio.isFile())cancel("Gespeicherte Aufnahme nicht mehr verfügbar.");
                else if(!app.gate.takePending().isEmpty())cancel("Wiederholung abgebrochen.");
                else processAudio();
            }else startRecording();
        }else if(requested==id){if("STOP".equals(command))stopRecording();else if("CANCEL".equals(command))cancel("Abgebrochen. Mikrofon aus.");}
        else if(id==-1)stopSelf();
        return START_NOT_STICKY;
    }
    static boolean dispatch(int session,String command){
        RecordingService service=active!=null?active:pendingCleanup;
        if(service!=null&&service.id==session){
            if(service.finished){if("CANCEL".equals(command))service.queueCleanup();return true;}
            if("STOP".equals(command))service.stopRecording();
            else if("CANCEL".equals(command))service.cancel("Abgebrochen. Mikrofon aus.");
            return true;
        }return false;
    }
    private void startRecording(){
        String early=app.gate.takePending();
        if("CANCEL".equals(early)||!current()){cancel("Start abgebrochen. Keine Aufnahme übertragen.");return;}
        try{
            if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){app.reportStart(StartStatus.Code.MIC_PERMISSION,null);cancel(app.startStatus.text());return;}
            startForeground(1,notification("Aufnahme wird gestartet",true),ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);foreground=true;
        }catch(RuntimeException e){app.reportStart(StartStatus.Code.FOREGROUND_FAILED,e);cancel(app.startStatus.text());return;}
        android.util.Log.i("SparkyTiming","MICROPHONE_SERVICE duration_ms="+Math.max(0,SystemClock.elapsedRealtime()-app.captureRequestedAt));
        micOwner=id;
        BoundedWork.microphone(()->{
            try{
                if(!current())return;
                captureProviders=app.testMode?null:app.vault.cachedProviders();
                boolean background=!app.testMode&&app.prefs().getBoolean("background_audio",true)&&(captureProviders==null||backgroundEligible(captureProviders));
                if(background){
                    // Microphone does not wait for Keystore, history or a network connection.
                    audio=File.createTempFile("recording-",".wav",getCacheDir());audioName=audio.getName();
                    pendingRealtime=new RealtimeSession();
                    pcm=new PcmCapture(audio,pendingRealtime,()->app.main.post(this::stopRecording),()->app.main.post(()->{if(current())interruptRecording();}));
                    if(!current())return;
                    pcm.start(getMainExecutor(),recordingMonitor);started=SystemClock.elapsedRealtime();
                    if(!current())return;
                    // Configuration and transport start separately after the recorder is live.
                }else{
                audio=File.createTempFile("recording-",".m4a",getCacheDir());audioName=audio.getName();
                recorder=new MediaRecorder(this);MediaRecorder r=recorder;
                r.setAudioSource(MediaRecorder.AudioSource.MIC);r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioChannels(SpeechEncoding.CHANNELS);r.setAudioSamplingRate(SpeechEncoding.SAMPLE_RATE);r.setAudioEncodingBitRate(SpeechEncoding.BIT_RATE);r.setOutputFile(audio);
                r.setMaxDuration(app.testMode?30000:300000);r.setMaxFileSize(10_000_000);
                r.setOnInfoListener((source,what,extra)->{if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED||what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)app.main.post(()->stopRecording());});
                r.setOnErrorListener((source,what,extra)->app.main.post(()->{if(current())cancel("Aufnahmefehler. Mikrofon wird freigegeben.");}));
                r.registerAudioRecordingCallback(getMainExecutor(),recordingMonitor);
                if(!current())return;
                long preparingAt=SystemClock.elapsedRealtime();r.prepare();
                android.util.Log.i("SparkyTiming","MICROPHONE_PREPARE duration_ms="+(SystemClock.elapsedRealtime()-preparingAt));
                if(!current())return;long activatingAt=SystemClock.elapsedRealtime();r.start();started=SystemClock.elapsedRealtime();
                android.util.Log.i("SparkyTiming","MICROPHONE_ACTIVATE duration_ms="+(started-activatingAt));
                }
                if(!app.testMode)configuration=new CompletableFuture<>();
                android.util.Log.i("SparkyTiming","MICROPHONE_START duration_ms="+Math.max(0,started-app.captureRequestedAt));
                app.main.post(()->{
                    if(!current()||stopping)return;
                    dev.patrickgold.florisboard.ime.input.InputFeedbackController feedback=dev.patrickgold.florisboard.FlorisImeService.Companion.inputFeedbackController();
                    if(feedback!=null)feedback.recordingFeedback(true);
                    app.reportStart(StartStatus.Code.RECORDING,null);app.state("recording",app.testMode?"Lokaler Mikrofontest läuft (max. 30 s).":realtime!=null?"Aufnahme und Übertragung laufen. Abbrechen beendet die Übertragung; bereits gesendetes Audio lässt sich nicht zurückholen.":"Aufnahme läuft. Tippen zum Stoppen; Abbrechen behält vorhandene Texte.");
                    getSystemService(NotificationManager.class).notify(1,notification(realtime!=null?"Aufnahme und Audioübertragung laufen":"Aufnahme läuft",true));
                    app.main.postDelayed(limit,app.testMode?30000:300000);app.main.postDelayed(ticker,1000);
                    statusPoll.run();
                    String pending=app.gate.takePending();if("CANCEL".equals(pending))cancel("Start abgebrochen.");else if("STOP".equals(early)||"STOP".equals(pending))stopRecording();
                });
                if(!app.testMode)prepareConfiguration();
            }catch(Exception e){app.main.post(()->{if(current()){app.reportStart(StartStatus.Code.MICROPHONE_INIT_FAILED,e);cancel(app.startStatus.text());}});}
        });
    }
    private boolean backgroundEligible(ProviderConfig config){
        return app.prefs().getBoolean("background_audio",true)&&(config.speech.provider==ProviderConfig.Provider.OPENAI&&"gpt-transcribe".equals(config.speech.model)||config.speech.provider==ProviderConfig.Provider.DEEPGRAM&&config.speech.model.startsWith("nova-"));
    }
    private void prepareConfiguration(){
        if(!BoundedWork.configuration(()->{
            try{
                ProviderConfig config=captureProviders!=null?captureProviders:app.vault.providers();
                config.validate();ModelSuitability.validate(config.speech,true);
                if(!current()){configuration.cancel(false);return;}
                captureProviders=config;
                if(pendingRealtime!=null&&backgroundEligible(config))realtime=pendingRealtime;
                else if(pendingRealtime!=null)pendingRealtime.cancel();
                configuration.complete(config);
                if(realtime!=null&&current()){realtime.setVocabulary(config.vocabulary);RealtimeTransport.connectProvider(realtime,config.speech);}
            }catch(Exception invalid){
                configuration.completeExceptionally(invalid);
                configurationFailure="Anbieter-Einrichtung konnte nicht gelesen oder geprüft werden. Aufnahme bleibt lokal.";
                if(pendingRealtime!=null)pendingRealtime.fail(configurationFailure);
                app.main.post(()->{if(current()&&!stopping)interruptRecording();});
            }
        }))configuration.completeExceptionally(new IllegalStateException("Configuration busy"));
    }
    private void stopRecording(){stopCapture(false);}
    private void interruptRecording(){stopCapture(true);}
    private void stopCapture(boolean interrupted){
        if(!current()||(recorder==null&&pcm==null)||stopping)return;stopping=true;
        // Acknowledge the first press before any native work. Further STOPs cannot queue duplicate work.
        // Stop the PCM reader immediately even when the native microphone lane is delayed.
        if(pcm!=null)pcm.requestStop();
        cachedLevel=0;app.main.removeCallbacks(statusPoll);
        app.state("stopping",interrupted?"Mikrofon unterbrochen. Aufnahme wird gesichert.":"Aufnahme wird beendet …");
        if(interrupted&&pendingRealtime!=null)pendingRealtime.cancel();
        if(!interrupted)stopRequestedAt=SystemClock.elapsedRealtime();
        app.main.removeCallbacks(limit);app.main.removeCallbacks(ticker);
        final long stopQueuedAt=SystemClock.elapsedRealtime();
        BoundedWork.microphone(()->{
            final long stopEnteredAt=SystemClock.elapsedRealtime();long stoppedAt=stopEnteredAt;
            boolean valid=SystemClock.elapsedRealtime()-started>=700;boolean released;boolean kept=false;
            try{if(pcm!=null){PcmCapture p=pcm;valid=p.stop()&&valid;kept=p.keptAfterFailure();}else if(recorder!=null)recorder.stop();else valid=false;}catch(RuntimeException e){valid=false;}finally{stoppedAt=SystemClock.elapsedRealtime();released=releaseRecorder();if(released&&micOwner==id)micOwner=-1;}
            android.util.Log.i("SparkyTiming","CAPTURE duration_ms="+Math.max(0,SystemClock.elapsedRealtime()-started));
            // Diagnostic only: where the time between the stop request and the released microphone went.
            android.util.Log.i("SparkyTiming","CAPTURE_STOP lane_wait_ms="+(stopEnteredAt-stopQueuedAt)+" stop_ms="+(stoppedAt-stopEnteredAt)+" release_ms="+(SystemClock.elapsedRealtime()-stoppedAt));
            // A read that failed after enough audio was stored is an interrupted recording, not an invalid one.
            final boolean cut=!valid&&kept&&audio!=null&&audio.length()>=128;
            final boolean usable=(valid||cut)&&audio!=null&&audio.length()>=128;
            app.main.post(()->{
                if(!current())return;
                if(!released){cancel("Android hat die Mikrofonfreigabe nicht bestätigt. Bitte erneut abbrechen.");return;}
                dev.patrickgold.florisboard.ime.input.InputFeedbackController feedback=dev.patrickgold.florisboard.FlorisImeService.Companion.inputFeedbackController();
                if(feedback!=null)feedback.recordingFeedback(false);
                if(!usable){cancel(realtime==null?"Aufnahme zu kurz oder ungültig. Nichts übertragen.":"Aufnahme zu kurz oder ungültig. Übertragung beendet; nichts eingefügt.");return;}
                if(app.testMode){if(app.testAudio!=null&&!app.testAudio.delete()&&app.testAudio.exists()){cancel("Alter Mikrofontest konnte nicht gelöscht werden.");return;}app.testAudio=audio;audio=null;complete("Lokaler Mikrofontest bereit. Keine API-Nutzung.");return;}
                if(interrupted||cut){
                    preserveAudio=true;
                    // Only promise a kept recording when the journal really took it.
                    if(!app.retainRecovery(audio,outputLanguage)){complete("Mikrofon unterbrochen. "+app.recoveryStatus());return;}
                    complete(configurationFailure.isEmpty()?"Mikrofon unterbrochen. Die Aufnahme ist gesichert und lässt sich im Verlauf erneut übertragen.":configurationFailure);return;
                }
                processAudio();
            });
        });
    }
    private void processAudio(){
        if(!current())return;
        try{
            int type=Build.VERSION.SDK_INT>=34?ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE:0;
            startForeground(1,notification("Verarbeitung · Mikrofon aus",false),type);foreground=true;
        }catch(RuntimeException e){failProcessing("Verarbeitung konnte hier nicht fortgesetzt werden.");return;}
        preserveAudio=true;
        if(!app.retainRecovery(audio,outputLanguage)){
            complete((realtime==null?"Keine Übertragung gestartet. ":"Übertragung beendet. ")+app.recoveryStatus());return;
        }
        app.state("processing",realtime==null?"Audio wird übertragen · Mikrofon aus":"Spracherkennung wird abgeschlossen · Mikrofon aus");
        getSystemService(NotificationManager.class).notify(1,notification("Verarbeitung · Mikrofon aus",false));
        client=new OpenAiClient();client.nameLookup=app.prefs().getBoolean("name_lookup",dev.patrickgold.florisboard.BuildConfig.PRIVATE_BUILD);app.main.postDelayed(deadline,120000);
        final File input=audio;final long historyAttempt=SystemClock.elapsedRealtimeNanos();this.historyAttempt=historyAttempt;this.historyId=HistoryStore.recordingId(input.getName());final boolean clean=app.prefs().getBoolean("cleanup",true);
        // Commit only the finished dictation. The raw transcript is retained in history.
        final ProgressiveDelivery progressive=new ProgressiveDelivery(id,false,outputLanguage,app.previewOnly);
        boolean submitted=BoundedWork.network(()->{
            try {
                if(!current())return;
                ProviderConfig providers=configuration!=null?configuration.get(20,TimeUnit.SECONDS):app.vault.providers();
                final String historyId=HistoryStore.recordingId(input.getName());
                java.util.function.Consumer<String> saveRaw=raw->{
                    if(!current())throw new java.util.concurrent.CancellationException();
                    // Writes already started before terminal cancellation may finish; never delete that received text.
                    app.main.post(()->{if(current()){
                        app.retain(new OpenAiClient.Result(raw,raw,"Rohtext"),historyId);
                        app.changed();
                    }});
                    app.history.raw(historyId,raw,System.currentTimeMillis(),historyAttempt);app.historyChanged();
                };
                java.util.function.Consumer<PhaseTrace.Event> events=event->{
                    if(!current())return;
                    if(event.ended)android.util.Log.i("SparkyTiming",event.phase.name()+" duration_ms="+event.durationMs);
                    else app.main.post(()->{if(current()){
                        app.message=(event.phase==PhaseTrace.Phase.FORMATTING||event.phase==PhaseTrace.Phase.RECHECK)&&progressive.early()==ProgressiveDelivery.Early.ACCEPTED
                            ?VoiceApp.EARLY:PhaseTrace.label(event.phase);app.changed();
                        getSystemService(NotificationManager.class).notify(1,notification(app.message,false));
                    }});
                };
                OpenAiClient.Result result=realtime==null?client.process(input,providers,clean,outputLanguage,saveRaw,events):client.processRealtime(realtime,input,providers,clean,outputLanguage,saveRaw,events);
                if(!current()||Thread.currentThread().isInterrupted())return;
                app.prefs().edit().putString("name_sources",client.nameSources).putString("name_lookup_status",client.nameLookupStatus+(result.formatted?"":" Ohne zusätzliche Textformatierung; Original gespeichert.")).apply();
                if(stopRequestedAt>=0)android.util.Log.i("SparkyTiming","STOP_TO_PROCESSED duration_ms="+(SystemClock.elapsedRealtime()-stopRequestedAt));
                try{app.history.complete(historyId,result.original,result.text,result.formatted,System.currentTimeMillis(),historyAttempt);app.historyChanged();}
                catch(HistoryStore.Problem storage){
                    // Keep the completed result reachable even when the durable history commit fails.
                    app.main.post(()->{
                        if(!current())return;
                        app.retain(result,historyId);app.previewSaveFailed=true;
                        app.finishDictation(result.text,result.autoInsert&&!app.previewOnly,app.target,delivery,progressive,outcome->{
                            if(current())failProcessing(storage.getMessage()+" "+outcome);
                        });
                    });return;
                }
                app.main.post(()->{
                    if(!current())return;
                    app.retain(result,historyId);
                    // A formatting fallback is a usable dictation, not a blocking delivery error.
                    // Keep its audio for optional retry without requiring that retry before insertion.
                    app.dictationFailed=!result.autoInsert;
                    String recoveryEnd=!result.formatted?" Aufnahme für erneuten Versuch erhalten.":app.previewSaveFailed?" Aufnahme bleibt bis zur sicheren Vorschauablage erhalten.":app.finishRecovery(input);
                    app.finishDictation(result.text,result.autoInsert&&!app.previewOnly,app.target,delivery,progressive,outcome->{
                        if(!current())return;
                        // A retained or pending result is not an insertion measurement. Never auto-copy.
                        android.util.Log.i("SparkyTiming","REFINEMENT outcome="+progressive.refine());
                        if(stopRequestedAt>=0)android.util.Log.i("SparkyTiming","STOP_TO_DELIVERY_FINISHED duration_ms="+(SystemClock.elapsedRealtime()-stopRequestedAt));
                        // A probed or waiting delivery reports its outcome later; it keeps this notice and remark.
                        app.outcomeFrame(result.notice,recoveryEnd);
                        complete(result.notice+" "+outcome+recoveryEnd);
                    });
                });
            }catch(Exception e){
                if(!current())return;
                try{app.history.interrupted(HistoryStore.recordingId(input.getName()),historyAttempt);app.historyChanged();}catch(HistoryStore.Problem storage){/* Keep audio/reference; never replace a corrupt record. */}
                final String safe=e instanceof OpenAiClient.Failure||e instanceof HistoryStore.Problem?e.getMessage():"Verarbeitung fehlgeschlagen. Schlüssel oder Gerätespeicher prüfen.";
                app.main.post(()->{if(current())failProcessing(safe);});
            }
        });
        if(!submitted)failProcessing("Das vorige Diktat wird noch beendet. Aufnahme erhalten; Verarbeitung nicht gestartet, keine automatische Wiederholung.");
    }
    private boolean releaseRecorder(){
        PcmCapture p=pcm;if(p!=null){if(!p.release(recordingMonitor))return false;pcm=null;}
        MediaRecorder r=recorder;if(r==null)return true;
        try{r.unregisterAudioRecordingCallback(recordingMonitor);}catch(RuntimeException ignored){}
        try{r.reset();}catch(RuntimeException ignored){}
        try{r.release();recorder=null;return true;}catch(RuntimeException uncertain){return false;}
    }
    private void complete(String message){
        if(finished)return;
        // An accepted start that ends before its microphone or processing notice: see keepForegroundPromise().
        if(id!=-1)keepForegroundPromise();
        finished=true;if(attempt!=null)attempt.terminate(); // BEFORE disconnect, recorder release, file I/O or other cleanup.
        cleanupMessage=message;cleanupDeliveryRevision=app.deferredDeliveryRevision;cleanupKeep=preserveAudio;pendingCleanup=this;
        if(pendingRealtime!=null)pendingRealtime.cancel();
        if(configuration!=null)configuration.cancel(false);
        if(realtime!=null)realtime.cancel();
        if(client!=null)client.cancel(); // Nonblocking; disconnect is in bounded separate lane.
        app.main.removeCallbacks(limit);app.main.removeCallbacks(ticker);app.main.removeCallbacks(deadline);app.main.removeCallbacks(statusPoll);
        cachedLevel=0;if(pcm!=null)pcm.requestStop();
        if(id==app.gate.generation){app.gate.closing();app.target=null;app.state("closing","Abbruch/Abschluss läuft. Mikrofon wird freigegeben …");}
        if(historyId!=null){final String h=historyId;final long a=historyAttempt;app.historyIo.execute(()->{try{app.history.interrupted(h,a);app.historyChanged();}catch(HistoryStore.Problem ignored){/* Existing text/audio remains. */}});}
        queueCleanup();
    }
    private void queueCleanup(){
        if(cleanupDone||cleanupScheduled)return;cleanupScheduled=true;
        BoundedWork.microphone(()->{
            if(!releaseRecorder()){
                app.main.post(()->{cleanupScheduled=false;app.message="Android hat das Mikrofon noch nicht freigegeben. Bitte erneut abbrechen; kein neues Mikrofon gestartet.";app.changed();});return;
            }
            if(micOwner==id)micOwner=-1;
            File file=audio;audio=null;String extra="";
            if(file!=null&&!cleanupKeep&&!file.delete()&&file.exists()){
                // Never claim deletion when it failed; keep a recoverable candidate.
                final File retained=file;app.main.post(()->app.retainRecovery(retained,outputLanguage));extra=" Datei konnte nicht gelöscht werden; Aufnahme bleibt erhalten.";
            }
            final String cleanupExtra=extra;
            app.main.post(()->{
                cleanupDone=true;if(pendingCleanup==this)pendingCleanup=null;
                if(id==app.gate.generation){
                    // A waiting result may reach its field while microphone cleanup is queued.
                    // Keep its newer delivered/lost outcome instead of restoring a stale wait notice.
                    app.message=(app.deferredDeliveryRevision==cleanupDeliveryRevision
                        ?cleanupMessage:app.deferredDeliveryStatus)+cleanupExtra;
                    app.changed();
                }
                stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();reconcile();
            });
        });
    }
    private void failProcessing(String message){
        if(finished)return;
        app.dictationFailed=true;
        if(audio!=null&&audio.isFile()){
            preserveAudio=true;
            boolean retained=app.retainRecovery(audio,outputLanguage);
            message+=" "+(retained?app.recoveryStatus():"Aufnahme konnte nicht gesichert werden: "+app.recoveryStatus());
        }
        cancel(message);app.notifyResult("Verarbeitung fehlgeschlagen. Verlauf öffnen, um die Aufnahme erneut zu übertragen.");
    }
    @Override public void onTimeout(int startId){failProcessing("Android hat das Verarbeitungszeitlimit beendet.");}
    @Override public void onTimeout(int startId,int fgsType){failProcessing("Android hat das Verarbeitungszeitlimit beendet.");}
    private void cancel(String message){
        // failProcessing() already reports where the audio went; never repeat that sentence.
        if(preserveAudio){String kept=app.recoveryStatus();if(!message.contains(kept))message+=" "+kept;}
        complete(message);
    }
    // Removing the UI task is not an explicit microphone action. Foreground notification remains.
    @Override public void onTaskRemoved(Intent intent){super.onTaskRemoved(intent);}
    @Override public void onDestroy(){
        if(!finished)cancel("Aufnahmedienst beendet. Mikrofon aus.");
        if(active==this)active=null;if(cleanupDone)reconcile();app.changed();super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}
