package de.sascha.voice;

/** Actual shared palette/state/motion rules; no Android rendering or lifecycle simulation. */
public final class SparkyDesignChecks {
    private static int checks;
    private static void expect(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static double channel(int v){double c=v/255.;return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    private static double luminance(int c){return .2126*channel((c>>16)&255)+.7152*channel((c>>8)&255)+.0722*channel(c&255);}
    private static void contrast(String name,int fg,int bg,double minimum){
        double a=luminance(fg),b=luminance(bg),ratio=(Math.max(a,b)+.05)/(Math.min(a,b)+.05);
        expect(ratio>=minimum,name+" contrast "+ratio+" < "+minimum);
        System.out.printf(java.util.Locale.ROOT,"contrast %s %.2f:1 PASS (>=%.1f)%n",name,ratio,minimum);
    }
    public static void main(String[] args){
        for(int bg:new int[]{SparkyDesign.BACKGROUND,SparkyDesign.SURFACE,SparkyDesign.SURFACE_TOP,SparkyDesign.RAISED,SparkyDesign.PAPER,SparkyDesign.WARNING}){
            contrast("ink/"+Integer.toHexString(bg),SparkyDesign.INK,bg,4.5);
            contrast("muted/"+Integer.toHexString(bg),SparkyDesign.MUTED,bg,4.5);
            contrast("amber/"+Integer.toHexString(bg),SparkyDesign.AMBER,bg,4.5);
            contrast("coral/"+Integer.toHexString(bg),SparkyDesign.CORAL,bg,4.5);
        }
        for(int bg:new int[]{SparkyDesign.AMBER,SparkyDesign.AMBER_END,SparkyDesign.CORAL,SparkyDesign.CORAL_END})
            contrast("primary gradient endpoint/"+Integer.toHexString(bg),SparkyDesign.BUTTON_INK,bg,4.5);
        contrast("secondary control edge",SparkyDesign.CONTROL_BORDER,SparkyDesign.RAISED,3);
        contrast("key field edge",SparkyDesign.CONTROL_BORDER,SparkyDesign.PAPER,3);
        contrast("disabled text (voluntary)",SparkyDesign.DISABLED_INK,SparkyDesign.DISABLED,4.5);
        expect(SparkyDesign.state("recording",true,true)==SparkyDesign.State.RECORDING,"actual recording overrides old text/recovery");
        expect(SparkyDesign.state("starting",false,false)==SparkyDesign.State.STARTING,"starting");
        expect(SparkyDesign.state("processing",true,true)==SparkyDesign.State.PROCESSING,"actual processing");
        expect(SparkyDesign.state("idle",false,false)==SparkyDesign.State.READY,"idle");
        expect(SparkyDesign.state("idle",true,false)==SparkyDesign.State.RESULT,"result");
        expect(SparkyDesign.state("idle",true,true)==SparkyDesign.State.ATTENTION,"pending recovery attention");
        for(SparkyDesign.State state:SparkyDesign.State.values()){
            boolean relevant=state==SparkyDesign.State.RECORDING||state==SparkyDesign.State.PROCESSING||state==SparkyDesign.State.STARTING;
            expect(SparkyDesign.motion(state,true,true,true,true,true)==relevant,"only active work animates");
            for(int missing=0;missing<5;missing++)
                expect(!SparkyDesign.motion(state,missing!=0,missing!=1,missing!=2,missing!=3,missing!=4),"pause/detach/clip/focus/reduced-motion gate");
            expect(!SparkyDesign.caption(state).isEmpty(),"state caption");
        }
        System.out.println(checks+" design checks PASS; no device/lifecycle/visual acceptance claimed");
    }
}
