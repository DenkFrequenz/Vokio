package de.sascha.voice;

/** Ownership and input authority, deliberately unrelated to keyboard-view visibility. */
final class FloatingPolicy {
    enum Owner { NONE, NATIVE, APPLICATION }
    static Owner choose(boolean bound,boolean selected,boolean application){
        return bound&&selected?Owner.NATIVE:application?Owner.APPLICATION:Owner.NONE;
    }
    static boolean application(boolean selected,boolean active){return selected||active;}
    static boolean input(boolean bound,boolean selected,boolean started){return bound&&selected&&started;}
}
