package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** A measured rise crosses one delayed analysis, followed by blank images.
 * The delayed image itself has a good but deliberately contradictory fit. */
public final class LateLiftTest {
    private static final long MS=1_000_000L;
    private static final double BASE=1.10, G=9.80665;
    private static final Vec2 ZERO=new Vec2(0,0),STEP=new Vec2(.08,0);
    private static final float[] VIEW=WorldAnchorTest.basis(Math.toRadians(58));
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static VisualWorker.Measurement send(TrackingLoop loop,int ms,int delay,double height,Vec2 steps)
            throws InterruptedException{
        byte[] image=height>0?WorldAnchorTest.scene(VIEW,ZERO,height/BASE):new byte[128*192];
        var frame=new GroundFlow.Frame(128,192,image,VIEW,new LiteGeometry.Crop(1,1,.62,.82,90),
            BASE,ms*MS,steps);
        loop.offer(frame,loop.fusion.at(steps));
        for(int i=0;i<2000;i++){
            var m=loop.poll((ms+delay)*MS);
            if(m!=null)return m;
            Thread.sleep(2);
        }
        throw new AssertionError("visual worker timeout");
    }

    private enum Case { RISE, REST, STEP, STEP_AFTER, RESTART, GENERATION, TOO_LATE, TWICE, SPIKE, GAP,
                        REVERSAL, RETURN }
    private static void run(Case test)throws InterruptedException{
        var loop=new TrackingLoop();loop.reset(BASE);loop.worker.start();
        try{
            for(int t=950;t<=2480;t+=10){
                if(test==Case.GAP&&t>=1550&&t<1650)continue;
                double acceleration=test==Case.SPIKE&&t==1560?8:test==Case.REVERSAL&&t>1400?-1.1:0;
                // 0.4 m/s until 2.1 s, then brake over 200 ms to rest.
                if(test==Case.RISE&&t>2100&&t<=2300)acceleration=-2;
                loop.vertical.sample(t*MS,G+acceleration);
            }
            for(int t=1000;t<=1400;t+=100){
                double h=BASE+(test==Case.REST?0:(t-1000)*.0004);
                send(loop,t,120,h,ZERO);
                check(t==1000||loop.accepted,"missing measured rise at "+t);
                loop.fusion.update(ZERO,t*MS,(t+120)*MS);
            }
            var anchor=loop.references.observationPose();
            var refs=loop.worker.referenceIds();
            var stale=send(loop,1500,test==Case.TOO_LATE?451:390,BASE,test==Case.STEP?STEP:ZERO);
            check(stale.anchor().fit()!=null&&!loop.accepted&&!loop.bridging&&loop.heightPrediction==null,
                "late solution or prediction applied");
            if(test==Case.RESTART)loop.restart("stream changed");
            if(test==Case.GENERATION)loop.worker.breakPair();
            Vec2 raw=test==Case.STEP||test==Case.STEP_AFTER?STEP:ZERO;
            if(test==Case.TWICE)send(loop,1700,390,0,ZERO);
            send(loop,test==Case.TWICE?2000:1800,180,0,raw);
            check(!loop.accepted&&!loop.localSaved&&!loop.fusion.fresh(1980*MS)
                &&refs.equals(loop.worker.referenceIds())&&anchor.equals(loop.references.observationPose()),
                "prediction learned as a visual observation");
            if(test!=Case.RISE&&test!=Case.RETURN){
                check(!loop.bridging&&loop.heightPrediction==null,"unexpected late lift "+test);
                return;
            }
            check(loop.bridging&&loop.heightPrediction.since()==1400*MS,"lost measured lift "+test);
            if(test==Case.RETURN){
                send(loop,2000,140,BASE,ZERO);
                check(loop.accepted&&!loop.bridging&&Math.abs(loop.fusion.targetHeight()-BASE)<.02,
                    "fresh optical fix did not supersede lift");
                return;
            }
            for(int t=1980;t<2240;t+=20)loop.fusion.update(ZERO,(t-100)*MS,t*MS);
            send(loop,2100,140,0,ZERO);
            check(loop.bridging&&loop.heightPrediction.since()==1400*MS,"prediction became a new origin");
            double predicted=Math.abs(loop.heightPrediction.height()-(BASE+.44));
            for(int t=2240;t<2460;t+=20)loop.fusion.update(ZERO,(t-100)*MS,t*MS);
            double error=Math.abs(loop.fusion.at(ZERO).height()-(BASE+.48));
            check(predicted<.03&&error<.06&&loop.fusion.at(ZERO).horizontal().length()<.02,"rise error "+error);
            send(loop,2450,140,0,ZERO);
            check(!loop.bridging&&loop.heightPrediction==null,"extended inertial limit");
            System.out.printf("Late lift | estimate at 700 ms off by %.3f m, rendered at rest off by %.3f m%n",
                predicted,error);
        }finally{loop.worker.stop();}
    }
    public static void main(String[] args)throws InterruptedException{
        for(Case test:Case.values())run(test);
    }
}
