package de.sascha.voice;

/** Touch decisions independent of Android; holding is explicit opt-in, never initiated by a drag. */
final class DotGesture {
    enum Action { NONE, TAP, OPEN_PREVIEW, START_HOLD, STOP_HOLD, CANCEL_HOLD }
    private boolean down,drag,holding,canHold;
    private float x,y;
    private long time;
    void down(float x,float y,long now,boolean allowHold){this.x=x;this.y=y;time=now;down=true;drag=false;holding=false;canHold=allowHold;}
    boolean holding(){return holding;}
    boolean dragging(){return drag;}
    Action move(float nx,float ny,float slop){
        if(!down)return Action.NONE;
        if(Math.hypot(nx-x,ny-y)>slop){drag=true;canHold=false;if(holding){holding=false;return Action.CANCEL_HOLD;}}
        return Action.NONE;
    }
    Action hold(){if(down&&!drag&&canHold&&!holding){holding=true;return Action.START_HOLD;}return Action.NONE;}
    Action up(long now){
        if(!down)return Action.NONE;down=false;
        if(holding){holding=false;return Action.STOP_HOLD;}
        if(drag)return Action.NONE;
        if(!canHold&&now-time>=600)return Action.OPEN_PREVIEW;
        return Action.TAP;
    }
    Action cancel(){boolean wasHolding=holding;down=false;holding=false;canHold=false;return wasHolding?Action.CANCEL_HOLD:Action.NONE;}
}
