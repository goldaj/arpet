package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Session-local floor footprints of repeatedly triangulated upright edges.
 * The short-lived point detector remains independent. Only walking consults
 * this map. A stale footprint must never relocate an anchored companion. */
final class RoomMap implements Ground.Navigation {
    private static final long MS=1_000_000L;
    private static final int CAPACITY=32;
    static final double BODY=PetTuning.DIAMETER*.65,RADIUS=BODY+.12;
    private static final int[] EXIT_DEGREES={0,20,-20,40,-40,60,-60,75,-75,84,-84};
    private final ObstacleMemory points;
    final SeenFloor seenFloor=new SeenFloor();
    final WalkingFlank flank=new WalkingFlank(seenFloor);
    final RoomTerrain terrain=new RoomTerrain();
    private final SupportedView stand=new SupportedView();
    int epoch;
    SessionLearning learning;
    RoomMemory.Preview forecast;
    private record Journey(long started,Vec2 origin,Vec2 goal,SessionLearning.Trial prediction){}
    private Journey journey;
    private record Finished(Journey route,Vec2 end,long stopped,boolean blocked){}
    private final java.util.ArrayDeque<Finished> awaiting=new java.util.ArrayDeque<>();
    int trips,delayed,expiredTrips;
    private long reviewed;
    int waitingTrips(){return awaiting.size();}
    void cancelTravel(){journey=null;awaiting.clear();reviewed=0;}
    // Geometry can arrive after a short walk has ended. Freeze the actual
    // segment at the stop and give it a brief chance to be observed.
    // Later positions, old samples and predictions are never evidence.
    private void review(long time){
        if(awaiting.isEmpty())return;
        var model=terrain.model();
        boolean fresh=model.time()>reviewed&&model.time()<=time;
        if(fresh)reviewed=model.time();
        for(int i=awaiting.size();i>0;i--){
            var completed=awaiting.removeFirst();
            var route=completed.route();
            long age=time-completed.stopped();
            if(age<0||age>1700*MS||time-route.started()>3100*MS){expiredTrips++;continue;}
            if(fresh&&model.time()>route.started()){
                Vec2 a=completed.blocked()?completed.end():route.origin();
                Vec2 b=completed.blocked()?route.goal():completed.end();
                int proof=evidence(model.cloud(),route.started(),a,b);
                if(proof<0&&!supportsSegment(a,b)||proof>0&&!completed.blocked()&&supportsSegment(a,b)){
                    if(learning.walk(route.prediction(),proof>0))delayed++;
                    continue;
                }
            }
            awaiting.addLast(completed);
        }
    }
    // Only a new checked sample can answer a journey. A new model time,
    // a remembered obstacle, or advancing the simulation is insufficient.
    static int evidence(List<SurfaceAtlas.Surfel> cloud,long since,Vec2 a,Vec2 b){
        int floor=0,wall=0;
        for(var s:cloud){
            if(s.sampled()<=since||s.hits()<2||SceneObjects.moving(s.label()))continue;
            var p=s.point();
            if(ObstacleMemory.squared(a,b,p.x(),p.z())>.18*.18)continue;
            if(s.floor()&&Math.abs(p.y())<.075)floor++;
            else if(p.y()>.105&&p.y()<.52)wall++;
        }
        if(wall>=2)return -1;
        return floor>=2&&wall==0?1:0;
    }
    void travel(long time,Vec2 position,Vec2 waypoint,boolean walking,boolean blocked){
        if(learning==null||!learning.enabled()||position==null){
            cancelTravel();return;
        }
        review(time);
        if(terrain.model().time()<=0){journey=null;return;}
        if(journey!=null){
            long dt=time-journey.started();
            var goal=journey.goal();
            double progress=journey.origin().distance(goal)-position.distance(goal);
            if(dt<0||dt>1_800*MS||position.distance(journey.origin())>.85||
                ObstacleMemory.squared(journey.origin(),goal,position.x(),position.z())>.18*.18)journey=null;
            else if(dt>=160*MS&&terrain.model().time()>journey.started()&&
                    !supportsSegment(position,goal)&&evidence(terrain.model().cloud(),journey.started(),position,goal)<0){
                // A new physical measurement obstructs the intended segment.
                learning.walk(journey.prediction(),false);journey=null;
            }else if(dt>=200*MS&&progress>.16&&!blocked&&terrain.model().time()>journey.started()&&
                    supportsSegment(journey.origin(),position)&&evidence(terrain.model().cloud(),journey.started(),journey.origin(),position)>0){
                learning.walk(journey.prediction(),true);journey=null;
            }else if(!walking||blocked||waypoint==null||position.distance(goal)<.08){
                if(dt>=160*MS&&blocked||dt>=200*MS&&progress>.16&&!blocked&&supportsSegment(journey.origin(),position)){
                    if(awaiting.size()==4){awaiting.removeFirst();expiredTrips++;}
                    awaiting.addLast(new Finished(journey,position,time,blocked));
                }
                journey=null;
            }
        }
        if(journey!=null||!walking||blocked||waypoint==null||position.distance(waypoint)<.25)return;
        var goal=position.plus(waypoint.minus(position).unit().times(Math.min(.60,position.distance(waypoint))));
        if(supportsSegment(position,goal)){
            journey=new Journey(time,position,goal,SpatialLearning.floor(learning,terrain.model(),position,goal));trips++;
        }
    }
    double landing(Vec2 p){
        var t=SpatialLearning.floor(learning,terrain.model(),null,p);
        double score=t==null?.5:t.used();
        return score+(terrain.model().support(p)>.7?0:RoomMemory.preference(forecast,p,p));
    }
    @Override public double preference(Vec2 from,Vec2 to){
        var t=SpatialLearning.floor(learning,terrain.model(),from,to);
        double prior=terrain.model().support(to)>.7?0:RoomMemory.preference(forecast,from,to);
        return .70*SpatialLearning.adjustment(t)+prior;
    }
    private final ArrayList<Post> posts=new ArrayList<>(CAPACITY);
    private long last=-1,seen=-1;
    private int added,contradicted,expired,checks;
    private int exits,exitSteps,exitWaits;
    private Vec2 exitTarget;
    private static final class Post {
        Vec2 at,view,clearView;
        long last,clearAt;
        double height;
        int hits=1;
        Post(Vec2 p,Vec2 v,double h,long t){at=p;view=v;height=h;last=t;}
        boolean active(){return hits>=2;}
        long lifetime(){return (hits<2?1600:hits==2?14000:30000)*MS;}
    }

    RoomMap(ObstacleMemory points){this.points=points;}
    int confirmed(){int n=0;for(var p:posts)if(p.active())n++;return n;}
    int pending(){return posts.size()-confirmed();}
    int added(){return added;}
    int contradicted(){return contradicted;}
    int expired(){return expired;}
    int checks(){return checks;}
    int exits(){return exits;}
    int exitSteps(){return exitSteps;}
    int exitWaits(){return exitWaits;}
    void clear(){
        epoch++;cancelTravel();forecast=null;
        posts.clear();last=seen=-1;
        flank.clear();seenFloor.clear();terrain.clear();stand.clear();
        added=contradicted=expired=checks=0;
        exits=exitSteps=exitWaits=0;exitTarget=null;
    }
    void expire(long time){
        terrain.expire(time);
        // A long gap leaves old and new world positions incomparable.
        boolean lost=seen>0&&time-seen>2_000*MS;
        for(int i=posts.size()-1;i>=0;i--){
            Post p=posts.get(i);
            if(lost||time-p.last>p.lifetime()){
                if(p.active())expired++;
                posts.remove(i);
            }
        }
    }
    void observe(long time,AnchoredPose.Pose pose,List<SceneTracks.Line> lines){
        if(time<=last||pose==null)return;
        expire(time);last=seen=time;
        for(var l:lines){
            var v=l.xyz();
            if(v==null||v.length!=6||l.views()<4||!(l.parallaxDeg()>=4.5&&l.residualPx()<=.95))continue;
            double lo=Math.min(v[1],v[4]),hi=Math.max(v[1],v[4]);
            // Require a visible upright span overlapping the body. A floating
            // shelf, a horizontal seam or a single pixel cannot imply a wall.
            if(!(lo>=-.12&&lo<=.32&&hi>=.27&&hi-lo>=.18&&hi<=2.6))continue;
            if(!(Math.hypot(v[0]-v[3],v[2]-v[5])<=.25*(hi-lo)))continue;
            double f=(.20-v[1])/(v[4]-v[1]);
            Vec2 point=new Vec2(v[0]+f*(v[3]-v[0]),v[2]+f*(v[5]-v[2]));
            double range=point.distance(pose.horizontal());
            if(range>=.20&&range<=3)remember(point,pose.horizontal(),hi,time);
        }
        // Positive contradictory evidence only. A floor seam passing through
        // the footprint must be seen from two new viewpoints. Absence of
        // detections or an off-screen post tells us nothing about clearance.
        for(int i=posts.size()-1;i>=0;i--){
            var p=posts.get(i);
            if(!p.active()||time-p.last<700*MS)continue;
            for(var l:lines){
                if(!crossesFloor(l,p.at))continue;
                if(p.clearView==null||time-p.clearAt>1200*MS){
                    p.clearView=pose.horizontal();p.clearAt=time;
                }else if(time-p.clearAt>=120*MS&&p.clearView.distance(pose.horizontal())>=.12){
                    posts.remove(i);contradicted++;
                }
                break;
            }
        }
    }
    void measured(GroundFlow.Frame frame,AnchoredPose.Pose pose,List<SceneTracks.Line> lines){
        if(frame.time()<=last||pose==null)return;
        observe(frame.time(),pose,lines);
        stand.remember(frame,pose);
    }
    boolean supported(GroundFlow.Frame frame,AnchoredPose.Pose pose,boolean resting){
        if(!resting||!stand.supports(frame,pose))return false;
        // Keep the frame of reference alive. Individual obstacles retain
        // their original last-seen time and expire even on a static stand.
        seen=frame.time();
        return true;
    }
    private static boolean crossesFloor(SceneTracks.Line line,Vec2 p){
        double[] a=line.xyz();
        if(a==null||a.length!=6||line.views()<4||!(line.parallaxDeg()>=5&&line.residualPx()<=.8)
                ||Math.abs(a[1])>.045||Math.abs(a[4])>.045)return false;
        double dx=a[3]-a[0],dz=a[5]-a[2],len=Math.hypot(dx,dz);
        if(len<.32)return false;
        double x=p.x()-a[0],z=p.z()-a[2],along=(x*dx+z*dz)/len;
        return along>.12&&along<len-.12&&Math.abs(x*dz-z*dx)<.055*len;
    }
    private void remember(Vec2 point,Vec2 view,double height,long time){
        Post match=null;
        double min=.135;
        for(var p:posts){
            double d=point.distance(p.at);
            if(d<min){match=p;min=d;}
        }
        if(match==null){
            if(posts.size()>=CAPACITY){
                Post evict=null;
                for(var p:posts)if(!p.active()&&(evict==null||p.last<evict.last))evict=p;
                if(evict==null)return;
                posts.remove(evict);
            }
            posts.add(new Post(point,view,height,time));return;
        }
        match.clearView=null;
        if(time-match.last<90*MS||view.distance(match.view)<.065)return;
        match.at=match.at.times(.75).plus(point.times(.25));
        match.height=.75*match.height+.25*height;
        if(!match.active())added++;
        match.hits=Math.min(8,match.hits+1);match.last=time;match.view=view;
    }
    /** Packed x, z, observed top, independent sightings, age in seconds. */
    float[] measurements(long now){
        float[] data=new float[posts.size()*5];int n=0;
        for(var p:posts){
            data[n++]=(float)p.at.x();data[n++]=(float)p.at.z();data[n++]=(float)p.height;
            data[n++]=p.hits;data[n++]=(now-p.last)*1e-9f;
        }
        return data;
    }
    @Override public boolean supports(Vec2 p){return points.supports(p);}
    @Override public boolean canOccupy(Vec2 p){
        if(!points.canOccupy(p)||terrain.room(p,p)<0)return false;
        for(var post:posts)if(post.active()&&post.at.distance(p)<RADIUS){
            checks++;return false;
        }
        return true;
    }
    @Override public boolean supportsSegment(Vec2 from,Vec2 to){
        if(!points.clearSegment(from,to)||terrain.room(from,to)<0)return false;
        for(var post:posts)if(post.active()&&ObstacleMemory.crosses(from,to,post.at,RADIUS)){
            checks++;return false;
        }
        return true;
    }

    /** No new entry into any clearance disk. An existing overlap is
     * recoverable only in the uncertainty margin, never inside the body.
     * A positive derivative of squared distance at the start ensures
     * strictly increasing clearance along the entire straight segment. */
    private boolean outward(Vec2 from,Vec2 to){
        if(!points.clearSegment(from,to)||!terrain.outward(from,to))return false;
        double dx=to.x()-from.x(),dz=to.z()-from.z();
        for(var post:posts)if(post.active()){
            Vec2 p=post.at;
            double d=from.distance(p);
            if(d<RADIUS){
                if(d<BODY||to.distance(p)<RADIUS||(from.x()-p.x())*dx+(from.z()-p.z())*dz<=0)return false;
            }else if(ObstacleMemory.crosses(from,to,p,RADIUS))return false;
        }
        return true;
    }

    @Override public Vec2 marginExit(Vec2 from,Predicate<Vec2> reachable){
        Vec2 sum=terrain.away(from);
        for(var post:posts)if(post.active()&&post.at.distance(from)<RADIUS){
            if(post.at.distance(from)<BODY){exitWaits++;exitTarget=null;return null;}
            sum=sum.plus(from.minus(post.at).unit());
        }
        if(sum.length()>1e-6&&points.canOccupy(from)){
            if(exitTarget!=null&&from.distance(exitTarget)<=.35
                    &&reachable.test(exitTarget)&&outward(from,exitTarget))return exitTarget;
            double heading=Math.atan2(sum.x(),sum.z());
            for(int offset:EXIT_DEGREES){
                Vec2 dir=Vec2.polar(heading+Math.toRadians(offset),1);
                double length=terrain.exitLength(from,dir);
                for(var post:posts)if(post.active()){
                    double d=post.at.distance(from);
                    if(d>=RADIUS)continue;
                    double projection=(from.x()-post.at.x())*dir.x()+(from.z()-post.at.z())*dir.z();
                    // Exit each overlapped circle by a small extra margin.
                    double edge=RADIUS+.025;
                    length=Math.max(length,Math.sqrt(edge*edge-d*d+projection*projection)-projection);
                }
                if(length>.35)continue;
                Vec2 to=from.plus(dir.times(length));
                if(reachable.test(to)&&outward(from,to)){exitTarget=to;return to;}
            }
        }
        exitWaits++;exitTarget=null;return null;
    }
    @Override public void exitStep(Vec2 position){
        exitSteps++;
        if(terrain.room(position,position)<0)return;
        for(var post:posts)if(post.active()&&post.at.distance(position)<RADIUS)return;
        exits++;exitTarget=null;
    }
    @Override public boolean walking(){return flank.walking();}
    @Override public boolean passing(){return flank.passing();}
    @Override public Vec2 followTarget(Vec2 from,Vec2 owner,double radius,boolean clearing,Predicate<Vec2> reachable){
        return flank.target(from,owner,radius,clearing,reachable);
    }
    @Override public Vec2 interest(Vec2 from,Vec2 previous){
        Vec2 found=terrain.interest(from,previous);
        double best=found==null?2.65:from.distance(found)*.65;
        for(var p:posts)if(p.active()){
            double cost=p.at.distance(from)+(previous!=null&&previous.distance(p.at)<.40?1.2:0);
            if(cost<best){best=cost;found=p.at;}
        }
        return found;
    }
    @Override public double room(Vec2 from,Vec2 to){
        if(to==null)return 0;
        double gap=Math.min(points.room(from,to),terrain.room(from,to));
        for(var p:posts)if(p.active())
            gap=Math.min(gap,ObstacleMemory.distance(from,to,p.at)-RADIUS);
        return gap;
    }
    @Override public double familiarity(Vec2 p){return terrain.familiarity(p);}
    @Override public double coverage(Vec2 p){return seenFloor.coverage(p);}
    @Override public Refuge refuge(Vec2 from,Predicate<Vec2> reachable){
        return terrain.refuge(from,p->canOccupy(p)&&supportsSegment(from,p)&&reachable.test(p));
    }
    @Override public boolean present(Refuge spot){return canOccupy(spot.at())&&terrain.present(spot);}
}
