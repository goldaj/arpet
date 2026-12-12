package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Random;

/** Optical measurements only. The hand drops while approaching a marked
 * point, then moves back. No true height or translation enters the solver. */
public final class HeightSweepTest {
    private static final int W=128,H=192;
    private static final double BASE=1.25;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.315,.70,90);
    private static final byte[] MAP=new byte[512*512];
    static{new Random(1985).nextBytes(MAP);}

    private static double tile(double x,double z,double frequency){
        double u=256+x*frequency,v=256+(z+1.30)*frequency;
        int i=(int)Math.floor(u),j=(int)Math.floor(v);
        if(i<0||j<0||i>510||j>510)return 0;
        int k=j*512+i;
        double a=u-i,b=v-j;
        return (1-b)*((1-a)*MAP[k]+a*MAP[k+1])+b*((1-a)*MAP[k+512]+a*MAP[k+513]);
    }

    private static GroundFlow.Frame frame(int i,double height,double approach,double extraPitch,double side){
        double pitch=Math.atan2(height,1.30-approach);
        if(extraPitch!=0||side!=0)pitch+=Math.toRadians(extraPitch+1.5*Math.sin(i));
        double c=Math.cos(pitch),s=Math.sin(pitch);
        double[] raw=new double[W*H];
        for(int y=0;y<H;y++){
            double ny=(2*(y+.5)/H-1)*CROP.tanY();
            double t=height/(s-c*ny);
            for(int x=0;x<W;x++){
                double nx=(2*(x+.5)/W-1)*CROP.tanX();
                double wx=t*nx+side*approach,wz=-approach-t*(c+s*ny);
                raw[y*W+x]=.38*tile(wx,wz,33)+.12*tile(wx,wz,11);
            }
        }
        byte[] image=new byte[W*H];
        Random sensor=new Random(31L+i);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int k=y*W+x;
            double v=raw[k];
            if(y>0&&x>0&&x<W-1&&y<H-1)v=.68*v+.08*(raw[k-1]+raw[k+1]+raw[k-W]+raw[k+W]);
            image[k]=(byte)Math.round((100+v)*(1+.03*Math.sin(.63*i))+sensor.nextInt(5)-2);
        }
        float[] basis=WorldAnchorTest.basis(pitch+Math.toRadians(.1*Math.sin(i)));
        // WorldAnchorTest's basis is made at 1.10 m. Restore the nominal
        // calibration used by both unprojection and projection here.
        LiteGeometry.viewFromBasis(basis,ZERO,BASE,basis);
        return new GroundFlow.Frame(W,H,image,basis,CROP,BASE,(1000L+i*180L)*1_000_000L,ZERO);
    }

    private static void sweep(double drop,double approach,int steps,double extraPitch,double side){
        GroundFlow.Frame old=frame(0,BASE,0,extraPitch,side);
        int solved=0;
        double worstY=0,worstXZ=0,h=BASE;
        Vec2 p=ZERO;
        for(int i=1;i<=2*steps;i++){
            int k=Math.min(i,2*steps-i);
            double y=BASE-k*drop,z=-k*approach;
            var next=frame(i,y,-z,extraPitch,side);
            MatchTrace.start();
            var fit=LocalGroundAnchor.estimate(LocalGroundAnchor.reference(old),next,ZERO,1);
            var trace=MatchTrace.finish();
            if(fit!=null){
                if(trace.residual()!=fit.residual()||trace.accepted().length!=fit.inliers()*4
                        ||trace.referenceTime()!=old.time()||trace.frameTime()!=next.time())
                    throw new AssertionError("Trace must describe the retained solution at step "+i);
                p=p.plus(fit.translation().times(h/BASE));
                h*=fit.heightRatio();
                solved++;
            }
            worstY=Math.max(worstY,Math.abs(h-y));
            worstXZ=Math.max(worstXZ,p.distance(new Vec2(-z*side,z)));
            old=next;
        }
        System.out.printf("drop %.2f approach %.2f pitch %+.0f side %.2f | %d/%d | max height %.3f m, horizontal %.3f m%n",
            drop,approach,extraPitch,side,solved,2*steps,worstY,worstXZ);
        if(solved!=2*steps||!(worstY<.05&&worstXZ<.05))
            throw new AssertionError("Missing or biased pose during descent or ascent");
    }

    private static void unrelated(){
        var old=frame(0,BASE,0,0,0);
        var ref=LocalGroundAnchor.reference(old);
        if(ref.features().size()<8)throw new AssertionError("Invalid reference");
        for(int i=1;i<=6;i++){
            var next=frame(i,BASE-.18,.15,0,0);
            if(i==1)java.util.Arrays.fill(next.grey(),(byte)124);
            else if(i==2){
                for(int k=0;k<next.grey().length;k++)next.grey()[k]=(byte)(((k%W/5+k/W/5)%2)*100+50);
            }else new Random(40+i).nextBytes(next.grey());
            if(LocalGroundAnchor.estimate(ref,next,ZERO,1)!=null)
                throw new AssertionError("Spurious scale on an unrelated floor "+i);
        }
    }

    /** A biased orientation makes the second fit no better. The trace must
     * still expose the first pass, including its zero-motion predictions. */
    private static void retainedTrace(){
        var old=frame(0,BASE,0,18,0);
        var next=frame(15,BASE-.07,.05,18,0);
        double pitch=Math.atan2(BASE-.07,1.30-.05)+Math.toRadians(18+1.5*Math.sin(15)+1.8);
        LiteGeometry.viewFromBasis(WorldAnchorTest.basis(pitch),ZERO,BASE,next.view());
        var ref=LocalGroundAnchor.reference(old);
        MatchTrace.start();
        var fit=LocalGroundAnchor.estimate(ref,next,ZERO,1);
        var trace=MatchTrace.finish();
        if(fit==null||trace.attempts()!=2||trace.residual()!=fit.residual()
                ||trace.accepted().length!=fit.inliers()*4)
            throw new AssertionError("Retained registration and trace disagree");
        var p=GroundFlow.project(next,ref.features().get(0).ground());
        if(p==null||trace.predictions()[2]!=(float)p.x()||trace.predictions()[3]!=(float)p.y())
            throw new AssertionError("Wrong predictions after rejecting the second fit");
    }

    private static void nadir(){
        float[] v=WorldAnchorTest.basis(Math.PI/2);
        var narrow=new GroundFlow.Frame(W,H,new byte[W*H],v,
            new LiteGeometry.Crop(1,1,.359,.723,90),1.6,1000L,ZERO);
        // Observe features near the centre in portrait, while retaining the
        // original parallax margin on wider crops.
        if(GroundFlow.ground(narrow,76,96)==null||GroundFlow.ground(
                WorldAnchorTest.f(narrow.grey(),v,1000L),76,96)!=null)
            throw new AssertionError("Wrong central margin near vertical");
    }
    public static void main(String[] args){
        nadir();
        sweep(.08,.06,7,0,0);
        sweep(.11,.08,5,0,0);
        sweep(.14,.11,4,0,0);
        sweep(.15,.10,4,0,0);
        sweep(.18,.15,3,0,0);
        sweep(.14,.03,4,0,0);
        sweep(.18,.15,3,0,.20);
        sweep(.18,.15,3,12,0);
        sweep(.15,.10,4,25,0);
        sweep(.08,.06,7,42,0);
        sweep(.18,.15,3,42,0);
        retainedTrace();
        unrelated();
    }
}
