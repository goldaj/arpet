package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.*;

/** Constant textured floors, blank/periodic negatives, a moving occluder
 * and four vertical walls. Recorded probe counts precede the independent
 * motion-scale check required to use one of these pairs in the app. */
public final class HorizonTest {
    static final long ORIGIN=1_000_000_000L;
    static final int W=MotionFixture.W,H=MotionFixture.H;
    static final Vec2 ZERO=new Vec2(0,0);
    static final double Y=1.8;
    static final double[] GR=new double[512*512];
    static{var r=new Random(234);for(int i=0;i<GR.length;i++)GR[i]=r.nextDouble()-.5;}
    static double film(double x,double y){
        int i=(int)Math.floor(x),j=(int)Math.floor(y);
        double fx=x-i,fy=y-j;
        int a=(j&511)<<9,b=((j+1)&511)<<9;i&=511;
        int k=(i+1)&511;
        return (GR[a+i]*(1-fx)+GR[a+k]*fx)*(1-fy)+(GR[b+i]*(1-fx)+GR[b+k]*fx)*fy;
    }
    static GroundFlow.Frame image(long t,Vec2 origin,double h,float[] view,float[] sensed,int scene){
        byte[] grey;
        if(scene<9)grey=MotionFixture.image(t,origin,h,view,sensed,scene).grey();
        else{
            var crop=MotionFixture.CROP;
            var noise=new Random(t);
            grey=new byte[W*H];
            double yaw=scene==12?.56:0,nx=Math.sin(yaw),nz=Math.cos(yaw);
            for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                double a=(2*(x+.5)/W-1)*crop.tanX(),b=(2*(y+.5)/H-1)*crop.tanY();
                double u=view[0]*a+view[1]*b-view[2],v=view[4]*a+view[5]*b-view[6],w=view[8]*a+view[9]*b-view[10];
                double d=((scene==9?1.18:scene==10?1.94:scene==11?2.63:2)+nx*origin.x()+nz*origin.z())/-(nx*u+nz*w);
                double l=(origin.x()+u*d)*nz-(origin.z()+w*d)*nx,r=h+v*d;
                double z=112+film(l*12,r*12)*76+film(l*34,r*34)*45+6*Math.cos(t*2e-9);
                grey[y*W+x]=(byte)Math.max(0,Math.min(255,Math.round(z+3*(noise.nextDouble()-.5))));
            }
        }
        var v=sensed.clone();for(int i=0;i<3;i++)v[i+12]=(float)(-Y*v[i+4]);
        return new GroundFlow.Frame(W,H,grey,v,MotionFixture.CROP,Y,t,ZERO);
    }
    static int controls,attempts,accepted,above,gaps,wall;
    static List<Double> errors=new ArrayList<>();
    static void run(int scene,double angle,int ix,int n,double size,int seed){
        var align=new DirectFloor();
        var points=new HashMap<Long,LivePoseFusion.Pose>();
        boolean negative=scene>=9||scene>=3&&scene<=6||ix==3;
        int confirmed=0;
        for(int i=0;i<=n;i++){
            long t=ORIGIN+i*33_333_333L;
            double f=i*1./n,turn=(ix==3?.6:.06)*Math.sin(f*4),pitch=Math.toRadians(angle)+.006*Math.sin(f*6);
            double roll=.13*Math.sin(f*4.5+ix);
            var view=MotionFixture.orientation(turn,pitch,roll);
            var rng=new Random(seed+i*713);
            var sensed=MotionFixture.orientation(turn+rng.nextGaussian()*size,
                pitch+rng.nextGaussian()*size,roll+rng.nextGaussian()*size);
            double weight=.5-.5*Math.cos(f*2*Math.PI);
            var p=ix==0?new Vec2(.36*weight,0):ix==1?new Vec2(0,-.52*weight):ix==2?new Vec2(.12*weight,-.36*weight):ZERO;
            double h=ix==2?Y-.50*weight:Y;
            var im=image(t,p,h,view,sensed,scene);
            points.put(t,new LivePoseFusion.Pose(p,h));
            if(align.track(im)!=null||align.close()!=null)throw new AssertionError("ungated shallow translation");
            if(i==0){if(align.probe()!=null)throw new AssertionError("unpaired");continue;}
            if(negative)controls++;else attempts++;
            var probe=align.probe();
            if(probe==null||!probe.confirmed())continue;
            if(negative){
                if(scene>=9)wall++;else gaps++;
                throw new AssertionError("false positive "+scene+" "+angle+" "+ix+" "+i);
            }
            var d=probe.optical();
            var guess=d.apply(points.get(d.from()));
            double gap=Math.hypot(p.distance(guess.horizontal()),h-guess.height());
            if(gap>.010)above++;
            if(!(gap<.035))throw new AssertionError("outlier "+gap);
            errors.add(1000*gap);
            accepted++;confirmed++;
        }
        if(!negative&&scene==8&&ix==0&&angle>=6&&confirmed<.4*n)throw new AssertionError("suppressed floor");
        align.reset();
        if(align.probe()!=null)throw new AssertionError("old scale probe after reset");
    }
    public static void main(String[] args){
        boolean full=Arrays.asList(args).contains("--full");
        for(int scene:new int[]{0,1,2,7,8,3,4,5,6,9,10,11,12})
            for(double angle:full?new double[]{0,3,6,9,11.3}:new double[]{6})
                for(int i=0;i<4;i++)run(scene,angle,i,42,scene>=9?.0012:.00055,9701);
        Collections.sort(errors);
        if(accepted<attempts*.44||above>accepted*.025)throw new AssertionError("low or inconsistent support");
        System.out.printf(Locale.ROOT,"Horizon · %d/%d, p50 %.2f p95 %.2f max %.2f mm, %d over 10 mm, controls %d/%d%n",
                accepted,attempts,errors.get(accepted/2),errors.get((int)(.95*accepted)),errors.get(accepted-1),above,wall+gaps,controls);
    }
}
