package de.sascha.voice;

import android.content.Context;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

/** Keystore I/O is serialized off the IME thread; publish only durable snapshots. */
public final class TextShortcuts {
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static volatile TextShortcutRules current=new TextShortcutRules(false,Collections.emptyList());
    public interface Callback {void done(TextShortcutRules rules,String error);}
    public static TextShortcutRules snapshot(){return current;}
    public static void prepare(Context context){load(context,null);}
    private static void read(Context context)throws Exception{current=TextShortcutRules.decode(VoiceApp.from(context).vault.get("text_shortcuts"));}
    private static void reply(Callback cb,String error){TextShortcutRules result=current;if(cb!=null)main.post(()->cb.done(result,error));}
    public static void load(Context context,Callback cb){Context app=context.getApplicationContext();io.execute(()->{try{read(app);reply(cb,"");}catch(Exception e){reply(cb,"Textkürzel konnten nicht gelesen werden. Deine gespeicherten Daten bleiben erhalten. Bitte erneut versuchen.");}});}
    public static void save(Context context,TextShortcutRules.Entry entry,String deleteId,Boolean enabled,Callback cb){
        Context app=context.getApplicationContext();io.execute(()->{
            try{read(app);}catch(Exception e){reply(cb,"Textkürzel konnten nicht gelesen werden. Deine gespeicherten Daten bleiben erhalten. Bitte erneut versuchen.");return;}
            try{TextShortcutRules next=current;if(entry!=null)next=next.put(entry);if(deleteId!=null)next=next.remove(deleteId);if(enabled!=null)next=new TextShortcutRules(enabled,next.entries);
                String encoded=next.encode();if(encoded.length()>2_000_000)throw new IllegalArgumentException("Der Gesamtspeicher für Textkürzel ist voll. Bitte kürze oder lösche einen Eintrag.");
                VoiceApp.from(app).vault.put("text_shortcuts",encoded);current=next;reply(cb,"");
            }catch(IllegalArgumentException e){reply(cb,e.getMessage());}
            catch(Exception e){reply(cb,"Speichern fehlgeschlagen. Deine bisherigen Textkürzel bleiben erhalten. Bitte erneut versuchen.");}
        });
    }
}
