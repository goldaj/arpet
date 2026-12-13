package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.List;

/** Analytical trajectories. Position is used only to synthesise the
 * homographies and check the result, never as an accelerometer sample. */
public final class MotionPlaneTest {
    private static final long ORIGIN=2_000_000_000L,MS=1_000_000L,DT=30*MS;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final double H=1.64,TABLE=.78;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void near(double a,double b){check(Math.abs(a-b)<.00001,"expected "+b+", got "+a);}
    private static double distance(double t,double a){return .08*t+.5*a*t*t;}
    private static final class Path {
        final MotionPlane planes=new MotionPlane();
        final HorizontalMotion motion=new HorizontalMotion();
        final VerticalMotion vertical=new VerticalMotion();
        final double acceleration,rise,angle;
        boolean low,denied,floor,unconfirmed;
        int applied;
        Path(double accel,double up,double yaw){
            acceleration=accel;rise=up;angle=yaw;
            for(int i=-2;i<=0;i++)sample(ORIGIN+i*10*MS);
        }
        void sample(long t){
            motion.sample(t,acceleration*Math.cos(angle),-acceleration*Math.sin(angle));
            vertical.sample(t,9.80665+rise);
        }
        double height(double t){return H+rise*t*t/2;}
        ForegroundMotion.Step step(int i,double above){
            long at=ORIGIN+i*DT;
            if(!denied)for(int j=2;j>=0;j--)sample(at-j*10*MS);
            double a=(i-1)*.03,b=i*.03;
            double clearance=height(a)-above,ratio=(height(b)-above)/clearance;
            double dx=distance(b,acceleration)-distance(a,acceleration);
            var optical=new DirectFloor.Delta(at-DT,at,new Vec2(dx/clearance,0),ratio,300,9,.96,.2,.018);
            var probe=low?new DirectFloor.Probe(optical,0,50,!unconfirmed):null;
            var step=planes.measure(at,low?null:optical,probe,motion,vertical,angle,height(a),floor);
            if(step!=null){
                applied++;
                check(step.source().equals("metric")&&step.votes()>=3,"unqualified link");
                near(step.motion().x()*height(a),dx);
                near(step.motion().z(),0);
                near(step.ratio()*height(a),height(b));
                near(step.clearance(),clearance);
            }
            return step;
        }
        void run(int first,int last,double elevation){
            for(int i=first;i<=last;i++)step(i,elevation);
        }
        LocalWindow.Key key(int i){
            var v=MotionFixture.orientation(0,.42,0);
            var frame=new GroundFlow.Frame(128,192,new byte[128*192],v,MotionFixture.CROP,H,ORIGIN+i*DT,ZERO);
            var ref=new LocalGroundAnchor.Reference(frame,List.of(),false,false);
            return new LocalWindow.Key(ref,new AnchoredPose.Pose(ZERO,height(i*.03)));
        }
        LocalGroundAnchor.Fit fit(int first,int last,boolean opposite){
            double a=first*.03,b=last*.03,scale=H/(height(a)-TABLE);
            double dx=(distance(b,acceleration)-distance(a,acceleration))*scale;
            return new LocalGroundAnchor.Fit(new Vec2(opposite?-dx:dx,0),
                (height(b)-TABLE)/(height(a)-TABLE),14,15,.006,List.of());
        }
    }

    private static void motion(double yaw,double rise,boolean low){
        var p=new Path(.51,rise,yaw);p.low=low;
        p.run(1,16,TABLE);
        check(p.applied==0,"scale too young");
        p.run(17,45,TABLE);
        check(p.applied>=24,"did not learn a plane");
        var key=p.key(38);
        long end=ORIGIN+43*DT;
        var fit=p.fit(38,43,false);
        var e=p.planes.select(key,fit,end);
        check(e!=null&&e.metric().score()>.99999,"missed scale");
        near(e.height(),TABLE);near(e.difference(),0);
        check(p.planes.select(key,p.fit(38,43,true),end)==null,"opposite motion");
        check(p.planes.select(key,fit,end-1)==null,"unpaired exposure");
        check(p.planes.select(p.key(10),p.fit(10,15,false),ORIGIN+15*DT)==null,"used future evidence");
        check(p.planes.select(p.key(1),p.fit(1,45,false),ORIGIN+45*DT)==null,"stale key");
        p.denied=true;p.run(46,50,TABLE);p.denied=false;
        check(p.step(51,TABLE)==null&&p.step(52,TABLE)==null,"reused a fit across an outage");
        check(p.planes.select(key,p.fit(38,52,false),ORIGIN+52*DT)==null,"gap");
        p.planes.clear();
        check(!p.planes.applied&&p.planes.measured==null&&p.planes.select(key,fit,end)==null,"retained calibration");
    }
    private static void controls(){
        var v=new Path(0,0,0);v.run(1,55,TABLE);
        check(v.applied==0&&v.planes.measured==null,"constant speed invented a scale");
        var blocked=new Path(.6,0,0);blocked.floor=true;blocked.run(1,48,TABLE);
        check(blocked.applied==0&&blocked.planes.decision==MotionPlane.Decision.ESTABLISHED,"overrode the floor");
        var wall=new Path(.6,0,0);wall.low=true;wall.unconfirmed=true;wall.run(1,48,TABLE);
        check(wall.applied==0&&wall.planes.decision==MotionPlane.Decision.UNCONFIRMED,"unqualified shallow pair");
        check(wall.planes.select(wall.key(39),wall.fit(39,44,false),ORIGIN+44*DT)==null,"promoted wall");
        var floor=new Path(.6,0,0);floor.run(1,45,0);
        check(floor.applied==0,"rescaled an ordinary view");
        floor.run(46,92,TABLE);
        check(floor.applied==0,"nearer object destroyed established scale");
        var strip=new Path(.6,0,0);strip.low=true;strip.run(1,41,0);
        check(strip.applied>16,"missed a proven shallow floor");
        var blockedProbe=new Path(.51,0,0);blockedProbe.low=true;blockedProbe.denied=true;
        blockedProbe.run(1,52,TABLE);
        check(blockedProbe.applied==0&&blockedProbe.planes.decision==MotionPlane.Decision.NO_SENSOR,"no sensor");
        var cold=new Path(.6,.05,0);cold.planes.disable();cold.run(1,44,TABLE);
        check(cold.applied==0&&cold.planes.measured==null,"disabled control");
    }
    public static void main(String[] args){
        for(double yaw:new double[]{0,.71,-1.02})for(double rise:new double[]{0,.12,-.11})
            for(boolean low:new boolean[]{false,true})motion(yaw,rise,low);
        controls();
        System.out.println("Inertial plane · 18 metric paths, rotation, rise, gaps, unobservable motion and floor priority");
    }
}
