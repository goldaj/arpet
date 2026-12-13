package fr.arpet.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Bitmap;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import fr.arpet.core.Garden;
import java.util.Random;

/** Illustrated front page. The shared emblem sits in an original landscape
 * drawn once per layout. There is no camera, sensor or GL context here. */
final class WelcomeScene extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final Drawable emblem;
    private Bitmap meadow;
    private long hello=-1;
    private boolean running;
    private Garden.Activity activity=Garden.Activity.OBSERVE;
    private int flowers;
    private boolean night;
    void activity(Garden.Activity next,int count,int hour){
        activity=next;flowers=Math.min(12,count);night=hour<6||hour>=21;
        invalidate();
    }
    WelcomeScene(Context context){
        super(context);
        emblem=getResources().getDrawable(R.drawable.pet_emblem,context.getTheme()).mutate();
        setContentDescription("Caresser le compagnon");
    }
    void animatePage(boolean value){running=value;if(value)invalidate();}
    void greet(){hello=SystemClock.uptimeMillis();invalidate();}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<=0||h<=0)return;
        meadow=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(meadow);
        c.scale(w/360f,h/214f);
        p.setShader(new LinearGradient(0,0,0,151,
            new int[]{0xFFB4E4DB,0xFFDEF0D1,0xFFFFE6AC},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,360,214,p);p.setShader(null);
        fill(0x49FFF8D6);c.drawCircle(268,88,36,p);
        fill(0xFFFFF1C0);c.drawCircle(268,88,26,p);
        fill(0x99FFFFFF);
        cloud(c,23,87,.82f);cloud(c,214,44,.6f);cloud(c,306,81,.58f);
        fill(0xFF90C9B0);
        path.reset();path.moveTo(0,95);path.cubicTo(72,78,100,150,212,121);
        path.cubicTo(278,125,304,70,366,104);land(c);
        fill(0xFF559B88);
        path.reset();path.moveTo(0,113);path.cubicTo(79,98,87,152,183,149);
        path.cubicTo(265,162,315,110,366,121);land(c);
        fill(0xFF277366);
        path.reset();path.moveTo(0,133);path.cubicTo(77,123,128,169,196,160);
        path.cubicTo(278,156,322,118,368,148);land(c);
        fill(0xFFABCE8D);
        path.reset();path.moveTo(0,168);path.cubicTo(99,132,205,173,364,149);land(c);
        fill(0xFF83B988);
        path.reset();path.moveTo(0,183);path.cubicTo(60,186,158,143,362,169);land(c);
        Random random=new Random(25);
        for(int i=0;i<122;i++){
            float x=random.nextFloat()*360,y=166+random.nextFloat()*36;
            fill(random.nextBoolean()?0x66D9F399:0x665B996D);
            c.drawOval(x,y,x+1+random.nextFloat()*5,y+1.4f,p);
        }
        // Layered clusters keep the centre free around the companion.
        plant(c,27,178,1.08f,0xFF1E6458);
        plant(c,75,181,.61f,0xFF39846C);
        plant(c,316,177,.92f,0xFF216658);
        plant(c,353,184,1.16f,0xFF1C594E);
        plant(c,3,200,.98f,0xFF184941);
        plant(c,54,211,.95f,0xFF205949);
        plant(c,298,200,.59f,0xFF285F52);
        plant(c,336,208,1.02f,0xFF174E44);
        for(int i=0;i<31;i++){
            float x=random.nextBoolean()?random.nextFloat()*112:248+random.nextFloat()*112;
            float y=151+random.nextFloat()*43;
            if(i%3==0)flower(c,x,y,1+random.nextFloat());
            else{fill(i%2==0?0xFFFFE078:0xFFFEF7CA);c.drawCircle(x,y,.8f+random.nextFloat(),p);}
        }
        fill(0xFFFAF8EF);
        path.reset();path.moveTo(0,214);path.quadTo(0,191,25,191);
        path.lineTo(335,191);path.quadTo(360,191,360,214);path.close();c.drawPath(path,p);
        int size=(int)Math.min(.74*w,h*1.12);
        emblem.setBounds(-size/2,-size/2,size/2,size/2);
    }
    private void fill(int color){p.setColor(color);}
    private void land(Canvas c){
        path.lineTo(365,214);path.lineTo(-2,214);path.close();c.drawPath(path,p);
    }
    private void cloud(Canvas c,float x,float y,float s){
        int saved=c.save();c.translate(x,y);c.scale(s,s);
        c.drawOval(0,-8,59,1,p);c.drawOval(9,-15,28,0,p);c.drawOval(21,-21,43,-1,p);
        c.restoreToCount(saved);
    }
    private void plant(Canvas c,float x,float y,float s,int color){
        int base=c.save();c.translate(x,y);c.scale(s,s);fill(color);
        for(int i=-3;i<=3;i++){
            int restore=c.save();c.rotate(i*23);
            float reach=(i%2==0?49:38)-Math.abs(i)*2;
            path.reset();path.moveTo(0,0);
            path.quadTo(-18,-reach*.7f,-3,-reach);
            path.cubicTo(9,-reach*.85f,11,-reach*.49f,0,0);c.drawPath(path,p);
            c.restoreToCount(restore);
        }
        c.restoreToCount(base);
    }
    private void flower(Canvas c,float x,float y,float size){
        fill(0xFFFFF6CC);
        for(int i=0;i<5;i++){
            double a=1.256*i;
            c.drawCircle(x+size*1.4f*(float)Math.cos(a),y+size*1.4f*(float)Math.sin(a),size,p);
        }
        fill(0xFFF9AA3C);c.drawCircle(x,y,size*.9f,p);
    }
    private void glint(Canvas c,float x,float y,float size){
        fill(0xFFFFF8D4);int base=c.save();c.translate(x,y);c.scale(size,size);
        path.reset();path.moveTo(0,-1);path.quadTo(.12f,-.1f,.88f,0);
        path.quadTo(.1f,.08f,0,1);path.quadTo(-.12f,.1f,-.88f,0);
        path.quadTo(-.09f,-.06f,0,-1);c.drawPath(path,p);c.restoreToCount(base);
    }
    @Override protected void onDraw(Canvas c){
        if(meadow==null)return;
        c.drawBitmap(meadow,0,0,null);
        long now=SystemClock.uptimeMillis();
        double t=(now%60000)*.001;
        float age=hello<0?2:(now-hello)*.001f;
        boolean bounce=age<.85f;
        float lift=bounce?4*age/.85f*(1-age/.85f):0;
        float w=getWidth(),h=getHeight(),s=h/214;
        boolean sleepy=activity==Garden.Activity.DREAM||activity==Garden.Activity.REST;
        boolean playful=activity==Garden.Activity.RUN||activity==Garden.Activity.FIREFLIES;
        if(night)c.drawColor(0x572B3056);
        for(int i=0;i<flowers;i++){
            float x=w*(.04f+.083f*i);
            flower(c,x,h*(.78f-.05f*(i%3)),s*(1.9f+.25f*(i%4)));
        }
        if(night||activity==Garden.Activity.FIREFLIES){
            for(int i=0;i<9;i++){
                float x=(.12f+.095f*i)*w+s*7*(float)Math.sin(t*1.1+i);
                float y=h*(.38f+.21f*(float)Math.cos(i*13+t*.48));
                fill(0x3BFFF0A3);c.drawCircle(x,y,6*s,p);
                fill(0xFFFFF2AB);c.drawCircle(x,y,(2+(float)Math.sin(i+t))*s,p);
            }
        }
        int saved=c.save();
        float shift=playful?(float)Math.sin(t*.85)*w*.15f:0;
        float stride=playful?Math.abs((float)Math.sin(t*4.25))*s*7:0;
        c.translate(w*.5f+shift,h*.476f);
        fill(0x33213931);c.drawOval(-h*.28f,h*.214f,h*.28f,h*.274f,p);
        float breath=(float)Math.sin(t*(sleepy?1.56:2.35));
        c.translate(0,-lift*s*16-stride-breath*.65f*s+(sleepy?6*s:0));
        c.rotate(bounce?6*(float)Math.sin(age*7.4):sleepy?-10:playful?(float)Math.cos(t*.85)*5:0);
        c.scale(1-breath*.005f,(sleepy?.87f:1)+breath*.012f);
        emblem.draw(c);
        c.restoreToCount(saved);
        glint(c,w*.294f,h*.38f,s*(6.5f+2*(float)Math.sin(t*2.1)));
        glint(c,w*.33f,h*.286f,s*3.1f);
        glint(c,w*.714f,h*.576f,s*(4.4f+1.5f*(float)Math.sin(t*2.4)));
        if(bounce){
            glint(c,w*.65f,h*(.50f-lift*.27f),s*10*lift);
            glint(c,w*.36f,h*(.49f-lift*.30f),s*8*lift);
        }
        if(running&&isShown()&&android.animation.ValueAnimator.areAnimatorsEnabled())
            postInvalidateDelayed(bounce?32:83);
    }
}
