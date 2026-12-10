package de.sascha.voice;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import dev.patrickgold.florisboard.R;
import java.util.concurrent.ConcurrentHashMap;

/** Small original samples, preloaded once. Playback never blocks microphone readiness. */
public final class KeyboardSounds {
    private static KeyboardSounds instance;
    private final SoundPool pool=new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
    private final int[] sounds=new int[6];
    private final java.util.Set<Integer> loaded=ConcurrentHashMap.newKeySet();
    private KeyboardSounds(Context context){
        pool.setOnLoadCompleteListener((p,id,status)->{if(status==0)loaded.add(id);});
        int[] resources={R.raw.vokio_key,R.raw.vokio_space,R.raw.vokio_delete,R.raw.vokio_enter,R.raw.vokio_record_start,R.raw.vokio_record_stop};
        for(int i=0;i<resources.length;i++)sounds[i]=pool.load(context,resources[i],1);
    }
    public static synchronized KeyboardSounds get(Context context){if(instance==null)instance=new KeyboardSounds(context.getApplicationContext());return instance;}
    public void play(int kind,float volume){
        if(kind<0||kind>=sounds.length||!loaded.contains(sounds[kind])||volume<=0)return;
        // No log line here: one entry per key press would write the rhythm of typing, passwords included, to the system log.
        pool.play(sounds[kind],Math.min(1,volume),Math.min(1,volume),1,0,1);
    }
}
