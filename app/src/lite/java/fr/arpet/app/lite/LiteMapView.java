package fr.arpet.app.lite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import fr.arpet.app.SessionLog;
import fr.arpet.core.Vec2;

/** Camera-centred view of the local floor. The outer ring is 3 m from
 * the lens. Unknown space is never claimed to be traversable. */
final class LiteMapView extends View {
    private static final float RANGE=3;
    private static final int CYAN=0xFF72EADC, GOLD=0xFFFFCF5A, PINK=0xFFFF84C7;
    record State(long time,Vec2 camera,double yaw,Vec2 pet,float[] posts,float[] points,boolean fresh){}
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow=new Path();
    private State state;
    LiteMapView(Context c){
        super(c);
        setVisibility(GONE);setClickable(true);
        setContentDescription("Carte locale. Caméra au centre, compagnon jaune, obstacles estimés roses. "+
            "Les points creux restent à vérifier. Un mètre par cercle. Toucher pour changer de côté.");
    }
    void update(State data){
        if(data!=null&&SystemClock.elapsedRealtimeNanos()-data.time()>550_000_000L)data=null;
        if(data==state)return;
        state=data;invalidate();
    }
    static State sample(long now,Vec2 camera,Vec2 pet,float[] view,float[] posts,float[] points,boolean fresh){
        // Use the display top when the optical axis points straight at the ground.
        double yaw=Math.hypot(view[2],view[10])>.18?
            Math.atan2(view[2],view[10]):Math.atan2(-view[1],-view[9]);
        SessionLog.event("lite.map","sampleNs",now,"camera",camera,"pet",pet,"yawRad",yaw,
            "radiusM",RANGE,"fresh",fresh,"posts",posts,"points",points);
        return new State(now,camera,yaw,pet,posts,points,fresh);
    }
    private void pen(int color,float width){
        paint.setColor(color);
        paint.setStyle(width>0?Paint.Style.STROKE:Paint.Style.FILL);
        if(width>0)paint.setStrokeWidth(width);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        var s=state;
        if(s==null)return;
        int save=c.save();
        float half=Math.min(getWidth(),getHeight())*.5f;
        c.translate(half,half);c.scale(half/66f,half/66f);
        pen(0xE20E2027,0);c.drawCircle(0,0,65,paint);
        pen(0x444AD8CF,1);
        c.drawLine(-60,0,60,0,paint);c.drawLine(0,-60,0,60,paint);
        for(int i=1;i<=3;i++)c.drawCircle(0,0,i*20,paint);
        pen(0x314AD8CF,0);c.drawArc(-60,-60,60,60,-115,50,true,paint);
        pen(s.fresh()?CYAN:0xFFA8B5BA,1);c.drawCircle(0,0,64,paint);
        int local=c.save();
        c.rotate((float)Math.toDegrees(s.yaw()));
        posts(c,s,s.points(),(float)ObstacleMemory.clearance());
        posts(c,s,s.posts(),(float)RoomMap.RADIUS);
        if(s.pet()!=null){
            float x=(float)(s.pet().x()-s.camera().x())*20,z=(float)(s.pet().z()-s.camera().z())*20;
            float length=(float)Math.hypot(x,z);
            pen(0xA6FFCF5A,1);
            float k=length>58?58/length:1;
            c.drawLine(0,0,x*k,z*k,paint);
            if(length>60){
                c.rotate((float)Math.toDegrees(Math.atan2(x,-z)));
                arrow(c,GOLD,-61,5); // farther than the visible map
            }else{
                pen(0xFF1F252E,0);c.drawCircle(x,z,6,paint);
                pen(GOLD,0);c.drawCircle(x,z,4.8f,paint);
            }
        }
        c.restoreToCount(local);
        arrow(c,CYAN,-7,5);
        c.restoreToCount(save);
    }
    private void arrow(Canvas c,int color,float y,float size){
        arrow.rewind();arrow.moveTo(0,y);arrow.lineTo(size,y+size*2);
        arrow.lineTo(0,y+size*1.55f);arrow.lineTo(-size,y+size*2);arrow.close();
        pen(0xFF0D1822,2); // keep a dark outline on a bright marker
        c.drawPath(arrow,paint);pen(color,0);c.drawPath(arrow,paint);
    }
    private void posts(Canvas c,State s,float[] a,float radius){
        for(int i=0;i<a.length;i+=5){
            float x=(float)(a[i]-s.camera().x())*20,z=(float)(a[i+1]-s.camera().z())*20;
            if(x*x+z*z>60*60)continue;
            if(a[i+3]<2){
                // Pas de disque de dégagement avant confirmation.
                pen(0xBEFFA2E2,1.2f);c.drawCircle(x,z,2.4f,paint);
                continue;
            }
            pen(0x4DFF84C7,0);c.drawCircle(x,z,20*radius,paint);
            pen(0xC4FF84C7,1);c.drawCircle(x,z,20*radius,paint);
            pen(PINK,0);c.drawCircle(x,z,2.7f,paint);
        }
    }
}
