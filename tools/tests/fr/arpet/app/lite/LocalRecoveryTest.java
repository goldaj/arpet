package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Start while aiming elsewhere. See the target floor only after a large
 * camera tilt, with zero steps. The first view must survive the blind turn. */
public final class LocalRecoveryTest {
    private static final long MS=1_000_000L;
    private static final double H=1.10;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static LivePoseFusion.Pose send(TrackingLoop loop,float[] v,Vec2 real,long time,boolean blank)
            throws InterruptedException{
        byte[] image=blank?new byte[128*192]:WorldAnchorTest.scene(v,real,1);
        var frame=WorldAnchorTest.f(image,v,time);
        loop.offer(frame,loop.fusion.at(ZERO));
        for(int i=0;i<2000&&loop.poll(time+50*MS)==null;i++)Thread.sleep(2);
        check(loop.worker.canCapture(),"worker timeout");
        for(int j=0;j<6;j++)loop.fusion.update(ZERO,time+j*25*MS,time+(50+j*25)*MS);
        return loop.fusion.at(ZERO);
    }
    public static void main(String[] args)throws InterruptedException{
        var loop=new TrackingLoop();loop.reset(H);loop.worker.start();
        try{
            float[] start=WorldAnchorTest.basis(Math.toRadians(22));
            float[] floor=WorldAnchorTest.basis(Math.toRadians(55));
            send(loop,start,ZERO,1000*MS,false);
            check(loop.referenceId==1,"first reference");
            send(loop,floor,ZERO,1150*MS,false);
            check(!loop.accepted,"invented a pose across a blind turn");
            double worst=0;
            for(int i=1;i<=16;i++){
                double step=Math.min(i,16-i);
                Vec2 real=new Vec2(.025*step,-.06*step);
                var camera=send(loop,floor,real,(1150+i*150L)*MS,false);
                check(loop.relative&&loop.accepted,"no local translation at "+i);
                worst=Math.max(worst,camera.horizontal().distance(real));
                check(loop.worker.referenceIds().equals(java.util.Collections.singletonList(1L)),"changed protected reference");
            }
            check(worst<.125,"relative travel wrong "+worst);
            send(loop,floor,ZERO,3700*MS,true);
            send(loop,floor,ZERO,3850*MS,true);
            check(!loop.accepted,"blank view treated as motion");
            send(loop,start,ZERO,4000*MS,false);
            check(loop.accepted&&!loop.relative&&loop.referenceId==1,"origin not recovered");
            loop.restart("test");
            send(loop,floor,ZERO,4150*MS,false);
            check(!loop.accepted,"linked two streams");
            send(loop,floor,new Vec2(0,-.10),4900*MS,false);
            check(!loop.accepted,"stale pair");
            System.out.printf("PASS local after 33 deg tilt, 16/16 poses, max %.3f m, origin recovered%n",worst);
        }finally{loop.worker.stop();}
    }
}
