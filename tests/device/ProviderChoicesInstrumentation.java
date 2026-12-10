package de.vokio.fixture;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;

/** Exercises the public chooser on the signed preview APK with synthetic, offline inputs. */
public final class ProviderChoicesInstrumentation extends Instrumentation {
    Activity activity; int checks; final List<String> passed=new ArrayList<>();
    interface Work{void run()throws Exception;}
    void main(Work work){Throwable[] error={null};runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);}
    void check(boolean value,String label){if(!value)throw new AssertionError(label);checks++;passed.add(label);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    String providers(Object vault)throws Exception{Method m=vault.getClass().getDeclaredMethod("get",String.class);m.setAccessible(true);return (String)m.invoke(vault,"providers");}
    View find(View v,String label,boolean description){
        CharSequence value=description?v.getContentDescription():v instanceof TextView?((TextView)v).getText():null;
        if(value!=null&&label.contentEquals(value))return v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View result=find(g.getChildAt(i),label,description);if(result!=null)return result;}}
        return null;
    }
    View view(String label,boolean description){View result=find(activity.getWindow().getDecorView(),label,description);check(result!=null,"control exists: "+label);return result;}
    void settle()throws Exception{Thread.sleep(300);waitForIdleSync();}
    void touch(Rect r)throws Exception{long t=SystemClock.uptimeMillis();for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,r.centerX(),r.centerY(),0);e.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(e,true);e.recycle();}settle();}
    void tap(String label,boolean description)throws Exception{
        View[] target={null};Rect r=new Rect();
        main(()->{target[0]=view(label,description);target[0].requestRectangleOnScreen(new Rect(0,0,target[0].getWidth(),target[0].getHeight()),true);});settle();
        main(()->check(target[0].getGlobalVisibleRect(r)&&r.height()>=target[0].getHeight()-2,"control is not clipped: "+label));touch(r);
    }
    List<EditText> fields(boolean audio){List<EditText> result=new ArrayList<>();collect((View)view(audio?"Sprachanbieter wählen":"Textanbieter wählen",true).getParent(),result);return result;}
    void collect(View v,List<EditText> out){if(v instanceof EditText)out.add((EditText)v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),out);}}
    boolean visibleText(String value){AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();if(root==null)return false;for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(value))if(n.isVisibleToUser()&&value.contentEquals(n.getText()==null?"":n.getText()))return true;return false;}
    void menu(String[] expected,String chosen,String shot)throws Exception{
        for(String name:expected)check(visibleText(name),"provider offered: "+name);
        for(String name:new String[]{"OpenAI","Anthropic","Deepgram","OpenRouter","Azure","Snowflake"})if(!Arrays.asList(expected).contains(name))check(!visibleText(name),"provider excluded: "+name);
        if(shot!=null)shot(shot);
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(chosen))if(n.isVisibleToUser()&&chosen.contentEquals(n.getText()==null?"":n.getText())){Rect r=new Rect();n.getBoundsInScreen(r);touch(r);return;}
        throw new AssertionError("Cannot choose "+chosen);
    }
    void shot(String name)throws Exception{File dir=getTargetContext().getExternalFilesDir("provider-choices");dir.mkdirs();Bitmap b=getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){check(b!=null&&b.compress(Bitmap.CompressFormat.PNG,100,out),"screenshot saved: "+name);}finally{if(b!=null)b.recycle();}}
    Intent intent(String cls){return new Intent().setClassName(getTargetContext().getPackageName(),"de.sascha.voice."+cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();Object vault=null;String original=null,originalEncrypted=null;boolean seeded=false;
        try{
            URL.setURLStreamHandlerFactory(p->"https".equals(p)||"http".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u)throws IOException{throw new IOException("Network disabled in provider chooser test");}}:null);
            activity=startActivitySync(intent("SetupActivity").putExtra("providers",true));settle();
            vault=field(activity.getApplication(),"vault");original=providers(vault);originalEncrypted=getTargetContext().getSharedPreferences("vault",0).getString("providers",null);
            main(()->{view("KI einrichten",false);view("Die Spracherkennung macht aus deiner Aufnahme Wörter. Die KI korrigiert, formatiert oder übersetzt den Text.",false);view("Ein OpenAI-Zugang erledigt beides. Andere Anbieter lassen sich kombinieren.",false);view("OpenRouter",false);view("Stimme mit Deepgram erkennen",false);});shot("01-explanation");
            // A typed OpenAI key must follow the voice task, never become an OpenRouter key.
            main(()->{int id=getTargetContext().getResources().getIdentifier("format_key","id",getTargetContext().getPackageName());((EditText)activity.findViewById(id)).setText("fixture-openai-draft");});
            tap("OpenRouter",false);
            main(()->{check(((TextView)view("Textanbieter wählen",true)).getText().toString().startsWith("OpenRouter"),"direct OpenRouter entry selects OpenRouter");check("fixture-openai-draft".contentEquals(fields(true).get(0).getText()),"OpenAI draft preserved for voice");check(fields(false).get(0).getText().length()==0,"OpenAI credential never copied to OpenRouter");});
            tap("Sprachanbieter wählen",true);menu(new String[]{"OpenAI","Deepgram"},"Deepgram","02-voice-providers");
            tap("Textanbieter wählen",true);menu(new String[]{"OpenAI","Anthropic","OpenRouter"},"OpenRouter","03-text-providers");
            main(()->{fields(true).get(0).setText("fixture-deepgram-draft");fields(false).get(0).setText("fixture-router-draft");fields(false).get(2).setText("openai/gpt-4.1");check(!fields(false).get(0).isSaveEnabled(),"credential field excluded from saved view state");});
            ActivityMonitor recreated=addMonitor("de.sascha.voice.SetupActivity",null,false);main(()->activity.recreate());activity=waitForMonitorWithTimeout(recreated,5000);removeMonitor(recreated);check(activity!=null,"setup recreated");settle();
            main(()->{check("fixture-deepgram-draft".contentEquals(fields(true).get(0).getText()),"voice key survives recreation in memory");check("fixture-router-draft".contentEquals(fields(false).get(0).getText()),"text key survives recreation in memory");check("openai/gpt-4.1".contentEquals(fields(false).get(2).getText()),"chosen model survives recreation");});
            tap("Zur einfachen Einrichtung",false);
            main(()->{int id=getTargetContext().getResources().getIdentifier("format_key","id",getTargetContext().getPackageName());check("fixture-openai-draft".contentEquals(((EditText)activity.findViewById(id)).getText()),"returning restores original automatic draft");});
            check(Objects.equals(original,providers(vault)),"changing setup selectors does not alter saved accounts");
            main(()->activity.finish());
            // The account manager requires a configured account. Isolate that page
            // with a synthetic one and restore the exact encrypted entry in finally.
            String fixture="{\"version\":1,\"speech\":{\"provider\":\"OPENAI\",\"key\":\"fixture-never-a-real-key\",\"base\":\"\",\"model\":\"gpt-4o-transcribe\"},\"format\":{\"provider\":\"OPENAI\",\"key\":\"fixture-never-a-real-key\",\"base\":\"\",\"model\":\"gpt-4.1\"}}";
            Method put=vault.getClass().getDeclaredMethod("put",String.class,String.class);put.setAccessible(true);seeded=true;put.invoke(vault,"providers",fixture);
            activity=startActivitySync(intent("ProviderAccountsActivity"));settle();tap("Zugang hinzufügen",false);tap("Anbieter: OpenAI",false);
            menu(new String[]{"OpenAI","Anthropic","Deepgram","OpenRouter"},"Deepgram","04-account-providers");
            main(()->{view("Erkennt deine Stimme. Für Korrekturen und Übersetzungen kommt OpenAI, Anthropic oder OpenRouter hinzu.",false);check(find(activity.getWindow().getDecorView(),"Modell zum Aufbereiten deines Diktats",false)==null,"Deepgram cannot be assigned a text model");});
            tap("Anbieter: Deepgram",false);menu(new String[]{"OpenAI","Anthropic","Deepgram","OpenRouter"},"Anthropic",null);
            main(()->{view("Modell zum Aufbereiten deines Diktats",false);check(find(activity.getWindow().getDecorView(),"Modell zum Erkennen deiner Stimme",false)==null,"Anthropic cannot be assigned a voice model");});
            check(Objects.equals(fixture,providers(vault)),"opening and changing account selectors does not save draft inputs");
            result.putString("status","passed");
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());}
        finally{try{if(activity!=null)main(()->activity.finish());if(seeded){android.content.SharedPreferences.Editor restore=getTargetContext().getSharedPreferences("vault",0).edit();if(originalEncrypted==null)restore.remove("providers");else restore.putString("providers",originalEncrypted);if(!restore.commit())throw new IOException("Restore failed");Field cache=vault.getClass().getDeclaredField("cachedProviders");cache.setAccessible(true);cache.set(vault,null);}if(vault!=null&&!Objects.equals(original,providers(vault)))result.putString("status","failed");}catch(Exception e){result.putString("cleanup","failed");result.putString("status","failed");}}
        result.putInt("checks",checks);result.putString("passed_checks",String.join("; ",passed));finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
