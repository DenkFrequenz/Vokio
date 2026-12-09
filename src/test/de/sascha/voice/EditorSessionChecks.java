package de.sascha.voice;

import android.text.InputType;
import java.util.EnumSet;
import de.sascha.voice.EditorEventPolicy.Code;

/** Host tests of the production policy/session state; no Android execution. */
public final class EditorSessionChecks {
    private static int count;
    private static final Object EDITOR=new Object();
    private static void check(boolean value){count++;if(!value)throw new AssertionError("Session check "+count);}
    private static Code capture(boolean started,boolean active,boolean sameEditor,boolean safe,
            int start,int end,int cs,int ce,boolean connection){
        return EditorEventPolicy.captureFailure(started,active,sameEditor,safe,start,end,cs,ce,connection);
    }
    private static EnumSet<Code> changes(long epoch,long currentEpoch,long revision,long currentRevision,
            int window,int currentWindow,int selection,int currentSelection){
        return EditorEventPolicy.targetChanges(EDITOR,EDITOR,epoch,currentEpoch,revision,currentRevision,
                window,currentWindow,selection,currentSelection);
    }
    private static boolean overlay(int type,String pkg,String cls,int eventWindow,int editorWindow,
            boolean fullscreen,boolean stable){
        return EditorEventPolicy.transientSystemOverlay(type,pkg,cls,eventWindow,editorWindow,fullscreen,stable);
    }
    public static void main(String[] args){
        EditorEventPolicy.Session session=new EditorEventPolicy.Session();
        check(!session.active);
        session.start();long capturedEpoch=session.epoch;
        check(session.active);
        check(capture(true,session.active,true,true,4,4,-1,-1,true)==null);
        check(changes(capturedEpoch,session.epoch,7,7,-1,-1,4,4).isEmpty());
        check(changes(capturedEpoch,session.epoch,7,7,-1,3,4,4).isEmpty());
        check(changes(capturedEpoch,session.epoch,7,7,3,-1,4,4).isEmpty());
        check(changes(capturedEpoch,session.epoch,7,7,3,5,4,4).contains(Code.window_changed));
        // Restart in the same editor is a new epoch, even if all other metadata matches.
        session.start();check(session.active&&session.epoch!=capturedEpoch);
        check(changes(capturedEpoch,session.epoch,7,7,-1,-1,4,4).contains(Code.session_changed));
        capturedEpoch=session.epoch;session.end();
        check(!session.active&&session.epoch!=capturedEpoch);
        check(capture(true,session.active,true,true,4,4,-1,-1,true)==Code.capture_no_session);
        check(changes(capturedEpoch,session.epoch,7,7,-1,-1,4,4).contains(Code.session_changed));
        // Each end (finish/interrupt/destroy) invalidates, including repeated end.
        long ended=session.epoch;session.end();check(!session.active&&session.epoch!=ended);
        check(capture(false,true,true,true,4,4,-1,-1,true)==Code.capture_input_not_started);
        check(capture(true,true,false,true,4,4,-1,-1,true)==Code.capture_editor_changed);
        check(capture(true,true,true,false,4,4,-1,-1,true)==Code.capture_unsafe_editor);
        check(capture(true,true,true,true,-1,-1,-1,-1,true)==Code.capture_selection);
        check(capture(true,true,true,true,4,8,-1,-1,true)==Code.capture_selection);
        check(capture(true,true,true,true,4,4,0,4,true)==Code.capture_composition);
        check(capture(true,true,true,true,4,4,-1,4,true)==Code.capture_composition);
        check(capture(true,true,true,true,4,4,-1,-1,false)==Code.capture_no_connection);
        check(changes(1,1,7,8,-1,-1,4,4).contains(Code.revision_changed)); // Text/focus edit.
        check(changes(1,1,7,9,-1,-1,4,4).contains(Code.revision_changed)); // Cursor/composition moved back.
        check(changes(1,1,7,7,-1,-1,4,5).contains(Code.selection_changed));
        check(EditorEventPolicy.targetChanges(EDITOR,new Object(),1,1,7,7,-1,-1,4,4).contains(Code.editor_changed));
        check(EditorEventPolicy.safeEditor("external","own",InputType.TYPE_CLASS_TEXT));
        for(int type:new int[]{InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD,InputType.TYPE_NULL}){
            boolean safe=EditorEventPolicy.safeEditor("external","own",type);
            check(!safe&&capture(true,true,true,safe,4,4,-1,-1,true)==Code.capture_unsafe_editor);
        }
        check(!EditorEventPolicy.safeEditor(null,"own",InputType.TYPE_CLASS_TEXT));
        check(!EditorEventPolicy.safeEditor("own","own",InputType.TYPE_CLASS_TEXT));
        check(overlay(32,"com.android.systemui","android.widget.FrameLayout",-1,-1,false,true));
        check(overlay(32,"com.android.systemui","android.widget.FrameLayout",5,-1,false,true));
        check(overlay(32,"com.android.systemui","android.widget.FrameLayout",-1,3,false,true));
        check(overlay(32,"com.android.systemui","android.widget.FrameLayout",5,3,false,true));
        check(!overlay(32,"com.android.systemui","android.widget.FrameLayout",3,3,false,true));
        check(!overlay(32,"com.android.systemui","android.widget.FrameLayout",-1,-1,true,true));
        check(!overlay(32,"com.android.systemui","android.widget.FrameLayout",-1,-1,false,false));
        for(int type:new int[]{8,16,8192})check(!overlay(type,"com.android.systemui","android.widget.FrameLayout",-1,-1,false,true));
        check(!overlay(32,"other","android.widget.FrameLayout",-1,-1,false,true));
        check(!overlay(32,"com.android.systemui","android.app.Dialog",-1,-1,false,true));
        check(!overlay(32,null,"android.widget.FrameLayout",-1,-1,false,true));
        check(!overlay(32,"com.android.systemui",null,-1,-1,false,true));
        System.out.println(count+" focused editor-session checks passed; host policy only, no Android run");
    }
}
