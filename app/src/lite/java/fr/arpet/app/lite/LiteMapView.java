package fr.arpet.app.lite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import fr.arpet.app.SessionLog;
import fr.arpet.core.Vec2;
import java.util.List;

/** The arrow marks the lens and the dashed circle follows the walking
 * centre. Each ring is a metre. Unknown floor stays empty. */
final class LiteMapView extends View {
    private static final int CYAN=0xFF72EADC, GOLD=0xFFFFCF5A, PINK=0xFFFF84C7;
    record State(long time,Vec2 camera,double yaw,Vec2 pet,float[] posts,float[] points,boolean fresh,
                 Vec2 centre,double roam,int range,float cone,SurfaceAtlas.Model model,List<SurfaceAtlas.Block> immediate){
        float unit(){return 60f/range;}
        float x(Vec2 p){return (float)(p.x()-camera.x())*unit();}
        float z(Vec2 p){return (float)(p.z()-camera.z())*unit();}
    }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow=new Path();
    private final Path limit=new Path();
    private final DashPathEffect dash=new DashPathEffect(new float[]{3,2},0);
    private State state;
    LiteMapView(Context c){
        super(c);
        setVisibility(GONE);setClickable(true);
        setContentDescription("Carte locale. Caméra au centre, compagnon jaune, obstacles estimés roses. "+
            "Les points creux restent à vérifier. Un mètre par cercle. Rayon de promenade en pointillés. "+
            "Sol observé en bleu, plateaux en violet et abris en vert. Toucher pour changer de côté.");
        limit.addCircle(0,0,61,Path.Direction.CW);
    }
    void update(State data){
        if(data!=null&&SystemClock.elapsedRealtimeNanos()-data.time()>550_000_000L)data=null;
        if(data==state)return;
        state=data;invalidate();
    }
    static State sample(long now,Vec2 camera,Vec2 pet,float[] view,float[] posts,float[] points,boolean fresh,
                        Vec2 centre,double roam,RoomTerrain terrain,float focal){
        // Use the display top when the optical axis points straight at the ground.
        double yaw=Math.hypot(view[2],view[10])>.18?
            Math.atan2(view[2],view[10]):Math.atan2(-view[1],-view[9]);
        int range=Math.max(3,(int)Math.ceil(roam+.50));
        float cone=focal>0?(float)Math.toDegrees(Math.atan(1./focal)):25;
        var model=terrain.model();
        SessionLog.event("lite.map","sampleNs",now,"camera",camera,"pet",pet,"yawRad",yaw,
            "radiusM",range,"fresh",fresh,"posts",posts,"points",points,"centre",centre,"roamM",roam,
            "halfFovDeg",cone,"terrainNs",model.time(),"immediate",terrain.immediate().size());
        return new State(now,camera,yaw,pet,posts,points,fresh,centre,roam,range,cone,model,terrain.immediate());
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
        for(int i=1;i<=s.range();i++)c.drawCircle(0,0,i*s.unit(),paint);
        pen(0x314AD8CF,0);c.drawArc(-60,-60,60,60,-90-s.cone(),2*s.cone(),true,paint);
        pen(s.fresh()?CYAN:0xFFA8B5BA,1);c.drawCircle(0,0,64,paint);
        int local=c.save();
        c.rotate((float)Math.toDegrees(s.yaw()));
        int scene=c.save();
        c.clipPath(limit);
        terrain(c,s);
        posts(c,s,s.points(),(float)ObstacleMemory.clearance());
        posts(c,s,s.posts(),(float)RoomMap.RADIUS);
        c.restoreToCount(scene);
        if(s.pet()!=null){
            float x=s.x(s.pet()),z=s.z(s.pet());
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
    private void terrain(Canvas c,State s){
        float unit=s.unit();
        var m=s.model();
        pen(0xA566D1F8,0);
        var floor=m.floor();
        int stride=Math.max(1,(floor.size()+119)/120);
        for(int i=0;i<floor.size();i+=stride){
            var p=floor.get(i);
            c.drawCircle(s.x(p),s.z(p),.98f,paint);
        }
        for(var p:m.shelves()){
            int local=c.save();
            c.translate(s.x(p.centre()),s.z(p.centre()));
            c.rotate((float)Math.toDegrees(Math.atan2(p.axis().z(),p.axis().x())));
            float x=(float)p.span()*unit*.5f,z=(float)p.depth()*unit*.5f;
            pen(m.shelter(p)?0xFF61F3AC:0xFFDBACFF,1.3f);
            var rim=p.rim();
            for(int i=0;i<rim.length;i+=4)c.drawLine(2*x*rim[i],2*z*rim[i+1],2*x*rim[i+2],2*z*rim[i+3],paint);
            c.restoreToCount(local);
        }
        for(var f:m.layout().faces()){
            pen(f.wall()?0xFFFCB088:0xFFA3C1FF,1.65f);
            c.drawLine(s.x(f.a()),s.z(f.a()),s.x(f.b()),s.z(f.b()),paint);
        }
        for(var gate:m.layout().openings()){
            pen(gate.floor()?0xFF6EEBB8:0xFF92A3AB,1.2f);paint.setPathEffect(dash);
            c.drawLine(s.x(gate.a()),s.z(gate.a()),s.x(gate.b()),s.z(gate.b()),paint);
            paint.setPathEffect(null);
        }
        for(var b:m.layout().occupied())block(c,s,b);
        for(var b:s.immediate())block(c,s,b);
        if(s.roam()>0&&s.centre()!=null){
            pen(0xE8B4EBD1,1.25f);paint.setPathEffect(dash);
            c.drawCircle(s.x(s.centre()),s.z(s.centre()),(float)s.roam()*unit,paint);
            paint.setPathEffect(null);
        }
    }
    private void block(Canvas c,State s,SurfaceAtlas.Block b){
        pen(SceneObjects.moving(b.label())?0xD6FF9770:0xBFFF84C7,0);
        c.drawCircle(s.x(b.at()),s.z(b.at()),Math.max(1.7f,(float)b.width()*s.unit()),paint);
    }
    private void arrow(Canvas c,int color,float y,float size){
        arrow.rewind();arrow.moveTo(0,y);arrow.lineTo(size,y+size*2);
        arrow.lineTo(0,y+size*1.55f);arrow.lineTo(-size,y+size*2);arrow.close();
        pen(0xFF0D1822,2); // keep a dark outline on a bright marker
        c.drawPath(arrow,paint);pen(color,0);c.drawPath(arrow,paint);
    }
    private void posts(Canvas c,State s,float[] a,float radius){
        for(int i=0;i<a.length;i+=5){
            float x=(float)(a[i]-s.camera().x())*s.unit(),z=(float)(a[i+1]-s.camera().z())*s.unit();
            if(x*x+z*z>60*60)continue;
            if(a[i+3]<2){
                // Pas de disque de dégagement avant confirmation.
                pen(0xBEFFA2E2,1.2f);c.drawCircle(x,z,2.4f,paint);
                continue;
            }
            pen(0x4DFF84C7,0);c.drawCircle(x,z,s.unit()*radius,paint);
            pen(0xC4FF84C7,1);c.drawCircle(x,z,s.unit()*radius,paint);
            pen(PINK,0);c.drawCircle(x,z,2.7f,paint);
        }
    }
}
