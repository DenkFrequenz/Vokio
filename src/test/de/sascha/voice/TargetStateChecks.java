package de.sascha.voice;

import java.util.EnumSet;
import de.sascha.voice.EditorEventPolicy.Code;

/** Host checks of the production comparison, not an Android editor simulation. */
public final class TargetStateChecks {
    private static int count;
    private static final Object EDITOR=new Object();
    private static void expect(EnumSet<Code> actual,Code... expected){
        count++;
        EnumSet<Code> wanted=EnumSet.noneOf(Code.class);
        for(Code code:expected)wanted.add(code);
        if(!actual.equals(wanted))throw new AssertionError("Target check "+count);
    }
    private static EnumSet<Code> changed(Object current,long revision,int window,int selection){
        return EditorEventPolicy.targetChanges(EDITOR,current,1,1,7,revision,3,window,4,selection);
    }
    public static void main(String[] args){
        expect(changed(EDITOR,7,3,4));
        expect(changed(new Object(),7,3,4),Code.editor_changed);
        expect(changed(EDITOR,8,3,4),Code.revision_changed);
        expect(changed(EDITOR,7,5,4),Code.window_changed);
        expect(changed(EDITOR,7,3,5),Code.selection_changed);
        // Selection returning to the original offset must not erase intervening revision.
        expect(changed(EDITOR,9,3,4),Code.revision_changed);
        expect(changed(EDITOR,8,5,4),Code.revision_changed,Code.window_changed);
        expect(changed(new Object(),8,3,4),Code.editor_changed,Code.revision_changed);
        expect(changed(new Object(),8,5,5),Code.editor_changed,Code.revision_changed,
                Code.window_changed,Code.selection_changed);
        // Equal metadata-like objects still do not establish editor identity.
        Object a=new String("synthetic"),b=new String("synthetic");
        expect(EditorEventPolicy.targetChanges(a,b,1,1,7,7,3,3,4,4),Code.editor_changed);
        // Fresh capture comparisons are not poisoned by a prior diagnostic result.
        EnumSet<Code> first=changed(EDITOR,8,3,4);first.clear();
        expect(changed(EDITOR,8,3,4),Code.revision_changed);
        expect(changed(EDITOR,7,3,4));
        System.out.println(count+" focused target-state checks passed (host only)");
    }
}
