package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Accelerometer preintegration is short and anchored in a visual measurement.
 * A loss of the floor cannot be counted as a solved pose. */
public final class HeightBridgeTest {
    private static final long MS=1_000_000L;
    private static final double G=9.80665;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void prime(HeightBridge bridge){
        for(int i=1;i<=5;i++)bridge.observe(i*100*MS,1.20);
    }
    private static void gates(){
        var imu=new VerticalMotion();
        var bridge=new HeightBridge(imu);
        for(int i=50;i<=1500;i+=10)imu.sample(i*MS,G+.10);
        prime(bridge);
        check(bridge.estimate(1400*MS)==null,"constant sensor bias");
        imu.clearSamples();
        for(int i=50;i<=1500;i+=10)imu.sample(i*MS,G+(i>=600&&i<640?3:i>=640&&i<680?-3:0));
        prime(bridge);
        check(bridge.estimate(900*MS)==null,"short shock");
        imu.clearSamples();
        for(int i=50;i<=1550;i+=10)if(i<650||i>740)imu.sample(i*MS,G+(i>500?1:0));
        prime(bridge);
        check(bridge.estimate(900*MS)==null,"integrated across gap");
        imu.clearSamples();
        for(int i=50;i<=1550;i+=10)imu.sample(i*MS,G+(i>500?1:0));
        prime(bridge);
        var estimate=bridge.estimate(1000*MS);
        check(estimate!=null&&Math.abs(estimate.displacement()-.125)<.005,"constant acceleration");
        check(bridge.estimate(1000*MS).equals(estimate),"counted the same impulse twice");
        check(bridge.estimate(1550*MS)==null,"expired integration");
        bridge.reset();
        check(bridge.estimate(1000*MS)==null,"calibration leaked");
    }

    private static double height(int ms,int sign){
        double t=Math.min(1,Math.max(0,(ms-1200)*.001));
        return 1.20+sign*.325*(1-Math.cos(Math.PI*t));
    }
    private static void blind(int sign)throws InterruptedException{
        var loop=new TrackingLoop();
        loop.reset(1.20);loop.worker.start();
        try{
            int count=0,sensor=50;
            var v=WorldAnchorTest.basis(Math.toRadians(58));
            // The camera is still until 1.2 s, when a vertical excursion starts.
            // Simulate 52 Hz sensor data and a blank image on the fastest part.
            double error=0;
            for(int ms=100;ms<=2800;ms+=100){
                long stamp=ms*MS;
                for(;sensor<=ms+110;sensor+=19){
                    double acc=(height(sensor+5,sign)-2*height(sensor,sign)+height(sensor-5,sign))/.000025;
                    loop.vertical.sample(sensor*MS,G+.09+acc+.04*Math.sin(sensor*.33));
                }
                boolean blank=ms>=1300&&ms<=2100;
                byte[] grey=blank?new byte[128*192]:WorldAnchorTest.scene(v,ZERO,height(ms,sign)/1.20);
                var frame=new GroundFlow.Frame(128,192,grey,v,new LiteGeometry.Crop(1,1,.62,.82,90),
                    1.20,stamp,ZERO);
                loop.offer(frame,loop.fusion.at(ZERO));
                for(int i=0;i<2000&&loop.poll(stamp+140*MS)==null;i++)Thread.sleep(2);
                check(loop.worker.canCapture(),"worker timeout");
                if(blank){
                    check(!loop.accepted&&!loop.localSaved&&!loop.revisited,"hallucinated visual fix");
                    if(loop.bridging)count++;
                }
                for(int i=0;i<5;i++)
                    loop.fusion.update(ZERO,stamp+(50+i*20)*MS,stamp+(140+i*20)*MS);
                if(ms==2100){
                    error=Math.abs(loop.fusion.at(ZERO).height()-height(ms,sign));
                    check(!loop.fusion.fresh(stamp+220*MS),"fake optical freshness");
                    check(count>=4&&error<.105,"blind vertical error "+error+" count "+count);
                }
            }
            var end=loop.fusion.at(ZERO);
            double after=Math.abs(end.height()-height(2800,sign));
            check(after<.10,"height on visual return "+after);
            check(end.horizontal().length()<.09,"vertical motion induced a stride");
            System.out.printf("Lift %+d | blind height error %.3f m, after %.3f m, %d predictions%n",sign,error,after,count);
        }finally{loop.worker.stop();}
    }
    private static GroundFlow.Frame pose(int t,double yaw,double tilt){
        var m=MotionFixture.orientation(yaw,tilt,.03);
        LiteGeometry.viewFromBasis(m,ZERO,1.20,m);
        return new GroundFlow.Frame(128,192,new byte[128*192],m,MotionFixture.CROP,1.20,t*MS,ZERO);
    }
    private static void send(TrackingLoop loop,GroundFlow.Frame frame)throws InterruptedException{
        loop.offer(frame,loop.fusion.at(ZERO));
        for(int i=0;i<2000;i++){
            if(loop.poll(frame.time()+140*MS)!=null)return;
            Thread.sleep(2);
        }
        throw new AssertionError("worker timeout");
    }
    private static void turn(int sign)throws InterruptedException{
        var loop=new TrackingLoop();loop.reset(1.20);loop.worker.start();
        try{
            for(int t=950;t<2200;t+=10)loop.vertical.sample(t*MS,G);
            for(int i=10;i<=13;i++)loop.bridge.observe(pose(i*100,0,.81),1.2+(i-10)*.05);
            // The camera is still pitched down, but the original detail is
            // now outside the crop. Do not extrapolate the old lift into a wall.
            send(loop,pose(1430,.21*sign,.67));
            check(loop.bridging&&loop.bridgeOverlap>.45,"Relais perdu en flexion");
            send(loop,pose(1600,1.02*sign,.48));
            check(loop.bridgeTurn&&loop.bridgeOverlap<.25&&!loop.bridging&&loop.heightPrediction==null,
                "Montée extrapolée sur le côté");
            send(loop,pose(1810,0,.81));
            check(!loop.bridging&&loop.heightPrediction==null,"Ancienne vitesse reprise après un tour");
        }finally{loop.worker.stop();}
    }
    public static void main(String[] args)throws InterruptedException{
        gates();turn(1);turn(-1);blind(-1);blind(1);
    }
}
