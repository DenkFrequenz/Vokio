package de.sascha.voice;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import dev.patrickgold.florisboard.R;

/** Shared typography and 24 dp line icons for the app, independent of the keyboard theme. */
final class AppUi {
    private static Typeface regular, medium, bold;
    static synchronized Typeface font(Context context, int weight) {
        if (regular == null) {
            Typeface base = context.getResources().getFont(R.font.vokio_roboto);
            regular = Typeface.create(base, 400, false);
            medium = Typeface.create(base, 500, false);
            bold = Typeface.create(base, 700, false);
        }
        return weight >= 600 ? bold : weight >= 500 ? medium : regular;
    }
    static final class Icon extends Drawable {
        private final String kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        Icon(String kind, int color) { this.kind = kind; this.color = color; }
        private void line(Canvas c, float a, float b, float x, float y) { c.drawLine(a,b,x,y,p); }
        public void draw(Canvas c) {
            c.save(); Rect b = getBounds(); c.translate(b.left,b.top); c.scale(b.width()/24f,b.height()/24f);
            p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.7f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
            switch(kind) {
                case "voice": c.drawRoundRect(9,3,15,14,3,3,p);c.drawArc(6,7,18,18,0,180,false,p);line(c,12,18,12,21);line(c,9,21,15,21);break;
                case "language": c.drawCircle(12,12,9,p);c.drawOval(8,3,16,21,p);line(c,3,12,21,12);break;
                case "correction": line(c,4,7,13,7);line(c,4,12,10,12);line(c,4,17,9,17);line(c,13,16,16,19);line(c,16,19,21,12);break;
                case "design": c.drawCircle(12,12,9,p);c.drawCircle(8,9,1,p);c.drawCircle(15,7,1,p);c.drawCircle(17,14,1,p);c.drawCircle(9,16,1,p);break;
                case "sound": line(c,4,9,7,9);line(c,7,9,12,5);line(c,12,5,12,19);line(c,12,19,7,15);line(c,7,15,4,15);line(c,4,15,4,9);c.drawArc(10,7,20,17,-60,120,false,p);break;
                case "gesture": line(c,6,16,6,12);c.drawRoundRect(9,4,13,16,2,2,p);line(c,13,10,17,10);c.drawArc(10,10,21,22,-90,210,false,p);line(c,5,16,9,21);break;
                case "clipboard": c.drawRoundRect(5,5,19,21,2,2,p);c.drawRoundRect(9,2,15,7,1,1,p);line(c,9,11,15,11);line(c,9,15,15,15);break;
                case "emoji": c.drawCircle(12,12,9,p);c.drawPoint(9,10,p);c.drawPoint(15,10,p);c.drawArc(7,9,17,17,20,140,false,p);break;
                case "extension": c.drawRoundRect(3,3,10,10,1,1,p);c.drawRoundRect(14,3,21,10,1,1,p);c.drawRoundRect(3,14,10,21,1,1,p);line(c,14,17,21,17);line(c,17.5f,14,17.5f,21);break;
                case "backup": c.drawArc(3,3,21,21,-90,290,false,p);line(c,3,4,3,10);line(c,3,10,9,10);line(c,12,7,12,13);line(c,12,13,16,15);break;
                case "info": c.drawCircle(12,12,9,p);c.drawPoint(12,7,p);line(c,12,11,12,17);break;
                case "text": line(c,4,5,20,5);line(c,4,10,20,10);line(c,4,15,15,15);line(c,4,20,12,20);break;
                case "shortcuts": line(c,14,3,6,13);line(c,6,13,12,13);line(c,12,13,10,21);line(c,10,21,19,10);line(c,19,10,13,10);line(c,13,10,14,3);break;
                default: c.drawRoundRect(2,5,22,19,3,3,p);for(int y=9;y<=12;y+=3)for(int x=6;x<=18;x+=4)c.drawPoint(x,y,p);line(c,7,16,17,16);break;
            }
            c.restore();
        }
        public void setAlpha(int a){p.setAlpha(a);} public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
