package de.sascha.voice;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;

/** Native expanding chapter register; settings actions remain owned by their existing screens. */
final class SettingsDeck extends ViewGroup {
    interface Selection { void changed(int group); }
    private final FrameLayout[] panels=new FrameLayout[4];
    private final ScrollView[] pages=new ScrollView[4];
    private final Rail[] rails=new Rail[4];
    private final float[] weights=new float[4];
    private final int[] offsets;
    private final Selection listener;
    private int selected;
    private ValueAnimator motion,slimming;
    /** Closed registers stay visible and selectable but give an opened setting more room. */
    private static final float RAIL=48,SLIM_RAIL=30;
    private float railDp=RAIL;
    private boolean slim;
    void setSlim(boolean value,boolean animate){
        if(slim==value)return;slim=value;if(slimming!=null)slimming.cancel();
        final float from=railDp,to=value?SLIM_RAIL:RAIL;
        if(!animate||!ValueAnimator.areAnimatorsEnabled()||!isLaidOut()){railDp=to;requestLayout();return;}
        slimming=ValueAnimator.ofFloat(from,to);slimming.setDuration(220);slimming.setInterpolator(new android.view.animation.PathInterpolator(.22f,.8f,.22f,1));
        slimming.addUpdateListener(a->{railDp=(Float)a.getAnimatedValue();requestLayout();});slimming.start();
    }
    /** Scroll container of a chapter, for bringing an opened setting into view. */
    ScrollView page(int index){return pages[index];}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    SettingsDeck(Context context,int initial,int[] scrollOffsets,Selection listener){
        super(context);this.listener=listener;offsets=scrollOffsets;selected=Math.max(0,Math.min(3,initial));weights[selected]=1;
        setClipChildren(true);setBackgroundColor(SparkyDesign.BORDER);
        String[] names={"Schreiben","Aussehen","Sprache","Verwalten"};
        for(int i=0;i<4;i++){
            final int n=i;panels[i]=new FrameLayout(context);panels[i].setBackgroundColor(SparkyDesign.SURFACE);panels[i].setClipChildren(true);addView(panels[i]);
            pages[i]=new ScrollView(context);pages[i].setAccessibilityPaneTitle(names[i]);pages[i].setFillViewport(true);pages[i].setNestedScrollingEnabled(true);pages[i].setVerticalScrollBarEnabled(false);pages[i].setSaveEnabled(false);
            pages[i].setOnScrollChangeListener((v,x,y,ox,oy)->offsets[n]=y);panels[i].addView(pages[i]);
            rails[i]=new Rail(context,n,names[i]);panels[i].addView(rails[i]);
            rails[i].setOnClickListener(v->select(n,true));
            rails[i].setOnKeyListener((v,key,e)->{if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){select((n+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:3))%4,true);return true;}return false;});
        }
        updateAccessibility();
    }
    void setPage(int index,View page){pages[index].addView(page,new ScrollView.LayoutParams(-1,-2));int position=offsets[index];pages[index].post(()->pages[index].scrollTo(0,position));}
    void select(int index,boolean animate){
        if(index==selected)return;final boolean moveFocus=rails[index].hasFocus();if(motion!=null)motion.cancel();selected=index;listener.changed(index);updateAccessibility();
        final float[] start=weights.clone();
        if(!animate||!ValueAnimator.areAnimatorsEnabled()){for(int i=0;i<4;i++)weights[i]=i==selected?1:0;requestLayout();if(moveFocus)pages[selected].post(()->pages[selected].requestFocus(View.FOCUS_FORWARD));return;}
        motion=ValueAnimator.ofFloat(0,1);motion.setDuration(480);motion.setInterpolator(new android.view.animation.PathInterpolator(.22f,.8f,.22f,1));
        motion.addUpdateListener(a->{float f=(Float)a.getAnimatedValue();for(int i=0;i<4;i++)weights[i]=start[i]+((i==selected?1:0)-start[i])*f;requestLayout();});motion.start();
        if(moveFocus)pages[selected].postDelayed(()->{if(isAttachedToWindow())pages[selected].requestFocus(View.FOCUS_FORWARD);},490);
    }
    private void updateAccessibility(){for(int i=0;i<4;i++){boolean open=i==selected;pages[i].setVisibility(open?VISIBLE:INVISIBLE);pages[i].setImportantForAccessibility(open?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);rails[i].setVisibility(open?INVISIBLE:VISIBLE);rails[i].setFocusable(!open);panels[i].setSelected(open);}}
    @Override protected void onMeasure(int w,int h){
        int width=MeasureSpec.getSize(w),height=resolveSize(Math.max(dp(280),getMinimumHeight()),h),rail=dp(railDp),extra=Math.max(0,width-4*rail),expanded=rail+extra;
        setMeasuredDimension(width,height);
        for(int i=0;i<4;i++){int panel=rail+Math.round(extra*weights[i]);panels[i].measure(MeasureSpec.makeMeasureSpec(Math.max(rail,panel)-dp(1),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));pages[i].measure(MeasureSpec.makeMeasureSpec(expanded-dp(1),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));rails[i].measure(MeasureSpec.makeMeasureSpec(rail-dp(1),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));}
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){int x=0,rail=dp(railDp),extra=Math.max(0,getWidth()-4*rail);for(int i=0;i<4;i++){int width=i==3?getWidth()-x:rail+Math.round(extra*weights[i]);panels[i].layout(x,0,x+width-dp(1),getHeight());pages[i].layout(0,0,pages[i].getMeasuredWidth(),getHeight());rails[i].layout(0,0,rail-dp(1),getHeight());x+=width;}}
    @Override protected void onDetachedFromWindow(){if(motion!=null)motion.cancel();if(slimming!=null)slimming.cancel();super.onDetachedFromWindow();}
    private final class Rail extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final int number;final String name;
        Rail(Context c,int n,String name){super(c);number=n;this.name=name;setClickable(true);setFocusable(true);setContentDescription(name+" öffnen");setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22d8f499),null,null));}
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);paint.setColor(isFocused()?SparkyDesign.AMBER:SparkyDesign.INK);paint.setTypeface(Typeface.create("sans-serif",0));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(11)*getResources().getConfiguration().fontScale);c.drawText("0"+(number+1),getWidth()/2f,dp(32),paint);c.save();c.translate(getWidth()/2f,dp(66));c.rotate(90);paint.setTextAlign(Paint.Align.LEFT);paint.setTextSize(dp(16)*Math.min(1.35f,getResources().getConfiguration().fontScale));c.drawText(name,0,dp(5),paint);c.restore();paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(getWidth()<dp(40)?20:26));c.drawText("+",getWidth()/2f,getHeight()-dp(20),paint);}
    }
}
