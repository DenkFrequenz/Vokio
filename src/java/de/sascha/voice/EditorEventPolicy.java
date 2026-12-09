package de.sascha.voice;

import java.util.EnumSet;
import android.text.InputType;
final class EditorEventPolicy {
    // Closed diagnostic vocabulary. Never add editor contents or identifiers to logs.
    enum Code {
        capture_no_service, capture_no_method, capture_input_not_started,
        capture_no_window, capture_no_session, capture_editor_changed, capture_unsafe_editor, capture_selection,
        capture_composition, capture_no_connection, captured,
        insert_target_null, insert_owner_changed, insert_current_unavailable,
        editor_changed, session_changed, revision_changed, window_changed, selection_changed,
        dispatched, dispatch_failed,
        revision_input_created, revision_input_start, revision_input_finish, revision_selection,
        revision_focus_event, revision_window_event, revision_text_event,
        revision_accessibility_selection_event, revision_interrupt,
        revision_configuration, revision_dispatch, revision_service_destroy
    }

    static final class Session {
        long epoch;
        boolean active;
        void start(){epoch++;active=true;} // Includes restarting: never reuse a captured target.
        void end(){epoch++;active=false;}
    }

    /** Marker on Vokio's own try-out field; every other Vokio field stays excluded from dictation. */
    static final String TRIAL_FIELD="de.sascha.voice.trial";
    static boolean safeEditor(String pkg,String ownPackage,int inputType,String privateOptions){
        if(pkg!=null&&pkg.equals(ownPackage)&&TRIAL_FIELD.equals(privateOptions))return safeEditor(pkg,null,inputType);
        return safeEditor(pkg,ownPackage,inputType);
    }
    static boolean safeEditor(String pkg,String ownPackage,int inputType){
        if(pkg==null||pkg.equals(ownPackage)||inputType==InputType.TYPE_NULL)return false;
        int cls=inputType&InputType.TYPE_MASK_CLASS,variation=inputType&InputType.TYPE_MASK_VARIATION;
        return !(cls==InputType.TYPE_CLASS_TEXT&&(variation==InputType.TYPE_TEXT_VARIATION_PASSWORD||variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD||variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
            && !(cls==InputType.TYPE_CLASS_NUMBER&&variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }

    // Null means a capturable editor. A window ID is deliberately not a prerequisite.
    static Code captureFailure(boolean started,boolean active,boolean editorMatches,
            boolean safe,int start,int end,int composingStart,int composingEnd,boolean connected){
        if(!started)return Code.capture_input_not_started;
        if(!active)return Code.capture_no_session;
        if(!safe)return Code.capture_unsafe_editor;
        if(!editorMatches)return Code.capture_editor_changed;
        if(start<0||start!=end)return Code.capture_selection;
        if(composingStart>=0||composingEnd>=0)return Code.capture_composition;
        if(!connected)return Code.capture_no_connection;
        return null;
    }

    static EnumSet<Code> targetChanges(Object savedEditor,Object currentEditor,
            long savedEpoch,long currentEpoch,long savedRevision,long currentRevision,
            int savedWindow,int currentWindow,int savedSelection,int currentSelection){
        EnumSet<Code> changes=EnumSet.noneOf(Code.class);
        if(savedEpoch!=currentEpoch)changes.add(Code.session_changed);
        if(savedEditor!=currentEditor)changes.add(Code.editor_changed);
        if(savedRevision!=currentRevision)changes.add(Code.revision_changed);
        // Known IDs are an additional guard, not the primary editor identity.
        if(savedWindow>=0&&currentWindow>=0&&savedWindow!=currentWindow)changes.add(Code.window_changed);
        if(savedSelection!=currentSelection)changes.add(Code.selection_changed);
        return changes;
    }

    static boolean transientSystemOverlay(int type,CharSequence pkg,CharSequence cls,
            int eventWindow,int editorWindow,boolean fullScreen,boolean stableExternalInput){
        // Never suppress focus/text/selection events. Unknown window IDs are allowed
        // only with a live, safe, unchanged InputMethod editor; lifecycle still invalidates.
        return type==32 && "com.android.systemui".contentEquals(pkg==null?"":pkg)
            && "android.widget.FrameLayout".contentEquals(cls==null?"":cls)
            && !fullScreen && stableExternalInput
            && !(editorWindow>=0&&eventWindow>=0&&eventWindow==editorWindow);
    }
}
