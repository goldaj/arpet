package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

/** Paired comparison with/without the optional second pass, before IMU,
 * pose fusion and history. Recorded camera poses are for scoring only,
 * except for the initial height and orientation supplied to both methods.
 * A feature match or revisit candidate alone never means a published pose. */
public final class FloorBandReplay {
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static final class Counts {
        int measured,strong,revisit,close,errors,severe;
        final ArrayList<Double> error=new ArrayList<>();
        double add(LocalWindow.Match match,GroundFlow.Frame next,Vec2 shift,double height,boolean test){
            if(match==null)return Double.NaN;
            measured++;
            var fit=match.fit();
            var ref=match.key().reference();
            if(LocalWindow.strong(fit))strong++;
            if(test&&LocalGroundAnchor.revisit(ref,next)!=null)revisit++;
            double gap=Math.hypot(shift.distance(fit.translation()),height-fit.heightRatio()*ref.frame().heightMetres());
            if(gap<=.030)close++;
            if(gap>.050)errors++;
            if(gap>.100)severe++;
            error.add(100*gap);
            return gap;
        }
        double quantile(double p){
            return error.isEmpty()?Double.NaN:error.get((int)((error.size()-1)*p));
        }
        void print(String kind){
            Collections.sort(error);
            System.out.printf(Locale.ROOT,"%s matches=%d strong=%d revisit=%d <=3cm=%d >5cm=%d >10cm=%d p50=%.3f p95=%.3f%n",
                kind,measured,strong,revisit,close,errors,severe,quantile(.5),quantile(.95));
        }
    }

    private static final class Pairs {
        final Counts coarse=new Counts(),refined=new Counts();
        int n,added,lost,used,addedWrong,regressions,corrected;
        void evaluate(GroundFlow.Frame a,GroundFlow.Frame b,Vec2 shift,double height,boolean test){
            var origin=new AnchoredPose.Pose(ORIGIN,a.heightMetres());
            var window=LocalWindow.advance(a,origin,null,null);
            var baseline=window.search(b,null,true,()->false);
            var current=window.search(b,null,true,()->true);
            n++;
            double old=coarse.add(baseline,b,shift,height,test);
            double diff=refined.add(current,b,shift,height,test);
            if(current!=null&&current.key().reference().band())used++;
            if(baseline==null&&current!=null){
                added++;
                if(diff>.05)addedWrong++;
            }else if(baseline!=null&&current==null)lost++;
            else if(old<=.05&&diff>.05)regressions++;
            else if(old>.05&&diff<=.05)corrected++;
        }
        void report(String kind){
            System.out.printf("%s pairs=%d band=%d added=%d addedWrong=%d lost=%d regressions=%d corrected=%d%n",
                kind,n,used,added,addedWrong,lost,regressions,corrected);
            coarse.print("baseline");
            refined.print("current");
        }
    }

    private static GroundFlow.Frame image(long t,double h,double base,double yaw,double theta,
                                          double roll,Vec2 pos,int scene){
        var view=MotionFixture.orientation(yaw,Math.toRadians(theta),roll);
        var sensed=MotionFixture.orientation(yaw+.0007*Math.sin(t*1.e-8),
            Math.toRadians(theta)+.00085*Math.cos(t*1.e-8),roll-.0006*Math.cos(t*3.e-9));
        var f=MotionFixture.image(t,pos,h,view,sensed,scene);
        return local(f,base);
    }
    // GroundFlow expects a local view translated vertically by the nominal
    // height. Never pass measured translation or height at the second time.
    private static GroundFlow.Frame local(GroundFlow.Frame f,double base){
        var view=f.view().clone();
        for(int i=0;i<3;i++)view[12+i]=(float)(-base*view[4+i]);
        return new GroundFlow.Frame(f.width(),f.height(),f.grey(),view,f.crop(),base,f.time(),ORIGIN);
    }

    private static void synthetic(){
        var positive=new Pairs();
        var controls=new Pairs();
        for(int scene:new int[]{0,2,7,8,1,3,4,5,6})for(double h:new double[]{1.58,1.8})
        for(int pitch:new int[]{0,3,6,9,12,16})for(int i=0;i<10;i++){
            long t=1_000_000_000L+182_000_000L*i;
            double yaw=.079*i,roll=.09*Math.sin(i*1.35);
            var a=image(t,h,h,yaw,pitch,roll,ORIGIN,scene);
            var p=new Vec2(.014*(i%4-1),.024*(i%5-2));
            double dy=.016*(i%3-1);
            var b=image(t+85_000_000L,h+dy,h,yaw+.022*(i%3-1),pitch+1.12*(i%3-1),
                roll+.018*Math.sin(i),p,scene);
            (scene>=3&&scene<=6?controls:positive).evaluate(a,b,p,h+dy,true);
        }
        positive.report("synthetic");
        controls.report("ambiguous");
        if(controls.refined.measured!=0||positive.refined.errors!=0||positive.lost!=0)
            throw new AssertionError("wrong, lost or ambiguous pair");
    }

    private static void recorded(Path file)throws Exception{
        var all=RgbdReplay.read(Files.newInputStream(file));
        var group=new Pairs();
        for(int i=1;i<all.size();i++){
            var a=all.get(i-1);var b=all.get(i);
            var u=a.camera().centre();var v=b.camera().centre();
            if(u.y()<.55||v.y()<.55||v.minus(u).norm()>.30||a.view().image().view()[6]>.56)continue;
            var shift=new Vec2(v.x()-u.x(),v.z()-u.z());
            group.evaluate(local(a.view().image(),u.y()),local(b.view().image(),u.y()),shift,v.y(),false);
        }
        group.report(file.getFileName().toString());
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0)synthetic();
        for(String arg:args)recorded(Path.of(arg));
    }
}
