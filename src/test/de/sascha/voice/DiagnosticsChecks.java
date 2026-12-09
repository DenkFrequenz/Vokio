package de.sascha.voice;

import java.util.ArrayList;
import java.util.List;

/** Composition of the diagnostics report: what counts as unexpected, what as a stop, and that messages are masked. */
public final class DiagnosticsChecks {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    public static void main(String[] args){
        List<DiagnosticsReport.Exit> exits=new ArrayList<>();
        exits.add(new DiagnosticsReport.Exit(5000,DiagnosticsReport.USER_REQUESTED,"stop de.sascha.voice.test due to from pid 123","de.sascha.voice.test",""));
        exits.add(new DiagnosticsReport.Exit(4000,DiagnosticsReport.CRASH,"crash","de.sascha.voice.test",""));
        exits.add(new DiagnosticsReport.Exit(3000,DiagnosticsReport.USER_REQUESTED,"installPackageLI","de.sascha.voice.test",""));
        exits.add(new DiagnosticsReport.Exit(2000,DiagnosticsReport.ANR,"user request after error","de.sascha.voice.test","\"main\" prio=5 tid=1 Blocked\n  at de.sascha.voice.Example.run(Example.java:1)"));
        exits.add(new DiagnosticsReport.Exit(1000,DiagnosticsReport.LOW_MEMORY,"","de.sascha.voice.test",""));
        check(DiagnosticsReport.latest(exits,0,false).time==4000,"latest unexpected end is the crash, not the stop or the update");
        check(DiagnosticsReport.latest(exits,4000,false)==null,"nothing unexpected after the crash was seen");
        check(DiagnosticsReport.latest(exits,0,true).time==5000,"an explicit stop is recognised");
        check(!DiagnosticsReport.stopped(exits.get(2)),"an update is not a stop");
        check(!DiagnosticsReport.unexpected(DiagnosticsReport.LOW_MEMORY)&&!DiagnosticsReport.unexpected(DiagnosticsReport.PACKAGE_UPDATED)&&DiagnosticsReport.unexpected(DiagnosticsReport.CRASH_NATIVE),"only crashes and ANRs count as unexpected");
        String trace="java.lang.NumberFormatException: For input string: \"mein geheimer Satz\"\n\tat java.lang.Integer.parseInt(Integer.java:1)\n\tat de.sascha.voice.Example.run(Example.java:7)\n";
        String clean=DiagnosticsReport.sanitize(trace,10);
        check(!clean.contains("geheimer")&&clean.contains("NumberFormatException")&&clean.contains("Example.java:7"),"quoted message parts are masked, type and location stay: "+clean);
        StringBuilder longTrace=new StringBuilder();for(int i=0;i<80;i++)longTrace.append("\tat a.B.c(B.java:").append(i).append(")\n");
        check(DiagnosticsReport.sanitize(longTrace.toString(),45).split("\n").length==46&&DiagnosticsReport.sanitize(longTrace.toString(),45).contains("gekürzt"),"long traces are cut and say so");
        List<DiagnosticsReport.Trace> traces=new ArrayList<>();traces.add(new DiagnosticsReport.Trace("13.11.2026 12:00:00",trace));
        exits.add(new DiagnosticsReport.Exit(500,DiagnosticsReport.USER_REQUESTED,"remove task","de.sascha.voice.test",""));
        String stored="";for(int i=1;i<=10;i++)stored=DiagnosticsReport.rememberSwitch(stored,i*1000L,i==10?"com.google.android.inputmethod.latin":"other|key;board"+i,8);
        List<String> switchLines=DiagnosticsReport.switches(stored);
        check(switchLines.size()==8&&switchLines.get(0).endsWith("gewechselt zu com.google.android.inputmethod.latin")&&switchLines.get(1).endsWith("other key board9"),"keyboard switches: newest first, at most eight, separators neutralised: "+switchLines);
        check(DiagnosticsReport.switches("").isEmpty()&&DiagnosticsReport.switches("damaged;x|y;|z").isEmpty(),"empty or damaged switch memory reads as none");
        String report=DiagnosticsReport.compose("0.20.36 (56, abc)","motorola moto","14 (API 34)","Vokio ist aktiviert, ausgewählt ist com.google.android.inputmethod.latin","Akku-Optimierung aktiv · Hintergrundnutzung eingeschränkt",exits,traces,switchLines);
        check(report.contains("Absturz (Java/Kotlin) [4]")&&report.contains("Reagierte nicht mehr (ANR) [6]")&&report.contains("Speichermangel")&&report.contains("installPackageLI"),"every recorded end is listed with its reason");
        check(report.contains("Example.java:1")&&report.contains("ausgewählt ist com.google.android.inputmethod.latin")&&report.contains("motorola moto")&&report.contains("Hintergrund: Akku-Optimierung aktiv · Hintergrundnutzung eingeschränkt"),"ANR stack, selected keyboard and device are part of the report");
        check(!report.contains("geheimer"),"no quoted message content in the report");
        check(report.indexOf("Angehalten (Beenden erzwungen) [10]")>=0&&report.indexOf("Angehalten (Beenden erzwungen)")<report.indexOf("Absturz (Java/Kotlin)"),"newest first as delivered by Android; a forced stop is named as such");
        check(report.contains("Auf Anforderung beendet (Nutzer/System) [10]"),"a reinstall on request is not called a stop");
        String empty=DiagnosticsReport.compose("v","d","a","k","b",new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        check(empty.contains("keine verzeichnet")&&empty.contains("  keine\n"),"empty record reads as empty");
        // Message lines: addresses lose path and query, long mixed runs (keys, tokens, ids) disappear; frames stay untouched.
        String risky="java.io.IOException: unexpected end of stream on https://api.example.org/v1/audio?key=sk-abc123DEF456ghi789JKL012 token Zx9Qw8Er7Ty6Ui5Op4As3Df2Gh1 (Bearer eyJhbGciOiJIUzI1NiJ9abc123)\n"
            +"\tat dev.patrickgold.florisboard.FlorisImeService.onCreate(r8-map-id-ea42e7c50aa3da8c84848379a81cea48cbe38adac91dd5a08e93e4d79dabc15d:8)\n"
            +"Caused by: java.lang.IllegalStateException: lateinit property popupUiController has not been initialized\n";
        String masked=DiagnosticsReport.sanitize(risky,10);
        check(!masked.contains("sk-abc123")&&!masked.contains("Zx9Qw8")&&!masked.contains("eyJhbGci")&&!masked.contains("key="),"addresses and key-like runs are masked in message lines: "+masked);
        check(masked.contains("https://api.example.org/…")&&masked.contains("java.io.IOException: unexpected end of stream"),"exception type, wording and host stay readable: "+masked);
        check(masked.contains("r8-map-id-ea42e7c50aa3da8c84848379a81cea48cbe38adac91dd5a08e93e4d79dabc15d:8")&&masked.contains("lateinit property popupUiController has not been initialized"),"stack frames and plain messages are kept as they are: "+masked);
        String system="android.app.RemoteServiceException$ForegroundServiceDidNotStartInTimeException: Context.startForegroundService() did not then call Service.startForeground(): ServiceRecord{a852a81 u0 de.sascha.voice.test/.RecordingService}";
        check(DiagnosticsReport.sanitize(system,3).trim().equals(system),"a real system message survives unchanged: "+DiagnosticsReport.sanitize(system,3));
        // The summary says what a stop means NOW: with Vokio selected again it must not claim another keyboard is selected.
        DiagnosticsReport.Exit crashExit=exits.get(1),stopExit=exits.get(0);
        String selectedAgain=DiagnosticsReport.summary(crashExit,stopExit,true),stillAway=DiagnosticsReport.summary(null,stopExit,false),calm=DiagnosticsReport.summary(null,null,true);
        check(selectedAgain.contains("Letztes unerwartetes Ende")&&selectedAgain.contains("wieder als Tastatur ausgewählt")&&!selectedAgain.contains("wählt Android eine andere Tastatur"),"stop with Vokio selected again: "+selectedAgain);
        check(stillAway.contains("kein unerwartetes Ende")&&stillAway.contains("wählt Android eine andere Tastatur aus")&&stillAway.contains("Diktieren"),"stop with another keyboard selected explains the way back: "+stillAway);
        check(calm.equals("Android verzeichnet derzeit kein unerwartetes Ende der Tastatur."),"no stop sentence without a stop");
        check(report.contains(DiagnosticsReport.NOTE)&&!report.contains("enthält keine getippten")&&report.contains("Gespeicherte Absturzspuren (neueste zuerst, höchstens fünf)"),"the report states what is not read and what is masked, not an absolute promise");
        check(report.contains("Beendet, weil die App aus der Übersicht geschlossen wurde [10]")&&!DiagnosticsReport.stopped(exits.get(exits.size()-1))&&!DiagnosticsReport.unexpected(DiagnosticsReport.USER_REQUESTED),"closing the app from the overview is named as such and is neither a stop nor a crash");
        check(report.contains("Wechsel von Vokio zu einer anderen Tastatur")&&report.contains("gewechselt zu com.google.android.inputmethod.latin")&&empty.contains("anderen Tastatur (von Vokio bemerkt, neueste zuerst)\n  keine"),"keyboard switches are part of the report");
        for(int reason=0;reason<=17;reason++)check(!DiagnosticsReport.reasonLabel(reason).isEmpty(),"label for reason "+reason);
        check(report.startsWith("Vokio-Diagnosebericht\n")&&!report.contains("Aufnahmestart"),"title line; no start note without a refused start");
        DiagnosticsReport.restoreStart("beliebiger Text aus einer Einstellung");check(!DiagnosticsReport.compose("v","d","a","k","b",new ArrayList<>(),new ArrayList<>(),new ArrayList<>()).contains("Aufnahmestart"),"a saved note that is none is ignored");
        String savedNote=DiagnosticsReport.when(5500)+" · stage=MICROPHONE; code=MICROPHONE_INIT_FAILED; exception=IllegalStateException";DiagnosticsReport.restoreStart(savedNote);
        check(DiagnosticsReport.compose("v","d","a","k","b",new ArrayList<>(),new ArrayList<>(),new ArrayList<>()).contains("Letzter abgelehnter Aufnahmestart: "+savedNote+"\n"),"a note saved before a restart is shown again");
        DiagnosticsReport.noteStart(6000,new StartStatus(StartStatus.Code.FOREGROUND_FAILED,new SecurityException("NEVER sensitive")).diagnostic());
        String noted=DiagnosticsReport.compose("v","d","a","k","b",new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        check(noted.contains("Letzter abgelehnter Aufnahmestart: "+DiagnosticsReport.when(6000)+" · stage=FOREGROUND; code=FOREGROUND_FAILED; exception=SecurityException\n")&&!noted.contains("NEVER"),"a refused recording start is named in the report by stage, code and exception class only");
        check(!new StartStatus(StartStatus.Code.FOREGROUND_FAILED,null).text().contains("[")&&!new StartStatus(StartStatus.Code.FOREGROUND_FAILED,null).text().contains("Berechtigungsumweg"),"the visible start text carries no diagnostic code");
        System.out.println(checks+" diagnostics report checks PASS; plain composition, no Android execution");
    }
}
