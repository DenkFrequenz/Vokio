package de.sascha.voice;

import java.util.function.Consumer;
import java.util.function.LongSupplier;
/** Monotonic, duration-only telemetry. No recording identity, content, credentials or URL. */
final class PhaseTrace {
    enum Phase { UPLOAD, TRANSCRIPTION, SAVE_ORIGINAL, RECHECK, FORMATTING, TRANSLATION, COMPLETE, FAILED, CANCELLED }
    static final class Event {
        final Phase phase;final long durationMs;final boolean ended;
        Event(Phase p,long ms,boolean end){phase=p;durationMs=ms;ended=end;}
    }
    private final LongSupplier clock;private final Consumer<Event> sink;
    private Phase phase;private long start;private boolean terminal;
    PhaseTrace(Consumer<Event> sink){this(System::nanoTime,sink);}
    PhaseTrace(LongSupplier clock,Consumer<Event> sink){this.clock=clock;this.sink=sink;}
    void next(Phase p){
        if(terminal)return;long now=clock.getAsLong();
        if(phase!=null)sink.accept(new Event(phase,Math.max(0,(now-start)/1_000_000L),true));
        phase=p;start=now;sink.accept(new Event(p,0,false));
        terminal=p==Phase.COMPLETE||p==Phase.FAILED||p==Phase.CANCELLED;
    }
    static String label(Phase p){switch(p){
        case UPLOAD:return "Audio wird übertragen · Mikrofon aus";
        case TRANSCRIPTION:return "Deutscher Text wird erkannt · Mikrofon aus";
        case SAVE_ORIGINAL:return "Original wird im Verlauf gesichert";
        case RECHECK:return "Ganze Aufnahme wird noch einmal genau gelesen";
        case FORMATTING:return "Absätze, Listen und Satzzeichen werden formatiert";
        case TRANSLATION:return "Diktat wird in die gewählte Sprache übersetzt";
        case COMPLETE:return "Ergebnis wird gesichert und bereitgestellt";
        default:return "Übertragung beendet · vorhandene Texte bleiben erhalten";
    }}
}
