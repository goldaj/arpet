package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Arrays;
import java.util.Random;

public final class MatchTraceTest {
    private static final int W=128,H=192;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static GroundFlow.Frame frame(byte[] grey,long ms){
        return WorldAnchorTest.f(grey,WorldAnchorTest.basis(Math.PI/2),ms*1_000_000L);
    }

    private static VisualWorker.Measurement capture(VisualWorker worker,GroundFlow.Frame frame)
            throws InterruptedException{
        worker.offer(frame);
        for(int i=0;i<2500;i++){
            var measurement=worker.poll();
            if(measurement!=null)return measurement;
            Thread.sleep(2);
        }
        throw new AssertionError("visual trace unavailable");
    }

    private static void trace()throws InterruptedException{
        byte[] source=new byte[W*H],moved=new byte[W*H],sparse=new byte[W*H];
        new Random(215).nextBytes(source);
        var old=frame(source,1000);
        var reference=LocalGroundAnchor.reference(old);
        var point=reference.features().get(0);
        for(int y=point.y()-3;y<=point.y()+3;y++)
            System.arraycopy(source,y*W+point.x()-3,sparse,y*W+point.x()-3,7);
        // A strip moves against the consensus. The texture and the real
        // solver decide membership, not another residual threshold here.
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int sx=x+(y<35?-4:4);
            if(sx>=0&&sx<W)moved[y*W+x]=source[y*W+sx];
        }
        var current=frame(moved,1150);
        var expected=LocalGroundAnchor.estimate(reference,current,ZERO,1);
        if(expected==null||expected.matches()<=expected.inliers())throw new AssertionError("missing outlier");
        var worker=new VisualWorker();
        worker.start();
        try{
            var poor=capture(worker,frame(sparse,850));
            if(poor.anchor()!=null||poor.trace().attempts()!=0||poor.trace().searched().length==0
                ||poor.trace().selected().length>=16)throw new AssertionError("failed seed lost its candidates");
            var seed=capture(worker,old);
            if(!worker.accept(seed,new AnchoredPose(),ZERO,1.10,old.time())
                ||seed.trace().selected().length!=reference.features().size()*2)
                throw new AssertionError("seed trace does not match reference");
            var tracked=capture(worker,current);
            MatchTrace t=tracked.trace();
            if(!expected.equals(tracked.anchor().fit())||t.residual()!=expected.residual()
                ||t.accepted().length!=4*expected.inliers()||t.rejected().length<4*(expected.matches()-expected.inliers())
                ||t.referenceTime()!=old.time()||t.frameTime()!=current.time()||t.attempts()!=1)
                throw new AssertionError("trace disagrees with returned solution");
            if(t.searched().length!=2*reference.features().size()||t.predictions().length!=2*t.searched().length)
                throw new AssertionError("incomplete search trace");
            for(int i=0;i<t.accepted().length;i+=4){
                if(Math.abs(t.accepted()[i+2]-t.accepted()[i]+4)>.01||
                   Math.abs(t.accepted()[i+3]-t.accepted()[i+1])>.01)
                    throw new AssertionError("accepted pixel endpoints changed");
            }
            float[] saved=t.accepted().clone();
            var lost=capture(worker,frame(sparse,1300)).trace();
            if(lost.accepted().length!=0||lost.rejected().length==0||!Double.isNaN(lost.residual())
                ||lost.attempts()==0||!Arrays.equals(saved,t.accepted()))
                throw new AssertionError("lost associations or stale task data");
            var turned=WorldAnchorTest.f(source,WorldAnchorTest.basis(0),1_450_000_000L);
            var skipped=capture(worker,turned).trace();
            if(skipped.referenceTime()!=old.time()||skipped.frameTime()!=turned.time()
                ||skipped.attempts()!=0||skipped.accepted().length!=0||skipped.selected().length==0)
                throw new AssertionError("incompatible image lost reference metadata");
        }finally{worker.stop();}

        MatchTrace.start();
        try{
            LocalGroundAnchor.estimate(reference,frame(sparse,1450),ZERO,1);
            LocalGroundAnchor.estimate(reference,frame(new byte[W*H],1450),ZERO,1);
            var best=MatchTrace.finish();
            if(best.attempts()<2||best.rejected().length==0)throw new AssertionError("empty retry replaced best failure");
        }finally{MatchTrace.clear();}
        if(MatchTrace.active()!=null||MatchTrace.finish().attempts()!=0)throw new AssertionError("uncleared recorder");
    }

    public static void main(String[] args)throws InterruptedException{
        trace();
        System.out.println("PASS trace of weak seeds, solution, discarded matches, best failed attempt and task isolation");
        System.out.println("Lite match trace contracts: 1 passed");
    }
}
