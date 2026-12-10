package de.vokio.fixture;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.InputStream;
import java.lang.reflect.*;
import java.util.*;

/** Times the shipped engine separately from touch injection, rendering and shell round trips. */
public final class TypingPerformanceInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();
        try{
            ClassLoader loader=getTargetContext().getClassLoader();
            Class<?> lexicon=loader.loadClass("de.sascha.voice.PredictiveLexicon"),context=loader.loadClass("de.sascha.voice.PredictiveContext");
            Object lex=lexicon.getConstructor(InputStream.class,String.class).newInstance(getTargetContext().getAssets().open("sparky/nlp/de.lex"),"de");
            Object prior=context.getConstructor(InputStream.class).newInstance(getTargetContext().getAssets().open("sparky/nlp/de.context.json"));
            // R8 inlines the two trivial public wrappers in this release. The
            // mapping file confirms that both call the retained findCorrection.
            Method lookup=lexicon.getDeclaredMethod("findCorrection",String.class,String.class,context);lookup.setAccessible(true);
            String[] words={"tasatur","funktioneirt","nachrihct","atnworetn","bseteleln","etnschuldignug","abreietn","afugaebn","berechtigugn","einstellugnen","möglichkti","speichren","mrogen","schnelll","vergesen","aktualisierne","wunderabr","rihctig","tastatur","ich"};
            List<Double> cold=new ArrayList<>(),warm=new ArrayList<>();int resolved=0;
            for(int round=0;round<4;round++)for(String word:words){long start=System.nanoTime();Object candidate=lookup.invoke(lex,word,"",prior);double elapsed=(System.nanoTime()-start)/1e6;(round==0?cold:warm).add(elapsed);if(candidate!=null)resolved++;}
            Collections.sort(cold);Collections.sort(warm);
            result.putString("first_pass_p95_ms",Double.toString(cold.get((int)(cold.size()*.95))));
            result.putString("steady_p50_ms",Double.toString(warm.get(warm.size()/2)));
            result.putString("steady_p95_ms",Double.toString(warm.get((int)(warm.size()*.95))));
            result.putInt("lookups",cold.size()+warm.size());result.putInt("resolved",resolved);result.putString("status","measured");
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());}
        finish("measured".equals(result.getString("status"))?-1:0,result);
    }
}
