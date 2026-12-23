package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Random;

/** Deterministic floor and sensor scenarios. No phone measurements or camera recordings. */
public final class TrackingRecoveryTest {
    private static final long MS=1_000_000L;
    private static final int W=128,H=192;
    private static final double BASE=1.10;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}

    private static Vec2 position(double radians){
        return new Vec2(BASE*Math.sin(radians),BASE*(Math.cos(radians)-1));
    }
    private static GroundFlow.Frame orbit(double degrees,long ms,double contrast){
        double radians=Math.toRadians(degrees);
        float c=(float)Math.cos(radians),s=(float)Math.sin(radians),q=(float)Math.sqrt(.5);
        float[] r={c,-s*q,s*q,s,c*q,-c*q,0,q,q},v=new float[16];
        LiteGeometry.view(r,0,ZERO,BASE,v);
        byte[] image=WorldAnchorTest.scene(v,position(radians),1);
        for(int i=0;i<image.length;i++)image[i]=(byte)Math.round(128+contrast*((image[i]&255)-128));
        return WorldAnchorTest.f(image,v,ms*MS);
    }
    private static VisualWorker.Measurement capture(VisualWorker worker,GroundFlow.Frame frame)
            throws InterruptedException {
        check(worker.canCapture(),"previous image still pending");
        worker.offer(frame);
        for(int i=0;i<2500;i++){
            var result=worker.poll();
            if(result!=null)return result;
            Thread.sleep(2);
        }
        throw new AssertionError("worker did not return");
    }
    private static void tour(int step,int ms,double contrast)throws InterruptedException{
        var w=new VisualWorker();
        var p=new AnchoredPose();
        LivePoseFusion fusion=new LivePoseFusion();
        fusion.reset(BASE);
        w.start();
        try{
            int n=360/Math.abs(step);
            double worst=0;
            for(int i=0;i<=n;i++){
                var frame=orbit(i*step,1000L+(long)i*ms,contrast);
                var m=capture(w,frame);
                check(w.accept(m,p,ZERO,BASE,frame.time(),solved->fusion.observe(solved,frame.steps(),
                    frame.time(),frame.time(),m.anchor().fit().inliers())),"lost view "+i+" for step "+step);
                var observed=p.observationPose();
                double error=observed.horizontal().distance(position(Math.toRadians(i*step)));
                worst=Math.max(worst,error);
                check(error<.045&&Math.abs(observed.height()-BASE)<.045,"orbit drift at "+i);
                check(w.referenceIds().size()<=4&&w.referenceIds().contains(1L),"lost origin or exceeded capacity");
            }
            System.out.printf("PASS orbit %d deg per %d ms, contrast %.2f: %d/%d, max horizontal error %.3f m%n",
                step,ms,contrast,n+1,n+1,worst);
        }finally{w.stop();}
    }
    private static void approach(){
        AnchorTrack t=new AnchorTrack();
        AnchoredPose p=new AnchoredPose();
        float[] v=WorldAnchorTest.basis(Math.PI/4);
        for(int i=0;i<=8;i++){
            Vec2 actual=new Vec2(0,-.15*Math.min(i,8-i));
            var frame=WorldAnchorTest.f(WorldAnchorTest.scene(v,actual,1),v,(1000+i*150L)*MS);
            var obs=t.observe(frame);
            check(p.accept(obs,frame,ZERO,BASE,frame.time()),"lost approach at "+i);
            if(obs.renew()){
                p.addReference(t.renew(frame),p.observationPose());
                p.retainReferences(t.ids());
            }
            check(p.observationPose().horizontal().distance(actual)<.025,"approach drift");
        }
        System.out.println("PASS approach and retreat at 15 cm per image");
    }
    private static void references(){
        AnchorTrack t=new AnchorTrack();
        t.observe(orbit(0,1000,1));
        long id=t.renew(orbit(45,1150,1));
        t.renew(orbit(90,1300,1));t.renew(orbit(135,1450,1));
        check(t.ids().size()==4,"missing reference");
        var recovered=t.observe(orbit(45,1600,1));
        check(recovered.referenceId()==id&&recovered.fit()!=null,"second reference never revisited");
        byte[] blank=new byte[W*H],tiled=new byte[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++)tiled[y*W+x]=(byte)(((x/4+y/4)%2)*255);
        float[] v=WorldAnchorTest.basis(Math.PI/4);
        check(new AnchorTrack().observe(WorldAnchorTest.f(blank,v,1800*MS))==null,"uniform floor accepted");
        check(new AnchorTrack().observe(WorldAnchorTest.f(tiled,v,1950*MS))==null,"repetitive floor accepted");
        Random dark=new Random(31);
        for(int i=0;i<blank.length;i++)blank[i]=(byte)(15+dark.nextInt(7));
        check(new AnchorTrack().observe(WorldAnchorTest.f(blank,v,2000*MS))==null,"seeded on noise alone");
        for(int i=0;i<4;i++){
            byte[] noise=new byte[W*H];
            new Random(231+i).nextBytes(noise);
            check(t.observe(WorldAnchorTest.f(noise,v,(2100L+i*150)*MS)).fit()==null,"unrelated view accepted");
        }
        // Equal orientations force the fallback to advance past a plausible
        // but wrong view, even when the protected and active images both miss.
        AnchorTrack parallel=new AnchorTrack();
        byte[] wanted=null;
        long target=-1;
        for(int i=0;i<4;i++){
            byte[] pattern=new byte[W*H];
            new Random(310+i).nextBytes(pattern);
            long key=parallel.renew(WorldAnchorTest.f(pattern,v,(3000L+i*150)*MS));
            if(i==2){wanted=pattern;target=key;}
        }
        boolean found=false;
        for(int i=0;i<4&&!found;i++){
            var x=parallel.observe(WorldAnchorTest.f(wanted,v,(3600L+i*150)*MS));
            found=x.fit()!=null&&x.referenceId()==target;
        }
        check(found,"fallback did not cycle across same-orientation candidates");
        System.out.println("PASS all retained references reachable, uniform, tiled and unrelated images rejected");
    }
    private static void restart()throws InterruptedException{
        var w=new VisualWorker();
        var poses=new AnchoredPose();
        w.start();
        try{
            w.offer(orbit(0,1000,1));w.breakPair();
            check(w.poll()==null&&w.referenceIds().isEmpty(),"cancelled job leaked a seed");
            var stale=capture(w,orbit(0,1200,1));
            w.breakPair();
            check(!w.accept(stale,poses,ZERO,BASE,1250*MS),"stale seed adopted");
            check(w.referenceIds().isEmpty()&&poses.observationPose()==null,"orphan after restart");
            var first=capture(w,orbit(0,1300,1));
            check(first.anchor().seed()&&w.accept(first,poses,ZERO,BASE,1350*MS),"could not seed");
            var vetoed=capture(w,orbit(16,1550,1));
            check(vetoed.renewalId()>0,"expected renewal proposal");
            check(!w.accept(vetoed,poses,ZERO,BASE,1600*MS,pose->false),"veto ignored");
            check(w.referenceIds().size()==1&&poses.observationPose().horizontal().equals(ZERO),
                "rejected fit changed the origin or retained references");
            var staleUpdate=capture(w,orbit(12,1800,1));
            w.stop();w.start();
            check(!w.accept(staleUpdate,poses,ZERO,BASE,1900*MS),"cancelled pose adopted");
            check(w.referenceIds().size()==1,"stop lost or renewed committed references");
            var rejoin=capture(w,orbit(0,2100,1));
            check(rejoin.anchor().fit()!=null&&w.accept(rejoin,poses,ZERO,BASE,2150*MS),"no recovery");
            check(!w.accept(rejoin,poses,ZERO,BASE,2160*MS),"double commit allowed");
            w.clear();poses.reset();
            check(w.referenceIds().isEmpty(),"full reset retained frames");
        }finally{w.stop();}
        System.out.println("PASS stream generation, first capture cancellation, restart, pause and clear");
    }
    private static void obstacles(){
        double h=BASE*1.2;
        Vec2 baseline=new Vec2(.15,0),point=new Vec2(1,0);
        ObstacleMemory memory=new ObstacleMemory();
        for(int i=1;i<=2;i++){
            Vec2 old=baseline.times(i-1),now=baseline.times(i);
            double previousHeight=i==1?h:h-.04;
            var obs=ObstacleInference.calibrated(baseline,point.minus(old).times(1/(previousHeight-.33)),
                point.minus(now).times(1/(h-.33)),previousHeight,h,.01);
            check(obs!=null&&now.plus(obs.relativeFootprint()).distance(point)<.00001,"height bias");
            memory.observe(now,List.of(obs),(1000+i*150L)*MS);
        }
        check(memory.confirmed()==1&&!memory.canOccupy(point),"confirmed obstacle not blocking");
        check(memory.canOccupy(new Vec2(.35,0)),"ghost blocked a free passage");
        check(ObstacleInference.calibrated(baseline,point.times(1/h),
            point.minus(baseline).times(1/h),h,h,.01)==null,"floor inferred as elevated");
        check(ObstacleInference.calibrated(baseline,new Vec2(1,.4),new Vec2(.8,.1),h,h,.01)==null,
            "inconsistent moving point accepted");
        memory.expire(12_000*MS);
        check(memory.canOccupy(point),"expired obstacle persisted");
        System.out.println("PASS independent camera heights, confirmed obstacle and free passage after 20% rise");
    }
    private static GroundFlow.Frame chair(int index,long ms,boolean elevated){
        byte[] floor=new byte[W*H],seat=new byte[W*H],image=new byte[W*H];
        new Random(1928).nextBytes(floor);new Random(123).nextBytes(seat);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int sx=x+8*index;
            if(sx<W)image[y*W+x]=floor[y*W+sx];
            int objectX=x+13*index;
            if(elevated&&y>=133&&y<177&&objectX>=76&&objectX<118)image[y*W+x]=seat[y*W+objectX];
        }
        return WorldAnchorTest.f(image,WorldAnchorTest.basis(Math.PI/2),ms*MS);
    }

    private static void imageObstacles()throws InterruptedException{
        var w=new VisualWorker();
        var poses=new AnchoredPose();
        var memory=new ObstacleMemory();
        w.start();
        try{
            for(int i=0;i<4;i++){
                var frame=chair(i,1000+i*150L,true);
                var m=capture(w,frame);
                check(w.accept(m,poses,ZERO,BASE*1.20,frame.time()),"chair lost ground");
                w.observeObstacles(m,memory);
            }
            check(memory.confirmed()>0,"raised static patch not confirmed");
            var covered=WorldAnchorTest.f(new byte[W*H],WorldAnchorTest.basis(Math.PI/2),1600*MS);
            check(!w.accept(capture(w,covered),poses,ZERO,BASE,covered.time()),"occlusion produced pose");
            var again=chair(0,3200,false);
            var m=capture(w,again);
            check(w.accept(m,poses,ZERO,BASE*1.20,again.time()),"ground not recovered after occlusion");
            w.observeObstacles(m,memory);
            check(memory.confirmed()==0,"stale evidence survived relocalization");
        }finally{w.stop();}
        System.out.println("PASS two-height tracking path with raised patch, occlusion and relocalization");
    }
    /** Resample the same static image around its principal point. No pose
     * change is allowed when only the focal length or preview aspect changes. */
    private static GroundFlow.Frame recrop(GroundFlow.Frame source,double xScale,double yScale,long ms){
        byte[] image=new byte[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double u=(x-(W-1)*.5)*xScale+(W-1)*.5;
            double v=(y-(H-1)*.5)*yScale+(H-1)*.5;
            int i=(int)u,j=(int)v;
            double a=u-i,b=v-j;
            image[y*W+x]=(byte)Math.round((1-b)*((1-a)*source.at(i,j)+a*source.at(i+1,j))
                +b*((1-a)*source.at(i,j+1)+a*source.at(i+1,j+1)));
        }
        var original=source.crop();
        var crop=new LiteGeometry.Crop(1,1,original.tanX()*xScale,original.tanY()*yScale,90);
        return new GroundFlow.Frame(W,H,image,source.view(),crop,BASE,ms*MS,ZERO);
    }

    private static void changingOptics()throws InterruptedException{
        var original=orbit(0,1000,1);
        var focal=recrop(original,.90,.90,1150);
        var aspect=recrop(original,.84,.90,1300);
        var poses=new AnchoredPose();
        var w=new VisualWorker();
        w.start();
        try{
            for(var frame:List.of(original,focal,aspect,orbit(0,1450,1))){
                var m=capture(w,frame);
                check(w.accept(m,poses,ZERO,BASE,frame.time()),"camera crop invalidated reference");
                if(frame!=original){
                    check(m.result().reliable()&&m.result().delta().length()<.025,"crop became motion");
                    check(!m.anchor().seed()&&m.anchor().referenceId()==1,"crop reset the local origin");
                    check(poses.observationPose().horizontal().length()<.025&&
                        Math.abs(poses.observationPose().height()-BASE)<.025,"crop changed solved pose");
                }
            }
            var bad=new GroundFlow.Frame(W,H,original.grey(),original.view(),
                new LiteGeometry.Crop(1,1,Double.NaN,.82,90),BASE,1600*MS,ZERO);
            check(!GroundFlow.estimate(aspect,bad).reliable(),"invalid projection produced flow");
            check(!w.accept(capture(w,bad),poses,ZERO,BASE,bad.time()),"invalid projection produced pose");
        }finally{w.stop();}
        System.out.println("PASS changing focal length and aspect, return to first view and invalid optics");
    }
    public static void main(String[] args)throws InterruptedException{
        approach();references();restart();obstacles();
        tour(4,150,.12);tour(8,300,1);tour(12,450,1);tour(-12,450,1);
        imageObstacles();changingOptics();
        System.out.println("Lite tracking recovery contracts: 10 passed");
    }
}
