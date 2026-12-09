package de.vokio.fixture;
import android.app.*;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.content.*;
import android.view.accessibility.*;
import android.view.inputmethod.*;
import java.net.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.cert.Certificate;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.HttpsURLConnection;

/** Real microphone/service/IME/editor with fake HTTPS responses. No sockets or real credentials. */
public final class KeyboardInstrumentation extends Instrumentation {
    static final String TRANSCRIPT="Das ist ein Test.";
    static final String MIXED="Zu Anfang hatte man das Gefühl, dass es wie Crying at the Discoteque klingt.";
    static final String ENGLISH="At first, it felt like it sounded like Crying at the Discoteque.";
    static final String FRENCH="Au début, on avait l’impression que cela ressemblait à Crying at the Discoteque.";
    static volatile String formatFailure="";
    static volatile boolean translatedMode,failTranslation,streamProbe,streamBreak,omissionProbe;
    static volatile String translationBody="",speechBody="", fidelityRaw="", fidelityFinal="";
    static final AtomicInteger requests=new AtomicInteger();
    private boolean overhaulOnly,messengerOnly,messengerBaseline,progressiveOnly,notificationsOnly;static volatile long messengerDelay;static volatile boolean progressiveProbe;
    private Object app;private Class<?> imeClass;private int checks;private boolean fallbackOnly,fidelityOnly,deliveryOnly,storageOnly,compactOnly,backgroundOnly,baseline,latencyOnly,latencyBaseline,streamOnly,streamBaseline;private Activity activeHome;
    private final List<String> passed=new ArrayList<>();
    interface Action {void run() throws Exception;}
    void main(Action task){final Throwable[] error={null};runOnMainSync(()->{try{task.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object call(Object o,String name,Class<?>[] types,Object... args)throws Exception{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(o,args);}
    Object ime()throws Exception{Field f=imeClass.getDeclaredField("instance");f.setAccessible(true);return f.get(null);}
    void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;passed.add(name);Bundle progress=new Bundle();progress.putString("check",name);sendStatus(1,progress);}
    void shell(String cmd)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd))){byte[] b=new byte[4096];while(in.read(b)!=-1){}}}
    void command(String op)throws Exception{shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op "+op);Thread.sleep(600);}
    AccessibilityNodeInfo find(AccessibilityNodeInfo root,String label){if(root==null)return null;if(label.contentEquals(root.getContentDescription()==null?"":root.getContentDescription())||label.contentEquals(root.getText()==null?"":root.getText()))return root;for(int i=0;i<root.getChildCount();i++){AccessibilityNodeInfo n=find(root.getChild(i),label);if(n!=null)return n;}return null;}
    AccessibilityNodeInfo node(String label){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo n=find(w.getRoot(),label);if(n!=null)return n;}return null;}
    void tap(String label)throws Exception{long end=SystemClock.uptimeMillis()+12000;while(SystemClock.uptimeMillis()<end){AccessibilityNodeInfo n=node(label);while(n!=null){if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;n=n.getParent();}Thread.sleep(100);}throw new AssertionError("Button missing: "+label);}
    String text(String label){AccessibilityNodeInfo n=node(label);return n==null?"<missing>":String.valueOf(n.getText());}
    /** Observe the host EditText mutation, not a possibly delayed accessibility-tree poll.
     * The event contains the actual fixture field text, not an IME commit acknowledgement. */
    final class EarlyTextObservation implements AutoCloseable {
        final java.util.concurrent.atomic.AtomicLong observed=new java.util.concurrent.atomic.AtomicLong(-1);
        EarlyTextObservation(String expected){getUiAutomation().setOnAccessibilityEventListener(event->{
            if(event.getEventType()!=AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED||!"de.vokio.fixture".contentEquals(event.getPackageName()==null?"":event.getPackageName()))return;
            for(CharSequence value:event.getText())if(expected.contentEquals(value))observed.compareAndSet(-1,event.getEventTime());
        });}
        boolean await(long ms)throws Exception{long end=SystemClock.uptimeMillis()+ms;while(observed.get()<0&&SystemClock.uptimeMillis()<end)Thread.sleep(10);return observed.get()>=0;}
        public void close(){getUiAutomation().setOnAccessibilityEventListener(null);}
    }
    String phase()throws Exception{return String.valueOf(field(app,"phase"));}
    void awaitPhase(String value)throws Exception{long end=SystemClock.uptimeMillis()+25000;while(SystemClock.uptimeMillis()<end){if(value.equals(phase()))return;Thread.sleep(100);}throw new AssertionError("Phase "+value+" not reached; actual="+phase());}
    void waitEditor()throws Exception{final int[] stalePolls={0};long end=SystemClock.uptimeMillis()+25000;int polls=0;while(SystemClock.uptimeMillis()<end){if(++polls%20==0)shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op reopen");final boolean[] ready={false};main(()->{Object i=ime();ready[0]=i!=null&&((InputMethodService)i).getCurrentInputConnection()!=null&&((InputMethodService)i).getCurrentInputEditorInfo()!=null&&"de.vokio.fixture".equals(((InputMethodService)i).getCurrentInputEditorInfo().packageName);
            // Precondition, not product behaviour: after the fixture's restartInput+setText Android can leave the keyboard with a
            // cancelled input session (no reads, no cursor updates, writes dropped). Start every case from a session that answers; each recovery is logged.
            if(ready[0]&&!((InputMethodService)i).getCurrentInputConnection().requestCursorUpdates(android.view.inputmethod.InputConnection.CURSOR_UPDATE_MONITOR)){ready[0]=false;stalePolls[0]++;}else stalePolls[0]=0;});
            if(stalePolls[0]>0&&stalePolls[0]%8==0){android.util.Log.i("SparkyTiming","FIXTURE_STALE_SESSION_RESET");shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op reset");}if(ready[0]&&node("Diktieren")!=null)return;Thread.sleep(100);}final String[] state={""};main(()->{InputMethodService i=(InputMethodService)ime();state[0]=i==null?"no instance":"shown="+i.isInputViewShown()+",editor="+(i.getCurrentInputEditorInfo()==null?"none":i.getCurrentInputEditorInfo().packageName)+",connection="+(i.getCurrentInputConnection()!=null);});throw new AssertionError("IME not ready: "+state[0]+",button="+(node("Diktieren")!=null));}
    Notification notification(int id){
        for(android.service.notification.StatusBarNotification n:getTargetContext().getSystemService(NotificationManager.class).getActiveNotifications())if(n.getId()==id)return n.getNotification();
        return null;
    }
    void checkNotificationIcon(Notification n,String label){
        check(n!=null&&n.getSmallIcon()!=null&&"ic_notification".equals(getTargetContext().getResources().getResourceEntryName(n.getSmallIcon().getResId())),label);
    }
    void awaitResultNotice(String expected,String label)throws Exception{
        long until=SystemClock.uptimeMillis()+2500;String actual;
        do{
            Notification n=notification(2);actual=n==null?null:n.extras.getCharSequence(Notification.EXTRA_TEXT,"").toString();
            if(Objects.equals(expected,actual)){check(true,label);return;}
            Thread.sleep(50);
        }while(SystemClock.uptimeMillis()<until);
        throw new AssertionError(label+": actual="+actual);
    }
    static final String KEPT_NOTICE="Keine nachträgliche Änderung im Textfeld: Der eingefügte Bereich wurde verändert oder ließ sich nicht sicher prüfen. Bitte das Textfeld prüfen; die endgültige Fassung steht im Verlauf.";
    static final String REJECTED_NOTICE="Endgültige Fassung nicht übernommen: Das Textfeld hat die Ersetzung abgelehnt. Der zuvor eingefügte Text bleibt erhalten; die endgültige Fassung steht im Verlauf.";
    static final String UNCERTAIN_NOTICE="Ersetzen nicht bestätigt: Die Verbindung zum Textfeld brach beim Ersetzen ab. Bitte das Textfeld prüfen; Original und endgültige Fassung stehen im Verlauf.";
    void seedResultNotice(String text)throws InterruptedException{
        // Separate synthetic cases: NotificationManager may shed rapid same-ID updates.
        // Do not turn a burst from the fixture into a supposed product delivery failure.
        Thread.sleep(1200);
        int icon=getTargetContext().getResources().getIdentifier("ic_notification","drawable",getTargetContext().getPackageName());
        getTargetContext().getSystemService(NotificationManager.class).notify(2,new Notification.Builder(getTargetContext(),"results").setSmallIcon(icon).setContentTitle("Vokio KI Keyboard").setContentText(text).build());
        Thread.sleep(1200);
    }
    /** Exercise the shipped completion policy with real NotificationManager side effects.
     * Real microphone/editor cases separately verify actual text delivery and ownership guards. */
    @SuppressWarnings({"unchecked","rawtypes"})
    void completionNoticeCases()throws Exception{
        Class<?> refineType=Class.forName("de.sascha.voice.ProgressiveInsertion$Refine",true,app.getClass().getClassLoader());
        String savedResult=String.valueOf(field(app,"result"));
        try{
            for(String outcome:new String[]{"REPLACED","UNCHANGED","SKIPPED_CHANGED","NOT_PROGRESSIVE","REJECTED","UNCERTAIN"}){
                Object refine=Enum.valueOf((Class)refineType,outcome);
                String[] completed={null};boolean warning="REJECTED".equals(outcome)||"UNCERTAIN".equals(outcome);
                seedResultNotice(KEPT_NOTICE);awaitResultNotice(KEPT_NOTICE,"old completion notice seeded before "+outcome);
                main(()->completed[0]=(String)call(app,"completeRefinement",new Class<?>[]{refineType,boolean.class},refine,true));
                String expected="REJECTED".equals(outcome)?REJECTED_NOTICE:"UNCERTAIN".equals(outcome)?UNCERTAIN_NOTICE:"REPLACED".equals(outcome)?"Endgültige Fassung an das Textfeld übergeben.":"UNCHANGED".equals(outcome)?"Text an das Textfeld übergeben.":KEPT_NOTICE;
                check(expected.equals(completed[0]),"in-app status retained and specific for "+outcome);
                awaitResultNotice(warning?expected:null,"system notice matches actual completion outcome "+outcome);
                check(savedResult.equals(String.valueOf(field(app,"result"))),"completion leaves accessible result intact for "+outcome);
                if(warning){
                    main(()->call(app,"clearLegacyDeliveryNotice",new Class<?>[]{}));awaitResultNotice(expected,"migration preserves real "+outcome+" warning");
                    shell("cmd statusbar expand-notifications");Thread.sleep(500);shot("notice-"+outcome.toLowerCase(java.util.Locale.ROOT));shell("cmd statusbar collapse");Thread.sleep(200);
                }
            }
            seedResultNotice(REJECTED_NOTICE);awaitResultNotice(REJECTED_NOTICE,"current warning exists before late completion");
            Object skipped=Enum.valueOf((Class)refineType,"SKIPPED_CHANGED");
            main(()->call(app,"completeRefinement",new Class<?>[]{refineType,boolean.class},skipped,false));
            awaitResultNotice(REJECTED_NOTICE,"cancelled old completion cannot clear a current warning");
            getTargetContext().getSystemService(NotificationManager.class).cancel(2);awaitResultNotice(null,"clean notice state before cancelled error");
            Object uncertain=Enum.valueOf((Class)refineType,"UNCERTAIN");
            main(()->call(app,"completeRefinement",new Class<?>[]{refineType,boolean.class},uncertain,false));
            awaitResultNotice(null,"cancelled old completion cannot post a warning");
            for(String obsolete:new String[]{KEPT_NOTICE,"Einfügen angefordert, Annahme nicht bestätigt. Bitte das Ziel prüfen."}){
                seedResultNotice(obsolete);awaitResultNotice(obsolete,"legacy notice present before migration");
                main(()->call(app,"clearLegacyDeliveryNotice",new Class<?>[]{}));awaitResultNotice(null,"migration removes only obsolete completion notice");
            }
        }finally{getTargetContext().getSystemService(NotificationManager.class).cancel(2);}
    }
    void record(String change,boolean cleanup)throws Exception{
        command("reset");waitEditor();
        getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",cleanup).commit();
        if("other".equals(change)||"cursor".equals(change)||"edit".equals(change))main(()->getTargetContext().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("fixture","Keep my clipboard")));
        if("composition".equals(change))command("compose");
        tap("Diktieren");awaitPhase("recording");Thread.sleep(1200);
        check(notification(2)==null,"new recording clears previous result notice");
        checkNotificationIcon(notification(1),"recording uses dedicated notification icon");
        if("equal".equals(change))main(()->{InputMethodService i=(InputMethodService)ime();i.onUpdateSelection(7,7,7,7,-1,-1);i.onUpdateSelection(7,7,7,7,-1,-1);});
        if("other".equals(change)||"cursor".equals(change)||"edit".equals(change))command(change);
        if("cancel".equals(change)){tap("Diktat abbrechen");awaitPhase("idle");check(text("fixture-first").equals("Before "),"cancel leaves editor unchanged");return;}
        tap("Diktat beenden");awaitPhase("idle");Thread.sleep(500);
        check(notification(1)==null,"recording notification removed after completion");
        if("other".equals(change)){
            check(!text("fixture-first").contains(TRANSCRIPT)&&!text("fixture-second").contains(TRANSCRIPT),"no stale insertion after "+change);
            final String[] clip={""};main(()->{ClipData c=getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClip();clip[0]=c==null?"":c.getItemAt(0).coerceToText(getTargetContext()).toString();});check(!TRANSCRIPT.equals(clip[0]),"no automatic clipboard overwrite after "+change);
            check((Boolean)field(app,"insertArmed"),"failed delivery reachable directly in keyboard after "+change);
            Notification n=notification(2);checkNotificationIcon(n,"retained result keeps actionable notice with dedicated icon");
            check(n.extras.getCharSequence(Notification.EXTRA_TEXT,"").toString().contains("Text einfügen"),"retained result notice describes explicit insertion");
            if("other".equals(change)){shell("cmd statusbar expand-notifications");Thread.sleep(600);shot("clipboard-notification");shell("cmd statusbar collapse");Thread.sleep(500);}
        }else{String expected="cursor".equals(change)?TRANSCRIPT+"Before ":"edit".equals(change)?"Edited "+TRANSCRIPT:"Before "+TRANSCRIPT;check(text("fixture-first").equals(expected),"exact insertion "+change+" cleanup="+cleanup);Thread.sleep(400);check(text("fixture-first").equals(expected),"no duplicate "+change);check(notification(2)==null,"direct insertion has no redundant result notification");}
    }
    void messengerCases()throws Exception{
        getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",true).commit();
        for(String scenario:new String[]{"normal","restart","cursor","edit","clicked","focuschanged","hidden","other","same-id-other","password","cancel","slowformat"}){
            command("reset");waitEditor();command("seed-clipboard");messengerDelay="slowformat".equals(scenario)?5000:1400;
            tap("Diktieren");awaitPhase("recording");Thread.sleep(700);long stopped=SystemClock.elapsedRealtime();tap("Diktat beenden");awaitPhase("processing");
            if("clicked".equals(scenario)||"focuschanged".equals(scenario))main(()->((InputMethodService)ime()).onViewClicked("focuschanged".equals(scenario)));
            else if("hidden".equals(scenario))command("hide");
            else if("cancel".equals(scenario))main(()->call(app,"command",new Class<?>[]{String.class},"CANCEL"));
            else if(!"normal".equals(scenario)&&!"slowformat".equals(scenario))command(scenario);
            long firstObserved=-1;
            if("slowformat".equals(scenario)&&!messengerBaseline){
                long until=SystemClock.elapsedRealtime()+2000;
                while(!text("fixture-first").equals("Before "+TRANSCRIPT)&&SystemClock.elapsedRealtime()<until)Thread.sleep(20);
                firstObserved=SystemClock.elapsedRealtime()-stopped;
                check(text("fixture-first").equals("Before "+TRANSCRIPT)&&!"idle".equals(phase()),"slow formatter does not delay original text until completion");
            }
            awaitPhase("idle");Thread.sleep(500);
            if("hidden".equals(scenario)){check(!text("fixture-first").contains(TRANSCRIPT),"hidden editor waits without insertion");command("reopen");waitEditor();Thread.sleep(600);}
            boolean insert=!Arrays.asList("other","same-id-other","password","cancel","focuschanged").contains(scenario)&&(!messengerBaseline||Arrays.asList("normal","slowformat").contains(scenario));
            if("slowformat".equals(scenario)&&!messengerBaseline)check(firstObserved<2500,"slow formatter full original visible before formatting budget");
            String expected="cursor".equals(scenario)?TRANSCRIPT+"Before ":"edit".equals(scenario)?"Edited "+TRANSCRIPT:"Before "+TRANSCRIPT;
            check(insert?expected.equals(text("fixture-first")):!text("fixture-first").contains(TRANSCRIPT),"messenger "+scenario+" "+(insert?"inserts at current cursor":"retains safely"));
            check(!text("fixture-second").contains(TRANSCRIPT),"messenger "+scenario+" never enters other field");
            if(insert){command("restart");Thread.sleep(400);check(expected.equals(text("fixture-first")),"messenger "+scenario+" inserts only once");}
            final String[] clip={""};main(()->{ClipData c=getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClip();clip[0]=c==null?"":String.valueOf(c.getItemAt(0).getText());});
            check("vokio-clipboard-sentinel".equals(clip[0]),"messenger "+scenario+" leaves clipboard unchanged");
            File screenshots=getTargetContext().getExternalFilesDir("dictation-tests");screenshots.mkdirs();shell("screencap -p "+new File(screenshots,"messenger-"+scenario+".png").getAbsolutePath());
        }
        messengerDelay=0;command("restore-clipboard");
    }
    void callbackOrderCases()throws Exception {
        progressiveProbe=true;fidelityRaw="das ist ein test";fidelityFinal="Das ist ein Test.";messengerDelay=1800;
        getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",true).commit();
        command("reset");waitEditor();command("seed-clipboard");tap("Diktieren");awaitPhase("recording");Thread.sleep(800);command("hide");
        main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));awaitPhase("idle");
        check(text("fixture-first").equals("Before "),"callback probe waits while actual keyboard hidden");
        java.util.concurrent.atomic.AtomicBoolean injected=new java.util.concurrent.atomic.AtomicBoolean();
        Runnable late=()->{try{Object i=ime();if(i!=null&&Boolean.TRUE.equals(field(i,"visible"))&&injected.compareAndSet(false,true))((InputMethodService)i).onWindowHidden();}catch(Exception e){throw new RuntimeException(e);}};
        main(()->((java.util.Set<Runnable>)field(app,"listeners")).add(late));
        try{
            command("reopen");waitEditor();Thread.sleep(400);
            check(injected.get(),"late hidden callback injected during real reopen");
            final boolean[] shown={false};main(()->shown[0]=((InputMethodService)ime()).isInputViewShown());
            check(shown[0],"framework requests shown input view despite stale callback");
            check(text("fixture-first").equals("Before Das ist ein Test."),"pending insertion survives stale visibility callback exactly once");
            command("reopen");waitEditor();Thread.sleep(300);check(text("fixture-first").equals("Before Das ist ein Test."),"repeated show never duplicates deferred insertion");
            check("vokio-clipboard-sentinel".equals(clipboardText()),"callback recovery leaves clipboard untouched");
        }finally{main(()->((java.util.Set<Runnable>)field(app,"listeners")).remove(late));}
        // Hold only terminal microphone cleanup: the same-field delivery may complete before it.
        command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(800);command("hide");
        main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));awaitPhase("processing");
        java.util.concurrent.CountDownLatch held=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
        main(()->{Class<?> c=Class.forName("de.sascha.voice.BoundedWork",true,getTargetContext().getClassLoader());Field f=c.getDeclaredField("MIC");f.setAccessible(true);((java.util.concurrent.ThreadPoolExecutor)f.get(null)).execute(()->{held.countDown();try{release.await(20,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});});
        try{
            check(held.await(2,java.util.concurrent.TimeUnit.SECONDS),"terminal microphone cleanup held for delivery race");awaitPhase("closing");
            main(()->{InputMethodService i=(InputMethodService)ime();check(!i.isInputViewShown(),"framework still requests hidden input view");i.onStartInputView(i.getCurrentInputEditorInfo(),false);});
            Thread.sleep(300);check(text("fixture-first").equals("Before "),"stale show callback never inserts into actually hidden field");
            command("reopen");waitEditor();Thread.sleep(400);
            check(text("fixture-first").equals("Before Das ist ein Test."),"pending text inserted while terminal cleanup held");
            check(String.valueOf(field(app,"message")).contains("Text an das Textfeld übergeben"),"delivery status replaces waiting before cleanup");
            release.countDown();awaitPhase("idle");
            check(String.valueOf(field(app,"message")).contains("Text an das Textfeld übergeben"),"late cleanup preserves newer delivered status");
            check(text("fixture-first").equals("Before Das ist ein Test."),"terminal cleanup never duplicates delivered text");
            check("vokio-clipboard-sentinel".equals(clipboardText()),"cleanup race leaves clipboard untouched");
        }finally{release.countDown();command("restore-clipboard");progressiveProbe=false;fidelityRaw="";fidelityFinal="";messengerDelay=0;}
    }

    /** Diagnostic log of the keyboard (closed vocabulary, never content). Kept complete for the run's timing record. */
    String timingLog()throws Exception{
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand("logcat -d -s SparkyTiming:I"))){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)bytes.write(b,0,n);return bytes.toString("UTF-8");
        }
    }
    static int occurrences(String all,String needle){int count=0;for(int at=all.indexOf(needle);at>=0;at=all.indexOf(needle,at+1))count++;return count;}
    String caseStart="";
    void markCase()throws Exception{caseStart=timingLog();}
    /** Entries of one diagnostic code since markCase(). */
    int logged(String needle)throws Exception{return occurrences(timingLog(),needle)-occurrences(caseStart,needle);}
    /** Duration of the last guarded commit with this outcome, or -1. */
    long lastCommitMs(String outcome)throws Exception{String all=timingLog();int at=all.lastIndexOf("FINAL_TEXT_COMMIT outcome="+outcome+" duration_ms=");if(at<0)return -1;int from=all.indexOf("duration_ms=",at)+12,to=from;while(to<all.length()&&Character.isDigit(all.charAt(to)))to++;return Long.parseLong(all.substring(from,to));}
    /**
     * The guarded final commit on the installed release keyboard: every final text that was not
     * inserted early must reach a living field exactly once, also when the editor offers no
     * optional features, answers slowly, restarts its input or hides the keyboard at that moment.
     */
    void finalCommitCases(String formatted)throws Exception{
        // 1. Minimal editor: never reported text, never granted cursor updates. Optional features, not a dead session.
        command("reset");waitEditor();command("plain-editor");Thread.sleep(1500);command("seed-clipboard");
        markCase();tap("Diktieren");awaitPhase("recording");Thread.sleep(800);tap("Diktat beenden");awaitPhase("idle");Thread.sleep(600);
        check(text("fixture-first").equals("Before "+formatted),"minimal editor without context or cursor updates receives the text: "+text("fixture-first"));
        check(String.valueOf(field(app,"message")).contains("Text an das Textfeld übergeben"),"minimal editor: delivered status: "+field(app,"message"));
        check(node("Vorbereiteten Text einfügen")==null,"minimal editor: nothing left for manual insertion");
        check(logged("FINAL_TEXT_COMMIT outcome=ACCEPTED")==1,"minimal editor: exactly one guarded commit logged");
        check("vokio-clipboard-sentinel".equals(clipboardText()),"minimal editor: clipboard unchanged");
        // 2. Slow editor: the context read outlasts the limit. The text still goes in once; the late answer adds nothing.
        command("reset");waitEditor();command("early-blind");command("slow-read");command("seed-clipboard");
        markCase();tap("Diktieren");awaitPhase("recording");Thread.sleep(800);tap("Diktat beenden");awaitPhase("idle");Thread.sleep(2600);
        check(text("fixture-first").equals("Before "+formatted),"slow final read: text is inserted exactly once instead of being held: "+text("fixture-first"));
        check(String.valueOf(field(app,"message")).contains("Text an das Textfeld übergeben"),"slow final read: delivered status: "+field(app,"message"));
        check(logged("FINAL_TEXT_COMMIT outcome=ACCEPTED")==1,"slow final read: one commit, none after the late answer");
        long slowCommit=lastCommitMs("ACCEPTED");check(slowCommit>=700&&slowCommit<1450,"slow final read: the write happened at the read limit, before the editor answered: "+slowCommit+" ms");
        check("vokio-clipboard-sentinel".equals(clipboardText()),"slow final read: clipboard unchanged");
        // 3. The app restarts its input exactly while the session is probed: nothing is sent to the old
        //    session object; the same field is probed again and receives the text once.
        command("reset");waitEditor();command("early-blind");command("restart-during-read");command("seed-clipboard");
        markCase();tap("Diktieren");awaitPhase("recording");Thread.sleep(800);tap("Diktat beenden");awaitPhase("idle");Thread.sleep(1800);
        check(text("fixture-first").equals("Before "+formatted),"restartInput during the final probe: inserted exactly once: "+text("fixture-first"));
        check(logged("FINAL_TEXT_COMMIT outcome=WAIT_AGAIN")>=1&&logged("FINAL_TEXT_COMMIT outcome=ACCEPTED")==1,"restartInput during the final probe: waited, then one commit");
        check(node("Vorbereiteten Text einfügen")==null,"restartInput during the final probe: no manual step needed");
        check("vokio-clipboard-sentinel".equals(clipboardText()),"restartInput during the final probe: clipboard unchanged");
        // 4. The keyboard hides during the probe: nothing is sent; reopening the same field inserts once.
        //    Needs an editor whose connection is served on its own thread; on a main-thread editor Android cannot
        //    apply the hide while that thread answers the read.
        command("reset");waitEditor();command("offthread-editor");Thread.sleep(900);waitEditor();command("early-blind");command("hide-during-read");command("seed-clipboard");
        markCase();tap("Diktieren");awaitPhase("recording");Thread.sleep(800);main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));awaitPhase("idle");Thread.sleep(1500);
        // Whether the hide is already in effect when the probe returns is the framework's timing. Both
        // outcomes are correct as long as nothing is written while hidden and the field gets the text once.
        boolean waited=logged("FINAL_TEXT_COMMIT outcome=WAIT_AGAIN")>=1;String whileHidden=text("fixture-first");
        check(waited?whileHidden.equals("Before ")&&logged("FINAL_TEXT_COMMIT outcome=ACCEPTED")==0:whileHidden.equals("Before "+formatted),"keyboard hiding during the final probe: "+(waited?"nothing written while hidden":"written once before the hide took effect")+": "+whileHidden);
        Bundle hideMode=new Bundle();hideMode.putString("check","hide-during-probe path="+(waited?"waited-for-reopen":"committed-before-hide"));sendStatus(1,hideMode);
        command("reopen");Thread.sleep(2500);
        check(text("fixture-first").equals("Before "+formatted),"keyboard reopened in the same field: inserted exactly once: "+text("fixture-first"));
        check(logged("FINAL_TEXT_COMMIT outcome=ACCEPTED")==1,"keyboard reopened: one commit");
        check("vokio-clipboard-sentinel".equals(clipboardText()),"keyboard hidden during the final probe: clipboard unchanged");
        command("reset");waitEditor();
    }
    void progressiveCases()throws Exception{
        String raw="das ist ein test",formatted="Das ist ein Test.";
        progressiveProbe=true;fidelityRaw=raw;fidelityFinal=formatted;messengerDelay=1800;
        getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",true).commit();
        boolean noticeScreenshot=false;
        String[] scenarios=notificationsOnly?new String[]{"unchanged","unchanged","unchanged","append-letter","cursor","other","hidden"}:new String[]{"unchanged","edit","append-letter","cursor","select-all","other","same-id-other","password","restart","clicked","hidden","cancel"};
        try{for(String scenario:scenarios){
            command("reset");waitEditor();command("seed-clipboard");
            if("unreadable".equals(scenario))command("unreadable");
            tap("Diktieren");awaitPhase("recording");Thread.sleep(800);
            boolean early;
            try(EarlyTextObservation observed=new EarlyTextObservation("Before "+raw)){
                // Button routing is covered by messenger/delivery/live suites. Dispatch the same
                // production STOP command here so UiAutomation action waits cannot eat the
                // finite window in which the post-insertion interaction must be exercised.
                main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));early=observed.await(1400);
            }
            if(!early){String during=phase();awaitPhase("idle");Thread.sleep(300);throw new AssertionError("progressive "+scenario+": no original text event; phase="+during+", final="+text("fixture-first")+", notice="+field(app,"message"));}
            check(early,"progressive "+scenario+": actual host original-text change before formatter");
            check(!"idle".equals(phase()),"progressive "+scenario+": early insertion precedes final completion");
            if("unchanged".equals(scenario)){File d=getTargetContext().getExternalFilesDir("dictation-tests");d.mkdirs();shell("screencap -p "+new File(d,"progressive-first.png").getAbsolutePath());}
            if("clicked".equals(scenario))main(()->((InputMethodService)ime()).onViewClicked(false));
            else if("cancel".equals(scenario))main(()->call(app,"command",new Class<?>[]{String.class},"CANCEL"));
            else if(!"unchanged".equals(scenario)&&!"unreadable".equals(scenario))command("hidden".equals(scenario)?"hide":scenario);
            String afterInteraction=text("fixture-first");
            awaitPhase("idle");Thread.sleep(300);
            if("hidden".equals(scenario)){command("reopen");waitEditor();}
            if("unchanged".equals(scenario)){check(text("fixture-first").equals("Before "+formatted),"unchanged self-inserted range is formatted once");shell("screencap -p "+new File(getTargetContext().getExternalFilesDir("dictation-tests"),"progressive-final.png").getAbsolutePath());}
            else check(text("fixture-first").equals(afterInteraction),"progressive "+scenario+": no late overwrite or duplicate");
            check(!text("fixture-second").contains(raw)&&!text("fixture-second").contains(formatted),"progressive "+scenario+": other field untouched");
            if(!"cancel".equals(scenario))check(formatted.equals(field(app,"result")),"progressive "+scenario+": formatted result retained");
            check("vokio-clipboard-sentinel".equals(clipboardText()),"progressive "+scenario+": clipboard unchanged");
            awaitResultNotice(null,"progressive "+scenario+": no routine completion notice after text was inserted");
            check(notification(1)==null,"progressive "+scenario+": recording notice removed at completion");
            if(notificationsOnly&&!noticeScreenshot&&"unchanged".equals(scenario)){
                shot("notice-normal-editor");shell("cmd statusbar expand-notifications");Thread.sleep(500);shot("notice-normal-shade");shell("cmd statusbar collapse");Thread.sleep(200);noticeScreenshot=true;
            }
            if("unreadable".equals(scenario))command("readable");
        }
        if(notificationsOnly)return;
        for(String scenario:new String[]{"unreadable","hide","reject-commit","filter-commit"}){
            command("reset");waitEditor();command("seed-clipboard");tap("Diktieren");awaitPhase("recording");Thread.sleep(800);
            command(scenario);main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));awaitPhase("idle");
            if("hide".equals(scenario)){check(text("fixture-first").equals("Before "),"hidden target waits for final delivery");command("reopen");waitEditor();Thread.sleep(400);}
            String expected="reject-commit".equals(scenario)?"Before ":"filter-commit".equals(scenario)?"Before "+raw.toUpperCase(java.util.Locale.ROOT):"Before "+formatted;
            check(text("fixture-first").equals(expected),"progressive initial "+scenario+": safe final-only or non-retried delivery");
            check(formatted.equals(field(app,"result")),"progressive initial "+scenario+": final text reachable");
            check("vokio-clipboard-sentinel".equals(clipboardText()),"progressive initial "+scenario+": clipboard unchanged");
            if("unreadable".equals(scenario))command("readable");
        }
        // An input session the app side has cancelled returns no context, refuses cursor updates and drops
        // writes while reporting success. The final text must be held for explicit insertion, never "delivered".
        command("reset");waitEditor();command("seed-clipboard");tap("Diktieren");awaitPhase("recording");Thread.sleep(800);
        command("dead-session");main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));awaitPhase("idle");Thread.sleep(300);
        check(text("fixture-first").equals("Before "),"dead session: nothing appears in the field");
        check(String.valueOf(field(app,"message")).contains("nicht reagiert")&&!String.valueOf(field(app,"message")).contains("übergeben"),"dead session: honest notice instead of a delivered claim: "+field(app,"message"));
        check(formatted.equals(field(app,"result")),"dead session: final text retained");
        check(node("Vorbereiteten Text einfügen")!=null,"dead session: explicit insertion offered in the keyboard");
        command("live-session");check(text("fixture-second").equals("Other "),"dead session: no write was sent into the dead session: "+text("fixture-second"));
        tap("Vorbereiteten Text einfügen");Thread.sleep(1200);
        check(text("fixture-first").equals("Before "+formatted),"dead session: explicit insertion after recovery inserts exactly once: "+text("fixture-first"));
        check("vokio-clipboard-sentinel".equals(clipboardText()),"dead session: clipboard unchanged");
        finalCommitCases(formatted);
        // A slow editor must never stall the keyboard main thread during early preparation/refinement.
        command("reset");waitEditor();command("slow-progressive-read");
        tap("Diktieren");awaitPhase("recording");Thread.sleep(800);
        tap("Diktat beenden");
        final java.util.concurrent.atomic.AtomicLong heartbeat=new java.util.concurrent.atomic.AtomicLong(-1);
        long requested=SystemClock.elapsedRealtime();
        new Handler(Looper.getMainLooper()).postDelayed(()->heartbeat.set(SystemClock.elapsedRealtime()-requested),100);
        long until=SystemClock.elapsedRealtime()+3000;
        while(heartbeat.get()<0&&SystemClock.elapsedRealtime()<until)Thread.sleep(20);
        check(heartbeat.get()>=100&&heartbeat.get()<500,"slow editor reads never block main-thread heartbeat");
        awaitPhase("idle");check(text("fixture-first").equals("Before "+formatted),"slow editor preserves final formatted delivery");
        command("reset");waitEditor();command("slow-progressive-read");
        tap("Diktieren");awaitPhase("recording");Thread.sleep(800);tap("Diktat beenden");Thread.sleep(150);
        main(()->call(app,"command",new Class<?>[]{String.class},"CANCEL"));awaitPhase("idle");Thread.sleep(1800);
        check(text("fixture-first").equals("Before "),"cancel during slow preparation prevents every late insertion");
        command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(800);
        try(EarlyTextObservation observed=new EarlyTextObservation("Before "+raw)){
            main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));check(observed.await(1400),"slow verification test starts with actual host original-text event");
        }
        final java.util.concurrent.atomic.AtomicBoolean pulseActive=new java.util.concurrent.atomic.AtomicBoolean(true);
        final java.util.concurrent.atomic.AtomicLong lastPulse=new java.util.concurrent.atomic.AtomicLong(SystemClock.elapsedRealtime()),maxGap=new java.util.concurrent.atomic.AtomicLong(0);
        Handler pulseHandler=new Handler(Looper.getMainLooper());Runnable pulse=new Runnable(){public void run(){long now=SystemClock.elapsedRealtime(),gap=now-lastPulse.getAndSet(now);maxGap.accumulateAndGet(gap,Math::max);if(pulseActive.get())pulseHandler.postDelayed(this,50);}};
        pulseHandler.post(pulse);command("slow-progressive-read");awaitPhase("idle");pulseActive.set(false);
        check(maxGap.get()<500,"slow refinement verification never blocks keyboard main thread");
        check(text("fixture-first").equals("Before "+raw),"slow verification timeout keeps original without unsafe replacement");
        Thread.sleep(1000);check(text("fixture-first").equals("Before "+raw),"late verification cannot replace text after timeout");
        check(formatted.equals(field(app,"result")),"timed-out refinement keeps formatted result available");
        // Required translated output is never preceded by the German raw transcript.
        command("reset");waitEditor();fidelityRaw="";fidelityFinal="";translatedMode=true;
        getTargetContext().getSharedPreferences("settings",0).edit().putString("dictation_output_language","Englisch").commit();
        tap("Diktieren");awaitPhase("recording");Thread.sleep(800);tap("Diktat beenden");awaitPhase("processing");Thread.sleep(700);
        check(text("fixture-first").equals("Before "),"translated dictation never inserts German original early");
        awaitPhase("idle");check(text("fixture-first").equals("Before "+ENGLISH),"translated final output inserted exactly once");
        }finally{progressiveProbe=false;translatedMode=false;fidelityRaw="";fidelityFinal="";messengerDelay=0;getTargetContext().getSharedPreferences("settings",0).edit().putString("dictation_output_language","Deutsch").commit();command("restore-clipboard");}
    }
    void deliveryEditors()throws Exception{
        record("normal",true);
        command("unreadable");
        try{record("normal",true);shot("unreadable-editor-inserted");}
        finally{command("readable");}
        main(()->getTargetContext().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("fixture","Keep my clipboard")));
        record("other",true);
        check("Keep my clipboard".equals(clipboardText()),"existing clipboard survives failed direct insertion");
        Thread.sleep(1800);shot("retained-in-keyboard");
        tap("Vorbereiteten Text einfügen");Thread.sleep(800);
        check(text("fixture-second").equals(TRANSCRIPT+"Other "),"explicit retry uses newly focused field exactly once");
        check(!(Boolean)field(app,"insertArmed")&&notification(2)==null,"successful explicit insertion clears pending action and notification");
        check("Keep my clipboard".equals(clipboardText()),"explicit retry needs no clipboard");
        Thread.sleep(500);check(text("fixture-second").equals(TRANSCRIPT+"Other "),"no duplicate after retry");
        shot("retained-inserted");
        command("unreadable");
        try{
            record("cursor",false);
            check(text("fixture-first").equals(TRANSCRIPT+"Before "),"automatic insertion without surrounding text uses current cursor");
        }finally{command("readable");}
        record("edit",true);
        record("equal",true);
        command("reset");waitEditor();
        // Change the editor's reported context between capture and dispatch of the explicit action.
        main(()->call(app,"armInsertion",new Class<?>[]{String.class},"Retry text."));
        command("alter-verify");tap("Vorbereiteten Text einfügen");Thread.sleep(800);
        check(text("fixture-first").equals("Before "),"changed context rejects explicit insertion");
        check((Boolean)field(app,"insertArmed")&&"Retry text.".equals(field(app,"armedText")),"rejected explicit insert remains available without losing text");
        tap("Vorbereiteten Text einfügen");Thread.sleep(800);
        check(text("fixture-first").equals("Before Retry text."),"next explicit retry succeeds with retained text");
        Activity copyHome=home();homeAction(copyHome,"copy_text","Ergebnis kopieren");
        check(TRANSCRIPT.equals(clipboardText()),"explicit copy keeps actual text, never literal asterisks");
        main(()->check(getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClipDescription().getExtras().getBoolean("android.content.extra.IS_SENSITIVE"),"explicitly copied dictation retains privacy metadata"));
        main(()->copyHome.finish());returnEditor();
        // Password input remains protected, including the pending insertion action.
        main(()->call(app,"armInsertion",new Class<?>[]{String.class},"Must not enter password"));
        shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --ei type 129 --es text secret");Thread.sleep(800);
        main(()->{call(ime(),"dictate",new Class<?>[]{boolean.class},true);check((Boolean)field(app,"insertArmed"),"password editor cannot consume pending dictation");});
        shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --ei type 131073 --es text Before");Thread.sleep(800);command("reset");waitEditor();
    }
    String clipboardText(){final String[] text={""};main(()->{ClipData c=getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClip();text[0]=c==null?"":c.getItemAt(0).coerceToText(getTargetContext()).toString();});return text[0];}
    void formatFallbacks()throws Exception{
        main(()->getTargetContext().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("fixture","Keep my clipboard")));
        try{
            for(String failure:new String[]{"http","malformed","timeout"}){
                formatFailure=failure;command("reset");waitEditor();
                getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",true).commit();
                tap("Diktieren");awaitPhase("recording");Thread.sleep(1200);
                tap("Diktat beenden");awaitPhase("idle");Thread.sleep(500);
                shot("format-fallback-"+failure);
                check(text("fixture-first").equals("Before "+TRANSCRIPT),"format "+failure+": original inserted without manual action");
                check(TRANSCRIPT.equals(field(app,"original"))&&TRANSCRIPT.equals(field(app,"result")),"format "+failure+": original preserved");
                check(String.valueOf(field(app,"message")).contains("Original verwendet"),"format "+failure+": fallback explained");
                check(notification(2)==null&&!(Boolean)field(app,"insertArmed"),"format "+failure+": no copy notice or pending insertion");
                check("Keep my clipboard".equals(clipboardText()),"format "+failure+": clipboard unchanged");
                Thread.sleep(400);check(text("fixture-first").equals("Before "+TRANSCRIPT),"format "+failure+": no duplicate insertion");
            }
            formatFailure="http";
            record("other",true);record("cursor",true);record("edit",true);
            record("cancel",true);
            // Explicit retry from the app is a preview, not permission to write to an old editor.
            // Exercise public UI and actual recovery audio, not an optimizer-sensitive private method.
            navigationInterrupt("back");
            Activity previewHome=home();homeAction(previewHome,"recovery_retry","Erneut übertragen");awaitPhase("idle");Thread.sleep(500);
            check((Boolean)field(app,"previewOnly")&&TRANSCRIPT.equals(field(app,"result")),"app recovery remains preview even with original fallback");
            check(notification(2)!=null&&notification(2).extras.getCharSequence(Notification.EXTRA_TEXT,"").toString().contains("Text erhalten"),"app preview is explicitly retained");
            check("Keep my clipboard".equals(clipboardText()),"app preview does not overwrite clipboard");
            shot("format-fallback-app-preview");main(()->previewHome.finish());returnEditor();
        }finally{formatFailure="";}
        record("normal",true);
    }
    void omittedWords()throws Exception{
        command("reset");waitEditor();
        getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",true).commit();
        omissionProbe=true;int before=requests.get();
        try{
            tap("Diktieren");awaitPhase("recording");Thread.sleep(1200);
            tap("Diktat beenden");awaitPhase("idle");Thread.sleep(500);
            check(requests.get()-before==2,"word retention uses existing two stages without extra model calls");
            check(text("fixture-first").equals("Before Bitte Brot und Milch kaufen."),"formatter omission replaced by complete original directly in editor");
            check("Bitte Brot und Milch kaufen.".equals(field(app,"original")),"full raw words retained after formatter omission");
            check("Bitte Brot und Milch kaufen.".equals(field(app,"result")),"safe fallback contains omitted word and conjunction");
            check(String.valueOf(field(app,"message")).contains("Original verwendet"),"rejected shortening is reported instead of claimed corrected");
            shot("word-loss-original-inserted");
        }finally{omissionProbe=false;}
        record("normal",true);
    }
    void wordFidelity()throws Exception{
        String[][] cases={
            {"ist eingelöst","Ist eingeschissen."},
            {"Der Gutschein ist eingelöst.","Der Gutschein ist eingeschissen."},
            {"verkeimte, versiffte Maschine","Verkeimte Maschine."},
            {"Das ist eine verkeimte, versiffte Maschine.","Das ist eine verkeimte Maschine."}
        };
        try{
            for(int i=0;i<cases.length;i++){
                command("reset");waitEditor();
                getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",true).commit();
                fidelityRaw=cases[i][0];fidelityFinal=cases[i][1];int before=requests.get();
                tap("Diktieren");awaitPhase("recording");Thread.sleep(1200);
                tap("Diktat beenden");awaitPhase("idle");Thread.sleep(500);
                check(requests.get()-before==2,"fidelity check adds no provider calls case="+i);
                check(text("fixture-first").equals("Before "+fidelityRaw),"original enters real editor instead of unsafe rewrite case="+i);
                check(fidelityRaw.equals(field(app,"original")),"complete raw transcript retained case="+i);
                check(fidelityRaw.equals(field(app,"result")),"safe result preserves original words case="+i);
                String notice=String.valueOf(field(app,"message"));
                check(notice.contains("Original verwendet"),"word change rejection retains an explanation case="+i);
                check(notification(2)==null,"inserted original does not request manual copying case="+i);
                check(!(Boolean)field(app,"insertArmed"),"inserted original is not armed a second time case="+i);
                Thread.sleep(400);check(text("fixture-first").equals("Before "+fidelityRaw),"original inserted exactly once case="+i);
                shot("fidelity-"+i);
            }
        }finally{fidelityRaw="";fidelityFinal="";}
        record("normal",true);
        check(node("Hinweis anzeigen")==null,"normal dictation clears previous fidelity warning");
    }
    Activity home()throws Exception{
        if(activeHome!=null&&!activeHome.isFinishing()&&!activeHome.isDestroyed())return activeHome;
        java.util.concurrent.atomic.AtomicReference<Activity> resumed=new java.util.concurrent.atomic.AtomicReference<>();
        Application application=(Application)getTargetContext().getApplicationContext();
        Application.ActivityLifecycleCallbacks callbacks=new Application.ActivityLifecycleCallbacks(){
            public void onActivityResumed(Activity a){if(a.getClass().getName().equals("de.sascha.voice.MainActivity"))resumed.set(a);}
            public void onActivityCreated(Activity a,Bundle b){}public void onActivityStarted(Activity a){}public void onActivityPaused(Activity a){}
            public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}public void onActivityDestroyed(Activity a){}
        };
        application.registerActivityLifecycleCallbacks(callbacks);
        try{
            main(()->getTargetContext().startActivity(new Intent().setClassName(getTargetContext(),"de.sascha.voice.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            long until=SystemClock.uptimeMillis()+10000;while(resumed.get()==null&&SystemClock.uptimeMillis()<until)Thread.sleep(50);
            if(resumed.get()==null)throw new AssertionError("Main activity did not resume");activeHome=resumed.get();Thread.sleep(800);return activeHome;
        }finally{application.unregisterActivityLifecycleCallbacks(callbacks);}
    }
    void homeAction(Activity a,String id,String label)throws Exception{
        // Saved recordings are offered under history only (0.20.35): go there the way the app's own links do.
        if(id.startsWith("recovery_")){main(()->a.startActivity(new Intent(a,a.getClass()).putExtra("sparky_page","history").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)));Thread.sleep(900);
            main(()->check(a.findViewById(getTargetContext().getResources().getIdentifier("history_list","id",getTargetContext().getPackageName()))!=null,"saved recording is reached on the history page"));}
        main(()->{if(id.startsWith("recovery_")){android.view.View toggle=a.findViewById(getTargetContext().getResources().getIdentifier("recovery_toggle","id",getTargetContext().getPackageName()));android.view.View target=a.findViewById(getTargetContext().getResources().getIdentifier(id,"id",getTargetContext().getPackageName()));if(toggle!=null&&target!=null&&!target.isShown())toggle.performClick();}android.view.View v=a.findViewById(getTargetContext().getResources().getIdentifier(id,"id",getTargetContext().getPackageName()));check(v!=null&&v.isEnabled(),"recovery action enabled");v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true);});Thread.sleep(400);tap(label);Thread.sleep(300);}
    void clearFixtureRecovery()throws Exception{if(!(Boolean)call(app,"canRetryRecovery",new Class<?>[]{}))return;Activity h=home();homeAction(h,"recovery_discard","Aufnahme verwerfen");tap("Verwerfen");Thread.sleep(500);main(()->h.finish());}
    void shot(String name)throws Exception{File dir=getTargetContext().getExternalFilesDir("dictation-tests");dir.mkdirs();android.graphics.Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    void chooseLanguage(String from,String to)throws Exception{tap("Ausgabesprache: "+from);Thread.sleep(500);tap(to);Thread.sleep(500);check(node("Ausgabesprache: "+to)!=null,"selected output language visible");check(to.equals(getTargetContext().getSharedPreferences("settings",0).getString("dictation_output_language","")),"output language persisted");}
    void translatedRecording(String change,boolean clean,String expected)throws Exception{
        translatedMode=true;command("reset");waitEditor();getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",clean).commit();
        int before=requests.get();tap("Diktieren");awaitPhase("recording");Thread.sleep(1200);
        if("other".equals(change))command("other");
        tap("Diktat beenden");awaitPhase("idle");Thread.sleep(600);
        check(requests.get()-before==2,"ASR plus translated output, no manual selection request");
        if(failTranslation){check(text("fixture-first").equals("Before "),"translation failure leaves editor unchanged");check(MIXED.equals(field(app,"original")),"raw title survives failed translation");check((Boolean)call(app,"canRetryRecovery",new Class<?>[]{}),"failed translation keeps recovery audio");checkNotificationIcon(notification(2),"failed translation keeps actionable error notification");return;}
        if("other".equals(change)){
            check(!text("fixture-first").contains(expected)&&!text("fixture-second").contains(expected),"translated result never enters changed editor");
            final String[] clip={""};main(()->{ClipData c=getTargetContext().getSystemService(ClipboardManager.class).getPrimaryClip();clip[0]=c==null?"":c.getItemAt(0).coerceToText(getTargetContext()).toString();});check(!expected.equals(clip[0]),"translated fallback does not overwrite clipboard");check(expected.equals(field(app,"armedText")),"translated result retained for direct explicit insertion");
        }else {check(text("fixture-first").equals("Before "+expected),"translated dictation inserted at cursor without marking");Thread.sleep(400);check(text("fixture-first").equals("Before "+expected),"translated text inserted once");shot(clean?"english-direct":"french-direct");}
        check(translationBody.contains(MIXED),"full song-title transcript reaches text model");
        check(speechBody.contains("name=\"languages[]\"\r\n\r\nde")&&speechBody.contains("name=\"languages[]\"\r\n\r\nen"),"real audio upload uses bilingual hints");
    }
    java.util.List<String> savedRecordings()throws Exception{
        File journal=new File(getTargetContext().getNoBackupFilesDir(),"recovery.ref");
        String text=journal.exists()?new String(java.nio.file.Files.readAllBytes(journal.toPath()),StandardCharsets.UTF_8):"";
        java.util.List<String> names=new ArrayList<>();java.util.regex.Matcher m=java.util.regex.Pattern.compile("recording-[A-Za-z0-9_-]+\\.m4a").matcher(text);
        while(m.find())names.add(m.group());return names;
    }
    byte[] savedAudio(String name)throws Exception{return java.nio.file.Files.readAllBytes(new File(getTargetContext().getCacheDir(),name).toPath());}
    void returnEditor()throws Exception{shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(700);command("reset");waitEditor();}
    void navigationInterrupt(String navigation)throws Exception{
        command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(1200);
        int before=requests.get();shell("input keyevent "+("back".equals(navigation)?"4":"3"));Thread.sleep(500);
        // Real Android microphone revocation/silencing reproduces a retained interruption.
        try{shell("cmd sensor_privacy enable 0 microphone");awaitPhase("idle");}
        finally{shell("cmd sensor_privacy disable 0 microphone");}
        check(requests.get()==before,"navigation and microphone interruption never auto-upload");
        check(!savedRecordings().isEmpty(),"interrupted audio retained after "+navigation);
        check(notification(1)==null,"interruption releases foreground recording notification");
        returnEditor();
    }
    void baselineRecovery()throws Exception{
        navigationInterrupt("back");tap("Diktieren");Thread.sleep(1200);
        check("idle".equals(phase()),"baseline cannot begin a new recording after retained interruption");
        check(String.valueOf(field(app,"message")).contains("Erst ausdrücklich"),"baseline exposes manual retry or discard requirement");shot("baseline-blocked");
    }
    void lifecycleRecovery()throws Exception{
        navigationInterrupt("back");String first=savedRecordings().get(0);byte[] firstAudio=savedAudio(first);
        record("normal",false);
        check(savedRecordings().contains(first)&&Arrays.equals(firstAudio,savedAudio(first)),"new dictation after Back succeeds without deleting old audio");
        chooseLanguage("Deutsch","Englisch");navigationInterrupt("home");String second=savedRecordings().get(0);byte[] secondAudio=savedAudio(second);
        check(savedRecordings().size()==2&&!first.equals(second),"multiple interrupted recordings retained independently");
        chooseLanguage("Englisch","Französisch");record("normal",false);
        check(savedRecordings().size()==2&&Arrays.equals(firstAudio,savedAudio(first))&&Arrays.equals(secondAudio,savedAudio(second)),"new dictation after Home preserves both previous recordings");
        tap("Diktieren");awaitPhase("recording");Thread.sleep(900);int before=requests.get();Activity h=home();
        homeAction(h,"abort_discard","Abbrechen und verwerfen");tap("Verwerfen");awaitPhase("idle");Thread.sleep(500);
        check(requests.get()==before,"explicit active discard sends no audio");
        check(savedRecordings().size()==2&&Arrays.equals(firstAudio,savedAudio(first))&&Arrays.equals(secondAudio,savedAudio(second)),"discard of current recording preserves older interrupted audio");
        translatedMode=true;homeAction(h,"recovery_retry","Erneut übertragen");awaitPhase("idle");Thread.sleep(500);
        check(ENGLISH.equals(field(app,"result")),"older English recording retains language despite newer French recording");
        check(savedRecordings().size()==1&&savedRecordings().contains(first),"retry disposes only selected recording");
        homeAction(h,"recovery_retry","Erneut übertragen");awaitPhase("idle");Thread.sleep(500);
        check(MIXED.equals(field(app,"result")),"oldest German recording retains original language");
        check(savedRecordings().isEmpty(),"all successful retries leave no retained recording");
        main(()->h.finish());returnEditor();chooseLanguage("Französisch","Deutsch");translatedMode=false;record("normal",false);
    }
    android.graphics.Rect bounds(String label)throws Exception{long until=SystemClock.uptimeMillis()+8000;while(SystemClock.uptimeMillis()<until){AccessibilityNodeInfo n=node(label);if(n!=null){android.graphics.Rect r=new android.graphics.Rect();n.getBoundsInScreen(r);return r;}Thread.sleep(100);}throw new AssertionError("Missing "+label);}
    void overhaulDictation()throws Exception{
        record("normal",true);record("cancel",true);
        command("reset");waitEditor();
        fidelityRaw="Das Auto ist blau, ach nee, das Auto ist rot.";
        fidelityFinal="Das Auto ist rot.";messengerDelay=1500;
        int before=requests.get();
        tap("Diktieren");awaitPhase("recording");Thread.sleep(1000);shot("overhaul-recording");
        tap("Diktat beenden");Thread.sleep(400);
        check(text("fixture-first").equals("Before "),"no raw text appears while formatting is pending");
        awaitPhase("idle");Thread.sleep(400);
        check(text("fixture-first").equals("Before Das Auto ist rot."),"spoken self correction inserted once into the actual editor");
        check(requests.get()-before==2,"one file recognition and one formatting call");
        shot("overhaul-dictation-result");
        messengerDelay=0;formatFailure="http";
        command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(900);tap("Diktat beenden");awaitPhase("idle");Thread.sleep(400);
        check(text("fixture-first").equals("Before "),"formatting failure leaves the target editor unchanged");
        check((Boolean)call(app,"canRetryRecovery",new Class<?>[]{}),"formatting failure keeps audio for explicit retry");
        formatFailure="";fidelityRaw="";fidelityFinal="";
        clearFixtureRecovery();
    }
    void compactKeyboard()throws Exception{
        command("reset");waitEditor();
        android.graphics.Rect row=bounds("Vokio Bedienzeile");float density=getTargetContext().getResources().getDisplayMetrics().density;
        check(row.height()<=Math.ceil(49*density),"single voice/tools row at most49dp");
        check(node("Vokio · Deutsch diktieren")==null,"no second persistent voice description row");
        shot("compact-idle");
        android.graphics.Rect before=bounds("fixture-first");
        getTargetContext().getSharedPreferences("vokio_toolbar",0).edit().putString("actions","clipboard,emoji,snippets,undo,tools").commit();Thread.sleep(400);
        check(node("Zwischenablage")!=null&&node("Emojis")!=null&&node("Textbausteine")!=null&&node("Rückgängig")!=null&&node("Kurzbefehle anordnen")!=null,"chosen shortcuts sit directly in the microphone row");
        tap("Alle Werkzeuge");Thread.sleep(350);check(node("Schreibwerkzeuge")!=null&&node("Einfügen")!=null&&node("Ausschneiden")!=null,"complete tool overview reachable as an optional shortcut");
        android.graphics.Rect opened=bounds("fixture-first");check(Math.abs(before.bottom-opened.bottom)<=Math.ceil(4*density),"tools replace keys without taking extra editor height");shot("compact-tools");
        tap("Alles wählen");Thread.sleep(200);tap("Kopieren");Thread.sleep(200);tap("Rechts");tap("Einfügen");Thread.sleep(500);
        check(text("fixture-first").equals("Before Before "),"select/copy/cursor/paste affect the actual editor");
        tap("Rückgängig");Thread.sleep(300);check(text("fixture-first").equals("Before "),"undo restores editor before paste");
        tap("Wiederholen");Thread.sleep(300);check(text("fixture-first").equals("Before Before "),"redo reapplies paste");
        Object snippetVault=field(app,"vault");String savedSnippets=String.valueOf(call(snippetVault,"get",new Class<?>[]{String.class},"text_shortcuts"));
        try{
            String snippets="{\"version\":1,\"enabled\":true,\"entries\":[{\"id\":\"fixture-shortcut\",\"trigger\":\"#1\",\"text\":\"mail@example.test\"}]}";
            call(snippetVault,"put",new Class<?>[]{String.class,String.class},"text_shortcuts",snippets);
            tap("Textbausteine");Thread.sleep(600);check(node("Textkürzel verwalten")!=null,"snippet management reachable from keyboard");shot("compact-snippets");
            tap("#1");Thread.sleep(500);check(text("fixture-first").equals("Before Before mail@example.test"),"saved snippet inserts exact text directly from keyboard");
            tap("Alle Werkzeuge");Thread.sleep(200);
        }finally{call(snippetVault,"put",new Class<?>[]{String.class,String.class},"text_shortcuts",savedSnippets);}
        tap("Zur Tastatur");Thread.sleep(300);check(node("Diktieren")!=null,"return from tools to microphone and keys");
        chooseLanguage("Deutsch","Englisch");translatedRecording("normal",true,ENGLISH);chooseLanguage("Englisch","Deutsch");translatedMode=false;
        command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(900);shot("compact-recording");
        check(bounds("Vokio Bedienzeile").height()<=Math.ceil(49*density),"recording retains single-row height");tap("Diktat abbrechen");awaitPhase("idle");
        shell("settings put system accelerometer_rotation 0");shell("settings put system user_rotation 1");Thread.sleep(1300);command("reset");waitEditor();shot("compact-landscape");
        tap("Alle Werkzeuge");Thread.sleep(300);shot("compact-landscape-tools");tap("Zur Tastatur");
        shell("settings put system user_rotation 0");Thread.sleep(1000);
    }
    void startupLatency()throws Exception{
        for(int round=0;round<3;round++){
            command("reset");waitEditor();command("slow-read");
            final Object storageVault=field(app,"vault");
            if(storageOnly&&!latencyBaseline&&round==1){Field cached=storageVault.getClass().getDeclaredField("cachedProviders");cached.setAccessible(true);cached.set(storageVault,null);}
            java.util.concurrent.CountDownLatch locked=new java.util.concurrent.CountDownLatch(storageOnly?1:0);
            if(storageOnly){Thread holder=new Thread(()->{synchronized(storageVault){locked.countDown();try{Thread.sleep(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}}},"Fixture-SlowVault");holder.start();locked.await();}
            long[] timing=new long[2];java.util.concurrent.atomic.AtomicLong heartbeat=new java.util.concurrent.atomic.AtomicLong(-1);
            main(()->{timing[0]=SystemClock.elapsedRealtime();imeClass.getMethod("toggleDictation").invoke(null);timing[1]=SystemClock.elapsedRealtime()-timing[0];new Handler(Looper.getMainLooper()).postDelayed(()->heartbeat.set(SystemClock.elapsedRealtime()-timing[0]),150);});
            awaitPhase("recording");long ready=SystemClock.elapsedRealtime()-timing[0];
            while(heartbeat.get()<0&&SystemClock.elapsedRealtime()-timing[0]<5000)Thread.sleep(20);
            Bundle metric=new Bundle();metric.putString("startup_timing","round="+round+",handler_ms="+timing[1]+",ready_ms="+ready+",heartbeat_ms="+heartbeat.get()+",editor_delay_ms=1500");sendStatus(1,metric);
            check(latencyBaseline?ready>=1400:heartbeat.get()>=150&&heartbeat.get()<500,"UI heartbeat "+(latencyBaseline?"baseline editor delay reproduced":"independent of slow editor")+" round="+round);
            if(!latencyBaseline)check(ready<(round==0?3000:1000),"microphone readiness within cold/warm budget round="+round);
            if(storageOnly&&round==1)check(currentAudioName().endsWith(".m4a"),"cold configuration preserves compressed recording when background transfer is disabled");
            if(!latencyBaseline)check(timing[1]<350,"dictation gesture does not block UI round="+round);
            if(round==0)shot("recording-start");
            if(!latencyBaseline&&round==1){
                long cancelAt=SystemClock.elapsedRealtime();main(()->call(app,"command",new Class<?>[]{String.class},"CANCEL"));awaitPhase("idle");
                check(SystemClock.elapsedRealtime()-cancelAt<750,"cancel remains responsive while editor snapshot is pending");
                Thread.sleep(1800);
            }else{Thread.sleep(1800);tap("Diktat abbrechen");awaitPhase("idle");}
            check(requests.get()==0,"cancelled latency probe sends no audio");
        }
    }
    void streamingLatency()throws Exception{
        streamProbe=true;
        for(int round=0;round<3;round++){
            command("reset");waitEditor();getTargetContext().getSharedPreferences("settings",0).edit().putBoolean("cleanup",true).commit();
            tap("Diktieren");awaitPhase("recording");Thread.sleep(1100);long started=SystemClock.uptimeMillis();tap("Diktat beenden");
            long inserted=-1;boolean sawFormatting=false,unchanged=true,noPreview=true;long until=started+20000;
            while(SystemClock.uptimeMillis()<until){
                String value=text("fixture-first");
                if(value.equals("Before "+TRANSCRIPT)){inserted=SystemClock.uptimeMillis()-started;break;}
                unchanged &= value.equals("Before ");
                noPreview &= node("Diktatvorschau")==null;
                if(!sawFormatting&&String.valueOf(field(app,"message")).contains("formatiert")){
                    sawFormatting=true;if(round==0)shot("processing-final-only");
                }
                Thread.sleep(50);
            }
            check(inserted>=0,"Corrected final text reached editor round="+round);
            check(unchanged,"Neither partial nor raw transcript entered editor round="+round);
            check(noPreview,"No transient transcript preview round="+round);
            check(sawFormatting,"Correction stage ran before insertion round="+round);
            awaitPhase("idle");Thread.sleep(200);
            check(text("fixture-first").equals("Before "+TRANSCRIPT),"Final result inserted exactly once round="+round);
            if(round==0)shot("corrected-final");
            Bundle metric=new Bundle();metric.putString("stream_timing","round="+round+",stop_to_final_editor_ms="+inserted+",provider_simulated=true");sendStatus(1,metric);
        }
        command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(1100);tap("Diktat beenden");awaitPhase("processing");Thread.sleep(500);
        check(node("Diktatvorschau")==null,"No preview while partial transcript arrives");int calls=requests.get();tap("Diktat abbrechen");awaitPhase("idle");Thread.sleep(3500);
        check(text("fixture-first").equals("Before "),"Cancel during transcript stream writes nothing");check(requests.get()==calls,"Cancelled stream never starts formatting");
        streamBreak=true;command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(1100);tap("Diktat beenden");awaitPhase("idle");
        check(text("fixture-first").equals("Before "),"Truncated stream writes nothing");check(node("Diktatvorschau")==null,"Truncated stream leaves no preview");check((Boolean)call(app,"canRetryRecovery",new Class<?>[]{}),"Truncated stream retains recording for explicit retry");streamBreak=false;
        shot("stream-final");streamProbe=false;
    }
    static volatile boolean backgroundProbe,socketFail;
    static volatile FakeSocket lastSocket;
    static final class FakeSocket implements InvocationHandler {
        final Object session;volatile boolean cancelled;volatile int commits;final ByteArrayOutputStream audio=new ByteArrayOutputStream();
        FakeSocket(Object session){this.session=session;}
        void event(String value)throws Exception{Method m=session.getClass().getDeclaredMethod("event",String.class);m.setAccessible(true);m.invoke(session,value);}
        void later(long delay,Action action){new Thread(()->{try{Thread.sleep(delay);if(!cancelled)action.run();}catch(Exception e){throw new RuntimeException(e);}},"Fixture-Socket").start();}
        public Object invoke(Object proxy,Method method,Object[] args)throws Exception{
            if(method.getName().equals("cancel")){cancelled=true;return null;}
            String message=(String)args[0];if(cancelled)return false;
            if(message.contains("\"type\":\"session.update\""))later(1500,()->event(socketFail?"{\"type\":\"error\"}":message.replace("session.update","session.updated")));
            else if(message.contains("input_audio_buffer.append")){String encoded=message.substring(message.indexOf("\"audio\":\"")+9,message.length()-2);synchronized(audio){audio.write(java.util.Base64.getDecoder().decode(encoded));}}
            else if(message.contains("input_audio_buffer.commit")){
                commits++;event("{\"type\":\"input_audio_buffer.committed\",\"item_id\":\"fixture\"}");
                event("{\"type\":\"conversation.item.input_audio_transcription.delta\",\"item_id\":\"fixture\",\"delta\":\"WRONG PARTIAL\"}");
                later(500,()->event("{\"type\":\"conversation.item.input_audio_transcription.completed\",\"item_id\":\"fixture\",\"content_index\":0,\"transcript\":\"Das ist ein test.\"}"));
            }
            return true;
        }
    }
    void installSocketFixture()throws Exception{
        ClassLoader loader=app.getClass().getClassLoader();Class<?> transport=Class.forName("de.sascha.voice.RealtimeTransport",true,loader),factory=Class.forName("de.sascha.voice.RealtimeTransport$Factory",true,loader),wire=Class.forName("de.sascha.voice.RealtimeSession$Wire",true,loader);
        Field f=transport.getDeclaredField("factory");f.setAccessible(true);f.set(null,java.lang.reflect.Proxy.newProxyInstance(loader,new Class<?>[]{factory},(proxy,method,args)->{
            if(!backgroundProbe)throw new AssertionError("Unexpected real-time connection in batch regression");
            FakeSocket socket=new FakeSocket(args[0]);lastSocket=socket;
            Method attach=args[0].getClass().getDeclaredMethod("attach",wire);attach.setAccessible(true);attach.invoke(args[0],java.lang.reflect.Proxy.newProxyInstance(loader,new Class<?>[]{wire},socket));
            Method open=args[0].getClass().getDeclaredMethod("opened");open.setAccessible(true);open.invoke(args[0]);return null;
        }));
    }
    void backgroundTransfer()throws Exception{
        backgroundProbe=true;long oldTotal=0,newTotal=0;
        SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);
        for(int round=0;round<3;round++)for(boolean background:new boolean[]{false,true}){
            prefs.edit().putBoolean("background_audio",background).putBoolean("cleanup",true).commit();command("reset");waitEditor();int before=requests.get();
            tap("Diktieren");awaitPhase("recording");Thread.sleep(2100);
            if(background){check(lastSocket.audio.size()>0&&lastSocket.commits==0,"PCM uploaded before Stop without recognition commit");check(requests.get()==before,"no text correction before Stop");check(text("fixture-first").equals("Before "),"recording leaves target unchanged");}
            // Invoke the same STOP action on main to avoid measuring Accessibility button search.
            long start=SystemClock.elapsedRealtime();main(()->call(app,"command",new Class<?>[]{String.class},"STOP"));
            long until=start+15000;boolean finalText=false;
            while(SystemClock.elapsedRealtime()<until){String value=text("fixture-first");if(value.equals("Before "+TRANSCRIPT)){finalText=true;break;}check(value.equals("Before "),"no raw/partial insertion while processing");Thread.sleep(50);}
            long elapsed=SystemClock.elapsedRealtime()-start;check(finalText,"completed corrected text inserted");awaitPhase("idle");
            if(background){newTotal+=elapsed;check(lastSocket.commits==1&&lastSocket.cancelled,"exactly one commit and transport closed");check(requests.get()-before==1,"only text HTTP call after background audio");}else oldTotal+=elapsed;
            Bundle timing=new Bundle();timing.putString("background_timing","round="+round+",background="+background+",stop_to_final_ms="+elapsed);sendStatus(1,timing);
            Thread.sleep(150);check(text("fixture-first").equals("Before "+TRANSCRIPT),"final output stays single");
        }
        check(oldTotal-newTotal>1500,"paired controlled post-stop time reduced by over 500ms on average");shot("background-final");
        command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(2200);shot("background-recording");FakeSocket cancelled=lastSocket;int calls=requests.get();tap("Diktat abbrechen");awaitPhase("idle");Thread.sleep(600);
        check(cancelled.cancelled&&cancelled.commits==0&&requests.get()==calls,"cancel stops uploaded stream without commit or text call");check(text("fixture-first").equals("Before "),"cancel leaves editor untouched");
        // A failed connection preserves a lossless local file for explicit batch retry.
        socketFail=true;command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(2300);check(notification(1).extras.getCharSequence(Notification.EXTRA_TEXT,"").toString().contains("Verbindung fehlgeschlagen"),"notification reports failed upload while local capture continues");tap("Diktat beenden");awaitPhase("idle");
        check(lastSocket.cancelled&&lastSocket.commits==0&&requests.get()==calls,"connection failure never auto-retries");check(text("fixture-first").equals("Before "),"failed connection does not insert");
        File wav=(File)field(app,"recoveryAudio");byte[] bytes=java.nio.file.Files.readAllBytes(wav.toPath());java.nio.ByteBuffer header=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        check(wav.getName().endsWith(".wav")&&header.getInt(24)==24000&&header.getInt(40)==bytes.length-44&&bytes.length>48044,"real AudioRecord recovery WAV header and duration valid");
        File proof=new File(getTargetContext().getExternalFilesDir("dictation-tests"),"captured.wav");java.nio.file.Files.write(proof.toPath(),bytes);
        socketFail=false;Activity h=home();homeAction(h,"recovery_retry","Erneut übertragen");awaitPhase("idle");
        check(TRANSCRIPT.equals(field(app,"result"))&&speechBody.contains("filename=\"aufnahme.wav\"")&&speechBody.contains("audio/wav"),"explicit WAV batch retry produces corrected result with matching MIME");
        main(()->h.finish());returnEditor();record("normal",true);check(lastSocket.commits==1,"next background recording usable after failure");
        for(String navigation:new String[]{"back","home"}){
            command("reset");waitEditor();tap("Diktieren");awaitPhase("recording");Thread.sleep(2000);FakeSocket interrupted=lastSocket;int before=requests.get();shell("input keyevent "+(navigation.equals("back")?"4":"3"));
            try{shell("cmd sensor_privacy enable 0 microphone");awaitPhase("idle");}finally{shell("cmd sensor_privacy disable 0 microphone");}
            check(interrupted.cancelled&&interrupted.commits==0&&requests.get()==before,"navigation/mic interruption closes stream without finalizing "+navigation);
            check((Boolean)call(app,"canRetryRecovery",new Class<?>[]{}),"interruption retains local WAV "+navigation);clearFixtureRecovery();returnEditor();
        }
        record("other",true); // Existing editor ownership check, now through the new PCM route.
    }
    String currentAudioName(){File newest=null;File[] files=getTargetContext().getCacheDir().listFiles();if(files!=null)for(File f:files)if(f.getName().startsWith("recording-")&&(newest==null||f.lastModified()>newest.lastModified()))newest=f;return newest==null?"":newest.getName();}
    public void onCreate(Bundle args){super.onCreate(args);overhaulOnly="true".equals(args.getString("overhaul"));notificationsOnly="true".equals(args.getString("notifications"));progressiveOnly="true".equals(args.getString("progressive"));messengerOnly="true".equals(args.getString("messenger"));messengerBaseline="true".equals(args.getString("messengerBaseline"));fallbackOnly="true".equals(args.getString("fallback"));fidelityOnly="true".equals(args.getString("fidelity"));deliveryOnly="true".equals(args.getString("delivery"));storageOnly="true".equals(args.getString("storage"));compactOnly="true".equals(args.getString("compact"));backgroundOnly=args!=null&&"true".equals(args.getString("background"));streamOnly=args!=null&&"true".equals(args.getString("stream"));streamBaseline=args!=null&&"true".equals(args.getString("streamBaseline"));latencyOnly=args!=null&&"true".equals(args.getString("latency"));latencyBaseline=args!=null&&"true".equals(args.getString("latencyBaseline"));baseline=args!=null&&"true".equals(args.getString("baseline"));start();}
    public void onStart(){Bundle result=new Bundle();if(notificationsOnly)result.putString("suite","notifications");Map<String,?> saved=null;Object vault=null;boolean seeded=false;
        try{
            URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)?new URLStreamHandler(){protected URLConnection openConnection(URL url){return new Fake(url);}}:null);
            AccessibilityServiceInfoCompat.configure(getUiAutomation());
            app=getTargetContext().getApplicationContext();imeClass=Class.forName("de.sascha.voice.SparkyInputMethodService",true,app.getClass().getClassLoader());
            final Object[] v={null};main(()->v[0]=field(app,"vault"));vault=v[0];
            if((Boolean)call(vault,"hasProviderConfig",new Class<?>[]{})){
                String stale=String.valueOf(call(vault,"get",new Class<?>[]{String.class},"providers"));
                if(stale.contains("synthetic-no-network")){call(vault,"removeKey",new Class<?>[]{});check(true,"removed synthetic provider left by timed-out instrumentation");}
            }
            check(!(Boolean)call(vault,"hasProviderConfig",new Class<?>[]{}),"isolated emulator has no provider credentials");
            SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);saved=prefs.getAll();
            final Object targetVault=vault;
            String endpoint="{\"provider\":\"OPENAI\",\"key\":\"synthetic-no-network\",\"base\":\"\",\"model\":\"gpt-transcribe\"}";
            final String config="{\"version\":1,\"speech\":"+endpoint+",\"format\":"+endpoint.replace("gpt-transcribe","gpt-4.1-mini")+"}";
            main(()->call(targetVault,"put",new Class<?>[]{String.class,String.class},"providers",config));seeded=true;
            installSocketFixture();
            prefs.edit().putBoolean("background_audio",false).putBoolean("setup_complete",true).putBoolean("cloud_consent",true).putString("setup_input_mode","keyboard").putString("dictation_output_language","Deutsch").commit();
            for(int remaining=0;remaining<8&&(Boolean)call(app,"canRetryRecovery",new Class<?>[]{});remaining++)clearFixtureRecovery();
            // Starting instrumentation restarts the target process. Explicitly rebind the isolated test IME before testing; never do this in production.
            shell("ime disable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(2000);waitEditor();
            if(overhaulOnly){overhaulDictation();}else if(notificationsOnly){progressiveCases();completionNoticeCases();}else if(progressiveOnly){progressiveCases();callbackOrderCases();}else if(messengerOnly){messengerCases();}else if(fallbackOnly){formatFallbacks();omittedWords();wordFidelity();deliveryEditors();}else if(fidelityOnly){wordFidelity();}else if(deliveryOnly){deliveryEditors();}else if(compactOnly){compactKeyboard();}else if(storageOnly){startupLatency();}else if(backgroundOnly){backgroundTransfer();}else if(streamOnly){streamingLatency();}else if(latencyOnly){startupLatency();}else if(baseline){baselineRecovery();}else{
            main(()->call(targetVault,"put",new Class<?>[]{String.class,String.class},"providers",config.replace("gpt-transcribe","gpt-6-astra")));
            int blockedRequests=requests.get();tap("Diktieren");Thread.sleep(600);
            check("idle".equals(phase())&&notification(1)==null,"saved text model cannot start audio recorder");
            check(requests.get()==blockedRequests,"invalid speech selection sends no HTTP request");
            tap("Hinweis anzeigen");Thread.sleep(300);check(node("Spracherkennungsmodell prüfen. Öffne in den Einstellungen „Zugänge verwalten“ und verbinde deinen Zugang erneut.")!=null,"keyboard explains incompatible speech model");tap("Schließen");
            main(()->call(targetVault,"put",new Class<?>[]{String.class,String.class},"providers",config));
            record("equal",true);record("composition",true);record("normal",false);record("edit",true);record("cursor",true);record("other",true);
            int before=requests.get();record("cancel",true);check(requests.get()==before,"cancel makes no HTTPS request");
            command("reset");waitEditor();main(()->call(app,"armInsertion",new Class<?>[]{String.class},"Vorbereiteter Text."));tap("Vorbereiteten Text einfügen");Thread.sleep(700);check(text("fixture-first").equals("Before Vorbereiteter Text."),"history reinsertion through keyboard");check(notification(2)==null,"prepared insertion has no redundant result notification");
            check(!Arrays.asList(getTargetContext().getPackageManager().getPackageInfo(getTargetContext().getPackageName(),android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions).contains("android.permission.SYSTEM_ALERT_WINDOW"),"no overlay permission");
            check(requests.get()==11,"real service consumed only scripted ASR/format responses");
            chooseLanguage("Deutsch","Englisch");translatedRecording("normal",true,ENGLISH);
            chooseLanguage("Englisch","Französisch");translatedRecording("normal",false,FRENCH);
            translatedRecording("other",true,FRENCH);
            failTranslation=true;translatedRecording("normal",true,FRENCH);failTranslation=false;
            chooseLanguage("Französisch","Deutsch");
            Activity recoveryHome=home();homeAction(recoveryHome,"recovery_retry","Erneut übertragen");awaitPhase("idle");Thread.sleep(500);
            check(FRENCH.equals(field(app,"result")),"explicit audio retry retains captured French target despite changed picker");
            main(()->recoveryHome.finish());shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(800);waitEditor();check(text("fixture-first").equals("Before "),"recovery preview does not write to an old editor");
            translatedMode=false;record("normal",false);shot("german-direct");
            lifecycleRecovery();omittedWords();
            }
            result.putString("status","passed");
        }catch(Throwable e){result.putString("status","failed");result.putString("failure",e.toString());sendStatus(0,result);try{shot("failure");}catch(Exception ignored){}}
        finally{
            try{if(seeded)for(int remaining=0;remaining<8&&(Boolean)call(app,"canRetryRecovery",new Class<?>[]{});remaining++)clearFixtureRecovery();if(seeded&&vault!=null)call(vault,"removeKey",new Class<?>[]{});if(saved!=null){SharedPreferences.Editor edit=getTargetContext().getSharedPreferences("settings",0).edit().clear();for(Map.Entry<String,?> e:saved.entrySet()){Object x=e.getValue();if(x instanceof Boolean)edit.putBoolean(e.getKey(),(Boolean)x);else if(x instanceof Integer)edit.putInt(e.getKey(),(Integer)x);else if(x instanceof Long)edit.putLong(e.getKey(),(Long)x);else if(x instanceof Float)edit.putFloat(e.getKey(),(Float)x);else if(x instanceof String)edit.putString(e.getKey(),(String)x);}edit.commit();}}catch(Exception e){result.putString("cleanup","failed");}
        }
        result.putInt("checks",checks);result.putString("passed_checks",String.join("; ",passed));result.putInt("fake_https_requests",requests.get());finish("passed".equals(result.getString("status"))?-1:0,result);
    }
    static class Fake extends HttpsURLConnection {
        Fake(URL url){super(url);requests.incrementAndGet();}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        final ByteArrayOutputStream body=new ByteArrayOutputStream();
        public OutputStream getOutputStream(){if(backgroundProbe&&url.getPath().contains("transcriptions"))try{Thread.sleep(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}return body;}
        public int getResponseCode(){return (failTranslation||"http".equals(formatFailure))&&!url.getPath().contains("transcriptions")?503:200;}
        boolean streamed(){String sent=new String(body.toByteArray(),StandardCharsets.UTF_8);return streamProbe&&(sent.contains("\"stream\":true")||sent.contains("name=\"stream\"\r\n\r\ntrue"));}
        public String getContentType(){return streamed()?"text/event-stream; charset=utf-8":"application/json";}
        public InputStream getInputStream()throws IOException{
            boolean speech=url.getPath().contains("transcriptions");if(speech&&messengerDelay>0&&!progressiveProbe)android.os.SystemClock.sleep(800);if(!speech&&messengerDelay>0)android.os.SystemClock.sleep(messengerDelay);String sent=new String(body.toByteArray(),StandardCharsets.UTF_8);
            if(speech)speechBody=sent;else translationBody=sent;
            if(!speech&&"timeout".equals(formatFailure))throw new SocketTimeoutException("synthetic formatter timeout");
            if(!speech&&"malformed".equals(formatFailure))return new ByteArrayInputStream("{".getBytes(StandardCharsets.UTF_8));
            String answer=translatedMode?(speech?MIXED:sent.contains("Französisch")?FRENCH:ENGLISH):TRANSCRIPT;
            if(!fidelityRaw.isEmpty())answer=speech?fidelityRaw:fidelityFinal;
            if(omissionProbe)answer=speech?"Bitte Brot und Milch kaufen.":"Bitte Brot kaufen.";
            if(backgroundProbe)try{Thread.sleep(500);}catch(InterruptedException e){Thread.currentThread().interrupt();}
            if((streamProbe||backgroundProbe)&&speech)answer="Das ist ein test.";
            String s=speech?"{\"text\":\""+answer+"\"}":"{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"role\":\"assistant\",\"status\":\"completed\",\"content\":[{\"type\":\"output_text\",\"text\":\""+answer+"\"}]}]}";
            if(!streamProbe)return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
            if(!streamed()){try{Thread.sleep(3000);}catch(InterruptedException e){Thread.currentThread().interrupt();}return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));}
            String early="data: {\"type\":\""+(speech?"transcript.text.delta":"response.output_text.delta")+"\",\"delta\":\"Das ist ein \"}\n\n";
            String end="data: "+(speech?"{\"type\":\"transcript.text.done\",\"text\":\""+answer+"\"}":"{\"type\":\"response.completed\",\"response\":"+s+"}")+"\n\n";
            return new InputStream(){byte[] a=early.getBytes(StandardCharsets.UTF_8),b=end.getBytes(StandardCharsets.UTF_8);int at;boolean second;
                public int read()throws IOException{if(at==a.length){if(second||streamBreak)return -1;try{Thread.sleep(3000);}catch(InterruptedException e){throw new IOException();}a=b;at=0;second=true;}return a[at++]&255;}
                public int read(byte[] dst,int off,int len)throws IOException{int first=read();if(first<0)return -1;dst[off]=(byte)first;int n=Math.min(len-1,a.length-at);System.arraycopy(a,at,dst,off+1,n);at+=n;return n+1;}
                public int available(){return a.length-at;}
            };}
        public String getCipherSuite(){return "TEST";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}public Principal getPeerPrincipal(){return null;}public Principal getLocalPrincipal(){return null;}
    }
    static class AccessibilityServiceInfoCompat {static void configure(UiAutomation ui){android.accessibilityservice.AccessibilityServiceInfo i=ui.getServiceInfo();i.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;ui.setServiceInfo(i);}}
}
