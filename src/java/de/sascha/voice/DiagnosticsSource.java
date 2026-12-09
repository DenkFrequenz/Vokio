package de.sascha.voice;

import java.util.ArrayList;
import java.util.List;

/**
 * Android side of the diagnostics report: the system's own record of process ends and the saved crash traces.
 * Reading keeps the traces; the only thing removed are traces beyond the newest five (CrashUtility.readStacktraces).
 */
final class DiagnosticsSource {
    static final String SWITCHES="diagnostics_keyboard_switches";
    /**
     * Called when the keyboard service ends: if Android has meanwhile selected another keyboard, remember when and
     * which. Nothing is changed back; this only makes a switch visible in the report.
     */
    static void noteServiceEnd(android.content.Context context){
        try{
            String selected=android.provider.Settings.Secure.getString(context.getContentResolver(),android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
            if(selected==null||selected.startsWith(context.getPackageName()+"/"))return;
            String other=selected.contains("/")?selected.substring(0,selected.indexOf('/')):selected;
            android.content.SharedPreferences prefs=VoiceApp.from(context).prefs();
            prefs.edit().putString(SWITCHES,DiagnosticsReport.rememberSwitch(prefs.getString(SWITCHES,""),System.currentTimeMillis(),other,8)).apply();
        }catch(RuntimeException unavailable){/* diagnostics only */}
    }
    static List<DiagnosticsReport.Exit> exits(android.content.Context context,int max){
        List<DiagnosticsReport.Exit> list=new ArrayList<>();
        try{
            android.app.ActivityManager manager=context.getSystemService(android.app.ActivityManager.class);
            for(android.app.ApplicationExitInfo info:manager.getHistoricalProcessExitReasons(context.getPackageName(),0,max)){
                String trace="";
                if(info.getReason()==DiagnosticsReport.ANR){
                    // Android's own record of the unresponsive process: thread stacks only.
                    try(java.io.InputStream in=info.getTraceInputStream()){
                        if(in!=null){byte[] buffer=new byte[12000];int n=in.read(buffer);if(n>0)trace=new String(buffer,0,n,java.nio.charset.StandardCharsets.UTF_8);}
                    }catch(java.io.IOException|RuntimeException unreadable){trace="";}
                }
                list.add(new DiagnosticsReport.Exit(info.getTimestamp(),info.getReason(),info.getDescription(),info.getProcessName(),trace));
            }
        }catch(RuntimeException unavailable){/* diagnostics only */}
        return list;
    }
    /** What Android currently allows this app in the background: restrictions here let the system stop the keyboard. */
    static String background(android.content.Context context){
        StringBuilder b=new StringBuilder();
        try{b.append(context.getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(context.getPackageName())?"Akku nicht optimiert":"Akku-Optimierung aktiv");}
        catch(RuntimeException unavailable){b.append("Akku-Optimierung nicht lesbar");}
        try{b.append(context.getSystemService(android.app.ActivityManager.class).isBackgroundRestricted()?" · Hintergrundnutzung eingeschränkt":" · Hintergrundnutzung erlaubt");}
        catch(RuntimeException unavailable){/* diagnostics only */}
        try{b.append(" · Standby-Stufe ").append(context.getSystemService(android.app.usage.UsageStatsManager.class).getAppStandbyBucket());}
        catch(RuntimeException unavailable){/* diagnostics only */}
        return b.toString();
    }
    static String collect(android.content.Context context){
        List<DiagnosticsReport.Trace> traces=new ArrayList<>();
        try{
            // Newest first; not consumed, so every later opening, rotation and share carries the same traces.
            for(dev.patrickgold.florisboard.lib.crashutility.CrashUtility.Stacktrace saved:
                    dev.patrickgold.florisboard.lib.crashutility.CrashUtility.Companion.readStacktraces(context,dev.patrickgold.florisboard.lib.crashutility.CrashUtility.KEPT_STACKTRACES)){
                String name=saved.getName();
                try{name=DiagnosticsReport.when(Long.parseLong(name.substring(0,name.indexOf('.'))));}catch(RuntimeException plain){/* keep the file name */}
                traces.add(new DiagnosticsReport.Trace(name,saved.getDetails()));
            }
        }catch(RuntimeException unavailable){/* diagnostics only */}
        ImeSetup.State state=ImeSetup.state(context);
        String selected=android.provider.Settings.Secure.getString(context.getContentResolver(),android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
        String other=selected==null?"unbekannt":selected.contains("/")?selected.substring(0,selected.indexOf('/')):selected;
        String keyboard=state==ImeSetup.State.SELECTED?"Vokio ist ausgewählt":state==ImeSetup.State.ENABLED?"Vokio ist aktiviert, ausgewählt ist "+other
            :state==ImeSetup.State.DISABLED?"Vokio ist in Android nicht aktiviert, ausgewählt ist "+other:"Status nicht lesbar";
        return DiagnosticsReport.compose(dev.patrickgold.florisboard.BuildConfig.VERSION_NAME+" ("+dev.patrickgold.florisboard.BuildConfig.VERSION_CODE+", "+dev.patrickgold.florisboard.BuildConfig.BUILD_COMMIT_HASH+")",
            android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL,android.os.Build.VERSION.RELEASE+" (API "+android.os.Build.VERSION.SDK_INT+")",keyboard,background(context),exits(context,16),traces,DiagnosticsReport.switches(VoiceApp.from(context).prefs().getString(SWITCHES,"")));
    }
}
