package de.vokio.fixture;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.*;
import java.util.*;

/** Real release Compose screens and system input; no added app test entry point or saved subtype. */
public final class DropdownInstrumentation extends Instrumentation {
    Activity activity;int checks;String variant;
    void check(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
    public void onCreate(Bundle args){super.onCreate(args);variant=args.getString("variant","phone");start();}
    AccessibilityNodeInfo root(){getUiAutomation().clearCache();for(int i=0;i<50;i++){AccessibilityNodeInfo r=getUiAutomation().getRootInActiveWindow();if(r!=null)return r;SystemClock.sleep(100);}throw new AssertionError("No active window after accessibility connection");}
    AccessibilityNodeInfo findNode(AccessibilityNodeInfo n,String text){if(n==null)return null;for(int i=n.getChildCount()-1;i>=0;i--){AccessibilityNodeInfo child=findNode(n.getChild(i),text);if(child!=null)return child;}if(n.isVisibleToUser()&&(text.contentEquals(n.getText()==null?"":n.getText())||text.contentEquals(n.getContentDescription()==null?"":n.getContentDescription())))return n;return null;}
    AccessibilityNodeInfo find(String text){return findNode(root(),text);}
    void dumpNode(AccessibilityNodeInfo n,StringBuilder out,int depth){if(n==null)return;out.append(depth).append(" ").append(n.getClassName()).append(" text=").append(n.getText()).append(" desc=").append(n.getContentDescription()).append(" visible=").append(n.isVisibleToUser()).append("\n");for(int i=0;i<n.getChildCount();i++)dumpNode(n.getChild(i),out,depth+1);}
    boolean scroll(AccessibilityNodeInfo n){if(n.isScrollable()&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null&&scroll(c))return true;}return false;}
    AccessibilityNodeInfo seek(String text)throws Exception{for(int i=0;i<25;i++){AccessibilityNodeInfo n=find(text);if(n!=null)return n;if(!scroll(root()))Thread.sleep(100);Thread.sleep(700);}throw new AssertionError("Missing visible text: "+text);}
    void point(int x,int y)throws Exception{long t=SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0),up=MotionEvent.obtain(t,t+50,MotionEvent.ACTION_UP,x,y,0);down.setSource(InputDevice.SOURCE_TOUCHSCREEN);up.setSource(InputDevice.SOURCE_TOUCHSCREEN);getUiAutomation().injectInputEvent(down,true);getUiAutomation().injectInputEvent(up,true);down.recycle();up.recycle();Thread.sleep(350);waitForIdleSync();}
    void tap(String text)throws Exception{AccessibilityNodeInfo n=seek(text);while(n!=null){if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){checks++;Thread.sleep(450);waitForIdleSync();return;}n=n.getParent();}throw new AssertionError("No clickable ancestor: "+text);}
    String label(String id){return getTargetContext().getString(getTargetContext().getResources().getIdentifier(id,"string",getTargetContext().getPackageName()));}
    void shot(String name)throws Exception{File dir=new File(getTargetContext().getExternalFilesDir("dropdown-tests"),variant);dir.mkdirs();Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    void launch(String route)throws Exception{Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse("ui://florisboard/"+route)).addCategory(Intent.CATEGORY_BROWSABLE).setClassName(getTargetContext(),"dev.patrickgold.florisboard.app.FlorisAppActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);activity=startActivitySync(intent);Thread.sleep(1600);waitForIdleSync();}
    public void onStart(){Bundle result=new Bundle();
        // Capture the linkage error on the old APK without producing persistent app crash files.
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{android.util.Log.e("VokioDropdownTest","Uncaught release UI error",error);android.os.Process.killProcess(android.os.Process.myPid());});
        try{
            getUiAutomation();
            launch("settings/localization/subtype/add");
            tap(getTargetContext().getString(android.R.string.cancel));
            check(seek(label("settings__localization__subtype_add_title"))!=null,"subtype editor rendered");shot("01-editor");
            tap("Latin");check(seek("Chinese shape-based")!=null,"provider dropdown opened");shot("02-provider-menu");tap("Chinese shape-based");check(find("Chinese shape-based")!=null,"provider selection applied");
            tap("Chinese shape-based");tap("Latin");check(find("Latin")!=null,"provider selection restored");
            // Reopen from the top to reach the first layout field without changing persisted preferences.
            runOnMainSync(()->activity.finish());launch("settings/localization/subtype/add");tap(getTargetContext().getString(android.R.string.cancel));
            Rect b=new Rect();seek(label("settings__localization__subtype_characters_layout")).getBoundsInScreen(b);
            point(b.centerX(),b.bottom+Math.round(32*getTargetContext().getResources().getDisplayMetrics().density));
            tap("QWERTZ");check(find("QWERTZ")!=null,"QWERTZ layout selected");shot("03-layout-selected");
            tap("QWERTZ");tap("QWERTY");check(find("QWERTY")!=null,"layout selection changes again");
            runOnMainSync(()->activity.finish());
            for(String page:new String[]{"settings/localization","settings/keyboard","settings/typing","settings/theme"}){launch(page);check(!activity.isFinishing(),"settings page rendered: "+page);shot(page.substring(page.lastIndexOf('/')+1));runOnMainSync(()->activity.finish());}
            result.putString("status","passed");
        }catch(Throwable e){try{shot("failure");StringBuilder tree=new StringBuilder();dumpNode(root(),tree,0);File dir=new File(getTargetContext().getExternalFilesDir("dropdown-tests"),variant);try(FileWriter w=new FileWriter(new File(dir,"tree.txt"))){w.write(tree.toString());}}catch(Exception ignored){}result.putString("status","failed");result.putString("failure",e.toString());}
        finally{if(activity!=null)runOnMainSync(()->activity.finish());}
        result.putInt("checks",checks);finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
