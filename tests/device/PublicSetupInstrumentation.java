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
    View description(View v,String label){if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View found=description(g.getChildAt(i),label);if(found!=null)return found;}}return null;}
    void fields(View v,List<EditText> out){if(v instanceof EditText)out.add((EditText)v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)fields(g.getChildAt(i),out);}}
    List<EditText> fields(boolean audio){List<EditText> out=new ArrayList<>();fields((View)description(activity.getWindow().getDecorView(),audio?"Sprachanbieter wählen":"Textanbieter wählen").getParent(),out);return out;}
    void select(boolean audio,String label)throws Exception{
        main(()->description(activity.getWindow().getDecorView(),audio?"Sprachanbieter wählen":"Textanbieter wählen").performClick());settle();
        for(int i=0;i<50;i++){android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();if(root!=null)for(android.view.accessibility.AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(label))if(label.contentEquals(n.getText()==null?"":n.getText())){android.graphics.Rect r=new android.graphics.Rect();n.getBoundsInScreen(r);long t=SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(t,t,0,r.centerX(),r.centerY(),0),up=MotionEvent.obtain(t,t+50,1,r.centerX(),r.centerY(),0);getUiAutomation().injectInputEvent(down,true);getUiAutomation().injectInputEvent(up,true);down.recycle();up.recycle();settle();return;}Thread.sleep(100);}throw new AssertionError("Provider choice missing: "+label);
    }
    Intent intent(String cls){return new Intent().setClassName(getTargetContext().getPackageName(),"de.sascha.voice."+cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);}
    void settle()throws Exception{Thread.sleep(350);waitForIdleSync();}
    void tapId(String name)throws Exception{main(()->{int id=getTargetContext().getResources().getIdentifier(name,"id",getTargetContext().getPackageName());View v=activity.findViewById(id);check(v!=null&&v.isEnabled(),name+" enabled");v.performClick();});settle();}
    View text(View root,String label){if(root instanceof TextView&&label.contentEquals(((TextView)root).getText()))return root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=text(g.getChildAt(i),label);if(v!=null)return v;}}return null;}
    void tapText(String value)throws Exception{main(()->{View v=text(activity.getWindow().getDecorView(),value);check(v!=null&&v.isEnabled(),value+" available");v.performClick();});settle();}
    void shell(String command)throws Exception{try(ParcelFileDescriptor p=getUiAutomation().executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(p)){byte[] b=new byte[4096];while(in.read(b)!=-1){}}settle();}
    void shot(String name)throws Exception{File dir=getTargetContext().getExternalFilesDir("public-setup");if(dir==null)throw new IOException("Screenshot directory unavailable");dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){Bitmap b=getUiAutomation().takeScreenshot();b.compress(Bitmap.CompressFormat.PNG,100,out);b.recycle();}}
    void state(int expected)throws Exception{main(()->check((Integer)field(activity,"step")==expected,"stays on step "+expected));}
    void allowMicrophone()throws Exception{
        for(int i=0;i<50;i++){android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();if(root!=null)for(String pkg:new String[]{"com.android.permissioncontroller","com.google.android.permissioncontroller"})for(android.view.accessibility.AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId(pkg+":id/permission_allow_foreground_only_button")){if(n.isVisibleToUser()){check(n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK),"microphone granted through Android dialog");settle();return;}}Thread.sleep(100);}throw new AssertionError("Microphone permission dialog missing");
    }
    void selectedActionsHidden()throws Exception{
        for(int i=0;i<60;i++){boolean[] ready={true};main(()->{for(String name:new String[]{"setup_input_permission","ime_choose"}){View v=activity.findViewById(getTargetContext().getResources().getIdentifier(name,"id",getTargetContext().getPackageName()));ready[0]&=!v.isShown()&&!v.isEnabled();}});if(ready[0]){check(true,"activation actions hidden and disabled after Android selection");return;}Thread.sleep(100);}
        throw new AssertionError("activation actions did not update after Android selection");
    }
    void awaitSelection(boolean selected)throws Exception{
        // Android applies `ime set` asynchronously. Wait for the state the app
        // actually observes before testing the completion guard.
        String own=getTargetContext().getPackageName()+"/de.sascha.voice.SparkyInputMethodService";
        for(int i=0;i<80;i++){boolean[] matches={false};main(()->{
            android.view.inputmethod.InputMethodManager manager=activity.getSystemService(android.view.inputmethod.InputMethodManager.class);
            boolean enabled=false;for(android.view.inputmethod.InputMethodInfo info:manager.getEnabledInputMethodList())if(own.equals(info.getId()))enabled=true;
            String current=android.provider.Settings.Secure.getString(activity.getContentResolver(),android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
            matches[0]=(enabled&&own.equals(current))==selected;
        });if(matches[0]){check(true,"Android selection observed: "+selected);return;}Thread.sleep(100);}
        throw new AssertionError("Android keyboard selection did not settle: "+selected);
    }
    public void onCreate(Bundle args){super.onCreate(args);start();}
    public void onStart(){Bundle result=new Bundle();Object vault=null;SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);
        try{
            URL.setURLStreamHandlerFactory(p->"https".equals(p)||"http".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u)throws IOException{throw new IOException("Network forbidden in public setup fixture");}}:null);
            String fallback=android.provider.Settings.Secure.getString(getTargetContext().getContentResolver(),android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
            check(fallback!=null&&!fallback.startsWith(getTargetContext().getPackageName()+"/"),"fixture starts with a different keyboard selected");
            ActivityMonitor setup=addMonitor("de.sascha.voice.SetupActivity",null,false);
            startActivitySync(intent("MainActivity").setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
            activity=waitForMonitorWithTimeout(setup,6000);removeMonitor(setup);check(activity!=null,"first launcher start opens setup");settle();
            vault=field(activity.getApplication(),"vault");check(!(Boolean)call(vault,"hasProviderConfig"),"public install has no account");
            check(!prefs.getBoolean("cloud_consent",false),"no pre-granted cloud consent");shot("01-welcome");
            tapId("setup_next");tapText("KI später einrichten");state(3);
            check(getTargetContext().checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED,"offline setup does not require microphone");
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            selectedActionsHidden();
            shot("02-offline-ready");tapId("setup_next");state(4);
            shell("ime set "+fallback);awaitSelection(false);tapId("setup_finish");state(4);check(!prefs.getBoolean("setup_complete",false),"missing selection never completes or jumps backwards");
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");awaitSelection(true);tapId("setup_finish");check(prefs.getBoolean("setup_complete",false),"offline setup completes");
            setup=addMonitor("de.sascha.voice.SetupActivity",null,false);activity=startActivitySync(intent("MainActivity").setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));settle();check(waitForMonitorWithTimeout(setup,600)==null,"completed launcher does not restart setup");removeMonitor(setup);
            main(()->check(activity.findViewById(getTargetContext().getResources().getIdentifier("nav_settings","id",getTargetContext().getPackageName())).isSelected(),"completed launcher opens selected settings tab"));shot("03-settings");
            tapId("nav_dictate");main(()->check(text(activity.getWindow().getDecorView(),"Tastatur bereit · KI optional")!=null,"offline keyboard is ready without suggesting incomplete setup"));shot("03-offline-keyboard");main(()->activity.finish());
            activity=startActivitySync(intent("SetupActivity").putExtra("providers",true));settle();tapText("Weitere Anbieter & eigene Modelle");
            select(true,"Azure");select(false,"OpenRouter");shot("04-manual-empty");
            main(()->{List<EditText> audio=fields(true),txt=fields(false);
                audio.get(0).setText("fixture-azure-key");audio.get(1).setText("https://fixture.openai.azure.com");audio.get(2).setText("speech-deployment");
                txt.get(0).setText("fixture-router-key");txt.get(2).setText("openai/gpt-4.1");
                check(!txt.get(0).isSaveEnabled(),"credential field excluded from saved view state");
            });
            setup=addMonitor("de.sascha.voice.SetupActivity",null,false);main(()->activity.recreate());activity=waitForMonitorWithTimeout(setup,6000);removeMonitor(setup);check(activity!=null,"setup recreates");settle();
            main(()->{check("fixture-router-key".contentEquals(fields(false).get(0).getText()),"manual credential draft survives recreation in memory");
                check(((TextView)description(activity.getWindow().getDecorView(),"Sprachanbieter wählen")).getText().toString().startsWith("Azure"),"provider selection survives recreation");});
            // Screenshots deliberately omit populated credential fields.
            tapId("setup_next");state(2);check(!prefs.getBoolean("cloud_consent",false)&&!prefs.getBoolean("setup_keyboard_only",true),"adding AI requires separate cloud consent");
            Method get=vault.getClass().getDeclaredMethod("get",String.class);get.setAccessible(true);String saved=(String)get.invoke(vault,"providers");check("AZURE".equals(SavedProviderConfig.selected(saved,true).getString("provider")),"Azure speech route saved");check("OPENROUTER".equals(SavedProviderConfig.selected(saved,false).getString("provider")),"OpenRouter text route saved");
            shot("04-consent");tapId("cloud_consent");tapId("setup_next");tapId("permission_microphone");allowMicrophone();tapId("setup_next");state(4);shot("05-finish");tapId("setup_finish");
            check(prefs.getBoolean("setup_complete",false)&&prefs.getBoolean("cloud_consent",false),"AI setup completes after explicit permission and consent");
            result.putString("status","passed");
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());try{shot("failure");}catch(Exception ignored){}}
        finally{try{if(vault!=null)call(vault,"removeKey");prefs.edit().putBoolean("cloud_consent",false).commit();}catch(Exception e){result.putString("cleanup","failed");}}
        result.putInt("checks",checks);result.putString("passed_checks",String.join("; ",passed));finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
