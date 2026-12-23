package fr.arpet.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

/** Rounded line icons at a 24 dp design size. */
public final class Symbol extends Drawable {
    public enum Shape { STAR, HEART, CALL, MOON, DANCE, CAMERA, EDIT, NEXT, SLIDERS, LOCATION, CUBE, REPLAY, EYE }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shape shape;
    private final Path path=new Path();
    public static void add(TextView text,Shape icon,int size,int color,boolean above){
        int length=Ui.dp(text.getContext(),size);
        var glyph=new Symbol(icon,color);
        glyph.setBounds(0,0,length,length);
        text.setCompoundDrawablePadding(Ui.dp(text.getContext(),above?3:8));
        text.setCompoundDrawablesRelative(above?null:glyph,above?glyph:null,null,null);
    }
    private Symbol(Shape shape,int color){
        this.shape=shape;
        p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    private void line(Canvas c,float x,float y,float endX,float endY){c.drawLine(x,y,endX,endY,p);}
    private void arc(Canvas c,float l,float t,float r,float b,float a,float sweep){c.drawArc(l,t,r,b,a,sweep,false,p);}
    @Override public void draw(Canvas c){
        int saved=c.save();
        var box=getBounds();c.translate(box.left,box.top);c.scale(box.width()/24f,box.height()/24f);
        path.reset();
        switch(shape){
            case STAR -> {
                for(int i=0;i<10;i++){
                    double a=Math.PI*i/5-Math.PI/2,r=i%2==0?10:5.25;
                    float x=12+(float)(r*Math.cos(a)),y=12.8f+(float)(r*Math.sin(a));
                    if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                }
                path.close();
            }
            case HEART -> {
                path.moveTo(12,21);path.cubicTo(-8,8,7,-1,12,7);path.cubicTo(17,-1,32,8,12,21);path.close();
            }
            case CALL -> {
                c.drawCircle(8.5f,12,2.4f,p);
                arc(c,1.5f,5,15.5f,19,-48,96);arc(c,-3,1,20,23,-47,94);
            }
            case MOON -> {
                path.moveTo(12,3);path.cubicTo(-2,4,1,23,14,21);path.quadTo(20,20,21,14);
                path.cubicTo(14,17,7,9,12,3);path.close();
                line(c,18,3,18,8);line(c,15.5f,5.5f,20.5f,5.5f);
            }
            case DANCE -> {
                c.drawOval(2,15,8.5f,20.5f,p);c.drawOval(14,12,20.5f,17.5f,p);
                path.moveTo(8.5f,18);path.lineTo(8.5f,6);path.lineTo(20.5f,3);path.lineTo(20.5f,15);
                line(c,8.5f,9.5f,20.5f,6.5f);
            }
            case CAMERA -> {
                path.moveTo(8,6);path.lineTo(10,3);path.lineTo(14,3);path.lineTo(16,6);
                c.drawRoundRect(2,6,22,20,3,3,p);c.drawCircle(12,13,4,p);
            }
            case EDIT -> {
                path.moveTo(3,21);path.lineTo(4,16);path.lineTo(17,3);path.quadTo(19,1,22,6);
                path.lineTo(8,20);path.close();line(c,14.5f,5.5f,18.5f,9.5f);
            }
            case NEXT -> {
                path.moveTo(10,5);path.lineTo(17,12);path.lineTo(10,19);
            }
            case SLIDERS -> {
                line(c,3,7,7,7);line(c,13,7,21,7);line(c,3,17,11,17);line(c,17,17,21,17);
                c.drawCircle(10,7,3,p);c.drawCircle(14,17,3,p);
            }
            case LOCATION -> {
                c.drawCircle(12,12,7,p);c.drawCircle(12,12,1,p);
                line(c,12,2,12,6);line(c,12,18,12,22);line(c,2,12,6,12);line(c,18,12,22,12);
            }
            case CUBE -> {
                path.moveTo(3,7);path.lineTo(12,2);path.lineTo(21,7);path.lineTo(21,17);
                path.lineTo(12,22);path.lineTo(3,17);path.close();
                line(c,3,7,12,12);line(c,21,7,12,12);line(c,12,12,12,22);
            }
            case REPLAY -> {
                arc(c,3.5f,3.5f,20.5f,20.5f,-151,290);
                path.moveTo(4,3);path.lineTo(4,8);path.lineTo(9,8);
            }
            case EYE -> {
                path.moveTo(2,12);path.quadTo(12,-2,22,12);path.quadTo(12,26,2,12);path.close();
                c.drawCircle(12,12,3,p);
            }
        }
        c.drawPath(path,p);c.restoreToCount(saved);
    }
    @Override public void setAlpha(int a){p.setAlpha(a);}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
