package de.vokio.fixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Verifies the public support actions while intercepting browser intents. No issue is submitted. */
public final class InfoLinksInstrumentation extends PersonalizationInstrumentation {
    volatile Intent opened;
    @Override public void onStart(){
        Bundle out=new Bundle();
        Instrumentation.ActivityMonitor browser=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(Intent.ACTION_VIEW.equals(intent.getAction())){opened=intent;return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null);}
                return null;
            }
        };
        addMonitor(browser);
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            getUiAutomation().setServiceInfo(info);
            main();seek("Info & Kontakt");tap("Info & Kontakt");await("GitHub-Repository");
            opened=null;tap("GitHub-Repository");
            check(opened!=null&&"https://github.com/DenkFrequenz/Vokio".equals(opened.getDataString()),"repository action opens the public Vokio repository");
            opened=null;tap("Fehler melden");
            Uri uri=opened==null?null:opened.getData();
            check(uri!=null&&"https".equals(uri.getScheme())&&"github.com".equals(uri.getHost())&&"/DenkFrequenz/Vokio/issues/new".equals(uri.getPath()),"report action opens Vokio GitHub Issues");
            check(uri!=null&&"bug_report.yml".equals(uri.getQueryParameter("template")),"report action selects the English bug report form");
            String version=getTargetContext().getPackageManager().getPackageInfo(getTargetContext().getPackageName(),0).versionName;
            check(uri!=null&&uri.getQueryParameter("version").startsWith(version)&&uri.getQueryParameter("android").startsWith("Android "),"report pre-fills application and Android versions");
            check(uri!=null&&uri.getQueryParameterNames().size()==3,"report shares only template and version metadata");
            shot("info-contact");out.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable failure){out.putString("status","failed");out.putString("failure",failure.toString());}
        finally{removeMonitor(browser);if(activity!=null){final Activity a=activity;runOnMainSync(a::finish);}}
        out.putString("passed_checks",String.join("; ",passed));out.putString("failed_checks",String.join("; ",failed));
        finish("passed".equals(out.getString("status"))?-1:0,out);
    }
}
