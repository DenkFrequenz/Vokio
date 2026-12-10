package de.sascha.voice;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;

/** Native counterpart of the accepted settings modal. No persistence or validation logic. */
final class SettingsDialog extends Dialog {
    final LinearLayout content, actions;
    private final SetupUi ui;
    private final Runnable close;
    SettingsDialog(Context context,String title,Runnable close){
        super(context);this.close=close;ui=new SetupUi(context);requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(context);scroll.setFillViewport(false);
        content=ui.column();content.setPadding(ui.dp(28),ui.dp(20),ui.dp(28),ui.dp(28));
        content.setBackground(ui.shape(0xff1c3037,18,0xff718686));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        LinearLayout top=new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView kicker=ui.text("VOKIO",10,ui.accent,true);kicker.setLetterSpacing(.22f);top.addView(kicker,new LinearLayout.LayoutParams(0,-2,1));
        Button x=button("×",false,false,this::cancel);x.setContentDescription("Schließen");x.setTextSize(25);x.setPadding(0,0,0,0);x.setIncludeFontPadding(false);x.setMinHeight(ui.dp(48));x.setMinimumHeight(ui.dp(48));x.setGravity(Gravity.CENTER);x.setBackgroundColor(Color.TRANSPARENT);top.addView(x,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));content.addView(top);ui.gap(content,16);
        TextView heading=ui.text(title,24,ui.ink,true);heading.setTypeface(AppUi.font(context,700));heading.setAccessibilityHeading(true);content.addView(heading);ui.gap(content,20);
        actions=new LinearLayout(context){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int required=0;
                for(int i=0;i<getChildCount();i++){
                    View child=getChildAt(i);
                    if(child instanceof Button){Button b=(Button)child;required+=Math.max(b.getMinimumWidth(),(int)Math.ceil(b.getPaint().measureText(b.getText().toString()))+b.getCompoundPaddingLeft()+b.getCompoundPaddingRight());}
                    else required+=ui.dp(8);
                }
                boolean stacked=MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED&&required>MeasureSpec.getSize(widthSpec);
                setOrientation(stacked?VERTICAL:HORIZONTAL);
                for(int i=0;i<getChildCount();i++){
                    View child=getChildAt(i);LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)child.getLayoutParams();
                    if(child instanceof Space){lp.width=stacked?1:ui.dp(8);lp.height=stacked?ui.dp(8):1;lp.weight=0;}
                    else{lp.width=stacked?LayoutParams.MATCH_PARENT:LayoutParams.WRAP_CONTENT;lp.height=LayoutParams.WRAP_CONTENT;lp.weight=stacked?0:1;}
                }
                super.onMeasure(widthSpec,heightSpec);
            }
        };actions.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout bounded=new FrameLayout(context){@Override protected void onMeasure(int w,int h){int limit=context.getResources().getDisplayMetrics().heightPixels-ui.dp(60);super.onMeasure(w,MeasureSpec.makeMeasureSpec((MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?limit:Math.min(MeasureSpec.getSize(h),limit)),MeasureSpec.AT_MOST));}};
        bounded.addView(scroll,new FrameLayout.LayoutParams(-1,-2));setContentView(bounded);
        setCanceledOnTouchOutside(false);setOnKeyListener((d,key,event)->{if(key==KeyEvent.KEYCODE_ESCAPE){if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())cancel();return true;}return false;});
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);getWindow().setDimAmount(.72f);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        getWindow().setBackgroundBlurRadius(ui.dp(5));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);WindowManager.LayoutParams attributes=getWindow().getAttributes();attributes.setBlurBehindRadius(ui.dp(5));getWindow().setAttributes(attributes);
    }
    @Override public void cancel(){if(close!=null)close.run();else dismiss();}
    Button button(String label,boolean primary,boolean danger,Runnable click){
        Button b=ui.action(label,View.generateViewId(),primary,click);b.setTextSize(14);b.setMinimumHeight(ui.dp(48));b.setMinHeight(ui.dp(48));
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(primary?0x22233729:0x22d8f499),ui.shape(primary?ui.accent:Color.TRANSPARENT,7,primary?ui.accent:danger?0xff996f65:0xff95aaa5),ui.shape(Color.WHITE,7,0)));b.setTextColor(primary?ui.buttonInk:danger?0xffffc1ac:ui.ink);return b;
    }
    void addAction(String label,boolean primary,boolean danger,Runnable click){
        if(actions.getChildCount()>0){Space gap=new Space(getContext());actions.addView(gap,new LinearLayout.LayoutParams(ui.dp(8),1));}
        actions.addView(button(label,primary,danger,click),new LinearLayout.LayoutParams(-2,-2,1));
    }
    @Override public void show(){
        if(actions.getParent()==null&&actions.getChildCount()>0){ui.gap(content,24);content.addView(actions,new LinearLayout.LayoutParams(-1,-2));}
        super.show();int width=Math.min(ui.dp(400),getContext().getResources().getDisplayMetrics().widthPixels-ui.dp(32));getWindow().setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT);
        if(android.animation.ValueAnimator.areAnimatorsEnabled()){content.setAlpha(0);content.setTranslationY(ui.dp(24));content.animate().alpha(1).translationY(0).setDuration(300).setInterpolator(new android.view.animation.PathInterpolator(.22f,.8f,.22f,1)).start();}
    }
}
