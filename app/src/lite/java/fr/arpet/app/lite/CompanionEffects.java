package fr.arpet.app.lite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import fr.arpet.core.Together;

/** A single transparent companion layer. Invalidated only while interacting.
 * The pet itself, the shadow and all contact deformation are rendered in 3D. */
final class CompanionEffects extends View {
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path heart=new Path(),star=new Path();
    private volatile PetTouch current;
    private PetTouch drawn;
    PetTouch drawn(){return drawn;}
    CompanionEffects(Context context){
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        heart.moveTo(0,.84f);
        heart.cubicTo(-1.9f,-.2f,-.62f,-1.27f,0,-.52f);
        heart.cubicTo(.62f,-1.27f,1.9f,-.2f,0,.84f);
        heart.close();
        for(int i=0;i<10;i++){
            double a=2*Math.PI*i/10.-Math.PI*.5;
            float radius=i%2==0?1f:.52f;
            float x=radius*(float)Math.cos(a),y=radius*(float)Math.sin(a);
            if(i==0)star.moveTo(x,y);else star.lineTo(x,y);
        }
        star.close();
        brush.setStrokeJoin(Paint.Join.ROUND);
    }
    void update(PetTouch next){
        if(next!=null&&!next.playing()&&next.mood()==Together.Action.NONE)next=null;
        if(next==null&&current==null)return;
        current=next;
        postInvalidateOnAnimation();
    }
    private void icon(Canvas c,Path p,float x,float y,float r,float a,int fill,float opacity){
        int saved=c.save();
        c.translate(x,y);c.rotate(a);c.scale(r,r);
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(.17f);
        brush.setColor(0xFF3B312B);brush.setAlpha((int)(220*opacity));c.drawPath(p,brush);
        brush.setStyle(Paint.Style.FILL);brush.setColor(fill);brush.setAlpha((int)(255*opacity));c.drawPath(p,brush);
        c.restoreToCount(saved);
    }
    @Override public void onDraw(Canvas c){
        PetTouch spot=current;drawn=spot;
        if(spot==null)return;
        float r=spot.starRadius(),t=spot.phase();
        if(spot.playing()&&spot.ready()){
            brush.setColor(0xFF19473F);brush.setAlpha(222);
            c.drawCircle(spot.starX(),spot.starY(),1.19f*r,brush);
            brush.setColor(0xFFFFEDB1);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(.06f*r);
            c.drawCircle(spot.starX(),spot.starY(),1.18f*r,brush);
            brush.setStyle(Paint.Style.FILL);
            icon(c,star,spot.starX(),spot.starY(),r,(float)(8*Math.sin(t*3)),0xFFFFD45D,1);
            brush.setColor(0xFFFFF8D2);
            c.drawCircle(spot.starX()-r*.24f,spot.starY()-r*.17f,.115f*r,brush);
        }
        switch(spot.mood()){
            case CUDDLE,GREET -> {
                for(int i=0;i<3;i++){
                    float a=t-i*.16f;
                    if(a<0||a>1.08f)continue;
                    float x=spot.cx()+r*(i-1)*1.12f+r*.22f*(float)Math.sin(a*7+i);
                    float y=spot.cy()-.58f*spot.ry()-a*r*2.9f;
                    float f=Math.min(1,Math.min(a*7,(1.08f-a)*4));
                    icon(c,heart,x,y,(i==1?.76f:.54f)*r*f,(i-1)*10,0xFFFF8176,f);
                }
            }
            case DANCE,WON,CATCH -> {
                int count=spot.mood()==Together.Action.CATCH?7:15;
                float age=t/(count==7?.72f:2.25f);
                if(age>=1)return;
                float alpha=Math.min(1,(1-age)*3);
                for(int i=0;i<count;i++){
                    double a=Math.PI*2*i/count+age*1.65;
                    float d=.7f+.69f*(float)Math.sin(age*3.1)+.15f*(i%3);
                    float x=spot.cx()+(float)Math.sin(a)*d*spot.rx();
                    float y=spot.cy()+(float)Math.cos(a)*d*spot.ry()-r*age*2;
                    int color=i%3==0?0xFFFFCE5B:i%3==1?0xFF92FDE2:0xFFFF9370;
                    icon(c,star,x,y,r*(.22f+(i%3)*.10f),i*32+age*180,color,alpha);
                }
            }
            case NAP -> {
                brush.setColor(0xFFF9F2D9);brush.setFakeBoldText(true);
                for(int i=0;i<3;i++){
                    float age=(t*.4f+i/3f)%1f;
                    brush.setTextSize(r*(.5f+.45f*age));
                    brush.setAlpha((int)(255*Math.sin(Math.PI*age)));
                    brush.setShadowLayer(2,0,1,0xFF243630);
                    c.drawText("z",spot.cx()+.4f*spot.rx()+r*age,spot.cy()-.4f*spot.ry()-2*r*age,brush);
                }
                brush.clearShadowLayer();
            }
            default -> { }
        }
    }
}
