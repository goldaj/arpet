package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** A session-only metric ruler learned from adjacent, regularly spaced
 * ground edges. A single image cannot determine the physical spacing.
 * Strong consecutive measurements initialise it from the calibrated pose.
 * Keep direction and scale across short occlusions, never count stripes
 * through a gap. No absolute heading or geographic coordinates. */
final class FloorGuide {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final int SEEDS=5;
    private final double[] widths=new double[SEEDS];
    private Vec2 normal;
    private int seeds,run;
    private long start=-1,last=-1,previousTime=-1;
    private double width,measured,rate,previousError,turn;
    private double origin=Double.NaN;
    record Reading(double height,double delta,Vec2 shift,double phaseError,int streak,double angle,
                   double pitch,double gain){
        AnchoredPose.Pose apply(AnchoredPose.Pose p){
            return new AnchoredPose.Pose(p.horizontal().plus(shift),p.height()+delta);
        }
    }
    Reading translate(Reading reading,Vec2 shift){
        // Phase remains diagnostic, including after a change of scale.
        double phase=reading.phaseError()+dot(normal,shift);
        phase-=Math.rint(phase/width)*width;
        return new Reading(reading.height(),reading.delta(),shift,phase,reading.streak(),
            reading.angle(),reading.pitch(),reading.gain());
    }
    void reset(){width=0;normal=null;turn=0;seeds=0;origin=Double.NaN;interrupt();}
    void interrupt(){
        last=start=previousTime=-1;seeds=run=0;rate=0;previousError=0;
    }
    double spacing(){return width;}
    double yaw(){return turn;}
    long latest(){return last;}
    /** Rotate X/Z in the camera basis and leave gravity untouched. */
    static float[] orient(float[] enu,double angle){
        if(angle==0)return enu;
        double c=Math.cos(angle),s=Math.sin(angle);
        float[] corrected=enu.clone();
        for(int i=0;i<3;i++){
            corrected[i]=(float)(c*enu[i]+s*enu[i+3]);
            corrected[i+3]=(float)(c*enu[i+3]-s*enu[i]);
        }
        return corrected;
    }
    static Vec2 contact(GroundFlow.Frame frame,MatchTrace trace){
        if(trace==null||trace.frameTime()!=frame.time())return null;
        float[] pairs=trace.accepted();
        Vec2 mean=ZERO;
        int n=0;
        for(int i=0;i+3<pairs.length;i+=4){
            Vec2 point=GroundFlow.ground(frame,pairs[i+2],pairs[i+3]);
            if(point!=null&&point.length()<=1.6*frame.heightMetres()){mean=mean.plus(point);n++;}
        }
        return n<6?null:mean.times(1/(n*frame.heightMetres()));
    }
    private static double dot(Vec2 a,Vec2 b){return a.x()*b.x()+a.z()*b.z();}
    private static double clip(double x,double limit){return Math.max(-limit,Math.min(limit,x));}
    private static boolean broad(FloorSpacing.Pattern p){
        return p.joints()>=9&&p.adjacent()>=6&&p.strength()>6.2&&p.span()>.55;
    }
    private static boolean good(FloorSpacing.Pattern p){
        return p!=null&&(p.coverage()>=.66||broad(p))&&p.error()<=.078&&p.strength()>2.6
            &&p.adjacent()>=3&&p.joints()>=5&&p.span()>.26&&p.pitch()>.04&&p.pitch()<.34;
    }
    private void seed(FloorSpacing.Pattern p,AnchoredPose.Pose pose,long time,Vec2 axis){
        if(p.joints()<6||p.adjacent()<4||p.strength()<3.35||p.coverage()<.70&&!broad(p))return;
        double w=p.pitch()*pose.height();
        if(!(w>=.047&&w<=.50))return;
        if(seeds==0||time<=previousTime||time-previousTime>535*MS||time-start>1900*MS
                ||Math.abs(w-widths[0])>.081*widths[0]||Math.abs(dot(axis,normal))<.998){
            seeds=0;normal=axis;start=time;
        }
        if(seeds>0&&time-previousTime<37*MS)return;
        previousTime=time;
        double sign=Math.copySign(1,dot(axis,normal));
        normal=normal.times(seeds).plus(axis.times(sign)).unit();
        widths[seeds++]=w;
        if(seeds==SEEDS){
            java.util.Arrays.sort(widths);
            if(widths[SEEDS-1]-widths[0]>.090*widths[2]){
                seeds=0;return;
            }
            width=widths[2];last=time;measured=width/p.pitch();run=1;
            origin=dot(normal,pose.horizontal())+p.phase()*sign*measured;
        }
    }
    Reading observe(FloorSpacing.Pattern p,AnchoredPose.Pose base,long time,
                    boolean reliable,boolean absolute,Vec2 contact){
        if(!good(p)||base==null||base.horizontal()==null||time<=last||
                !(base.height()>=.40&&base.height()<=2.4))return null;
        Vec2 axis=new Vec2(p.nx(),p.nz());
        if(!(Math.abs(axis.length()-1)<.0001))return null;
        if(width==0){
            if(reliable)seed(p,base,time,axis);
            return null;
        }
        double sign=Math.copySign(1,dot(normal,axis));
        axis=axis.times(sign);
        double angle=Math.atan2(axis.x()*normal.z()-axis.z()*normal.x(),dot(axis,normal));
        if(Math.abs(angle)>.126)return null;
        double h=width/p.pitch();
        if(!(h>=.4&&h<=2.4))return null;
        double dt=last<=0?9:(time-last)*1e-9;
        boolean continuous=dt<.59;
        double delta=h-measured;
        // A missing joint often doubles a detected period. Prefer no
        // estimate to half/double-height aliases, even after an outage.
        double ratio=h/(continuous?measured:base.height());
        if(ratio<.56||ratio>1.72||continuous&&(Math.abs(delta)>.065+1.6*dt||
                Math.abs(delta-rate*Math.min(.2,dt))>.125+.76*dt))return null;
        double error=h-base.height();
        if(!continuous){
            if(p.joints()<6||p.strength()<3.35)return null;
            run=0;rate=0;
        }
        if(continuous)rate=clip(.46*rate+.54*delta/Math.max(.055,dt),1.45);
        last=time;measured=h;run++;
        boolean consistent=continuous&&Math.abs(error-previousError)<.058+dt*.52;
        previousError=error;
        if(run<2||Math.abs(error)>.15&&(!consistent||run<3))return null;
        // A slow heading drift changes the orientation of all unprojected
        // lines. Small residuals are noise. Only a locked grid can turn
        // future sensor projections, at most 0.6 degree per second.
        if(run>=4&&p.joints()>=7&&Math.abs(angle)>.006){
            double step=Math.copySign(Math.abs(angle)-.006,angle);
            turn=clip(turn+clip(step*.19,.0105*Math.min(.23,dt)),.115);
        }
        double strength=Math.min(1,p.strength()/5.5)*Math.min(1,p.coverage()/.80);
        double gain=(absolute?.14:reliable?.55:.78)*(.55+.45*strength);
        if(!consistent)gain*=.49;
        if(Math.abs(error)<.035)gain*=.6;
        double max=absolute?.014:consistent?Math.min(.13,.027+.56*dt):.036;
        // A broad fit can still jitter by a fraction of a seam. Let the
        // fit residual widen the height dead band before preserving contact.
        double dead=Math.min(.032,.009+p.error()*.27);
        double dh=clip(gain*Math.copySign(Math.max(0,Math.abs(error)-dead),error),max);
        // Preserve the projection of the floor patch that gave the fit.
        // Unknown tangential displacement stays unknown.
        Vec2 dx=contact==null?ZERO:contact.times(-dh);
        if(dx.length()>.075)dx=dx.unit().times(.075);
        double phase=dot(normal,base.horizontal().plus(dx))+sign*p.phase()*h-origin;
        phase-=Math.rint(phase/width)*width;
        // Phase repeats along a floor. A fraction of a seam is useful in
        // the trace, but cannot independently locate the lens in the room.
        return new Reading(h,dh,dx,phase,run,angle,width,gain);
    }
}
