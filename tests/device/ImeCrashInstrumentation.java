package de.vokio.fixture;

import android.app.Instrumentation;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.inputmethodservice.InputMethodService;
import java.lang.reflect.Field;

/** Test-only fault injection; never packaged in the released app. */
public final class ImeCrashInstrumentation extends Instrumentation {
    private boolean recent;
    public void onCreate(Bundle args) { super.onCreate(args); recent="true".equals(args.getString("recent"));start(); }
    public void onStart() {
        try {
            Class<?> type=Class.forName("de.sascha.voice.SparkyInputMethodService",true,getTargetContext().getClassLoader());
            Field instance=type.getDeclaredField("instance");instance.setAccessible(true);
            long end=android.os.SystemClock.uptimeMillis()+15000;
            while(android.os.SystemClock.uptimeMillis()<end) {
                final boolean[] ready={false};
                runOnMainSync(()->{try {InputMethodService s=(InputMethodService)instance.get(null);ready[0]=s!=null&&s.isInputViewShown()&&s.getCurrentInputEditorInfo()!=null&&"de.vokio.fixture".equals(s.getCurrentInputEditorInfo().packageName);}catch(Exception e){throw new RuntimeException(e);}});
                if(ready[0]) {
                    getTargetContext().getSharedPreferences("crash_utility",0).edit().putLong("last_crash_timestamp",recent?System.currentTimeMillis():0).commit();
                    Bundle b=new Bundle();b.putString("fault","armed");b.putString("selected",Settings.Secure.getString(getTargetContext().getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD));sendStatus(1,b);
                    new Handler(Looper.getMainLooper()).postDelayed(()->{throw new IllegalStateException("Vokio synthetic IME retention crash");},300);
                    return;
                }
                Thread.sleep(100);
            }
            throw new AssertionError("Vokio IME not visible before fault injection");
        } catch(Throwable t) {Bundle b=new Bundle();b.putString("failure",t.toString());finish(0,b);}
    }
}
