package de.sascha.voice;

import android.media.*;
import java.io.*;

/** One bounded reader, also persists exactly the PCM sent to the provider. */
final class PcmCapture {
    private final AudioRecord recorder;
    private final File file;
    private final RealtimeSession session;
    private final Runnable limit,error;
    private volatile boolean running,valid=true,kept;
    volatile float level;
    private Thread reader;
    PcmCapture(File file,RealtimeSession session,Runnable limit,Runnable error){
        this.file=file;this.session=session;this.limit=limit;this.error=error;
        int size=AudioRecord.getMinBufferSize(24000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(size<=0)throw new IllegalStateException("PCM unavailable");
        recorder=new AudioRecord(SpeechEncoding.AUDIO_SOURCE,24000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(size*2,19200));
        if(recorder.getState()!=AudioRecord.STATE_INITIALIZED){recorder.release();throw new IllegalStateException("PCM unavailable");}
    }
    void start(java.util.concurrent.Executor executor,AudioManager.AudioRecordingCallback monitor){
        recorder.registerAudioRecordingCallback(executor,monitor);recorder.startRecording();
        if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("PCM not recording");
        running=true;reader=new Thread(this::read,"Vokio-Pcm");reader.start();
    }
    private void read(){
        long count=0;boolean stored=false;
        try(RandomAccessFile out=new RandomAccessFile(file,"rw")){
            Wav.header(out,0);byte[] buffer=new byte[9600];
            try{
                int drained=0;
                // A stop used to discard PCM still queued by AudioRecord, clipping the last syllable.
                // Drain only already available buffers, never wait for more audio after stopping.
                while(running||drained<4){
                    boolean stopping=!running;
                    int n=recorder.read(buffer,0,buffer.length,AudioRecord.READ_NON_BLOCKING);
                    if(stopping)drained++;
                    if(n==0){if(stopping)break;java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);continue;}
                    if(n<=0){if(running)throw new IOException("PCM read failed");break;}
                    if((n&1)!=0)throw new IOException("PCM frame incomplete");
                    int peak=0;
                    for(int i=0;i+1<n;i+=2){int sample=(short)((buffer[i]&255)|(buffer[i+1]<<8));peak=Math.max(peak,Math.abs(sample));}
                    level=Math.min(1f,peak/12000f);
                    int allowed=(int)Math.min(n,14_400_000-count);
                    if(allowed>0){out.write(buffer,0,allowed);count+=allowed;session.append(buffer,allowed);}
                    if(count>=14_400_000){limit.run();break;}
                }
            }finally{Wav.header(out,count);out.getFD().sync();stored=true;}
        }catch(Exception failure){
            // The microphone stopped delivering. What was recorded until then is a complete WAV file
            // (header and data are on disk) and must not be thrown away with the failed read.
            valid=false;kept=stored&&count>=MIN_KEPT_BYTES;session.fail("Audioaufnahme unterbrochen. Keine automatische Übertragung.");error.run();
        }
    }
    /** 0.7 s of 24 kHz mono PCM: the shortest recording the service accepts at all. */
    static final long MIN_KEPT_BYTES=33_600;
    /** After a failed read: the file is complete and long enough to be kept for a retry. */
    boolean keptAfterFailure(){return kept;}
    void requestStop(){running=false;if(reader!=null)java.util.concurrent.locks.LockSupport.unpark(reader);}
    boolean stop(){
        requestStop();
        // Finish the bounded nonblocking read before native stop: never wait for stop to unblock read.
        if(reader!=null)try{reader.join(2000);}catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
        if(reader!=null&&reader.isAlive())return false;
        try{if(recorder.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)recorder.stop();}catch(RuntimeException e){valid=false;}
        return valid&&(reader==null||!reader.isAlive());
    }
    boolean release(AudioManager.AudioRecordingCallback monitor){
        stop();if(reader!=null&&reader.isAlive())return false;
        try{recorder.unregisterAudioRecordingCallback(monitor);}catch(RuntimeException ignored){}
        try{recorder.release();return true;}catch(RuntimeException e){return false;}
    }
    AudioRecordingConfiguration configuration(){return recorder.getActiveRecordingConfiguration();}
}
