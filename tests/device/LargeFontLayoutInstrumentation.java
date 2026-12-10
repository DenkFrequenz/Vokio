package de.vokio.fixture;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;

/** Run in a fresh process after the host sets font_scale; never changes configuration mid-instrumentation. */
public final class LargeFontLayoutInstrumentation extends TypingInstrumentation {
    AccessibilityNodeInfo button(AccessibilityNodeInfo n,String label){if(n==null)return null;if(n.isVisibleToUser()&&n.isClickable()&&label.contentEquals(n.getText()==null?"":n.getText()))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=button(n.getChild(i),label);if(found!=null)return found;}return null;}
    void nav(String label)throws Exception{getUiAutomation().clearCache();AccessibilityNodeInfo n=button(getUiAutomation().getRootInActiveWindow(),label);if(n==null||!n.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Missing navigation: "+label);Thread.sleep(600);}
    @Override public void onStart(){Bundle out=new Bundle();Activity a=null;
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            a=startActivitySync(getTargetContext().getPackageManager().getLaunchIntentForPackage(getTargetContext().getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));waitForIdleSync();Thread.sleep(700);
            // Starting instrumentation stops the target process; Android may select its fallback IME then.
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            check(a.getResources().getConfiguration().fontScale>=1.2f,"large font is applied to the activity resources");shot("settings-large-font");
            tap("Sprache & KI");shot("voice-settings-large-font");seek("In Android verwalten");shot("voice-settings-large-font-permissions");
            shell("input keyevent 4");Thread.sleep(500);nav("Verlauf");Thread.sleep(700);check(node("Noch keine Diktate",false)!=null,"fresh installation shows the empty history state");shot("history-empty-large-font");
            nav("Diktieren");shot("dictation-home-large-font");tap("Tastatur ausprobieren");for(int i=0;i<60&&node("a",true)==null&&node("A",true)==null;i++)Thread.sleep(150);check(node("a",true)!=null||node("A",true)!=null,"trial field opens the real keyboard");shot("dictation-trial-large-font");shell("input keyevent 4");Thread.sleep(400);
            a=startActivitySync(new Intent().setClassName(getTargetContext(),"de.sascha.voice.SetupActivity").putExtra("step",3).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(600);shot("setup-permissions-large-font");seek("Benachrichtigungen · optional");shot("setup-permissions-large-font-bottom");
            check(node("Weiter zum Start",false)!=null,"setup action remains reachable at large font");
            out.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable failure){out.putString("status","failed");out.putString("failure",failure.getClass().getSimpleName());out.putString("location",java.util.Arrays.toString(failure.getStackTrace()));try{shot("layout-failure");}catch(Exception ignored){}}
        finally{if(a!=null){final Activity last=a;runOnMainSync(last::finish);}}
        out.putString("passed_checks",String.join("; ",passed));out.putString("failed_checks",String.join("; ",failed));finish("passed".equals(out.getString("status"))?-1:0,out);
    }
}
