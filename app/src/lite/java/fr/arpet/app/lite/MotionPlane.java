package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayDeque;
import java.util.Arrays;

/** GL-thread fallback for a view dominated by a horizontal surface. Keep
 * the metric vote separate from the rapid velocity filter and from geometry
 * in the room. A clearance estimates the distance down from the lens, not
 * the altitude of either the camera or the object in world coordinates. */
final class MotionPlane {
    private static final long MS=1_000_000L;
    record Estimate(double depth,int votes,double deviation,double score,long age){}
    record Evidence(double height,Estimate metric,double difference){}
    private record Sample(DirectFloor.Delta delta,RangeFit.Fit range,Estimate estimate){}
    private final RangeFit fit=new RangeFit(true);
    private final ArrayDeque<Sample> samples=new ArrayDeque<>(72);
    private final double[] votes=new double[30];
    private long last=-1,knownFloor=-1;
    enum Decision { INVALID, NO_SENSOR, NO_SCALE, UNCONFIRMED, ESTABLISHED, NOMINAL, OUTSIDE, SCALED }
    Decision decision=Decision.INVALID;
    Estimate measured;
    boolean available,applied;
    private boolean enabled=true;
    // Paired replay can disable this fallback without changing the existing solver.
    void disable(){clear();enabled=false;}

    void clear(){samples.clear();fit.reset();last=knownFloor=-1;resetDecision();}
    private void resetDecision(){measured=null;applied=available=false;decision=Decision.INVALID;}

    private static Vec2 orient(Vec2 v,double angle){
        if(angle==0)return v;
        double c=Math.cos(angle),s=Math.sin(angle);
        return new Vec2(c*v.x()-s*v.z(),s*v.x()+c*v.z());
    }
    /** Preserve independent ground measurements. A near-horizon pair
     * consistent with an already confirmed floor can still measure motion.
     * Weak probes may calibrate scale over a longer interval, but cannot by
     * themselves move a camera, validate an anchor or propagate a velocity. */
    ForegroundMotion.Step measure(long at,DirectFloor.Delta delta,DirectFloor.Probe probe,
            HorizontalMotion motion,VerticalMotion vertical,double yaw,double h,boolean floor){
        resetDecision();
        if(!enabled||at<=last||!(h>=.4&&h<=2.4))return null;
        boolean low=probe!=null;
        var d=low?probe.optical():delta;
        last=at;
        if(d==null||at!=d.time()||at-d.from()>120*MS||at-d.from()<9*MS||d.bins()<6||d.samples()<108||
            d.motion()==null||!Double.isFinite(d.motion().length())||
            !(d.ratio()>.72&&d.ratio()<1.35&&d.correlation()>.75&&d.error()<=1)||!Double.isFinite(yaw))return null;
        var hor=motion.shortMotion(d.from(),at);
        var up=vertical.shortMotion(d.from(),at);
        if(hor==null||up==null){decision=Decision.NO_SENSOR;return null;}
        var s=fit.add(d,orient(hor.dv(),yaw),up.dv(),orient(hor.distance(),yaw),up.distance());
        measured=combine(d,s);
        if(measured!=null&&measured.depth()>.85*h&&measured.depth()<1.17*h&&
                measured.votes()>=4&&measured.deviation()<.08*h)knownFloor=at;
        // The independent floor interval lasts as long as the maximum
        // parallax chain. Never erase a floor lock on one nearer object.
        available=measured!=null&&!floor&&(knownFloor<0||at-knownFloor>5240*MS);
        boolean usable=available&&(!low||probe.confirmed());
        record(d,s,usable?measured:null);
        if(measured==null){decision=Decision.NO_SCALE;return null;}
        if(low&&!probe.confirmed()){decision=Decision.UNCONFIRMED;return null;}
        if(!available&&(!low||measured.depth()<.85*h)){decision=Decision.ESTABLISHED;return null;}
        if(!low&&measured.depth()>=.74*h){decision=Decision.NOMINAL;return null;}
        double clearance=measured.depth()/d.ratio(),r=Math.min(1,clearance/h);
        if(!(r>=.24&&clearance>=.28&&clearance<=1.2*h)){decision=Decision.OUTSIDE;return null;}
        applied=true;decision=Decision.SCALED;
        return new ForegroundMotion.Step(d.from(),at,d.motion().times(r),1+(d.ratio()-1)*r,
            "metric",measured.age(),Double.NaN,Double.NaN,clearance,measured.votes(),null,false,up.gravity());
    }

    private void record(DirectFloor.Delta d,RangeFit.Fit s,Estimate scale){
        while(!samples.isEmpty()&&(samples.size()>=105||d.time()-samples.peekFirst().delta().time()>2150*MS))
            samples.removeFirst();
        samples.addLast(new Sample(d,s,scale));
    }
    // Each measured clearance belongs to its own ending exposure.
    // Carry it through consecutive raw ratios before comparing votes.
    private Estimate combine(DirectFloor.Delta d,RangeFit.Fit s){
        long at=d.time(),age=-1,span=0;
        int n=0;double factor=1,score=0;
        var it=samples.descendingIterator();
        while(at-d.time()<=600*MS&&n<votes.length){
            if(s!=null&&s.correlation()>=.88&&s.rms()<=.085&&s.span()>=285*MS){
                double depth=s.depth()*factor;
                if(depth>.24&&depth<2.6){
                    if(age<0)age=at-d.time();
                    votes[n++]=depth;
                    score+=s.correlation();
                    span=at-d.time()-age;
                }
            }
            if(!it.hasNext())break;
            var old=it.next();
            if(d.from()!=old.delta().time())break;
            factor*=d.ratio();
            d=old.delta();s=old.range();
        }
        if(n<3||age>235*MS||span<62*MS)return null;
        Arrays.sort(votes,0,n);
        double median=.5*(votes[n/2]+votes[(n-1)/2]),scatter=0;
        int agreeing=0;
        for(int i=0;i<n;i++){
            double delta=Math.abs(votes[i]-median);
            if(delta<=.045+.10*median){agreeing++;scatter+=delta;}
        }
        if(agreeing<3||agreeing<n*.72||score<n*.9)return null;
        return new Estimate(median,agreeing,scatter/agreeing,score/n,age);
    }
    /** A slow local fit can use an inertial scale only if the fast
     * measurements cover exactly the same interval and agree on direction,
     * size and rise. No extrapolation across a dropped frame, no future
     * votes, and no use of this scale on a protected world reference. */
    Evidence select(LocalWindow.Key source,LocalGroundAnchor.Fit solve,long time){
        if(solve==null||source==null||source.reference().frame().blurred()||solve.inliers()<9||
                solve.inliers()<.70*solve.matches()||!(solve.residual()<=.016))return null;
        long from=source.reference().frame().time();
        double h=source.pose().height(),nominal=source.reference().frame().heightMetres();
        if(time<=from||time-from>1300*MS||!(solve.heightRatio()>.48&&solve.heightRatio()<1.8&&nominal>0))return null;
        long at=time;
        Estimate metric=null;
        double x=0,z=0,ratio=1;
        var it=samples.descendingIterator();
        while(it.hasNext()&&at>from){
            var v=it.next();
            var d=v.delta();
            if(d.time()>time)continue;
            if(d.time()!=at||d.from()<from)return null;
            if(at==time){
                metric=v.estimate();
                if(metric==null)return null;
            }
            x=d.motion().x()+x*d.ratio();z=d.motion().z()+z*d.ratio();ratio*=d.ratio();
            at=d.from();
        }
        if(metric==null||at!=from)return null;
        double depth=metric.depth()/solve.heightRatio(),height=h-depth;
        if(!(depth>.27&&depth>.23*h&&height>.27&&height<1.40&&depth<.79*h))return null;
        double delta=Math.hypot(solve.translation().distance(new Vec2(x,z).times(nominal))/nominal,ratio-solve.heightRatio());
        double length=Math.hypot(solve.translation().length()/nominal,solve.heightRatio()-1);
        if(!(length>.008&&delta<.009+.25*length&&delta<.58*length))return null;
        return new Evidence(height,metric,delta);
    }
}
