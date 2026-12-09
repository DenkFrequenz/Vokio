package de.sascha.voice;
import java.util.concurrent.atomic.AtomicBoolean;
/** Terminal first, without acquiring any network/history lock. Existing committed text is never deleted. */
final class CaptureAttempt {
    final int generation;
    private final AtomicBoolean terminal=new AtomicBoolean();
    CaptureAttempt(int generation){this.generation=generation;}
    boolean active(){return !terminal.get();}
    boolean accepts(int current){return active()&&current==generation;}
    boolean terminate(){return terminal.compareAndSet(false,true);}
}
