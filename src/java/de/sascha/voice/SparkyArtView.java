package de.sascha.voice;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Original procedural illustration. Motion represents state, never measured sound levels. */
final class SparkyArtView extends View {
    static final int ORB=0,HISTORY=1,TEXT=2,ATTENTION=3;
    private final int kind;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private SparkyDesign.State state=SparkyDesign.State.READY;
    private boolean active;
    private float cycle;
    private ValueAnimator animator;
    private RadialGradient halo,orb;
    private final Rect visibleRect=new Rect();
    SparkyArtView(Context context,int kind){
        super(context);this.kind=kind;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);setClickable(false);
        addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or_,ob)->reconcile());
    }
    void setState(SparkyDesign.State value){if(state!=value){state=value;invalidate();}reconcile();}
    void setActive(boolean value){active=value;reconcile();}
    void refreshVisibility(){reconcile();}
    private void reconcile(){
        boolean run=kind==ORB&&SparkyDesign.motion(state,active,isAttachedToWindow(),isShown()&&getWindowVisibility()==VISIBLE&&getGlobalVisibleRect(visibleRect),hasWindowFocus(),ValueAnimator.areAnimatorsEnabled());
        if(!run){stop();return;}
        if(animator!=null)return;
        animator=ValueAnimator.ofFloat(0f,1f);animator.setDuration(2800);animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a->{
            if(!ValueAnimator.areAnimatorsEnabled()){stop();return;}
            cycle=(Float)a.getAnimatedValue();invalidate();
        });animator.start();
    }
    private void stop(){
        if(animator!=null){ValueAnimator old=animator;animator=null;old.cancel();old.removeAllUpdateListeners();}
        if(cycle!=0){cycle=0;invalidate();}
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();reconcile();}
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
    @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);reconcile();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);reconcile();}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);reconcile();}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        // Fixed normalized canvas; shader creation stays outside the frame loop.
        halo=new RadialGradient(160,78,92,new int[]{0x45edaa70,0x18edaa70,0x00edaa70},new float[]{0,.48f,1},Shader.TileMode.CLAMP);
        orb=new RadialGradient(148,56,67,new int[]{0xff6e5548,0xff3b3333,0xff23242b},new float[]{0,.6f,1},Shader.TileMode.CLAMP);
    }
    private void stroke(int color,float width){paint.setShader(null);paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);}
    private void fill(int color){paint.setShader(null);paint.setColor(color);paint.setStyle(Paint.Style.FILL);}
    private void spark(Canvas c,float x,float y,float r,int color){fill(color);path.reset();path.moveTo(x,y-r);path.lineTo(x+r*.28f,y-r*.28f);path.lineTo(x+r,y);path.lineTo(x+r*.28f,y+r*.28f);path.lineTo(x,y+r);path.lineTo(x-r*.28f,y+r*.28f);path.lineTo(x-r,y);path.lineTo(x-r*.28f,y-r*.28f);path.close();c.drawPath(path,paint);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float scale=Math.min(getWidth()/320f,getHeight()/156f);
        c.save();c.translate((getWidth()-320*scale)/2,(getHeight()-156*scale)/2);c.scale(scale,scale);
        if(kind!=ORB){drawCompanion(c);c.restore();return;}
        int accent=state==SparkyDesign.State.RECORDING||state==SparkyDesign.State.ATTENTION?SparkyDesign.CORAL:SparkyDesign.AMBER;
        fill(accent);paint.setShader(halo);c.drawCircle(160,78,92,paint);paint.setShader(null);
        // Quiet etched orbit/waves, explicitly decorative rather than a sound meter.
        stroke(0xff595052,1);c.drawArc(22,45,298,111,195,143,false,paint);c.drawArc(12,32,308,124,15,125,false,paint);
        stroke(0xff746055,1);c.drawArc(54,25,266,131,170,82,false,paint);
        spark(c,44,65,4,0xffa38770);spark(c,276,91,5,accent);spark(c,241,31,3,SparkyDesign.MUTED);
        fill(SparkyDesign.PAPER);c.drawOval(121,127,199,136,paint);
        float breath=(float)Math.sin(cycle*Math.PI*2)*1.3f;
        c.save();c.translate(160,78);c.scale(1+breath*.007f,1+breath*.007f);c.translate(-160,-78);
        fill(accent);paint.setShader(orb);c.drawCircle(160,78,50,paint);paint.setShader(null);
        stroke(0xff9b7861,1.2f);c.drawCircle(160,78,50,paint);
        stroke(accent,2);c.drawArc(110,28,210,128,225,70,false,paint);
        if(state==SparkyDesign.State.PROCESSING||state==SparkyDesign.State.STARTING){
            stroke(accent,3);c.drawArc(137,55,183,101,-90+cycle*360,245,false,paint);
            spark(c,160,78,9,SparkyDesign.INK);
        }else if(state==SparkyDesign.State.RECORDING){
            fill(accent);c.drawRoundRect(146,64,174,92,6,6,paint);
            stroke(0x90ed9b87,1);c.drawCircle(160,78,38+breath,paint);
        }else if(state==SparkyDesign.State.RESULT){
            stroke(accent,3);path.reset();path.moveTo(145,78);path.lineTo(156,88);path.lineTo(176,67);c.drawPath(path,paint);
        }else if(state==SparkyDesign.State.ATTENTION){
            stroke(accent,3);c.drawLine(160,63,160,82,paint);fill(accent);c.drawCircle(160,92,2,paint);
        }else spark(c,160,78,22,SparkyDesign.AMBER);
        c.restore();c.restore();
    }
    private void drawCompanion(Canvas c){
        fill(SparkyDesign.RAISED);c.drawCircle(160,78,58,paint);
        stroke(0xff6d5b52,1);c.drawArc(72,34,248,122,20,140,false,paint);
        if(kind==ATTENTION){stroke(SparkyDesign.CORAL,2);c.drawRoundRect(128,48,192,108,13,13,paint);c.drawLine(160,61,160,80,paint);fill(SparkyDesign.CORAL);c.drawCircle(160,91,2,paint);}
        else{
            stroke(SparkyDesign.AMBER,2);c.save();c.rotate(-8,160,78);c.drawRoundRect(130,40,190,115,9,9,paint);
            for(int i=0;i<3;i++)c.drawLine(142,62+i*13,176-(i==2?12:0),62+i*13,paint);c.restore();
            if(kind==HISTORY){fill(SparkyDesign.RAISED);c.drawCircle(187,105,17,paint);stroke(SparkyDesign.INK,2);c.drawCircle(187,105,13,paint);c.drawLine(187,97,187,105,paint);c.drawLine(187,105,193,108,paint);}
        }
        spark(c,224,54,7,SparkyDesign.CORAL);spark(c,100,106,4,SparkyDesign.AMBER);
    }
}
