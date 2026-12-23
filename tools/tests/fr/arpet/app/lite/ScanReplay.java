package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Random;

/** A physical rolling-shutter camera, including simultaneous translation and
 * the optional integration of multiple samples during the exposure. Rasterise
 * raw Y in sensor order before the Android sampler sees any of the pixels. */
public final class ScanReplay {
    private static final long SPAN=ScanWarpTest.SPAN;
    private static final int W=640,H=360;
    private static final LiteGeometry.Optics OPTICS=new LiteGeometry.Optics(1280,720,90,.723,.723*9/16,true,true);
    private static final LiteGeometry.Crop CROP=LiteGeometry.crop(OPTICS,1080,2176,0);
    private static final Vec2 ZERO=new Vec2(0,0);
    private final PlaneSampler sampler=new PlaneSampler(W,H,W,1,OPTICS,CROP,128,192);
    private final ByteBuffer y=ByteBuffer.allocate(W*H);
    private final double[] line=new double[W];
    private final Random noise=new Random(3425);
    private final boolean moving;
    private final boolean blur;
    private final double speed;
    private ScanReplay(boolean moving,boolean blur,double speed){
        this.moving=moving;this.blur=blur;this.speed=speed;
    }
    private record Pose(Vec2 pos,double height,float[] axes){}
    private Pose at(double t){
        double bend=RoomReplay.smooth((t-.52)/1.30)-RoomReplay.smooth((t-2.8)/1.34);
        double turn=speed*(.48*Math.sin(2.64*t)+.12*Math.cos(4.21*t));
        var v=MotionFixture.orientation(turn,.84+.13*speed*Math.cos(3.55*t),.095*speed*Math.sin(4.67*t));
        Vec2 p=moving?new Vec2(.29*Math.sin(t*1.78),-.61*bend):ZERO;
        return new Pose(p,moving?1.5-.68*bend:1.5,v);
    }
    private void render(double t){
        y.clear();
        for(int j=0;j<H;j++){
            double ox=1-(2*j+1.)/H;
            double mid=t-ox*.5e-9*SPAN;
            int samples=blur?3:1;
            java.util.Arrays.fill(line,0.);
            for(int s=0;s<samples;s++){
                var a=at(mid+(blur?(s-1)*.010:0));
                var m=a.axes;
                for(int i=0;i<W;i++){
                    double u=ox*OPTICS.tanY(),v=(1-(2*i+1.)/W)*OPTICS.tanX();
                    double depth=a.height/Math.max(.09,m[6]-u*m[4]-v*m[5]);
                    double x=a.pos.x()+depth*(m[0]*u+m[1]*v-m[2]);
                    double z=a.pos.z()+depth*(m[8]*u+m[9]*v-m[10]);
                    double tone=.17*RoomReplay.grain(11*x,10*z)+.13*RoomReplay.grain(35*x,28*z)
                        +.082*RoomReplay.grain(63*x,60*z);
                    double seam=(x*.55+z*.8351)/.144;
                    double gap=seam-Math.rint(seam);
                    if(Math.abs(gap)<.050)tone-=28*(1-400*gap*gap);
                    line[i]+=tone;
                }
            }
            for(int i=0;i<W;i++)y.put((byte)Math.round(137+line[i]/samples+noise.nextDouble()*4-2));
        }
    }
    private static final class Path {
        final DirectFloor direct=new DirectFloor();
        double square,worst,travel;
        int n;
        final ArrayList<Long> ns=new ArrayList<>();
    }
    static double[] run(boolean moving,boolean blur,double speed,int count){
        return new ScanReplay(moving,blur,speed).compare(count);
    }
    private double[] compare(int count){
        Path[] trial={new Path(),new Path()};
        for(int i=0;i<=count;i++){
            double t=.033*i;
            long time=RoomReplay.stamp(i);
            var expected=at(t);
            render(t);
            var model=ScanWarp.fit(CROP,SPAN,at(t-.016).axes,at(t+.016).axes,32_000_000L);
            for(int k=0;k<2;k++){
                var path=trial[k];
                y.position(0);
                long start=System.nanoTime();
                byte[] grey=sampler.read(y,k==1?model:null);
                path.ns.add(System.nanoTime()-start);
                var frame=new GroundFlow.Frame(128,192,grey,expected.axes,CROP,1.5,time,ZERO);
                var d=path.direct.track(frame);
                if(d==null)continue;
                var from=at((d.from()-RoomReplay.stamp(0))*1e-9);
                var estimated=d.apply(new LivePoseFusion.Pose(from.pos,from.height));
                double e=Math.hypot(estimated.horizontal().distance(expected.pos),estimated.height()-expected.height);
                path.travel+=e;path.square+=e*e;path.worst=Math.max(e,path.worst);path.n++;
            }
        }
        var result=new double[4];
        int i=0;
        for(var path:trial){
            path.ns.sort(null);
            result[i]=Math.sqrt(path.square/path.n);result[i+2]=path.n;
            System.out.printf(Locale.US,"Y scan %b moving %b blur %b speed %.1f valid %d/%d RMS %.3f mm peak %.3f mm sampler %.3f ms%n",
                i==1,moving,blur,speed,path.n,count,result[i]*1000,path.worst*1000,path.ns.get(path.ns.size()/2)/1e6);
            i++;
        }
        return result;
    }
    public static void main(String[] args){
        for(boolean blur:new boolean[]{false,true})for(boolean moving:new boolean[]{false,true})
            for(double speed:new double[]{1,.4,-.78})run(moving,blur,speed,150);
    }
}
