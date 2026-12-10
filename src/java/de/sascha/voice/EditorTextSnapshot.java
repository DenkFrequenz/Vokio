package de.sascha.voice;

/** Bounded, ephemeral editor context. Never logged, persisted, or sent to a provider. */
final class EditorTextSnapshot {
    private final String before,after;
    private EditorTextSnapshot(String before,String after){this.before=before;this.after=after;}
    static EditorTextSnapshot capture(CharSequence before,CharSequence after){
        if(before==null||after==null)return null;
        return new EditorTextSnapshot(before.toString(),after.toString());
    }
    // Some valid editors implement commitText but expose no surrounding text. Metadata ownership
    // still has to match; reject changes in readable context or in its availability.
    static boolean compatible(EditorTextSnapshot initial,EditorTextSnapshot current){
        return initial==null?current==null:initial.matches(current);
    }
    boolean matches(EditorTextSnapshot current){
        return current!=null&&before.equals(current.before)&&after.equals(current.after);
    }
}
