package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Random;

/** Repeated deadline misses must still leave every protected view reachable. */
public final class AnchorBudgetTest {
    private static final long MS=1_000_000L;
    private static final float[] VIEW=WorldAnchorTest.basis(Math.PI/4);
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static GroundFlow.Frame image(int key,long time){
        byte[] grey=new byte[128*192];
        new Random(310+key).nextBytes(grey);
        return WorldAnchorTest.f(grey,VIEW,time*MS);
    }
    private static LocalWindow nearby(GroundFlow.Frame image){
        var pose=new AnchoredPose.Pose(new Vec2(0,0),image.heightMetres());
        return LocalWindow.advance(image,pose,null,null);
    }
    private static AnchorTrack seeded(){
        var tracker=new AnchorTrack();
        for(int i=0;i<4;i++)check(tracker.renew(image(i,1000+i*150))==i+1,"missing reference");
        return tracker;
    }
    private static void priority(){
        for(int key:new int[]{0,3}){
            var tracker=seeded();
            var observation=tracker.observe(image(key,1800),nearby(image(key,1650)),
                ()->{throw new AssertionError("budget used for root or active view");});
            check(observation.fit()!=null&&observation.referenceId()==key+1&&!tracker.deferred(),
                "root or active view lost priority");
        }
        var single=new AnchorTrack();
        single.renew(image(0,1000));
        var failed=single.observe(image(2,1800),nearby(image(2,1650)),()->100*MS);
        check(failed.fit()==null&&!single.deferred(),"reported a non-existent alternative");
    }
    private static void immediate(LocalWindow window,long elapsed){
        var tracker=seeded();
        var observation=tracker.observe(image(1,1800),window,()->elapsed);
        check(observation.referenceId()==2&&observation.fit()!=null&&!tracker.deferred(),
            "deferred without an eligible local pair or before deadline");
    }
    private static void eligibility(){
        immediate(null,100*MS);
        immediate(nearby(image(1,1650)),60*MS-1);
        immediate(nearby(image(1,1200)),100*MS);
        immediate(nearby(image(1,1800)),100*MS);
        var rotated=WorldAnchorTest.f(image(1,1650).grey(),WorldAnchorTest.basis(0),1650*MS);
        immediate(nearby(rotated),100*MS);
    }
    private static void fairness(){
        var tracker=seeded();
        var ids=tracker.ids();
        for(int i=0;i<4;i++){
            long now=1800+140L*i;
            var frame=image(2,now);
            var window=nearby(image(2,now-140));
            // Same copy/adopt path as VisualWorker.poll after a failed fit.
            var proposal=tracker.copy();
            var observation=proposal.observe(frame,window,()->60*MS);
            check(proposal.deferred()==(i%2==0),"missed scheduled retry "+i);
            if(proposal.deferred())check(window.search(frame)!=null,"local pair unavailable");
            if(i<3)check(observation.fit()==null,"unrelated view accepted");
            else check(observation.referenceId()==3&&observation.fit()!=null,"second alternative starved");
            tracker.adoptSearchProgress(proposal);
            check(tracker.ids().equals(ids)&&tracker.activeTime()==1450*MS,"uncommitted view became active");
        }
        var root=tracker.observe(image(0,2600),nearby(image(0,2460)),()->100*MS);
        check(root.referenceId()==1&&root.fit()!=null&&!tracker.deferred(),"periodic origin missed");
    }
    public static void main(String[] args){
        priority();eligibility();fairness();
        System.out.println("Anchor search budget checks: 3 passed");
    }
}
