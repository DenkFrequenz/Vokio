package de.sascha.voice;

import dev.patrickgold.florisboard.R;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Setup-only visual system. No provider, permission or recording decisions. */
final class SetupUi {
    static final boolean DARK=true;
    final int background=SparkyDesign.BACKGROUND, ink=SparkyDesign.INK,
        muted=SparkyDesign.MUTED, card=SparkyDesign.SURFACE,
        border=SparkyDesign.BORDER, accent=SparkyDesign.AMBER,
        tint=SparkyDesign.RAISED, buttonInk=SparkyDesign.BUTTON_INK,
        danger=SparkyDesign.CORAL;
    private final Context context;
    SetupUi(Context context){this.context=context;}
    int dp(float value){return Math.round(value*context.getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout v=new LinearLayout(context);v.setOrientation(LinearLayout.VERTICAL);return v;}
    TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(context);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);t.setLineSpacing(dp(3),1);
        t.setTypeface(AppUi.font(context,bold?500:400));return t;
    }
    TextView centered(String value,int size,int color,boolean bold){TextView t=text(value,size,color,bold);t.setGravity(Gravity.CENTER);return t;}
    GradientDrawable shape(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    void gap(LinearLayout parent,int height){parent.addView(new Space(context),new LinearLayout.LayoutParams(1,dp(height)));}
    /** Flat section under a hairline, as on the accepted settings pages; no card surface. */
    LinearLayout card(LinearLayout parent){
        LinearLayout c=column();c.setPadding(dp(18),dp(18),dp(18),dp(18));c.setBackground(shape(card,16,0));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);p.bottomMargin=dp(4);parent.addView(c,p);return c;
    }
    /** Lowercase wordmark with the metrics of the app masthead. */
    TextView brand(){
        TextView mark=text(context.getString(R.string.vokio_brand_name),22,ink,true);mark.setTypeface(AppUi.font(context,700));mark.setLetterSpacing(-.03f);mark.setContentDescription(context.getString(R.string.vokio_brand_name));return mark;
    }
    /** Calm first line; an optional second line becomes the italic accent line. */
    void title(LinearLayout parent,String title,String subtitle){
        TextView h=text(title.replace('\n',' '),28,ink,true);h.setTypeface(AppUi.font(context,700));h.setLetterSpacing(-.02f);h.setAccessibilityHeading(true);parent.addView(h,new LinearLayout.LayoutParams(-1,-2));
        gap(parent,12);TextView sub=text(subtitle,15,muted,false);sub.setLineHeight(Math.round(sub.getTextSize()*1.5f));parent.addView(sub);gap(parent,18);
    }
    void eyebrow(LinearLayout parent,String text){TextView t=text(text,11,accent,true);t.setLetterSpacing(.08f);parent.addView(t,new LinearLayout.LayoutParams(-1,-2));gap(parent,12);}
    Button action(String text,int id,boolean primary,Runnable action){
        Button b=new Button(context);b.setId(id);b.setText(text);b.setTextSize(15);b.setAllCaps(false);b.setTypeface(AppUi.font(context,500));b.setIncludeFontPadding(false);
        b.setMinHeight(dp(52));b.setMinimumHeight(dp(52));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(14),dp(12),dp(14),dp(12));b.setStateListAnimator(null);
        b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{muted,primary?buttonInk:ink}));
        StateListDrawable state=new StateListDrawable();state.addState(new int[]{-android.R.attr.state_enabled},shape(primary?SparkyDesign.DISABLED:Color.TRANSPARENT,7,border));state.addState(new int[]{},shape(primary?accent:Color.TRANSPARENT,7,primary?0:SparkyDesign.CONTROL_BORDER));
        b.setBackgroundTintList(null);b.setBackground(new RippleDrawable(ColorStateList.valueOf(DARK?0x22ffffff:0x22176b52),state,shape(Color.WHITE,7,0)));b.setOnClickListener(v->action.run());return b;
    }
    void addAction(LinearLayout parent,Button b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);parent.addView(b,p);}
    CheckBox check(String label,int id,boolean checked){
        CheckBox c=new CheckBox(context);c.setText(label);c.setId(id);c.setChecked(checked);c.setTextColor(ink);c.setTextSize(14);c.setMinHeight(dp(52));c.setPadding(dp(2),dp(6),dp(4),dp(6));
        c.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));return c;
    }
    void info(LinearLayout parent,String icon,String title,String detail){
        LinearLayout group=new LinearLayout(context);group.setGravity(Gravity.TOP);
        ImageView mark=new ImageView(context);mark.setImageDrawable(new Icon(icon,accent));mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(24),dp(24));ip.rightMargin=dp(14);ip.topMargin=dp(1);group.addView(mark,ip);
        LinearLayout words=column();TextView h=text(title,17,ink,true);h.setAccessibilityHeading(true);words.addView(h);gap(words,8);TextView d=text(detail,14,muted,false);d.setLineHeight(Math.round(d.getTextSize()*1.5f));words.addView(d);group.addView(words,new LinearLayout.LayoutParams(0,-2,1));parent.addView(group,new LinearLayout.LayoutParams(-1,-2));
    }
    void illustration(LinearLayout parent){
        LinearLayout c=card(parent);
        LinearLayout wave=new LinearLayout(context);wave.setGravity(Gravity.CENTER);
        ImageView mic=new ImageView(context);mic.setImageDrawable(new Icon("mic",accent));wave.addView(mic,new LinearLayout.LayoutParams(dp(24),dp(24)));
        int[] heights={8,18,28,14,36,24,12,30,20,9,26,16};
        for(int height:heights){View bar=new View(context);bar.setBackground(shape(accent,3,0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(3),dp(height));p.leftMargin=dp(6);wave.addView(bar,p);}
        c.addView(wave,new LinearLayout.LayoutParams(-1,dp(44)));gap(c,14);
        TextView quote=centered("Bin in 10 Minuten da.",26,ink,false);quote.setTypeface(Typeface.create("serif",Typeface.ITALIC));c.addView(quote);gap(c,14);
        c.addView(centered("Beispiel · gesprochen, nicht getippt",12,muted,false));gap(c,10);
        c.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);c.setContentDescription("Diktat-Beispiel: Bin in 10 Minuten da. Bereit für dein Textfeld.");
        for(int i=0;i<c.getChildCount();i++)c.getChildAt(i).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    final class Icon extends Drawable {
        private final String kind;private final Paint p=new Paint(3);private final int color;
        Icon(String kind,int color){this.kind=kind;this.color=color;}
        public void draw(Canvas c){c.save();Rect b=getBounds();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);p.setColor(color);p.setStrokeWidth(1.7f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
            if("mic".equals(kind)){c.drawRoundRect(9,3,15,15,3,3,p);c.drawArc(6,8,18,18,0,180,false,p);c.drawLine(12,18,12,21,p);c.drawLine(9,21,15,21,p);}
            else if("key".equals(kind)){c.drawCircle(8,9,4,p);c.drawLine(11,12,20,21,p);c.drawLine(16,17,19,14,p);c.drawCircle(7,8,.6f,p);}
            else if("keyboard".equals(kind)){c.drawRoundRect(2,5,22,19,3,3,p);for(int y=9;y<=12;y+=3)for(int x=6;x<=18;x+=4)c.drawPoint(x,y,p);c.drawLine(7,16,17,16,p);}
            else if("back".equals(kind)){c.drawLine(15,5,8,12,p);c.drawLine(8,12,15,19,p);}
            else if("check".equals(kind)){c.drawCircle(12,12,9,p);c.drawLine(7,12,10,15,p);c.drawLine(10,15,17,8,p);}
            else if("text".equals(kind)){c.drawRoundRect(3,3,21,21,4,4,p);c.drawLine(7,8,17,8,p);c.drawLine(7,12,17,12,p);c.drawLine(7,16,13,16,p);}
            else{Path path=new Path();path.moveTo(12,2);path.lineTo(20,5);path.lineTo(20,12);path.quadTo(19,18,12,22);path.quadTo(5,18,4,12);path.lineTo(4,5);path.close();c.drawPath(path,p);c.drawLine(8,12,11,15,p);c.drawLine(11,15,16,9,p);}
            c.restore();}
        public void setAlpha(int a){p.setAlpha(a);}public void setColorFilter(ColorFilter f){p.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
