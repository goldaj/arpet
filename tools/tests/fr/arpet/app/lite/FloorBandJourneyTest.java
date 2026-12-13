package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Locale;

/** A hand moves 27 cm out and back with four blind frames and no steps.
 * Exercise the real asynchronous search and fusion, decoupling simulated
 * exposure time from machine speed. Repeat with and without a protected
 * view acquired before the shallow segment. */
public final class FloorBandJourneyTest {
    private static final long START=1_000_000_000L,STEP=85_000_000L;
    private static final Vec2 ORIGIN=new Vec2(0,0);

    private static void journey(int scene,int pitch,boolean root,boolean report)throws InterruptedException{
        var loop=new TrackingLoop(()->0L);
        loop.reset(1.8);
        loop.worker.start();
        try{
            int measures=0,mem=0,seen=0,noRoot=0;
            double worst=0,peak=0,end=0;
            for(int i=root?-1:0;i<75;i++){
                double step=i<0?0:Math.min(Math.max(0,i-2),Math.max(0,62-i));
                var p=new Vec2(.009*step,-.001*step);
                long t=START+STEP*i;
                boolean blind=i>=25&&i<=28;
                var frame=FloorBandTest.image(t,p,1.8,i<0?47:pitch,.001*step,blind?5:scene);
                loop.offer(frame,loop.fusion.at(ORIGIN));
                VisualWorker.Measurement measurement=null;
                for(int j=0;j<2500&&(measurement=loop.poll(t+18_000_000L))==null;j++)Thread.sleep(1);
                if(measurement==null)throw new AssertionError("worker failed");
                for(int j=0;j<4;j++)loop.fusion.update(ORIGIN,t+j*20_000_000L,t+18_000_000L+j*20_000_000L);
                if(i<0)continue;
                if(loop.accepted){
                    if(blind)throw new AssertionError("measured blank image");
                    if(measurement.anchor()==null){
                        if(!loop.relative||!loop.worker.referenceIds().isEmpty())throw new AssertionError("new origin");
                        noRoot++;
                    }
                    measures++;
                }
                if(loop.revisited)seen++;
                mem=Math.max(mem,loop.memorySize);
                Vec2 now=loop.fusion.at(ORIGIN).horizontal();
                worst=Math.max(worst,now.distance(p));
                peak=Math.max(peak,now.length());
                end=now.length();
            }
            if(root&&!loop.worker.referenceIds().equals(List.of(1L)))throw new AssertionError("origin changed");
            System.out.printf(Locale.ROOT,"scene %d pitch %d root %s accept %d pre %d mem %d seen %d peak %.3f worst %.3f end %.3f%n",
                scene,pitch,root,measures,noRoot,mem,seen,peak,worst,end);
            if(!report&&(measures<65||peak<.25||peak>.30||worst>.060||end>.050||
                    (root||scene==7)&&mem==0||!root&&scene==7&&pitch==0&&noRoot==0))
                throw new AssertionError("lost low-angle path");
        }finally{loop.worker.stop();}
    }

    public static void main(String[] args)throws InterruptedException{
        boolean report=args.length>0&&args[0].equals("--report");
        for(boolean root:new boolean[]{false,true})for(int scene:new int[]{0,2,7,8})
            for(int pitch:new int[]{0,3,6,9,12})
                if(report||scene==7&&(pitch==0||pitch==6)||scene==2&&pitch==3)
                    journey(scene,pitch,root,report);
    }
}
