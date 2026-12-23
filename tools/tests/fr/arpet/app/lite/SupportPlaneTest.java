package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SupportPlaneTest {
    private static final long ORIGIN=2_000_000_000L,STEP=125_000_000L;
    private static final double H=1.58,TABLE=.76;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final int EPOCH=3;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}

    private static GroundFlow.Frame image(long t,Vec2 origin,double h,double elevation,double pitch){
        float[] v=MotionFixture.orientation(0,Math.toRadians(pitch),0);
        var f=MotionFixture.image(t,origin,h-elevation,v,v,0);
        for(int i=0;i<3;i++)v[i+12]=(float)(-H*v[i+4]);
        return new GroundFlow.Frame(f.width(),f.height(),f.grey(),v,f.crop(),H,t,ZERO);
    }
    private static SurfaceAtlas.Model map(long t,double offset,int label,int hits,double... heights){
        var points=new ArrayList<SurfaceAtlas.Surfel>();
        var rectangles=new ArrayList<SurfaceAtlas.Patch>();
        for(double height:heights){
            for(int i=0;i<8;i++)for(int j=0;j<8;j++){
                var p=new SceneTriangulation.V(offset+(i-3.5)*.136,height,-.16-j*.185);
                points.add(new SurfaceAtlas.Surfel(p,label,hits,t,false));
            }
            rectangles.add(new SurfaceAtlas.Patch(new Vec2(offset,-.79),new Vec2(1,0),1.2,1.58,
                height,label,64,t));
        }
        return new SurfaceAtlas.Model(t,points,List.of(),List.of(),rectangles,0,0,0);
    }

    private static void validation(){
        var view=image(ORIGIN,ZERO,H,TABLE,50);
        var next=image(ORIGIN+STEP,new Vec2(.025,.01),H,TABLE,50);
        var base=new AnchoredPose.Pose(ZERO,H);
        var fit=LocalGroundAnchor.estimate(LocalGroundAnchor.reference(view),next,ZERO,1);
        check(fit!=null,"missing visual estimate");
        var before=map(ORIGIN-STEP,0,SceneObjects.TABLE,2,TABLE);
        var prior=SupportPlane.snapshot(before,ORIGIN,EPOCH);
        check(prior!=null,"missing verified shelf");
        var evidence=SupportPlane.select(prior,EPOCH,ORIGIN,base,H,fit);
        check(evidence!=null&&evidence.height()==TABLE&&evidence.verified()>=5,"support");
        var reference=view.withSurfaces(prior);
        check(FloorContrast.enhance(reference).surfaces()==prior,"reference enhancement lost evidence");
        check(SupportPlane.select(prior,EPOCH+1,ORIGIN,base,H,fit)==null,"epoch");
        check(SupportPlane.select(prior,EPOCH,ORIGIN-STEP*2,base,H,fit)==null,"future view");
        check(SupportPlane.select(prior,EPOCH,ORIGIN+2_000_000_000L,base,H,fit)==null,"stale model");
        check(SupportPlane.select(prior,EPOCH,ORIGIN,new AnchoredPose.Pose(ZERO,.6),H,fit)==null,"lens below table");
        var blank=new SurfaceAtlas.Model(before.time(),List.of(),List.of(),List.of(),before.shelves(),0,0,0);
        for(var bad:List.of(blank,map(ORIGIN,0,0,3,TABLE),map(ORIGIN+STEP,0,0,3,TABLE),map(ORIGIN-1,0,0,1,TABLE),
                map(ORIGIN-1,0,SceneObjects.PERSON,3,TABLE),map(ORIGIN-1,0,0,2,.07),
                map(ORIGIN-1_800_000_000L,0,0,4,TABLE),map(ORIGIN-1,3,0,2,TABLE),map(ORIGIN-1,0,0,2,TABLE,1.02))){
            var snap=SupportPlane.snapshot(bad,ORIGIN,EPOCH);
            check(SupportPlane.select(snap,EPOCH,ORIGIN,base,H,fit)==null,"unverified or conflicting surface");
        }
        check(SupportPlane.select(prior,EPOCH,ORIGIN,base,H,null)==null,"no optical pose");
    }

    private static VisualWorker.Measurement send(TrackingLoop loop,GroundFlow.Frame frame)throws InterruptedException{
        long t=frame.time();
        loop.offer(frame,loop.fusion.at(ZERO));
        VisualWorker.Measurement m=null;
        for(int i=0;i<3000&&(m=loop.poll(t+24_000_000L))==null;i++)Thread.sleep(1);
        if(m==null)throw new AssertionError("no response");
        loop.fusion.update(ZERO,t,t+24_000_000L);
        return m;
    }
    private static double solve(boolean local,int policy,Vec2 target,double rise)throws InterruptedException{
        var loop=new TrackingLoop(()->0L);loop.reset(H);loop.worker.start();
        try{
            if(local)send(loop,image(ORIGIN-STEP,ZERO,H,0,8));
            if(policy>0)loop.room.terrain.update(map(ORIGIN-STEP,0,SceneObjects.TABLE,3,TABLE));
            send(loop,image(ORIGIN,ZERO,H,TABLE,50));
            if(policy==2)loop.room.clear();
            var m=send(loop,image(ORIGIN+STEP,target,H+rise,TABLE,50));
            check(loop.relative==local,"wrong source");
            check(loop.accepted,"not accepted");
            check((loop.surface!=null)==(policy==1),"surface state");
            check(!loop.localSaved&&!loop.revisited&&loop.memorySize==0,"promoted key");
            check(loop.worker.referenceIds().equals(List.of(1L)),"changed origin");
            if(policy==1)check(!loop.usedDirect&&loop.obstacles.pending()==0,"double accounting");
            check((m.local()!=null)==local,"incorrect solution");
            var point=loop.sampledPose;
            return Math.hypot(point.horizontal().distance(target),point.height()-(H+rise));
        }finally{loop.worker.stop();}
    }

    // A close plane can also be measured by the independent optical
    // and inertial chain before a triangulated map is available.
    private static void motionGuard(boolean mapped,boolean covered)throws InterruptedException{
        var loop=new TrackingLoop(()->0L);loop.reset(H);loop.worker.start();
        try{
            if(mapped)loop.room.terrain.update(map(ORIGIN-STEP,0,0,3,TABLE));
            send(loop,image(ORIGIN,ZERO,H,TABLE,50));
            var p=new Vec2(0,-.061);
            for(int i=1;i<=4;i++){
                long t=ORIGIN+i*STEP/4,from=t-STEP/4;
                if(!covered&&i==2)continue;
                var raw=new DirectFloor.Delta(from,t,p.times(.25/(H-TABLE)),1,100,14,.98,.004,.3);
                var measured=new ForegroundMotion.Step(from,t,p.times(.25/H),1,"plane",0,0,0,H-TABLE,4,null,false,0);
                loop.rapid.add(t,raw,measured);
            }
            var m=send(loop,image(ORIGIN+STEP,p,H,TABLE,50));
            check(m.anchor()!=null&&m.anchor().fit()!=null,"missing protected observation");
            check(loop.raisedRejected==(!mapped&&covered),"missing or spurious motion veto");
            check(loop.accepted==(mapped||!covered),"ignored veto or rejected verified scale");
            check(loop.worker.referenceIds().equals(List.of(1L)),"motion guard replaced origin");
        }finally{loop.worker.stop();}
    }

    public static void main(String[] args)throws Exception{
        validation();
        motionGuard(false,true);motionGuard(false,false);motionGuard(true,true);
        double worst=0,original=0;
        int n=0;
        for(boolean local:new boolean[]{false,true})for(int sign:new int[]{-1,1})for(double rise:new double[]{0,.012,-.012}){
            var p=new Vec2(sign*.024,.011);
            double raw=solve(local,0,p,rise),corrected=solve(local,1,p,rise);
            check(raw==solve(local,2,p,rise),"retained geometry after reset");
            check(corrected<raw*.62&&corrected<.016,"wrong scale "+raw+" -> "+corrected);
            worst=Math.max(worst,corrected);original=Math.max(original,raw);n++;
        }
        System.out.printf(Locale.ROOT,"Surface scale %d movements, worst %.4f -> %.4f m%n",n,original,worst);
    }
}
