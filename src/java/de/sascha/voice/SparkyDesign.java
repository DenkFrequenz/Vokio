package de.sascha.voice;

/** Presentation vocabulary only. No recording, text delivery or persistence decisions. */
public final class SparkyDesign {
    public static final int BACKGROUND=0xff101b20, SURFACE=0xff1b3037, SURFACE_TOP=0xff21383f,
        RAISED=0xff263e45, PAPER=0xff14242a, INK=0xffeef0eb, MUTED=0xffa6b6b7,
        AMBER=0xffd8f499, AMBER_END=0xffd8f499, CORAL=0xffffb6a4, CORAL_END=0xffffb6a4,
        BUTTON_INK=0xff142722, BORDER=0xff33454a, CONTROL_BORDER=0xff829b9e,
        DISABLED=0xff263e45, DISABLED_INK=0xffb6c4c3, WARNING=0xff39292a;
    enum State { READY, STARTING, RECORDING, PROCESSING, RESULT, ATTENTION }
    static State state(String phase,boolean hasResult,boolean recovery){
        if("recording".equals(phase))return State.RECORDING;
        if("starting".equals(phase))return State.STARTING;
        if("processing".equals(phase)||"stopping".equals(phase)||"closing".equals(phase))return State.PROCESSING;
        if("error".equals(phase)||recovery)return State.ATTENTION;
        return hasResult?State.RESULT:State.READY;
    }
    static boolean motion(State state,boolean active,boolean attached,boolean visible,boolean focused,boolean enabled){
        return active&&attached&&visible&&focused&&enabled&&
            (state==State.STARTING||state==State.RECORDING||state==State.PROCESSING);
    }
    static String caption(State state){
        switch(state){
            case STARTING:return "Gleich geht’s los";
            case RECORDING:return "Deine Stimme zählt";
            case PROCESSING:return "Aus Gedanken wird Text";
            case RESULT:return "Bereit für deinen nächsten Gedanken";
            case ATTENTION:return "Dein nächster Schritt";
            default:return "Raum für deine Gedanken";
        }
    }
}
