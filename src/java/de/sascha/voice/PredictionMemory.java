package de.sascha.voice;
import android.content.Context;
import java.util.*;
import java.util.concurrent.*;
/** Small encrypted learning store. All Keystore/disk work is outside the input/UI thread. */
public final class PredictionMemory {
    private static final NextWordModel model=new NextWordModel();
    private static final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16),r->{Thread t=new Thread(r,"sparky-local-learning");t.setDaemon(true);return t;},new ThreadPoolExecutor.DiscardPolicy());
    private static volatile boolean loaded,failed;private static boolean requested;
    private static synchronized void prepare(Context c){if(requested)return;requested=true;Context app=c.getApplicationContext();worker.execute(()->{try{String saved=VoiceApp.from(app).vault.get("typing_predictions");if(!saved.isEmpty())model.load(saved);loaded=true;}catch(Exception e){failed=true;}});}
    public static List<String> predict(Context c,String language,String before,String prefix){if(!KeyboardPreferences.learning(c))return Collections.emptyList();prepare(c);return loaded?model.predict(language,before,prefix):Collections.emptyList();}
    public static boolean knows(Context c,String language,String word){if(!KeyboardPreferences.learning(c))return false;prepare(c);return loaded&&model.knows(language,word);}
    public static String correction(Context c,String language,String before,String word){if(!KeyboardPreferences.learning(c))return null;prepare(c);return loaded?model.correction(language,before,word):null;}
    public static void learn(Context c,String language,String before,String word,boolean privateSession){
        if(privateSession||!KeyboardPreferences.learning(c)||word.isEmpty())return;prepare(c);String prev=before.substring(Math.max(0,before.length()-100));Context app=c.getApplicationContext();
        worker.execute(()->{if(!loaded||failed||!KeyboardPreferences.learning(app))return;model.learn(language,prev,word);try{VoiceApp.from(app).vault.put("typing_predictions",model.encode());}catch(Exception e){failed=true;}});
    }
    public static void clear(Context c){Context app=c.getApplicationContext();worker.getQueue().clear();worker.execute(()->{model.clear();try{VoiceApp.from(app).vault.put("typing_predictions",model.encode());loaded=true;failed=false;}catch(Exception e){failed=true;}});}
}
