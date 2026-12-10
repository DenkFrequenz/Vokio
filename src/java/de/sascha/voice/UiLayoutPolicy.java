package de.sascha.voice;

/** Size decisions only; actual Android measurement/visual checks remain necessary. */
final class UiLayoutPolicy {
    static int margin(int widthDp){return widthDp>=840?32:16;}
    static int contentWidth(int widthDp){return Math.min(1120,Math.max(0,widthDp));}
    static boolean twoColumns(int widthDp,int heightDp,float fontScale){
        int usable=contentWidth(widthDp)-2*margin(widthDp)-20;
        return widthDp>heightDp&&widthDp>=840&&usable/Math.max(1f,fontScale)>=720;
    }
    static String phaseLabel(String phase){
        if("stopping".equals(phase))return "Aufnahme wird beendet";
        if("closing".equals(phase))return "Abschluss wird bestätigt";
        if("recording".equals(phase))return "Aufnahme läuft";
        if("starting".equals(phase))return "Wird gestartet";
        if("processing".equals(phase))return "Text wird verarbeitet";
        return "Keine Aufnahme aktiv";
    }
}
