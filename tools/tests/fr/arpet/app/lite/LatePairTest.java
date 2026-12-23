package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.List;

/** Real worker with a simulated late completion. The next camera image can
 * have been exposed before the GL thread polls the previous result. */
public final class LatePairTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0),STEP=new Vec2(.045,-.035);
    private static final float[] ROOT=WorldAnchorTest.basis(Math.toRadians(22));
    private static final float[] FLOOR=WorldAnchorTest.basis(Math.toRadians(55));
    private static final LivePoseFusion.Pose BASE=new LivePoseFusion.Pose(ZERO,1.10);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static GroundFlow.Frame frame(float[] v,Vec2 real,long time){
        return WorldAnchorTest.f(WorldAnchorTest.scene(v,real,1),v,time*MS);
    }
    private static VisualWorker.Measurement send(TrackingLoop loop,GroundFlow.Frame frame,
            LivePoseFusion.Pose pose,long now)throws InterruptedException{
        check(loop.worker.canCapture(),"concurrent work");
        loop.offer(frame,pose);
        for(int i=0;i<2000;i++){
            var m=loop.poll(now*MS);
            if(m!=null)return m;
            Thread.sleep(2);
        }
        throw new AssertionError("worker timeout");
    }
    private static void seed(TrackingLoop loop)throws InterruptedException{
        loop.reset(1.10);
        send(loop,frame(ROOT,ZERO,1000),BASE,1130);
        check(loop.referenceId==1,"missing protected origin");
    }
    private static void late(TrackingLoop loop,long delay)throws InterruptedException{
        seed(loop);
        send(loop,frame(FLOOR,ZERO,1300),BASE,1300+delay);
        check(!loop.accepted&&loop.cause().equals("analyse tardive")&&!loop.fusion.fresh((1300+delay)*MS),
            "a stale image became a pose");
    }
    private static void rejected(TrackingLoop loop,GroundFlow.Frame second,LivePoseFusion.Pose pose)
            throws InterruptedException{
        var m=send(loop,second,pose,second.time()/MS+220);
        check(!loop.accepted&&m.local()==null,"invalid continuity formed a pair");
    }
    public static void main(String[] args)throws InterruptedException{
        var loop=new TrackingLoop();loop.worker.start();
        try{
            late(loop,380);
            var next=frame(FLOOR,STEP,1580);
            var m=send(loop,next,BASE,1800);
            check(loop.accepted&&loop.relative&&loop.latePairNs==1300*MS&&m.local()!=null&&!m.local().fromSaved()
                &&m.trace().referenceTime()==1300*MS,"immediate fresh pair lost");
            check(loop.fusion.target().distance(STEP)<.02&&loop.fusion.ageMillis(1800*MS)==220,
                "wrong relative origin or clock");
            check(!loop.localSaved&&loop.memorySize==0&&m.result().rays().isEmpty()
                &&loop.worker.referenceIds().equals(List.of(1L)),"stale image promoted or used as obstacle");
            for(int i=1;i<=4;i++){
                long time=1580+i*150L;
                var fresh=send(loop,frame(FLOOR,STEP,time),BASE,time+220);
                check(loop.accepted&&loop.latePairNs<0&&fresh.local()!=null
                    &&fresh.local().key().reference().frame().time()>=1580*MS,"reused stale endpoint");
                if(i==1)check(!loop.localSaved&&loop.memorySize==0&&fresh.result().rays().isEmpty(),
                    "recovery pair leaked into key or obstacle history");
            }
            check(loop.memorySize>0&&loop.localKeyTime>1580*MS,"new clean sequence never established a key");
            send(loop,frame(ROOT,ZERO,2330),BASE,2530);
            check(loop.accepted&&!loop.relative&&loop.referenceId==1,"protected view no longer works");
            late(loop,451);rejected(loop,next,BASE);
            late(loop,380);loop.restart("test");rejected(loop,next,BASE);
            late(loop,380);rejected(loop,frame(FLOOR,STEP,1651),BASE);
            late(loop,351);
            send(loop,frame(FLOOR,STEP,1320),BASE,1656);
            check(!loop.accepted&&loop.latePairNs<0,"duplicate clock span");
            late(loop,380);loop.worker.breakPair();
            send(loop,next,BASE,1800);
            check(!loop.accepted&&loop.latePairNs<0,"cancelled generation accepted");
            late(loop,380);rejected(loop,next,new LivePoseFusion.Pose(new Vec2(.4,0),1.10));
            late(loop,380);rejected(loop,next,new LivePoseFusion.Pose(ZERO,.80));
            late(loop,380);
            rejected(loop,new GroundFlow.Frame(next.width(),next.height(),next.grey(),next.view(),next.crop(),
                next.heightMetres(),next.time(),new Vec2(.70,0)),BASE);
            late(loop,380);
            rejected(loop,WorldAnchorTest.f(new byte[next.width()*next.height()],FLOOR,next.time()),BASE);
            check(loop.latePairNs==1300*MS,"missing failed recovery diagnostic");
            late(loop,380);
            send(loop,next,new LivePoseFusion.Pose(new Vec2(-.25,0),1.10),1800);
            check(loop.latePairNs==1300*MS&&!loop.accepted,"large correction after fallback");
            seed(loop);
            var stale=send(loop,frame(ROOT,STEP,1300),BASE,1680);
            check(stale.anchor().fit()!=null&&!loop.accepted&&loop.fusion.target().equals(ZERO)
                &&loop.references.observationPose().horizontal().equals(ZERO),"late solution applied");
            System.out.println("PASS one fresh pair after timeout, no stale pose, promotion, stream or motion jump");
        }finally{loop.worker.stop();}
    }
}
