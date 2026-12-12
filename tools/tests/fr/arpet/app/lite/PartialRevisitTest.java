package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Reprojection of a textured plane with a new pitch, soft focus and occlusion. */
public final class PartialRevisitTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private final TrackingLoop loop=new TrackingLoop();
    private long time=1000*MS;
    private long send(int degrees,int covered,int blur)throws InterruptedException{
        float[] v=WorldAnchorTest.basis(Math.toRadians(degrees));
        byte[] image=WorldAnchorTest.scene(v,ZERO,1);
        for(int p=0;p<blur;p++){
            byte[] src=image.clone();
            for(int y=1;y<191;y++)for(int x=1;x<127;x++){
                int sum=0;
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++)
                    sum+=(dx==0?2:1)*(dy==0?2:1)*(src[(y+dy)*128+x+dx]&255);
                image[y*128+x]=(byte)((sum+8)/16);
            }
        }
        for(int y=0;y<192;y++)for(int x=0;x<covered;x++)image[y*128+x]=84;
        loop.offer(WorldAnchorTest.f(image,v,time),loop.fusion.at(ZERO));
        for(int i=0;i<2000&&loop.poll(time+50*MS)==null;i++)Thread.sleep(2);
        if(!loop.worker.canCapture())throw new AssertionError("timeout");
        for(int i=0;i<6;i++)loop.fusion.update(ZERO,time+i*25*MS,time+(50+i*25)*MS);
        time+=150*MS;
        return time-150*MS;
    }
    private void run()throws InterruptedException{
        loop.reset(1.10);loop.worker.start();
        try{
            send(22,0,0);
            for(int i=0;i<6;i++)send(55,0,0);
            if(loop.memorySize!=1)throw new AssertionError("no local key");
            long learned=time;
            loop.restart("test");
            for(int i=0;i<6;i++){
                send(60,92,6);
                if(loop.revisited)throw new AssertionError("strong blur and occlusion");
            }
            loop.interrupt("test");
            for(int i=0;i<9;i++){
                send(60,26,1);
                if(loop.revisited&&loop.localKeyTime<learned){
                    if(i<2||loop.correction.length()>.025)throw new AssertionError("unsafe correction");
                    System.out.println("Partial revisit: changed pitch, masked band and blur passed");
                    return;
                }
            }
            throw new AssertionError("did not find the old view");
        }finally{loop.worker.stop();}
    }
    public static void main(String[] args)throws InterruptedException{new PartialRevisitTest().run();}
}
