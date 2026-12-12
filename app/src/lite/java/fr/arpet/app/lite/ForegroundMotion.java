package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Compares the translation measured on the dominant image plane with
 * changes of velocity measured on the phone. For a table at height y the
 * apparent motion per unit lens height is really divided by (h-y).
 * Only the rapid camera chain receives the new ratio. The raw solve,
 * the user's anchor, the pedometer and the obstacle map stay independent. */
final class ForegroundMotion {
    private static final long MS=1_000_000L;
    record Step(long from,long time,Vec2 motion,double ratio,String source,
                long age,double mismatch,double threshold,double clearance,int votes,
                RangeFit.Fit scale,boolean usedScale,double gravity){}
    private long last=-1,good=-1,layer=-1,reference=-1;
    private LivePoseFusion.Pose key;
    private Vec2 velocity;
    private double rise,plane;
    private int seen,votes;
    private final RangeFit range=new RangeFit();
    private boolean correcting;
    long blindNs=-1;
    boolean direction;
    boolean driftLimited;
    private long conflict=-1,observed=-1,voteTime=-1,scaled=-1;
    private double quietTime,gravity,slow,stable;
    private static final Vec2 ZERO=new Vec2(0,0);
    private Vec2 drift=ZERO;

    // Values projected from the device into east/south axes are
    // stable under later corrections to the estimated yaw of the floor.
    Vec2 horizontalBias(){
        return quietTime>.255&&drift.length()<.185?drift:ZERO;
    }
    double calibratedSeconds(){return quietTime;}

    private void clearVelocity(){
        range.reset();velocity=null;observed=conflict=good=layer=voteTime=scaled=-1;votes=seen=0;plane=rise=slow=stable=0;correcting=false;
    }
    void reset(){blindNs=-1;direction=driftLimited=false;clearVelocity();reference=last=-1;key=null;gravity=quietTime=0;drift=ZERO;}

    private static Vec2 orient(Vec2 v,double angle){
        if(angle==0)return v;
        double c=Math.cos(angle),s=Math.sin(angle);
        return new Vec2(c*v.x()-s*v.z(),s*v.x()+c*v.z());
    }

    /** Compare a second, longer baseline only when both of its endpoints
     * were registered to the scene. The full solve arrives after its image.
     * Transport the velocity to the most recent rapid observation. */
    void registered(long time,LivePoseFusion.Pose p,HorizontalMotion motion,VerticalMotion vertical,double yaw){
        if(p==null||time<=reference||reference>0&&time-reference<265*MS)return;
        if(reference>0&&time-reference<=610*MS&&velocity!=null&&time<=last){
            var a=motion.integrate(reference,time);
            var b=vertical.integral(reference,time);
            var c=motion.shortMotion(time,last);
            var e=vertical.shortMotion(time,last);
            if(a!=null&&b!=null&&(time==last||c!=null&&e!=null)){
                double dt=(time-reference)*1e-9;
                Vec2 v=p.horizontal().minus(key.horizontal()).minus(orient(a.distance(),yaw))
                    .times(1/dt).plus(orient(a.dv(),yaw));
                double vy=(p.height()-key.height()-b.distance())/dt+b.dv();
                if(time<last){v=v.plus(orient(c.dv(),yaw));vy+=e.dv();}
                double distance=Math.hypot(v.distance(velocity),vy-rise);
                // A reference correction or a relocalization must not
                // become a spuriously high physical speed.
                if(distance<.45&&v.length()<2.3&&Math.abs(vy)<1.9){
                    velocity=velocity.plus(v.minus(velocity).times(.42));
                    rise+=(vy-rise)*.38;
                    if(distance<.13)good=Math.max(good,time);
                }
            }
        }
        reference=time;key=p;
    }

    private record Plane(double depth,Vec2 horizontal,double up){}
    /** Least squares distance along the measured vector. A moving object
     * that crosses the camera's motion cannot supply this scale. */
    private Plane raised(DirectFloor.Delta d,Vec2 move,double dy,double h,double seconds,double speed,long at){
        var o=d.motion();
        double v=d.ratio()-1;
        double norm=o.x()*o.x()+o.z()*o.z()+v*v;
        double dot=move.x()*o.x()+move.z()*o.z()+v*dy;
        double distance=dot/Math.max(1e-10,norm);
        double offset=h-distance;
        double across=Math.hypot(move.distance(o.times(distance)),dy-distance*v)/seconds;
        if(!(distance>.085&&distance<h*.88&&across<.09+speed*.17))return null;
        if(votes==0||Math.abs(plane-offset)>.21*h||voteTime>0&&at-voteTime>185*MS){
            if(at-good>1450*MS&&layer<=good){votes=0;return null;}
            plane=offset;votes=1;
        }else{
            votes++;
            plane+=(offset-plane)/Math.min(14,votes);
        }
        voteTime=at;
        if(votes<3)return null;
        double depth=h-plane;
        if(depth<.08)return null;
        var diff=o.times(depth).minus(move);
        double delta=depth*v-dy;
        if(Math.hypot(diff.length(),delta)>seconds*(.15+.29*speed))return null;
        layer=at;
        return new Plane(depth,diff,delta);
    }

    /** GL thread, one call per completed exposure. Null means use the
     * original optical result (which may itself be absent). */
    Step filter(DirectFloor.Delta d,long at,HorizontalMotion motion,VerticalMotion vertical,double h,double yaw){
        driftLimited=direction=false;blindNs=-1;
        if(at<=last)return null;
        long from=last;last=at;
        double dt=(at-from)*1e-9;
        if(from<=0||!(h>=.4&&h<=2.4)||dt<.009||dt>.105||!Double.isFinite(yaw)){
            clearVelocity();return null;
        }
        var hor=motion.shortMotion(from,at);
        var up=vertical.shortMotion(from,at);
        if(hor==null||up==null){clearVelocity();return null;}
        Vec2 impulse=orient(hor.dv(),yaw),distance=orient(hor.distance(),yaw);
        boolean use=d!=null&&d.time()==at&&d.from()==from&&d.bins()>=6&&d.samples()>=108
            &&d.correlation()>.75&&d.error()<=1&&d.motion()!=null&&d.ratio()>0;
        // Refine sensor offsets only during optically quiet intervals. The
        // longer baseline in VerticalMotion keeps its own calibration.
        if(use&&d.motion().length()*h<.044*dt&&Math.abs(d.ratio()-1)*h<.040*dt&&
                hor.dv().length()<.58*dt&&Math.abs(up.dv())<.65*dt){
            double value=up.gravity()+up.dv()/dt;
            quietTime+=dt;
            gravity+=(value-gravity)*dt/Math.min(1.35,quietTime);
            drift=drift.plus(hor.dv().times(1/dt).minus(drift).times(dt/Math.min(1.35,quietTime)));
        }
        if(quietTime>.255&&Math.abs(gravity-9.80665)<.205){
            double bias=gravity-up.gravity();
            up=new AxisIntegral(up.dv()-dt*bias,up.distance()-.5*dt*dt*bias,gravity,up.peak());
        }
        var offset=horizontalBias();
        if(offset.length()>0){
            Vec2 bias=orient(offset,yaw);
            impulse=impulse.minus(bias.times(dt));distance=distance.minus(bias.times(dt*dt*.5));
        }
        var fitted=range.add(use?d:null,impulse,up.dv(),distance,up.distance());
        // A succession of plausible raised planes cannot renew the
        // original reference indefinitely. No forecast across a gap in
        // accelerometer coverage, a reset or a large shock.
        // Require renewed optical evidence. A measured nearer plane
        // allows slightly longer interruptions than one contradiction.
        // A vertical face fits a floor homography poorly. Its lateral
        // motion can still independently confirm a translation direction,
        // never the height, speed or distance of the supposed floor.
        if(!use&&layer>good&&velocity!=null&&d!=null&&d.time()==at&&d.from()==from&&
                d.bins()>=9&&d.samples()>=185&&d.correlation()>.89&&d.error()<=1.16&&d.motion()!=null){
            Vec2 o=d.motion(),v=velocity.times(dt).plus(distance);
            double a=v.length(),b=o.length();
            direction=a>.14*dt&&b*h>a*.95&&b*.09<a&&v.x()*o.x()+v.z()*o.z()>.932*a*b;
        }
        if(use||direction)observed=at;
        blindNs=observed<=0?-1:at-observed;
        boolean recentScale=scaled>good&&at-scaled<=1580*MS;
        long age=at-good;
        long budget=layer<=good?1450:recentScale?7400:4300;
        driftLimited=velocity!=null&&(blindNs>(layer>good?740:475)*MS||
            at-Math.max(good,layer)>1950*MS||age>budget*MS);
        if(velocity==null||driftLimited){
            clearVelocity();
            if(use){
                velocity=d.motion().times(h).minus(distance).times(1/dt).plus(impulse);
                rise=((d.ratio()-1)*h-up.distance())/dt+up.dv();seen=1;observed=good=at;
            }
            return null;
        }
        Vec2 move=velocity.times(dt).plus(distance);
        double dy=rise*dt+up.distance();
        double speed=Math.hypot(move.length(),dy)/dt;
        slow+=(dy/dt-slow)*Math.min(1,dt/.215);
        if(Math.abs(slow)>.16||Math.abs(rise)>.335)stable=0;else stable+=dt;
        velocity=velocity.plus(impulse);rise+=up.dv();
        double mismatch=use?Math.hypot(move.distance(d.motion().times(h)),dy-(d.ratio()-1)*h)/dt:Double.NaN;
        double gate=.068+.06*speed+.0004/dt;
        if(!(speed<=2.2&&Math.abs(rise)<=1.65)){clearVelocity();return null;}
        String source;
        double clearance=Double.NaN;
        boolean usedScale=false;
        if(use&&(seen<4||mismatch<gate)){
            double a=seen<5?.45:.058*Math.min(1,.45*gate/Math.max(.001,mismatch));
            velocity=velocity.plus(d.motion().times(h).minus(move).times(a/dt));
            rise+=((d.ratio()-1)*h-dy)*a/dt;
            seen++;good=at;votes=0;plane=0;layer=-1;correcting=false;
            if(seen<4||mismatch<=gate*.54)return null;
            double k=Math.min(1,(mismatch/gate-.54)*2);
            move=move.times(k).plus(d.motion().times(h*(1-k)));
            dy=dy*k+(d.ratio()-1)*h*(1-k);
            source="blend";
        }else{
            // A blank image by itself is not evidence of a nearer plane.
            // Leave brief ordinary losses to RapidTrack.display().
            if(use)conflict=at;
            if(seen<4||!use&&!correcting&&at-conflict>265*MS){clearVelocity();return null;}
            correcting=true;
            var surface=use&&speed>.14?raised(d,move,dy,h,dt,speed,at):null;
            if(surface!=null){
                clearance=surface.depth();
                double k=.08*Math.min(1,votes*.13);
                velocity=velocity.plus(surface.horizontal().times(k/dt));
                rise+=surface.up()*k*.72/dt;
                move=move.plus(surface.horizontal().times(k*2));dy+=surface.up()*k;
                source="plane";
            }else source="inertia";
            if(fitted!=null&&fitted.correlation()>.935&&fitted.span()>420*MS&&fitted.rms()<.078){
                Vec2 shift=fitted.velocity().minus(velocity);double dr=fitted.rise()-rise;
                double diff=Math.hypot(shift.length(),dr);
                if(fitted.depth()<h*1.09&&diff<.21+.215*speed){
                    double gain=.08;
                    velocity=velocity.plus(shift.times(gain));rise+=dr*gain;
                    move=move.plus(shift.times(gain*dt));dy+=dr*gain*dt;
                    usedScale=true;
                    // Motion on a table can remain the dominant observation
                    // for seconds. A new acceleration transient supplying
                    // consistent metric depth can renew it briefly.
                    if(surface!=null&&votes>=8&&fitted.span()>570*MS&&fitted.correlation()>.95&&
                            Math.abs(fitted.depth()-clearance)<.155&&diff<.12)scaled=at;
                }
            }
        }
        // A near vertical face can leak sideways parallax into height.
        // Attenuate only the small slow term after a sustained conflict.
        // A lift, a crouch, or a full floor match cancels this condition.
        if(correcting&&stable>.445&&speed>.14&&at-good>98*MS){
            double amount=slow*Math.min(1,Math.max(0,(.156-Math.abs(slow))/.055))*Math.min(.2,dt*2.45);
            rise-=amount;dy-=dt*amount;
        }
        return new Step(from,at,move.times(1/h),1+dy/h,source,at-good,mismatch,gate,clearance,votes,fitted,usedScale,up.gravity());
    }
}
