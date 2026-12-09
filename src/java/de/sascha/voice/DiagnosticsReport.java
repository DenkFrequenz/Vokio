package de.sascha.voice;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Technical record of how the keyboard process ended, as Android reports it, plus saved crash traces.
 * Nothing here reads typed or dictated text or credentials. Error messages are written by Android and by code,
 * not by this class: quoted parts, addresses and long character runs in them are masked and long lines cut, which
 * lowers the chance of foreign text in the report but cannot rule it out. Plain Java (host-checked);
 * DiagnosticsSource reads Android.
 */
final class DiagnosticsReport {
    /** One process end as reported by Android (ApplicationExitInfo). */
    static final class Exit {
        final long time;final int reason;final String description,process,trace;
        Exit(long time,int reason,String description,String process,String trace){this.time=time;this.reason=reason;this.description=description==null?"":description;this.process=process==null?"":process;this.trace=trace==null?"":trace;}
    }
    static final class Trace {final String name,text;Trace(String name,String text){this.name=name;this.text=text;}}
    // android.app.ApplicationExitInfo reason codes
    static final int EXIT_SELF=1,SIGNALED=2,LOW_MEMORY=3,CRASH=4,CRASH_NATIVE=5,ANR=6,INITIALIZATION_FAILURE=7,PERMISSION_CHANGE=8,
        EXCESSIVE_RESOURCE_USAGE=9,USER_REQUESTED=10,USER_STOPPED=11,DEPENDENCY_DIED=12,OTHER=13,FREEZER=14,PACKAGE_STATE_CHANGE=15,PACKAGE_UPDATED=16;
    static String reasonLabel(int reason){
        switch(reason){
            case CRASH:return "Absturz (Java/Kotlin)";
            case CRASH_NATIVE:return "Absturz (nativer Code)";
            case ANR:return "Reagierte nicht mehr (ANR)";
            case LOW_MEMORY:return "Vom System wegen Speichermangel beendet";
            case EXCESSIVE_RESOURCE_USAGE:return "Vom System wegen Ressourcenverbrauch beendet";
            case USER_REQUESTED:return "Auf Anforderung beendet (Nutzer/System)";
            case USER_STOPPED:return "Angehalten (Nutzer beendet)";
            case PACKAGE_UPDATED:return "Durch App-Update beendet";
            case PACKAGE_STATE_CHANGE:return "Durch Änderung des App-Zustands beendet";
            case PERMISSION_CHANGE:return "Durch Berechtigungsänderung beendet";
            case INITIALIZATION_FAILURE:return "Start fehlgeschlagen";
            case DEPENDENCY_DIED:return "Abhängiger Prozess beendet";
            case SIGNALED:return "Durch Signal beendet";
            case EXIT_SELF:return "Selbst beendet";
            case FREEZER:return "Im eingefrorenen Zustand beendet";
            default:return "Sonstiges Prozessende";
        }
    }
    /** The keyboard died without anyone asking for it. */
    static boolean unexpected(int reason){return reason==CRASH||reason==CRASH_NATIVE||reason==ANR;}
    /** An explicit stop of the whole app ("Beenden erzwingen", a system or vendor stop). Android then selects another keyboard. */
    static boolean stopped(Exit exit){
        if(exit.reason==USER_STOPPED)return true;
        String d=exit.description.toLowerCase(Locale.ROOT);
        return exit.reason==USER_REQUESTED&&d.contains("stop")&&!d.contains("install");
    }
    /** Android ended the app because its page was removed from the overview of recent apps ("close all"). No fault. */
    static boolean removedFromOverview(Exit exit){return exit.reason==USER_REQUESTED&&exit.description.toLowerCase(Locale.ROOT).contains("remove task");}
    /**
     * Remembers that Android replaced Vokio by another keyboard: "time|keyboard" entries, newest first, at most max.
     * A change without a process end near it was a switch (switch button, keyboard menu), not a crash.
     */
    static String rememberSwitch(String stored,long time,String keyboard,int max){
        StringBuilder b=new StringBuilder().append(time).append('|').append(keyboard.replace(';',' ').replace('|',' '));int kept=1;
        for(String entry:(stored==null?"":stored).split(";"))if(!entry.isEmpty()&&kept++<max)b.append(';').append(entry);
        return b.toString();
    }
    static List<String> switches(String stored){
        List<String> lines=new ArrayList<>();
        for(String entry:(stored==null?"":stored).split(";")){
            int cut=entry.indexOf('|');if(cut<=0)continue;
            try{lines.add(when(Long.parseLong(entry.substring(0,cut)))+" · gewechselt zu "+entry.substring(cut+1));}catch(NumberFormatException damaged){/* skip */}
        }
        return lines;
    }
    static Exit latest(List<Exit> exits,long after,boolean stops){
        Exit found=null;
        for(Exit e:exits)if(e.time>after&&(stops?stopped(e):unexpected(e.reason))&&(found==null||e.time>found.time))found=e;
        return found;
    }
    static String when(long time){return new SimpleDateFormat("dd.MM.yyyy HH:mm:ss",Locale.GERMANY).format(new Date(time));}
    /**
     * Keeps exception types and code locations. In message lines (everything that is not a stack frame) quoted
     * parts, the path and query of addresses and long runs of mixed letters and digits (keys, tokens, ids) are
     * masked; long lines are cut. At most maxLines lines.
     */
    static String sanitize(String trace,int maxLines){
        StringBuilder out=new StringBuilder();int lines=0;
        for(String line:trace.split("\n")){
            if(line.trim().isEmpty())continue;
            if(++lines>maxLines){out.append("  … (gekürzt)\n");break;}
            String clean=line;
            if(!line.trim().startsWith("at ")){
                clean=clean.replaceAll("\"[^\"]*\"","\"…\"").replaceAll("'[^']{12,}'","'…'")
                    .replaceAll("([a-zA-Z][a-zA-Z0-9+.-]*://[^/\\s]+)\\S*","$1/…")
                    .replaceAll("(?<![A-Za-z0-9_-])(?=[A-Za-z0-9_-]*[0-9])(?=[A-Za-z0-9_-]*[A-Za-z])[A-Za-z0-9_-]{24,}","…");
            }
            if(clean.length()>320)clean=clean.substring(0,320)+" …";
            out.append(clean).append('\n');
        }
        return out.toString();
    }
    /** The two sentences above the report: the latest unexpected end, and the latest stop with what it means now. */
    static String summary(Exit crash,Exit stop,boolean selected){
        String text=crash!=null?"Letztes unerwartetes Ende: "+when(crash.time)+" · "+reasonLabel(crash.reason)+"."
            :"Android verzeichnet derzeit kein unerwartetes Ende der Tastatur.";
        if(stop!=null)text+="\nZuletzt angehalten: "+when(stop.time)+(selected?". Vokio ist inzwischen wieder als Tastatur ausgewählt."
            :". Nach einem Anhalten wählt Android eine andere Tastatur aus; auf „Diktieren“ stellst du Vokio wieder ein.");
        return text;
    }
    static final String NOTE="Für diesen Bericht werden keine getippten oder diktierten Texte und keine Zugangsdaten ausgelesen. "
        +"Zitate, Adressen und lange Zeichenfolgen in Fehlermeldungen sind unkenntlich gemacht.";
    /** Last recording start Android refused: time, stage, code and exception class only. Set and kept across restarts by VoiceApp. */
    private static volatile String startNote="";
    static String noteStart(long time,String diagnostic){return startNote=when(time)+" · "+diagnostic;}
    /** Takes back a note saved before a restart; anything that does not look like one is ignored. */
    static void restoreStart(String saved){if(startNote.isEmpty()&&saved!=null&&saved.matches("[0-9.: ]{19} · stage=[A-Z_]{1,40}; code=[A-Z_]{1,40}(; exception=[A-Za-z0-9_$]{1,96})?"))startNote=saved;}
    static String compose(String version,String device,String android,String keyboard,String background,List<Exit> exits,List<Trace> traces,List<String> switches){
        StringBuilder b=new StringBuilder();
        b.append("Vokio-Diagnosebericht\n");
        b.append("Vokio: ").append(version).append('\n');
        b.append("Gerät: ").append(device).append('\n');
        b.append("Android: ").append(android).append('\n');
        b.append("Tastatur: ").append(keyboard).append('\n');
        b.append("Hintergrund: ").append(background).append('\n');
        if(!startNote.isEmpty())b.append("Letzter abgelehnter Aufnahmestart: ").append(startNote).append('\n');
        b.append("\nProzessenden laut Android (neueste zuerst)\n");
        if(exits.isEmpty())b.append("  keine verzeichnet\n");
        for(Exit e:exits){
            b.append("- ").append(when(e.time)).append(" · ").append(stopped(e)?"Angehalten (Beenden erzwungen)":removedFromOverview(e)?"Beendet, weil die App aus der Übersicht geschlossen wurde":reasonLabel(e.reason)).append(" [").append(e.reason).append(']');
            if(!e.process.isEmpty())b.append(" · ").append(e.process);
            b.append('\n');
            if(!e.description.isEmpty())b.append("  ").append(sanitize(e.description,2).trim()).append('\n');
            if(!e.trace.isEmpty())b.append(indent(sanitize(e.trace,40)));
        }
        b.append("\nWechsel von Vokio zu einer anderen Tastatur (von Vokio bemerkt, neueste zuerst)\n");
        if(switches.isEmpty())b.append("  keine\n");
        for(String line:switches)b.append("- ").append(line).append('\n');
        b.append("\nGespeicherte Absturzspuren (neueste zuerst, höchstens fünf)\n");
        if(traces.isEmpty())b.append("  keine\n");
        for(Trace t:traces)b.append("- ").append(t.name).append('\n').append(indent(sanitize(t.text,45)));
        b.append('\n').append(NOTE).append('\n');
        return b.toString();
    }
    private static String indent(String text){StringBuilder b=new StringBuilder();for(String line:text.split("\n"))if(!line.isEmpty())b.append("  ").append(line).append('\n');return b.toString();}
}
