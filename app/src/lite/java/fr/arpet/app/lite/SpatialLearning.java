package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.app.lite.SessionLearning.Task;
import fr.arpet.app.lite.SessionLearning.Trial;
import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Short-lived questions, answered solely by later raw, checked stereo.
 * The classifier never learns from its own map, mesh, extrapolated mask
 * or confidence as an outcome. Invisible or occluded is not negative. */
final class SpatialLearning {
    private static final long MS=1_000_000L;
    private record Probe(long at,V eye,V point,Vec2 origin,Trial trial){}
    private final ArrayDeque<Probe> pending=new ArrayDeque<>();
    private final SessionLearning model;
    private long last;
    private int phase;
    SpatialLearning(SessionLearning model){this.model=model;}
    void clear(){last=0;pending.clear();}
    static double adjustment(Trial t){return t==null?0:t.used()-t.base();}
    private Trial detect(DepthSweep.Result stereo,DepthSweep.Point p){
        double trust=Math.min(1,Math.max(0,(p.score()-.78)/.22));
        double base=.65+.22*trust;
        int neighbours=0,inconsistent=0;
        for(var q:stereo.points()){
            if(!q.checked())continue;
            int x=q.x()-p.x(),y=q.y()-p.y();
            if(x*x+y*y>20*20)continue;
            if(Math.abs(p.depth()-q.depth())>.12+.07*p.depth())inconsistent++;
            else neighbours++;
        }
        return model.predict(Task.DETECT,base,trust,neighbours*.25,stereo.baseline()*3,
            p.depth()*.32,Math.abs(p.world().y())<.075?1:0,Math.abs(p.world().y())*.7,
            inconsistent*.25,stereo.checked()/(double)Math.max(1,stereo.tested()));
    }
    boolean usable(DepthSweep.Result stereo,DepthSweep.Point p){
        if(p.score()<.81||SceneObjects.moving(p.label()))return false;
        // An unverified point can only support a hypothesis, never confirm one.
        if(p.checked()||!model.enabled()||p.score()<.90||p.score()>=.96)
            return p.checked()||p.score()>=.93;
        return p.score()+.088*adjustment(detect(stereo,p))>=.93;
    }
    static Trial floor(SessionLearning model,SurfaceAtlas.Model map,Vec2 from,Vec2 to){
        if(model==null||!model.enabled()||map==null||map.time()<=0)return null;
        double gap=.88,near=0,under=0;
        var a=from==null?to:from;
        for(var b:map.layout().occupied()){
            if(!RoomVolumes.body(b))continue;
            double d=ObstacleMemory.distance(a,to,b.at())-b.width()-.24;
            gap=Math.min(gap,d);
            if(d<.38)near+=.2;
        }
        for(var surface:map.shelves())if(surface.includes(to,0))under=surface.height();
        double support=map.support(to),mid=from==null?support:map.support(a.plus(to).times(.5));
        double distance=a.distance(to);
        double base=.51+.22*support+.11*mid+.09*gap-(gap<0?.39:0);
        return model.predict(from==null?Task.PLACE:Task.ROUTE,base,
            support,mid,gap,near,under,distance*.75,map.floor().size()/65.,map.blocks().size()/40.);
    }
    void observe(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model prior){
        var c=view.camera();long time=c.time();
        if(!model.enabled()||time<=last||time-last>1500*MS)clear();
        if(!model.enabled())return;
        last=time;
        int n=pending.size();
        for(int i=0;i<n;i++){
            var q=pending.removeFirst();
            long age=time-q.at();
            if(age>1800*MS)continue;
            int y=age>=150*MS&&apart(q.eye(),c.centre())&&stereo.checked()>0?
                answer(q,view,stereo):0;
            if(y!=0)model.observe(q.trial(),y>0);else pending.addLast(q);
        }
        if(stereo.points().isEmpty())return;
        // Rotate a bounded, distributed sample. A long scan does not make
        // either the replay queue or the on-disk model grow.
        int seen=0,length=stereo.points().size();
        for(int i=0;i<length&&seen<10;i++){
            var p=stereo.points().get((17*phase+i)%length);
            if(p.checked()||p.score()<.87||SceneObjects.moving(p.label())||p.world().y()<-.07||p.depth()>4.5)continue;
            queue(c,p.world(),null,detect(stereo,p));seen++;
        }
        int inc=Math.max(1,(stereo.points().size()+9)/10),count=0;
        for(int k=phase++%inc;k<stereo.points().size();k+=inc){
            var p=stereo.points().get(k);
            if(p.score()<.81||SceneObjects.moving(p.label())||p.world().y()<-.07||p.depth()>4.5)continue;
            if(prior.time()<=0||time-prior.time()>1300*MS||count>=4||p.world().y()>.65)continue;
            Vec2 pos=new Vec2(p.world().x(),p.world().z());
            V ground=new V(pos.x(),0,pos.z());
            queue(c,ground,null,floor(model,prior,null,pos));
            var eye=new Vec2(c.centre().x(),c.centre().z());
            var d=eye.minus(pos);
            if(d.length()>.62){
                var from=pos.plus(d.unit().times(.52));
                queue(c,ground,from,floor(model,prior,from,pos));
            }
            count++;
        }
    }
    private void queue(Camera c,V p,Vec2 from,Trial trial){
        if(trial==null)return;
        if(pending.size()>=80)pending.removeFirst();
        pending.addLast(new Probe(c.time(),c.centre(),p,from,trial));
    }
    private static boolean apart(V a,V b){
        double dx=a.x()-b.x(),dy=a.y()-b.y(),dz=a.z()-b.z();
        return dx*dx+dy*dy+dz*dz>.12*.12;
    }
    private static int answer(Probe q,DepthSweep.View view,DepthSweep.Result stereo){
        var c=view.camera();var target=q.point();
        var ray=target.minus(c.centre());
        double depth=ray.dot(c.forward());
        if(depth<.27||depth>5)return 0;
        double u=c.cx()+c.fx()*ray.dot(c.right())/depth,v=c.cy()+c.fy()*ray.dot(c.up())/depth;
        if(u<3||v<3||u>=view.image().width()-3||v>=view.image().height()-3||
            view.mask()!=null&&SceneObjects.moving(view.mask().label((int)u,(int)v)))return 0;
        int free=0,occupied=0,through=0,mid=0;
        boolean detect=q.trial().task()==Task.DETECT;
        double mx=0,mz=0;
        if(q.origin()!=null){mx=.5*(target.x()+q.origin().x());mz=.5*(target.z()+q.origin().z());}
        for(var p:stereo.points()){
            if(!p.checked()||p.score()<.86||SceneObjects.moving(p.label()))continue;
            var world=p.world();double dx=world.x()-target.x(),dz=world.z()-target.z();
            if(detect){
                double dy=world.y()-target.y();
                if(dx*dx+dy*dy+dz*dz<.0056)return 1;
                double du=p.x()-u,dv=p.y()-v;
                double dist=du*du+dv*dv;
                if(dist<34&&p.depth()>depth+.25)through+=dist<5&&p.depth()>depth+.32?2:1;
            }else{
                boolean near=dx*dx+dz*dz<.19*.19;
                double x=world.x()-mx,z=world.z()-mz;
                boolean between=q.origin()!=null&&x*x+z*z<.19*.19;
                if(!near&&!between)continue;
                if(Math.abs(world.y())<.055){if(near)free++;else mid++;}
                else if(world.y()>.105&&world.y()<.505)occupied++;
            }
        }
        if(detect)return through>=2?-1:0;
        if(occupied>=2&&free==0)return -1;
        if(free>=2&&occupied==0&&(q.origin()==null||mid>0))return 1;
        return 0;
    }
}
