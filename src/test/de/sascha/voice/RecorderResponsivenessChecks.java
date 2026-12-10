package de.sascha.voice;

import java.util.concurrent.*;

/** Stall the real optional-status lane; microphone commands and editor work must still complete. */
public final class RecorderResponsivenessChecks {
    static int checks;
    static void yes(boolean value,String label){if(!value)throw new AssertionError(label);checks++;}
    public static void main(String[] args)throws Exception{
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1),stopped=new CountDownLatch(1),editor=new CountDownLatch(1);
        try{
            yes(BoundedWork.recorderStatus(()->{entered.countDown();try{release.await();}catch(InterruptedException e){Thread.currentThread().interrupt();}}),"status work accepted");
            yes(entered.await(2,TimeUnit.SECONDS),"status worker actually stalled");
            long start=System.nanoTime();
            for(int i=0;i<1000;i++)yes(!BoundedWork.recorderStatus(()->{throw new AssertionError("must not queue");}),"stalled status does not queue more work");
            yes(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)<500,"busy status returns without waiting");
            BoundedWork.microphone(stopped::countDown);
            yes(stopped.await(2,TimeUnit.SECONDS),"native stop lane independent of stalled meter");
            yes(BoundedWork.editor(editor::countDown)&&editor.await(2,TimeUnit.SECONDS),"editor still usable");
            RecordingGate gate=new RecordingGate();
            yes(gate.busy("stopping"),"cannot start overlapping microphone while stopping");
            yes(UiLayoutPolicy.phaseLabel("stopping").equals("Aufnahme wird beendet"),"honest stop status");
            yes(SparkyDesign.state("stopping",false,false)==SparkyDesign.State.PROCESSING,"stopping never presented as ready");
        }finally{release.countDown();}
        System.out.println(checks+" recorder responsiveness checks PASS; controlled stalled status worker, not a physical-device driver test");
    }
}
