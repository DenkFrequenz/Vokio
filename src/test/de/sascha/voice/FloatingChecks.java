package de.sascha.voice;

/** Actual geometry/owner/gesture/session policies only. No Android window or receiver simulation claimed. */
public final class FloatingChecks {
    private static int checks;
    private static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    private static void inside(FloatingBounds b,int x,int y,int size){check(x>=b.left&&y>=b.top&&x+size<=b.right&&y+size<=b.bottom,"fully inside usable bounds");}
    public static void main(String[] args){
        for(FloatingBounds b:new FloatingBounds[]{
            new FloatingBounds(0,0,2560,1600,0,32,0,64),
            new FloatingBounds(0,0,1600,900,0,24,96,0),
            new FloatingBounds(50,30,650,350,28,24,0,64),
            new FloatingBounds(0,0,360,640,0,32,0,48),
            new FloatingBounds(0,0,640,320,0,20,72,0)}){
            check(b.fits(52),"dot fits");
            for(int x:new int[]{-999,0,200,99999})for(int y:new int[]{-999,0,300,99999})inside(b,b.x(x,52),b.y(y,52),52);
            int width=Math.min(320,b.width()),height=Math.min(440,b.height());inside(b,b.x(10000,width),b.y(10000,height),Math.min(width,height));
            check(b.x(9999,width)+width<=b.right&&b.y(9999,height)+height<=b.bottom,"popup right/bottom including navigation and short landscape");
            for(float fraction:new float[]{0,.35f,.86f,1,Float.NaN,Float.POSITIVE_INFINITY})inside(b,b.restoreX(fraction,52),b.restoreY(fraction,52),52);
            int x=b.restoreX(.86f,52),y=b.restoreY(.35f,52);
            check(Math.abs(b.restoreX(b.fractionX(x,52),52)-x)<=1&&Math.abs(b.restoreY(b.fractionY(y,52),52)-y)<=1,"position round trip");
        }
        check(!new FloatingBounds(0,0,40,70,0,20,0,20).fits(52),"hide instead of clipped dot in unusably tiny window");
        check(FloatingPolicy.choose(true,true,true)==FloatingPolicy.Owner.NATIVE,"native preferred, one owner");
        check(FloatingPolicy.choose(false,true,true)==FloatingPolicy.Owner.ACCESSIBILITY,"unbound native cannot own");
        check(FloatingPolicy.choose(true,false,true)==FloatingPolicy.Owner.ACCESSIBILITY,"keyboard switched optional access fallback");
        check(FloatingPolicy.choose(false,false,false)==FloatingPolicy.Owner.NONE,"no keepalive service");
        check(FloatingPolicy.choose(true,true,false)==FloatingPolicy.Owner.NATIVE,"accessibility off works");
        check(FloatingPolicy.input(true,true,true),"bound selected started authority independent of input view");
        check(!FloatingPolicy.input(false,true,true)&&!FloatingPolicy.input(true,false,true)&&!FloatingPolicy.input(true,true,false),"binding/selection/start all mandatory");
        DotGesture g=new DotGesture();g.down(10,10,0,false);check(g.up(100)==DotGesture.Action.TAP,"tap");
        g.down(10,10,0,false);g.move(90,50,8);check(g.up(200)==DotGesture.Action.NONE,"drag never starts");
        g.down(10,10,0,false);check(g.up(700)==DotGesture.Action.OPEN_PREVIEW,"long press controls");
        g.down(10,10,0,true);check(g.hold()==DotGesture.Action.START_HOLD,"opt-in hold");check(g.up(800)==DotGesture.Action.STOP_HOLD,"release stop");
        g.down(10,10,0,true);g.hold();check(g.move(80,10,8)==DotGesture.Action.CANCEL_HOLD,"drag while holding cancels without upload");check(g.up(900)==DotGesture.Action.NONE,"no tap after hold-drag");
        g.down(0,0,0,true);g.move(20,0,8);check(g.hold()==DotGesture.Action.NONE,"drag blocks delayed hold");g.cancel();
        Object editor=new Object();ImeTargetSession s=new ImeTargetSession();s.start(editor,5,5);s.show();s.anchor(5,5,-1);
        ImeTargetSession.Target original=s.capture(editor,true,true);check(original!=null,"zero-height view does not remove safe metadata channel");
        s.hide();s.show();check(!s.consume(original,editor,true,true),"hide invalidates previous capture");
        check(s.capture(editor,true,true)==null,"composition unknown after hide");s.anchor(5,5,-1);ImeTargetSession.Target fresh=s.capture(editor,true,true);check(s.consume(fresh,editor,true,true),"fresh metadata target available while bound despite hidden visual view");
        for(String change:new String[]{"finish","restart","selection","composition","editor","password"}){
            s=new ImeTargetSession();s.start(editor,5,5);s.show();s.anchor(5,5,-1);ImeTargetSession.Target saved=s.capture(editor,true,true);Object current=editor;boolean safe=true;
            if(change.equals("finish"))s.finish();if(change.equals("restart")){s.start(editor,5,5);s.show();s.anchor(5,5,-1);}
            if(change.equals("selection")){s.selection(6,6,-1,-1);s.selection(5,5,-1,-1);}if(change.equals("composition"))s.anchor(5,5,0);
            if(change.equals("editor"))current=new Object();if(change.equals("password"))safe=false;
            final boolean dispatch=s.consume(saved,current,safe,true);final int[] calls={0,0};
            TextDelivery.Outcome result=new TextDelivery.Once().run(true,new TextDelivery.Port(){public boolean dispatch(){if(dispatch)calls[0]++;return dispatch;}public boolean copy(){calls[1]++;return true;}});
            check(result==TextDelivery.Outcome.COPIED&&calls[0]==0&&calls[1]==1,"invalid target -> clipboard: "+change);
        }
        check(ImeTargetSession.cancelRecording(4,4,"recording")&&!ImeTargetSession.cancelRecording(4,5,"recording")&&!ImeTargetSession.cancelRecording(4,4,"processing"),"only own active microphone cancellation; processing no auto retry");
        System.out.println(checks+" floating geometry/owner/gesture/channel checks PASS; no Android window or microphone proof");
    }
}
