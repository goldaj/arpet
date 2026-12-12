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
    private final BearingWindow bearingWindow=new BearingWindow();
    private final RangeFit range=new RangeFit();
    private boolean correcting;
    long blindNs=-1;
    boolean direction;
    boolean driftLimited;
    double layerGain,layerMismatch;
    boolean layerRefined;
    long layerAt=-1;
    boolean closeAligned;
    BearingWindow.Fit turnFit;
    double directionGain,turnGain;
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
        bearingWindow.reset();range.reset();velocity=null;observed=conflict=good=layer=voteTime=scaled=-1;votes=seen=0;plane=rise=slow=stable=0;correcting=false;
    }
    private void clearLayer(){
        closeAligned=false;layerAt=-1;layerRefined=false;layerGain=0;layerMismatch=Double.NaN;
        turnFit=null;directionGain=turnGain=0;
    }
    void reset(){clearLayer();blindNs=-1;direction=driftLimited=false;clearVelocity();reference=last=-1;key=null;gravity=quietTime=0;drift=ZERO;}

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
        return filter(d,at,motion,vertical,h,yaw,null);
    }
    Step filter(DirectFloor.Delta d,long at,HorizontalMotion motion,VerticalMotion vertical,double h,double yaw,DirectFloor.Close close){
        clearLayer();driftLimited=direction=false;blindNs=-1;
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
        var orientation=d!=null&&d.time()==at&&d.from()==from?d.bearing():null;
        if(orientation!=null&&!orientation.usable())orientation=null;
        bearingWindow.add(from,at,orientation,impulse,up.dv(),distance,up.distance());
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
        // A rejected optical scale may still support an already measured
        // change of direction. Compare all three components, including
        // during a lift. Only reset the time since the last visible motion.
        if(d==null&&close!=null&&velocity!=null&&correcting&&seen>=4&&close.from()==from&&close.time()==at){
            Vec2 m=velocity.times(dt).plus(distance);
            double dh=rise*dt+up.distance();
            double a=Math.hypot(m.length(),dh),b=Math.hypot(close.motion().length(),close.rise());
            double dot=m.x()*close.motion().x()+m.z()*close.motion().z()+dh*close.rise();
            closeAligned=a>.19*dt&&a>.041*b&&a<.58*h*b&&dot>.963*a*b;
        }
        if(use||direction||closeAligned)observed=at;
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
                double residual=surface.up()/(dt*.105);
                double confidence=1/(1+residual*residual);
                rise+=surface.up()*k*.72*confidence/dt;
                move=move.plus(surface.horizontal().times(k*2));dy+=surface.up()*k*confidence;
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
        // The global fit may be a foreground surface. A second peak
        // alone cannot set scale. Require simultaneous inertial support.
        // Its cells can also recover a rise less biased by vertical edges.
        if(correcting&&use&&d.layer()!=null&&d.layer().support()>3.5&&speed>.24&&d.correlation()>.89&&d.error()<.84){
            var depth=d.layer();
            boolean refine=depth.motion()!=null&&depth.support()>5;
            double unit=h*depth.factor();
            Vec2 m=d.motion().times(unit);
            if(refine)m=m.times(.45).plus(depth.motion().times(.55*h));
            double dh=refine?depth.rise()*h:(d.ratio()-1)*unit;
            var diff=m.minus(move);
            double lift=dh-dy;
            double error=Math.hypot(diff.length(),lift)/dt;
            layerMismatch=error;
            if(error<Math.min(.16+.11*speed,mismatch*.67)){
                double residual=lift/(dt*.105);
                double confidence=refine?1:1/(1+residual*residual);
                double gain=.27*Math.min(1,depth.support()/8);
                layerAt=at;layerGain=gain;layerRefined=refine;
                velocity=velocity.plus(diff.times(gain/dt));rise+=lift*gain*(refine?.58:.08)*confidence/dt;
                move=move.plus(diff.times(gain*1.25));dy+=lift*gain*(refine?.83:.16)*confidence;
            }
        }
        // During a conflict, the epipolar fit can correct direction
        // independently of the shape or depth of the nearest surface.
        // Reduce its weight if a second plane already supplied a vector.
        if(correcting&&speed>.23&&orientation!=null){
            double length=Math.hypot(move.length(),dy);
            var offsetMove=orientation.axis().times(length).minus(move);
            double offsetLift=orientation.up()*length-dy;
            double change=Math.hypot(offsetMove.length(),offsetLift)/dt;
            if(change<.06+.26*speed){
                directionGain=(layerRefined?.085:.32)*Math.min(1,orientation.count()/32.);
                velocity=velocity.plus(offsetMove.times(directionGain/dt));rise+=offsetLift*directionGain/dt;
                move=move.plus(offsetMove.times(directionGain));dy+=offsetLift*directionGain;
            }
            // Only a series spanning a turn can constrain the speed.
            var fit=bearingWindow.fit(velocity,rise);
            turnFit=fit;
            if(fit!=null){
                Vec2 shift=fit.velocity().minus(velocity);double dr=fit.rise()-rise;
                double diff=Math.hypot(shift.length(),dr);
                if(diff<.12+.15*speed){
                    double gain=(layerRefined?.025:.092)*Math.min(1,fit.rank()/.035)
                                *Math.min(1,.035/Math.max(.001,fit.error()));
                    turnGain=gain;
                    velocity=velocity.plus(shift.times(gain));rise+=dr*gain;
                    move=move.plus(shift.times(gain*dt));dy+=dr*gain*dt;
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
