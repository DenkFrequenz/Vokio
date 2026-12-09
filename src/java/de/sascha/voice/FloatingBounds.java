package de.sascha.voice;

/** Pixel geometry shared by actual overlay and host tests. Coordinates use full current WindowMetrics. */
final class FloatingBounds {
    final int left,top,right,bottom;
    FloatingBounds(int l,int t,int r,int b,int il,int it,int ir,int ib){
        left=l+Math.max(0,il);top=t+Math.max(0,it);right=Math.max(left,r-Math.max(0,ir));bottom=Math.max(top,b-Math.max(0,ib));
    }
    int width(){return right-left;}int height(){return bottom-top;}
    boolean fits(int size){return width()>=size&&height()>=size;}
    int x(int value,int size){return Math.max(left,Math.min(value,right-size));}
    int y(int value,int size){return Math.max(top,Math.min(value,bottom-size));}
    int restoreX(float fraction,int size){return x(left+Math.round(valid(fraction)*Math.max(0,width()-size)),size);}
    int restoreY(float fraction,int size){return y(top+Math.round(valid(fraction)*Math.max(0,height()-size)),size);}
    float fractionX(int x,int size){return valid((x-left)/(float)Math.max(1,width()-size));}
    float fractionY(int y,int size){return valid((y-top)/(float)Math.max(1,height()-size));}
    private static float valid(float f){return Float.isNaN(f)||Float.isInfinite(f)?0.5f:Math.max(0,Math.min(1,f));}
}
