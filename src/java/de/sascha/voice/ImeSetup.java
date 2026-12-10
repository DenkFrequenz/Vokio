package de.sascha.voice;

import android.content.*;
import android.provider.Settings;
import android.view.inputmethod.*;

/** Read-only Android IME state. Enabling and selecting are always explicit system UI actions. */
final class ImeSetup {
    enum State { DISABLED, ENABLED, SELECTED, UNKNOWN }
    static State state(Context context){
        try{
            InputMethodManager manager=context.getSystemService(InputMethodManager.class);
            ComponentName component=new ComponentName(context,SparkyInputMethodService.class);
            String ownId=null;
            for(InputMethodInfo info:manager.getEnabledInputMethodList()){
                if(component.equals(info.getComponent())){ownId=info.getId();break;}
            }
            if(ownId==null)return State.DISABLED;
            String selected=Settings.Secure.getString(context.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
            if(selected==null)return State.UNKNOWN;
            return ownId.equals(selected)?State.SELECTED:State.ENABLED;
        }catch(RuntimeException inaccessible){return State.UNKNOWN;}
    }
    static boolean enabled(Context context){State s=state(context);return s==State.ENABLED||s==State.SELECTED;}
    static String label(State state){
        switch(state){case SELECTED:return "Aktiviert und als Standard ausgewählt";
            case ENABLED:return "Aktiviert · jetzt als Tastatur auswählen";
            case DISABLED:return "Noch nicht in Android aktiviert";
            default:return "Status nicht lesbar · in Android prüfen";}
    }
    static void picker(Context context){context.getSystemService(InputMethodManager.class).showInputMethodPicker();}
}
