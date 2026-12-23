package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.function.Predicate;

/** Optional steering of an existing catch-up only. The direction is measured
 * between actual footfalls, independently of camera yaw or hand movement. */
final class WalkingFlank {
    private static final long MS=1_000_000L;
    private static final double[] LEADS={1.36,1.52,1.64},OFFSETS={.04,.21,.38};
    private Vec2 lastFoot,forward,landing,course;
    private long time=-1,stepTime=-1,lastUse=-1,period;
    private int steps=-1,side,starts,proposals,intervals;
    private boolean facing;
    private final SeenFloor seenFloor;
    WalkingFlank(SeenFloor seenFloor){this.seenFloor=seenFloor;}
    int starts(){return starts;}
    int proposals(){return proposals;}
    boolean walking(){return facing&&intervals>=2;}
    boolean passing(){return walking()&&side!=0;}
    boolean landing(){return landing!=null&&lastUse==time;}
    void clear(){
        steps=-1;starts=proposals=0;
        time=stepTime=lastUse=-1;
        lastFoot=forward=landing=course=null;side=intervals=0;facing=false;period=0;
    }
    private static double dot(Vec2 a,Vec2 b){return a.x()*b.x()+a.z()*b.z();}

    void observe(Vec2 centre,int count,long now,boolean enabled,float[] view){
        if(!enabled||steps<0||count<steps||now<=time||now-time>300*MS){
            lastFoot=forward=landing=course=null;side=intervals=0;stepTime=lastUse=-1;facing=false;period=0;
            steps=enabled?count:-1;time=now;
            return;
        }
        time=now;
        if(count>steps){
            long dt=now-stepTime;
            Vec2 delta=lastFoot==null?null:centre.minus(lastFoot);
            // Some devices report every other footfall. A long step is only
            // plausible with enough travel time and a coherent next one.
            if(delta==null||count!=steps+1||dt<240*MS||dt>1750*MS||delta.length()<.20
                    ||delta.length()>Math.min(1.95,.20+dt*2.30e-9)){
                forward=null;side=intervals=0;
            }else{
                Vec2 heading=delta.unit();
                if(forward==null||dot(heading,forward)<.70){
                    forward=heading;intervals=1;side=0;period=dt;
                }else{
                    forward=forward.times(.36).plus(heading.times(.64)).unit();intervals++;
                    period=(period+dt)/2;
                }
            }
            lastFoot=centre;stepTime=now;steps=count;
        }
        if(now-stepTime>Math.min(1800*MS,Math.max(1050*MS,period+550*MS))){forward=null;side=intervals=0;}
        if(now-lastUse>630*MS)side=0;
        // The lens can veto a pass when aimed elsewhere. It cannot provide
        // heading, start a catch-up or select a side.
        double n=Math.hypot(view[2],view[10]);
        course=forward;
        if(forward!=null&&intervals>=2){
            // On slow pedometers a whole turn may begin between ticks.
            // Only sustained displacement can refine a measured heading.
            var delta=centre.minus(lastFoot);
            if(delta.length()>.24&&dot(delta,forward)>.4*delta.length()){
                double w=Math.min(.65,(delta.length()-.24)*2);
                course=forward.times(1-w).plus(delta.unit().times(w)).unit();
            }
        }
        facing=course!=null&&n>.17&&-(course.x()*view[2]+course.z()*view[10])>=n*(side==0?.70:.40);
        if(!passing())landing=null;
    }

    Vec2 target(Vec2 from,Vec2 owner,Predicate<Vec2> reachable){
        return target(from,owner,2,false,reachable);
    }

    Vec2 target(Vec2 from,Vec2 owner,double range,boolean clearing,Predicate<Vec2> reachable){
        if(!walking())return null;
        Vec2 offset=from.minus(owner);
        double d=offset.length(),along=dot(offset,course);
        Vec2 right=new Vec2(-course.z(),course.x());
        double lateral=dot(offset,right);
        if(side==0&&!clearing&&along>.37*d)return null;
        // Once ahead, finish the stride on a world-space patch. A new
        // destination is only needed as the walker catches up or turns.
        if(landing!=null){
            Vec2 delta=landing.minus(owner);
            if(dot(delta,course)>1.24&&delta.length()<=range&&Math.abs(dot(delta,right))<.48
                    &&reachable.test(landing)){
                lastUse=time;proposals++;
                return landing;
            }
            landing=null;
        }
        int preferred=side!=0?side:lateral<0?-1:1;
        for(int i=0;i<(side==0?2:1);i++){
            int sign=i==0?preferred:-preferred;
            double angle=Math.atan2(sign*lateral,along);
            if(angle<0&&along<0)angle+=2*Math.PI;
            // Advance in short chords, first catching up and then moving
            // towards a front quarter. Never cut across the owner's disk.
            double turn=Math.toRadians(d>1.75?12:angle<1.6?15:24);
            double goal=Math.max(Math.toRadians(7),angle-turn);
            double radius=Math.min(range-.04,angle>2.0?1.34:1.55);
            Vec2 candidate=owner.plus(course.times(radius*Math.cos(goal)))
                .plus(right.times(sign*radius*Math.sin(goal)));
            if(!reachable.test(candidate))continue;
            if(side==0)starts++;
            if(goal<.14){
                candidate=lead(owner,right,sign,range,candidate,reachable);
                landing=candidate;
            }
            side=sign;lastUse=time;proposals++;
            return candidate;
        }
        return null;
    }

    // At a new landing only, prefer a nearby patch on the chosen side
    // already observed in several views. All exits remain ground-tested.
    private Vec2 lead(Vec2 owner,Vec2 right,int sign,double range,Vec2 base,Predicate<Vec2> reachable){
        if(seenFloor.samples()<3)return base;
        double best=seenFloor.coverage(base)+.08;
        if(best>=1)return base;
        for(double ahead:LEADS)for(double edge:OFFSETS){
            if(Math.hypot(ahead,edge)>range-.04)continue;
            Vec2 p=owner.plus(course.times(ahead)).plus(right.times(sign*edge));
            double score=seenFloor.coverage(p)-.08*Math.abs(edge-.20)-.24*Math.abs(ahead-1.52);
            if(score>best&&reachable.test(p)){base=p;best=score;}
        }
        return base;
    }
}
