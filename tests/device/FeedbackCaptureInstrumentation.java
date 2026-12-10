package de.vokio.fixture;
import android.media.*;
import android.os.Bundle;
import java.io.*;

/** Capture the emulator's actual playback mix while the existing fixture touches keys. */
public class FeedbackCaptureInstrumentation extends TypingInstrumentation {
    AudioRecord recorder; Thread reader; volatile boolean capture;
    final ByteArrayOutputStream pcm=new ByteArrayOutputStream();
    String captureError="";
    public void onStart(){
        try {
            getUiAutomation().adoptShellPermissionIdentity("android.permission.CAPTURE_AUDIO_OUTPUT","android.permission.RECORD_AUDIO","android.permission.MODIFY_AUDIO_ROUTING");
            recorder=new AudioRecord.Builder().setAudioSource(8).setAudioFormat(new AudioFormat.Builder().setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(48000).build();
            recorder.startRecording(); capture=true;
            reader=new Thread(()->{byte[] bytes=new byte[8192];while(capture){int n=recorder.read(bytes,0,bytes.length);if(n>0)pcm.write(bytes,0,n);else if(n<0){captureError="read="+n;break;}}});reader.start();
        } catch(Exception e){captureError=e.getClass().getSimpleName();}
        super.onStart();
    }
    @Override public void finish(int code,Bundle results){
        try {
            capture=false;if(recorder!=null)recorder.stop();if(reader!=null)reader.join(2000);if(recorder!=null)recorder.release();
            File d=getTargetContext().getExternalFilesDir("feedback-capture");d.mkdirs();
            try(OutputStream out=new FileOutputStream(new File(d,"playback.pcm"))){pcm.writeTo(out);}
            results.putString("capture_bytes",String.valueOf(pcm.size()));results.putString("capture_error",captureError);
        } catch(Exception e){results.putString("capture_error",e.getClass().getSimpleName());}
        finally {getUiAutomation().dropShellPermissionIdentity();}
        super.finish(code,results);
    }
}
