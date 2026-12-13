package fr.arpet.app.lite;

import android.opengl.Matrix;
import fr.arpet.app.SessionLog;
import fr.arpet.app.render.Guides;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;

/** Latest optical observation plus the current projected world. Chains are
 * keyed by the analysis image, not by the render that first receives them. */
final class LiteGuides {
    private static final int CYAN=0xE05DDCFF,RED=0xF5FF6356,GREEN=0xFF42FD96;
    LiteMapView.State plan;
    private final SceneOverlay scene=new SceneOverlay();
    void preview(SceneWorker.Preview p,int stream){scene.preview(p,stream);}
    void scene(SceneWorker.Result result,int current){scene.store(result,current);}
    String report(){return scene.report();}
    private final Guides g=new Guides();
    private final float[] vp=new float[16];
    private MatchTrace trace;
    private int stream;
    private long time;
    private float[] flow;
    private float w,h;
    private boolean accepted;
    void clear(){plan=null;trace=null;flow=null;scene.clear();}
    void track(VisualWorker.Measurement m,int stream,boolean accepted){
        var next=m.next();
        w=next.width();h=next.height();time=next.time();
        this.stream=stream;this.accepted=accepted;trace=m.trace();
        var rays=m.result().rays();
        flow=new float[rays.size()*5];int n=0;
        for(var ray:rays){
            var p=GroundFlow.project(next,ray.currentGround());
            if(p==null)continue;
            flow[n++]=ray.x();flow[n++]=ray.y();
            flow[n++]=(float)p.x();flow[n++]=(float)p.y();flow[n++]=(float)ray.cost();
        }
        if(n<flow.length)flow=java.util.Arrays.copyOf(flow,n);
        SessionLog.event("lite.matches","stream",stream,"captureNs",time,"width",w,"height",h,
            "referenceNs",trace.referenceTime(),"targetNs",trace.frameTime(),"attempts",trace.attempts(),
            "searched",trace.searched(),"selected",trace.selected(),"predictions",trace.predictions(),
            "accepted",trace.accepted(),"rejected",trace.rejected(),"residualM",trace.residual(),
            "fusionAccepted",accepted,"flowReferenceNs",m.old()==null?null:m.old().time(),"flowXYXYCost",flow);
    }
    private float u(float x){return (x+.5f)/w;}
    private float v(float y){return 1-(y+.5f)/h;}
    private void points(String layer,int color,float[] xy){
        for(int i=0;i<xy.length;i+=2)g.point(layer,color,u(xy[i]),v(xy[i+1]));
    }
    private void pairs(String name,int color,float[] a,int step,boolean mark){
        for(int i=0;i<a.length;i+=step){
            float x=u(a[i+2]),y=v(a[i+3]);
            g.line(name,color,u(a[i]),v(a[i+1]),x,y);
            if(mark)g.point(name,color,x,y);
            if(color==RED){
                g.line("reject.cross",color,x-.005f,y-.005f*w/h,x+.005f,y+.005f*w/h);
                g.line("reject.cross",color,x-.005f,y+.005f*w/h,x+.005f,y-.005f*w/h);
            }
        }
    }
    void draw(boolean visible,TraceMode mode,int width,int height,float[] projection,float[] view,
              PetController.Snapshot pet,Vec2 owner,Vec2 hit,TrackingLoop tracking,
              long now,int currentStream,boolean vision,SpatialDisplay spatial,Vec2 lens,double roam){
        g.begin(visible,width,height);
        Matrix.multiplyMM(vp,0,projection,0,view,0);
        g.recordOnly(!mode.calculations);
        // Flat local metric grid at 25 cm intervals. Assumption, not a detected plane.
        Vec2 p=pet.position()!=null?pet.position():hit;
        if(p!=null){
            float x=(float)p.x(),z=(float)p.z();
            for(int i=-4;i<=4;i++){
                float d=i*.25f;
                g.world("floor.x",0x745CCFFF,vp,x-1,0,z+d,x+1,0,z+d);
                g.world("floor.z",0x745CCFFF,vp,x+d,0,z-1,x+d,0,z+1);
            }
        }
        // Source grid, not a reconstruction of the current floor. Age from
        // the earlier exposure of the pair and never keep through a gap.
        if(vision&&tracking.layerFrom>0&&now>=tracking.layerFrom&&now-tracking.layerFrom<=225_000_000L){
            String name=tracking.layerUsed?"parallax.used":"parallax.candidate";
            int color=tracking.layerUsed?0xFFFF9E64:0x96FFD3AB;
            for(long cells=tracking.layerCells;cells!=0;cells&=cells-1){
                int bit=Long.numberOfTrailingZeros(cells);
                float x=((bit&7)+.5f)/8,y=1-((bit>>3)+.5f)/8;
                g.line(name,color,x-.012f,y,x+.012f,y);
            }
        }
        // Measured residual flows after removing rotation. Segment
        // endpoints are already in top-left screen coordinates.
        if(vision&&tracking.motionLines!=null&&tracking.motionAt>0&&now>=tracking.motionAt&&
                now-tracking.motionAt<=175_000_000L){
            var lines=tracking.motionLines;
            for(int i=0;i<lines.length;i+=4)
                g.line("parallax.flow",0xDEB8FFB6,lines[i],lines[i+1],lines[i+2],lines[i+3]);
        }
        var paper=tracking.paper;
        if(vision&&paper.enabled()&&!paper.locked()){
            g.line("paper.aim",CYAN,.47f,.5f,.53f,.5f);
            g.line("paper.aim",CYAN,.5f,.5f-.03f*width/height,.5f,.5f+.03f*width/height);
        }
        if(vision&&paper.locked()){
            double a=paper.angle(),c=Math.cos(a),s=Math.sin(a);
            var centre=paper.target();
            int color=paper.recent(now)?0xFFFFE987:0x88E4DABD;
            float lastX=0,lastZ=0;
            for(int i=0;i<5;i++){
                double dx=(i%4==0||i%4==3?-.5:.5)*PaperSurface.A;
                double dz=(i%4<2?-.5:.5)*PaperSurface.B;
                float x=(float)(centre.x()+c*dx-s*dz),z=(float)(centre.z()+s*dx+c*dz);
                if(i>0)g.world("paper.a4",color,vp,lastX,0,lastZ,x,0,z);
                lastX=x;lastZ=z;
            }
        }
        var contact=tracking.contact;
        if(vision&&contact.target()!=null){
            // The inspected region is not the measured outline of an object.
            float x=(float)contact.target().x(),z=(float)contact.target().z();
            float r=(float)(ContactPatch.STEP*ContactPatch.N*.5);
            int color=contact.referenceTime()<0?0xBFFFC873:0xBD76F3CE;
            for(int sign=-1;sign<=1;sign+=2){
                g.world("contact.zone",color,vp,x-r,0,z+sign*r,x+r,0,z+sign*r);
                g.world("contact.zone",color,vp,x+sign*r,0,z-r,x+sign*r,0,z+r);
            }
        }
        // Draw the scene before target and match markers. The latter are
        // often exactly on top of a high-contrast camera edge.
        g.recordOnly(!mode.edges);
        long edgeTime=vision?scene.draw(g,view,projection,vp,now,currentStream):-1;
        g.recordOnly(!mode.calculations);
        if(hit!=null){
            g.line("centre",CYAN,.48f,.5f,.52f,.5f);
            float dy=.02f*width/height;
            g.line("centre",CYAN,.5f,.5f-dy,.5f,.5f+dy);
            if(p!=null)g.world("target",CYAN,vp,(float)p.x(),0,(float)p.z(),(float)hit.x(),0,(float)hit.z());
        }
        boolean fresh=vision&&trace!=null&&stream==currentStream&&now>=time&&now-time<=LivePoseFusion.MAX_LATENCY;
        if(fresh){
            points("candidates",0xB4FFFFFF,trace.searched());
            if(trace.attempts()==0)points("selected",CYAN,trace.selected());
            pairs("flow",0xC6C39CFF,flow,5,false);
            pairs("predicted",CYAN,trace.predictions(),4,false);
            pairs("rejected",RED,trace.rejected(),4,true);
            pairs("fit",accepted?GREEN:RED,trace.accepted(),4,true);
        }
        g.recordOnly(!mode.obstacles());
        float[] obstacles=tracking.obstacles.measurements(now);
        for(int i=0;i<obstacles.length;i+=5){
            float x=obstacles[i],z=obstacles[i+1],y=obstacles[i+2];
            boolean confirmed=obstacles[i+3]>=2;
            int color=confirmed?0xFFFF65CA:0xBEFFA2E2;
            g.world("obstacle.height",color,vp,x,0,z,x,y,z);
            g.ring(confirmed?"obstacle.clearance":"obstacle.candidate",color,vp,x,0,z,
                confirmed?(float)ObstacleMemory.clearance():.045f);
        }
        var map=tracking.room;
        float[] posts=map.measurements(now);
        for(int i=0;i<posts.length;i+=5){
            float x=posts[i],z=posts[i+1];
            if(posts[i+3]<2){
                g.ring("map.candidate",0xBEFFA2E2,vp,x,0,z,.045f);
                continue;
            }
            g.world("map.upright",0xFFFFBBEA,vp,x,0,z,x,posts[i+2],z);
            g.ring("map.footprint",0xFFF86FBD,vp,x,0,z,(float)RoomMap.RADIUS);
        }
        g.recordOnly(!mode.map);
        if(vision)spatial.guides(g,vp,now,visible&&mode.map);
        if(!visible||!mode.map)plan=null;
        else if(plan==null||now-plan.time()>=95_000_000L)
            plan=LiteMapView.sample(now,lens,pet.position(),view,posts,obstacles,vision&&tracking.fusion.fresh(now),
                owner,roam,map.terrain,projection[0]);
        g.recordOnly(false);
        g.pet(vp,pet,owner);
        SessionLog.event("lite.construction","captureNs",fresh?time:null,"stream",currentStream,
            "mapXZHeightHitsAge",posts,"mapRadiusM",RoomMap.RADIUS,
            "mapAdded",map.added(),"mapRemoved",map.contradicted(),"mapExpired",map.expired(),
            "edgeNs",edgeTime,"previewNs",vision?scene.previewTime():-1,"mode",mode.code,"obstaclesXZHeightHitsAge",obstacles,"clearanceM",ObstacleMemory.clearance(),"gridM",.25);
        g.end();
    }
}
