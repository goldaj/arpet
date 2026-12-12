package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.function.Predicate;

/** Optional steering of an existing catch-up only. The direction is measured
 * between actual footfalls, independently of camera yaw or hand movement. */
final class WalkingFlank {
    private static final long MS=1_000_000L;
    private Vec2 lastFoot,forward;
    private long time=-1,stepTime=-1,lastUse=-1;
    private int steps=-1,side,starts,proposals,intervals;
    private boolean facing;
    int starts(){return starts;}
    int proposals(){return proposals;}
    void clear(){
        steps=-1;starts=proposals=0;
        time=stepTime=lastUse=-1;
        lastFoot=forward=null;side=intervals=0;facing=false;
    }
    private static double dot(Vec2 a,Vec2 b){return a.x()*b.x()+a.z()*b.z();}

    void observe(Vec2 centre,int count,long now,boolean enabled,float[] view){
        if(!enabled||steps<0||count<steps||now<=time||now-time>300*MS){
            lastFoot=forward=null;side=intervals=0;stepTime=lastUse=-1;
            steps=enabled?count:-1;time=now;
            return;
        }
        time=now;
        if(count>steps){
            long dt=now-stepTime;
            Vec2 delta=lastFoot==null?null:centre.minus(lastFoot);
            if(delta==null||count!=steps+1||dt<240*MS||dt>1050*MS||delta.length()<.23||delta.length()>1.05){
                forward=null;side=intervals=0;
            }else{
                Vec2 heading=delta.unit();
                if(forward==null||dot(heading,forward)<.90){
                    forward=heading;intervals=1;side=0;
                }else{forward=forward.times(.6).plus(heading.times(.4)).unit();intervals++;}
            }
            lastFoot=centre;stepTime=now;steps=count;
        }
        if(now-stepTime>950*MS){forward=null;side=intervals=0;}
        if(now-lastUse>250*MS)side=0;
        // The lens can veto a pass when aimed elsewhere. It cannot provide
        // heading, start a catch-up or select a side.
        double n=Math.hypot(view[2],view[10]);
        facing=forward!=null&&n>.35&&-(forward.x()*view[2]+forward.z()*view[10])>=n*(side==0?.94:.80);
    }

    Vec2 target(Vec2 from,Vec2 owner,Predicate<Vec2> reachable){
        if(!facing||intervals<2)return null;
        Vec2 offset=from.minus(owner);
        double d=offset.length(),along=dot(offset,forward);
        Vec2 right=new Vec2(-forward.z(),forward.x());
        double lateral=dot(offset,right);
        if(side==0&&along>-.30*d)return null;
        int preferred=side!=0?side:lateral<0?-1:1;
        for(int i=0;i<(side==0?2:1);i++){
            int sign=i==0?preferred:-preferred;
            double angle=Math.atan2(sign*lateral,along);
            if(angle<0&&along<0)angle+=2*Math.PI;
            // Advance in short chords, first catching up and then moving
            // towards a front quarter. Never cut across the owner's disk.
            double turn=Math.toRadians(d>1.75?12:angle<1.6?13:24);
            double goal=Math.max(Math.toRadians(11),angle-turn);
            double radius=angle>2.0?1.37:1.65;
            Vec2 candidate=owner.plus(forward.times(radius*Math.cos(goal)))
                .plus(right.times(sign*radius*Math.sin(goal)));
            if(!reachable.test(candidate))continue;
            if(side==0)starts++;
            side=sign;lastUse=time;proposals++;
            return candidate;
        }
        return null;
    }
}
