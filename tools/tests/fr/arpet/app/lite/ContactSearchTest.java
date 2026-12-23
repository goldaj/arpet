package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

/** Place the target off-centre too. A successful registration has to
 * explain the measured appearance, even when the prior is a metre off. */
public final class ContactSearchTest {
    private static final long MS=1_000_000L;
    private static final Vec2 POINT=new Vec2(0,-RoomReplay.D);
    private static final LivePoseFusion.Pose ORIGIN=new LivePoseFusion.Pose(new Vec2(0,0),RoomReplay.H);

    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void orbit(int scene,int r,Vec2 point){
        var buffers=new ContactSearch();
        ArrayList<Double> times=new ArrayList<>();
        ContactPatch key=null;
        ArrayList<Double> errors=new ArrayList<>();
        double worstScale=0;
        for(int i=0;i<535;i+=5){
            double t=.033*i;
            var c=RoomReplay.at(t,r);
            var truth=MotionFixture.orientation(c.yaw(),c.tilt(),c.roll());
            var basis=MotionFixture.orientation(c.yaw()-.0011*t,c.tilt()+.0017*Math.cos(t*2.7),c.roll());
            var f=scene<10?RoomReplay.image(i,c,0,scene):
                MotionFixture.image(RoomReplay.stamp(i),c.pos(),c.height(),truth,basis,scene-10);
            // Change the camera scale AND its horizontal origin. The
            // reference gets no information about the synthetic mistake.
            double scale=1+.165*Math.sin(.84*t);
            var shift=new Vec2(.936*Math.sin(.73*t),.911*Math.sin(.57*t));
            var pos=point.plus(c.pos().minus(point).times(scale)).plus(shift);
            var estimate=new LivePoseFusion.Pose(pos,c.height()*scale);
            if(key==null){
                key=new ContactPatch(point,f,estimate,new float[ContactPatch.N*ContactPatch.N]);
                continue;
            }
            long begin=System.nanoTime();
            var result=buffers.find(key,f,estimate);
            times.add((System.nanoTime()-begin)*1e-6);
            if(result==null)continue;
            var fit=result.fit();
            // Where the physical point lands when seen through estimated
            // camera axes and height. This includes intentional IMU drift.
            var off=point.minus(c.pos());
            double d=c.height()*truth[6]-off.x()*truth[2]-off.z()*truth[10];
            double u=(truth[0]*off.x()+truth[8]*off.z()-truth[4]*c.height())/d;
            double v=(truth[1]*off.x()+truth[9]*off.z()-truth[5]*c.height())/d;
            double q=basis[6]-basis[4]*u-basis[5]*v;
            var ray=new Vec2(basis[0]*u+basis[1]*v-basis[2],basis[8]*u+basis[9]*v-basis[10]);
            var expected=pos.minus(point).plus(ray.times(estimate.height()/q));
            errors.add(fit.shift().distance(expected));
            worstScale=Math.max(worstScale,Math.abs(fit.scale()-scale));
        }
        Collections.sort(errors);Collections.sort(times);
        int n=errors.size();
        if(scene>=13&&scene<=16)check(n==0,"Fausse reprise sur aplat, rayures ou bruit");
        else if(scene==0||scene==8||scene==10||scene==17)check(n>=72,"Trop peu de points retrouvés");
        double p95=n>0?errors.get(n*95/100):0;
        check(n==0||p95<.040&&errors.get(n-1)<.060&&worstScale<.05,"Ambiguïté "+scene+"/"+r);
        System.out.printf(Locale.US,"Search %d/%d · %d/106 · p95 %.1f mm · peak %.1f mm · worst scale %.2f%% · clock %.3f/%.3f ms%n",
            scene,r,n,p95*1000,n>0?errors.get(n-1)*1000:0,worstScale*100,times.get(53),times.get(100));
    }
    private static void persistence(){
        var track=new GroundContact();
        var buffers=new ContactPatch.Scratch();
        track.place(POINT);
        var base=new AnchoredPose.Pose(ORIGIN.horizontal(),ORIGIN.height());
        var c=RoomReplay.at(0,0);
        var f=RoomReplay.image(0,c,0,8);
        var learn=track.request(f.time(),false).measure(f,ORIGIN,buffers);
        check(track.observe(learn,f.time(),ORIGIN,base,true,false)==base,"Apprentissage");
        var bad=new LivePoseFusion.Pose(new Vec2(.84,-.35),ORIGIN.height()+.09);
        var drift=new AnchoredPose.Pose(bad.horizontal(),bad.height());
        for(int i=1;i<=7;i++){
            int t=i*12;
            f=RoomReplay.image(t,c,0,8);
            var shot=track.request(f.time(),false).measure(f,bad,buffers);
            var solved=track.observe(shot,f.time(),bad,drift,i!=3,false);
            if(i<7)check(solved==drift,"Reprise trop rapide "+i);
            else{
                check(track.recovered&&solved.horizontal().length()<.044,"Échec après quatre confirmations");
                check(Math.abs(solved.height()-ORIGIN.height())<.025,"Hauteur après reprise");
            }
        }
        check(track.target().equals(POINT)&&track.referenceTime()==RoomReplay.stamp(0),"Cible déplacée");
    }
    public static void main(String[] args){
        persistence();
        if(args.length==0){
            for(int scene:new int[]{0,2,8,14,16})orbit(scene,1,POINT);
            orbit(0,3,POINT.plus(new Vec2(.21,-.14)));
            return;
        }
        for(int s:new int[]{0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18}){
            for(int r:new int[]{1,3}){
                orbit(s,r,args[0].equals("off")?POINT.plus(new Vec2(.21,-.14)):POINT);
            }
        }
    }
}
