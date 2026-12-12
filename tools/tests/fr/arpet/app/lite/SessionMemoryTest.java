package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Random;

/** Synthetic trial. A blind segment removes a known distance from visual
 * odometry. Only a genuine return to a previously measured view can close it. */
public final class SessionMemoryTest {
    private static final long MS=1_000_000L;
    private static final int W=128,H=192;
    private static final double BASE=1.10;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final float[] DOWN=WorldAnchorTest.basis(Math.PI/2);
    private static final byte[] FLOOR=new byte[W*H*3],OTHER=new byte[W*H*3];
    static{new Random(1928).nextBytes(FLOOR);new Random(211).nextBytes(OTHER);}
    private final TrackingLoop loop=new TrackingLoop();
    private VisualWorker.Measurement measurement;
    private long time=1000*MS;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static byte[] floor(int shift){
        byte[] image=new byte[W*H];
        for(int y=0;y<H;y++)System.arraycopy(FLOOR,y*3*W+shift,image,y*W,W);
        return image;
    }

    private void send(GroundFlow.Frame frame)throws InterruptedException{
        loop.offer(frame,loop.fusion.at(ZERO));
        for(int i=0;i<2500&&(measurement=loop.poll(time+50*MS))==null;i++)Thread.sleep(2);
        check(measurement!=null&&loop.worker.canCapture(),"worker timeout");
        for(int i=0;i<6;i++)loop.fusion.update(ZERO,time+i*25*MS,time+(50+i*25)*MS);
        time+=150*MS;
    }
    private void send(byte[] image)throws InterruptedException{send(WorldAnchorTest.f(image,DOWN,time));}

    private void seed()throws InterruptedException{
        loop.reset(BASE);loop.worker.start();
        float[] tilted=WorldAnchorTest.basis(Math.toRadians(22));
        send(WorldAnchorTest.f(WorldAnchorTest.scene(tilted,ZERO,1),tilted,time));
        check(loop.referenceId==1,"missing protected origin");
        send(floor(0));
        check(!loop.accepted&&!loop.localSaved,"unmeasured turn became a reference");
        send(floor(0));
        check(loop.accepted&&loop.relative&&!loop.localSaved,"first relative pair promoted");
        send(floor(0));
        check(loop.localSaved&&loop.memorySize==0,"missing local key or premature session memory");
        send(floor(0));
        check(loop.localKeyTime>0&&loop.memorySize==1,"third observation did not confirm local view");
    }

    private void trip()throws InterruptedException{
        try{
            seed();
            for(int x=5;x<=60;x+=5)send(floor(x));
            for(int i=0;i<4;i++){
                send(new byte[W*H]);
                check(!loop.accepted&&!loop.localSaved&&!loop.revisited,"blank frame became a solution");
            }
            // 20 pixels of real travel were never seen by the camera.
            for(int x=80;x<=120;x+=5)send(floor(x));
            for(int x=115;x>0;x-=5)send(floor(x));
            double before=0,correction=0;
            boolean restored=false;
            for(int i=0;i<20;i++){
                send(floor(0));
                if(loop.revisited){
                    restored=true;
                    correction=loop.correction.length();
                    check(loop.fusion.predictionWeight()==0,"correction became a camera velocity");
                }else if(!restored)before=loop.fusion.target().length();
            }
            double after=loop.fusion.at(ZERO).horizontal().length();
            check(before>.12&&restored&&correction>.12&&after<.02,
                "loop drift before="+before+" after="+after+" correction="+correction);
            check(loop.worker.referenceIds().equals(List.of(1L))&&loop.memorySize<=4,"changed origin or exceeded capacity");
            System.out.printf("PASS return across blind segment, horizontal error %.3f m before and %.3f m after%n",before,after);
        }finally{loop.worker.stop();}
    }

    private void decoys()throws InterruptedException{
        try{
            seed();
            loop.restart("test");
            byte[] similar=floor(0),repeated=new byte[W*H];
            for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                if(x>W*.40)similar[y*W+x]=OTHER[y*W+x];
                repeated[y*W+x]=(byte)(60+12*((x/5+y/5)%2));
            }
            for(int i=0;i<12;i++){
                send(similar);
                check(!loop.revisited,"partly similar floor closed loop");
            }
            for(int i=0;i<5;i++){
                send(repeated);
                check(!loop.accepted&&!loop.revisited,"repetitive floor closed loop");
            }
            for(int i=0;i<10;i++){
                send(floor(0));
                if(measurement.probe()!=null&&measurement.probe().fit()!=null)break;
            }
            check(measurement.probe()!=null&&measurement.probe().fit()!=null&&!loop.revisited,
                "first return lacks independent confirmation");
            send(new byte[W*H]);
            send(floor(0));
            check(!loop.revisited,"matched nonconsecutive views across a loss");
            loop.calibrate(1.30);
            check(loop.memorySize==0&&loop.worker.referenceIds().isEmpty(),"old calibration leaked");
            System.out.println("PASS similar, periodic, single returning frame and calibration");
        }finally{loop.worker.stop();}
    }

    private void obstacles(int step)throws InterruptedException{
        try{
            seed();
            loop.restart("test");
            var crop=new LiteGeometry.Crop(1,1,1.34,.9,90);
            for(int i=0;i<5;i++){
                var image=floor(step*i);
                for(int y=35;y<87;y++)for(int x=0;x<W;x++){
                    int sx=x+step*3/2*i;
                    if(sx>=59&&sx<111)image[y*W+x]=OTHER[y*W+sx];
                }
                send(new GroundFlow.Frame(W,H,image,DOWN,crop,BASE,time,ZERO));
                if(i==1||i==2&&step==2)check(loop.obstacles.pending()==0,"premature obstacle evidence");
            }
            check(loop.obstacles.confirmed()>0,"relative raised patch missed");
            loop.interrupt("test");
            check(loop.obstacles.confirmed()==0,"old obstacle survived interruption");
            System.out.println("PASS consecutive local rays, raised patch, interruption at "+step+" px per image");
        }finally{loop.worker.stop();}
    }

    public static void main(String[] args)throws InterruptedException{
        new SessionMemoryTest().trip();
        new SessionMemoryTest().decoys();
        new SessionMemoryTest().obstacles(4);
        new SessionMemoryTest().obstacles(2);
        System.out.println("Lite session memory contracts: 4 passed");
    }
}
