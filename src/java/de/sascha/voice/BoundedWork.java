package de.sascha.voice;
import java.util.concurrent.*;
/** Process-wide bounded lanes, never one leaked thread per service/cancellation. No network on caller. */
final class BoundedWork {
    private static ThreadPoolExecutor lane(String name,int queue){
        return new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,queue==0?new SynchronousQueue<Runnable>():new ArrayBlockingQueue<Runnable>(queue),r->{Thread t=new Thread(r,name);t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    }
    /**
     * Hands a task to a lane without a queue. A worker that has just finished its task needs a moment
     * until it takes the next one, so a refusal is only final after a fifth of a second.
     */
    private static boolean handOver(ThreadPoolExecutor lane,Runnable task){
        for(int attempt=0;;attempt++){
            try{lane.execute(task);return true;}
            catch(RejectedExecutionException busy){
                if(attempt>=20)return false;
                try{Thread.sleep(10);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();return false;}
            }
        }
    }
    private static final ThreadPoolExecutor FORMAT=lane("VokioFormatting",0);
    static boolean formatting(Runnable task){return handOver(FORMAT,task);}
    private static final ThreadPoolExecutor RECHECK=lane("VokioRecheck",0);
    /** Own lane: a slow second reading of a recording never takes the formatting worker. */
    static boolean recheck(Runnable task){return handOver(RECHECK,task);}
    private static final ThreadPoolExecutor LISTEN=lane("VokioListening",0);
    /** The listening model's reading runs beside the file model's, each on its own worker. */
    static boolean listening(Runnable task){return handOver(LISTEN,task);}
    private static final ThreadPoolExecutor CONFIG=lane("VokioConfiguration",2);
    static boolean configuration(Runnable task){try{CONFIG.execute(task);return true;}catch(RejectedExecutionException busy){return false;}}
    private static final ThreadPoolExecutor NETWORK=lane("SparkyNetwork",0),DISCONNECT=lane("SparkyDisconnect",1),MIC=lane("SparkyMicrophone",3),EDITOR=lane("VokioEditorSnapshot",1);
    static boolean network(Runnable task){try{NETWORK.execute(task);return true;}catch(RejectedExecutionException busy){return false;}}
    static void disconnect(Runnable task){try{DISCONNECT.execute(task);}catch(RejectedExecutionException busy){/* Bounded: transport timeouts/worker finally remain responsible. */}}
    static void microphone(Runnable task){MIC.execute(task);} // At most start, stop and one terminal cleanup, fenced by owned mic lease.
    // Optional native meter/config queries must never block input or hold up microphone stop/cleanup.
    private static final ThreadPoolExecutor METER=lane("VokioRecorderStatus",0);
    static boolean recorderStatus(Runnable task){try{METER.execute(task);return true;}catch(RejectedExecutionException busy){return false;}}
    static boolean editor(Runnable task){try{EDITOR.execute(task);return true;}catch(RejectedExecutionException busy){return false;}}
}
