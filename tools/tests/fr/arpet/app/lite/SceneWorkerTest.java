package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.function.Supplier;

public final class SceneWorkerTest {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static GroundFlow.Frame frame(int i){
        var pixels=new byte[128*192];
        for(int y=26;y<160;y++)for(int x=16;x<88;x++)pixels[128*y+x]=(byte)123;
        var view=new float[16];
        view[0]=view[5]=view[10]=view[15]=1;
        return new GroundFlow.Frame(128,192,pixels,view,new LiteGeometry.Crop(1,1,.32,.71,90),
            1.5,i*125_000_000L,ZERO);
    }
    private static <T> T await(Supplier<T> poll) throws InterruptedException {
        long start=System.nanoTime();
        do {
            T result=poll.get();
            if(result!=null)return result;
            Thread.sleep(2);
        }while(System.nanoTime()-start<5_000_000_000L);
        throw new AssertionError("worker did not produce a result");
    }
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args) throws InterruptedException {
        var worker=new SceneWorker();
        var prior=new LivePoseFusion.Pose(ZERO,1.5);
        var pose=new AnchoredPose.Pose(ZERO,1.5);
        try{
            worker.start();
            var a=frame(1);
            worker.offer(a,prior);
            // The preview does not require either a floor pose or a completed solver.
            var early=await(worker::preview);
            check(early.frame()==a&&early.detection().segments().size()>=4&&worker.preview()==null);
            check(worker.peek(a.time()+1)==null&&await(()->worker.peek(a.time()))==early.detection());
            worker.resolve(frame(2),pose,false,false);
            check(worker.poll()==null);
            worker.resolve(a,null,false,false);
            var unmeasured=await(worker::poll);
            check(!unmeasured.measured()&&unmeasured.lines().isEmpty()&&unmeasured.detection()==early.detection());
            for(int index=2;index<6;index++){
                var next=frame(index);
                worker.offer(next,prior);
                worker.resolve(next,pose,index==5,false);
                var result=await(worker::poll);
                check(result.frame()==next&&result.measured()&&!result.lines().isEmpty());
                for(var line:result.lines()){
                    check(line.xyz()==null);
                    if(index==5)check(line.views()==1);
                }
            }
            worker.offer(frame(6),prior);
            worker.clear();
            check(worker.poll()==null&&worker.preview()==null);
            worker.offer(frame(7),prior);
            worker.offer(frame(8),prior);
            worker.resolve(frame(8),pose,false,false);
            var latest=await(worker::poll);
            check(latest.skipped()==1&&latest.frame().time()==frame(8).time());
            worker.stop();
            worker.offer(frame(9),prior);
            check(worker.poll()==null&&worker.preview()==null);
            worker.start();
            worker.offer(frame(10),prior);
            check(await(worker::preview).frame().time()==frame(10).time());
        }finally{worker.stop();}
        System.out.println("Scene worker preview, fallback, stationary rejection, reset, supersession and stop passed");
    }
}
