package de.vokio.fixture;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Test APK only. Writes a few synthetic dictations into the app's real history store and makes the newest one
 * the preview of the dictation page, so that a walk can delete records without a provider or a microphone.
 * No real record is read or changed; the texts say that they are test data.
 */
public final class HistorySeedInstrumentation extends Instrumentation {
    public static final String[] TEXTS={
        "Testdiktat eins: Der Gutschein ist eingelöst.",
        "Testdiktat zwei: Bitte ruf mich morgen früh zurück.",
        "Testdiktat drei: Die Unterlagen liegen im Büro.",
        "Testdiktat vier: Wir treffen uns um zehn Uhr.",
        "Testdiktat fünf: Vielen Dank für deine Nachricht.",
        "Testdiktat sechs: Das Paket kommt am Donnerstag."};
    static Object get(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    static Object call(Object o,String name,Class<?>[] types,Object... args)throws Exception{Method m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(o,args);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle out=new Bundle();int written=0;
        try{
            Context app=getTargetContext().getApplicationContext();
            // The store is opened by the app on its own worker; wait until it reports ready.
            for(int i=0;i<100&&!(Boolean)get(app,"historyReady");i++)Thread.sleep(100);
            if(!(Boolean)get(app,"historyReady"))throw new IllegalStateException("history not ready");
            Object history=get(app,"history");long now=System.currentTimeMillis();
            for(int i=0;i<TEXTS.length;i++){
                String id=String.format("%064x",new java.math.BigInteger("a0",16).add(java.math.BigInteger.valueOf(i)));
                // The six-argument method is the one the app itself uses; the release build drops unused overloads.
                call(history,"complete",new Class<?>[]{String.class,String.class,String.class,boolean.class,long.class,long.class},id,TEXTS[i].toLowerCase(java.util.Locale.GERMAN),TEXTS[i],true,now-(TEXTS.length-i)*60000L,0L);written++;
            }
            String newest=TEXTS[TEXTS.length-1];
            call(get(app,"vault"),"put",new Class<?>[]{String.class,String.class},"preview","{\"original\":\""+newest.toLowerCase(java.util.Locale.GERMAN)+"\",\"text\":\""+newest+"\"}");
            // No refresh call here: the release build inlines the app's small notifier methods. The walk
            // starts the app afterwards, which reads store and preview afresh.
            out.putString("status","passed");
        }catch(Throwable error){
            Throwable cause=error;while(cause.getCause()!=null)cause=cause.getCause();
            out.putString("status","failed");out.putString("failure",cause.getClass().getSimpleName()+": "+cause.getMessage());
        }
        out.putInt("written",written);finish("passed".equals(out.getString("status"))?-1:0,out);
    }
}
