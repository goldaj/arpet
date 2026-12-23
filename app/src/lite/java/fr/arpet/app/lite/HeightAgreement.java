package fr.arpet.app.lite;

/** Reject spurious changes of optical scale before a new local reference
 * can accumulate them. Integrate over ONE camera interval, with the velocity
 * corroborated by the preceding intervals. Never recover absolute altitude
 * from acceleration. A static image, an outage or a protected fix wins. */
final class HeightAgreement {
    private static final long MS=1_000_000L;
    record Estimate(long time,double height,double adjusted,double predictedSpeed,
                    double innovation,double endSpeed,int samples,double evidence){
        double correction(){return adjusted-height;}
    }
    private double calibration=1.25,height,velocity,evidence;
    private long last=-1;
    private int count;
    Estimate latest;
    void reset(double h){calibration=h;interrupt();}
    void interrupt(){last=-1;count=0;velocity=evidence=0;latest=null;}
    void reference(long t,double h){
        last=t;height=h;count=0;velocity=evidence=0;
    }
    Estimate estimate(VerticalMotion imu,long time,double measured){
        long span=time-last;
        if(last<=0||span<35*MS||span>320*MS||!Double.isFinite(measured)||measured<.33||measured>2.55)return null;
        var a=imu.integral(last,time);
        if(a==null)return null;
        double dt=span*1e-9,dy=measured-height,raw=dy/dt;
        if(Math.abs(raw)>2.1)return null;
        double expected=velocity+a.distance()/dt;
        double innovation=raw-expected;
        double dir=Math.signum(dy);
        // Keep a short record of independent support for real lifts, including
        // travel above the calibration height or below a normal crouch.
        double impulse=Math.max(Math.abs(a.dv()),Math.abs(a.distance()/dt));
        double support=Math.max(0,1-3.5*Math.abs(innovation))*Math.min(1,impulse*7);
        double credit=Math.max(evidence*Math.exp(-dt*1.65),support);
        double edge=Math.max((height-Math.max(1.48,calibration+.11))/.24,(.69-height)/.19);
        boolean outward=height>calibration&&dir>0||height<.69&&dir<0;
        double risk=outward?Math.min(1,Math.max(0,edge))*(1-credit):0;
        // Allow a low, continuous speed and the measured acceleration. When
        // the lens is close to a limit, avoid learning an uncorroborated
        // optical jump as a new launch velocity.
        double tolerance=(count==0?.23:.085)+.022*Math.min(3,a.peak());
        double allowed=Math.max(0,dir*expected)+tolerance*(1-.79*risk);
        boolean quiet=count>=2&&a.peak()<.22&&Math.abs(velocity)<.095&&Math.abs(innovation)>.24;
        if(quiet)allowed=Math.min(allowed,.048+Math.max(0,dir*expected));
        double excess=Math.max(0,Math.abs(raw)-allowed);
        double weight=quiet?.94:Math.min(.97,(count==0?.24:.50)+.53*risk);
        // In the normal range a continuous, supported optical trajectory
        // outranks the accumulated velocity. Limit soft braking to real
        // contradictions or a growing risk near a calibration limit.
        if(!quiet)weight*=risk;
        double correction=-dir*Math.min(.055,excess*dt*weight);
        double adjusted=measured+correction;
        double mean=(adjusted-height)/dt;
        double gain=(count==0?.65:.23)*(1-.9*risk);
        double speed=velocity+a.dv()+gain*(mean-expected);
        if(Math.abs(mean)<.035&&Math.abs(a.dv())<.06)speed*=.56;
        return new Estimate(time,measured,adjusted,expected,innovation,
            Math.max(-1.7,Math.min(1.7,speed)),count+1,credit);
    }
    void commit(Estimate e,long t,double h){
        latest=null;
        if(e==null||e.time()!=t||Math.abs(e.adjusted()-h)>.001){
            reference(t,h);return;
        }
        latest=e;last=t;height=h;velocity=e.endSpeed();count=e.samples();evidence=e.evidence();
    }
    /** The fitted floor point must keep its image coordinates if the
     * vertical ratio changes. A ratio without its paired translation would
     * slide a stationary companion when the user bends. */
    static LocalGroundAnchor.Fit centre(LocalGroundAnchor.Fit fit,double delta,double clearance,
                                         GroundFlow.Frame old,GroundFlow.Frame frame,MatchTrace trace){
        if(Math.abs(delta)<.00025||clearance<.18||trace==null||
                trace.frameTime()!=frame.time()||trace.referenceTime()!=old.time())return fit;
        double x=0,z=0;int n=0;
        var pairs=trace.accepted();
        for(int i=0;i<pairs.length;i+=4){
            var p=GroundFlow.ground(frame,pairs[i+2],pairs[i+3]);
            if(p!=null){x+=p.x();z+=p.z();n++;}
        }
        if(n<8)return fit;
        return RelativeScale.retarget(fit,old,frame,trace,fit.heightRatio()+delta/clearance,x/n,z/n);
    }
}
