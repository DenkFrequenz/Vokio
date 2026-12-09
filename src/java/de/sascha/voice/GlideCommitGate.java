package de.sascha.voice;
/** UI-thread generation gate: expected keyboard commits may continue; external edits invalidate pending work. */
public final class GlideCommitGate {
    private long generation;private boolean visible;
    public long token(){return generation;}
    public void invalidate(){generation++;}
    public void show(){generation++;visible=true;}
    public void hide(){generation++;visible=false;}
    public boolean accepts(long token){return visible&&generation==token;}
}
