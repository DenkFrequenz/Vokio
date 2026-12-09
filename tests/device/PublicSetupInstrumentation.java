package de.vokio.fixture;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;

/** Public first-run and delayed AI setup. No real credentials or network calls. */
public final class PublicSetupInstrumentation extends Instrumentation {
    Activity activity; int checks; final List<String> passed=new ArrayList<>();
    interface Work{void run()throws Exception;}
    void main(Work work){Throwable[] failure={null};runOnMainSync(()->{try{work.run();}catch(Throwable e){failure[0]=e;}});if(failure[0]!=null)throw new AssertionError(failure[0]);}
    void check(boolean value,String label){if(!value)throw new AssertionError(label);checks++;passed.add(label);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object call(Object o,String name)throws Exception{Method m=o.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(o);}
    void select(Object o,String name)throws Exception{Class<?> type=field(o,"provider").getClass();Object p=Enum.valueOf((Class)type,name);Method m=o.getClass().getDeclaredMethod("select",type);m.setAccessible(true);m.invoke(o,p);}
    Intent intent(String cls){return new Intent().setClassName(getTargetContext().getPackageName(),"de.sascha.voice."+cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);}
    void settle()throws Exception{Thread.sleep(350);waitForIdleSync();}
    void tapId(String name)throws Exception{main(()->{int id=getTargetContext().getResources().getIdentifier(name,"id",getTargetContext().getPackageName());View v=activity.findViewById(id);check(v!=null&&v.isEnabled(),name+" enabled");v.performClick();});settle();}
    View text(View root,String label){if(root instanceof TextView&&label.contentEquals(((TextView)root).getText()))return root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=text(g.getChildAt(i),label);if(v!=null)return v;}}return null;}
    void tapText(String value)throws Exception{main(()->{View v=text(activity.getWindow().getDecorView(),value);check(v!=null&&v.isEnabled(),value+" available");v.performClick();});settle();}
    void shell(String command)throws Exception{try(ParcelFileDescriptor p=getUiAutomation().executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(p)){byte[] b=new byte[4096];while(in.read(b)!=-1){}}settle();}
    void shot(String name)throws Exception{File dir=new File(getContext().getExternalFilesDir(null),"public-setup");dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){Bitmap b=getUiAutomation().takeScreenshot();b.compress(Bitmap.CompressFormat.PNG,100,out);b.recycle();}}
    void state(int expected)throws Exception{main(()->check((Integer)field(activity,"step")==expected,"stays on step "+expected));}
    public void onCreate(Bundle args){super.onCreate(args);start();}
    public void onStart(){Bundle result=new Bundle();Object vault=null;SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);
        try{
            URL.setURLStreamHandlerFactory(p->"https".equals(p)||"http".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u)throws IOException{throw new IOException("Network forbidden in public setup fixture");}}:null);
            ActivityMonitor setup=addMonitor("de.sascha.voice.SetupActivity",null,false);
            startActivitySync(intent("MainActivity").setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
            activity=waitForMonitorWithTimeout(setup,6000);removeMonitor(setup);check(activity!=null,"first launcher start opens setup");settle();
            vault=field(activity.getApplication(),"vault");check(!(Boolean)call(vault,"hasProviderConfig"),"public install has no account");
            check(!prefs.getBoolean("cloud_consent",false),"no pre-granted cloud consent");shot("01-welcome");
            tapId("setup_next");tapText("KI später einrichten");state(3);
            check(getTargetContext().checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED,"offline setup does not require microphone");
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            main(()->{for(String name:new String[]{"setup_input_permission","ime_choose"}){View v=activity.findViewById(getTargetContext().getResources().getIdentifier(name,"id",getTargetContext().getPackageName()));check(!v.isShown()&&!v.isEnabled(),name+" hidden after selection");}});
            shot("02-offline-ready");tapId("setup_next");state(4);
            shell("ime set com.android.inputmethod.latin/.LatinIME");tapId("setup_finish");state(4);check(!prefs.getBoolean("setup_complete",false),"missing selection never completes or jumps backwards");
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");tapId("setup_finish");check(prefs.getBoolean("setup_complete",false),"offline setup completes");
            setup=addMonitor("de.sascha.voice.SetupActivity",null,false);activity=startActivitySync(intent("MainActivity"));settle();check(waitForMonitorWithTimeout(setup,600)==null,"completed launcher does not restart setup");removeMonitor(setup);
            main(()->check(text(activity.getWindow().getDecorView(),"Einstellungen")!=null,"completion opens settings"));shot("03-settings");main(()->activity.finish());
            activity=startActivitySync(intent("SetupActivity").putExtra("providers",true));settle();tapText("Weitere Anbieter & eigene Modelle");
            main(()->{Object form=field(activity,"manualSetup"),audio=field(form,"speech"),txt=field(form,"text");select(audio,"AZURE");select(txt,"OPENROUTER");
                ((EditText)field(audio,"key")).setText("fixture-azure-key");((EditText)field(audio,"base")).setText("https://fixture.openai.azure.com");((EditText)field(audio,"model")).setText("speech-deployment");
                ((EditText)field(txt,"key")).setText("fixture-router-key");((EditText)field(txt,"model")).setText("openai/gpt-4.1");
                check(!((EditText)field(txt,"key")).isSaveEnabled(),"credential field excluded from saved view state");
            });
            setup=addMonitor("de.sascha.voice.SetupActivity",null,false);main(()->activity.recreate());activity=waitForMonitorWithTimeout(setup,6000);removeMonitor(setup);check(activity!=null,"setup recreates");settle();
            main(()->{Object form=field(activity,"manualSetup");check("fixture-router-key".contentEquals(((EditText)field(field(form,"text"),"key")).getText()),"manual credential draft survives recreation in memory");
                check("AZURE".equals(field(field(form,"speech"),"provider").toString()),"provider selection survives recreation");});
            // Screenshots deliberately omit populated credential fields.
            tapId("setup_next");state(2);check(!prefs.getBoolean("cloud_consent",false)&&!prefs.getBoolean("setup_keyboard_only",true),"adding AI requires separate cloud consent");
            Object config=call(vault,"providers");check("AZURE".equals(field(field(config,"speech"),"provider").toString()),"Azure speech route saved");check("OPENROUTER".equals(field(field(config,"format"),"provider").toString()),"OpenRouter text route saved");
            shot("04-consent");tapId("cloud_consent");tapId("setup_next");shell("pm grant de.denkfrequenz.vokio android.permission.RECORD_AUDIO");tapId("setup_next");state(4);shot("05-finish");tapId("setup_finish");
            check(prefs.getBoolean("setup_complete",false)&&prefs.getBoolean("cloud_consent",false),"AI setup completes after explicit permission and consent");
            result.putString("status","passed");
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());try{shot("failure");}catch(Exception ignored){}}
        finally{try{if(vault!=null)call(vault,"removeKey");prefs.edit().putBoolean("cloud_consent",false).commit();}catch(Exception e){result.putString("cleanup","failed");}}
        result.putInt("checks",checks);result.putString("passed_checks",String.join("; ",passed));finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
