package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import fr.arpet.core.PetTuning;
import java.util.Random;

/** Regression for optional vision, rapid repeated placements and camera recovery. */
public final class LiveFallbackTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static void near(double a,double b,double e){check(Math.abs(a-b)<=e,"Expected "+b+", got "+a);}
    public static void main(String[] args){
        LivePoseFusion f=new LivePoseFusion();f.reset(1.10);
        LiteWorld world=new LiteWorld(new Random(5));
        world.setMovementEnabled(false);
        Vec2 fixed=new Vec2(0,-1.30);
        check(world.placeFixed(fixed,ZERO,p->true),"manual placement");
        // Vision never acquired, then orientation/step motion. No visibility gate.
        for(int i=0;i<100;i++){
            long now=(1000+i*20)*MS;
            var pose=f.update(new Vec2(i*.025,0),now);
            var s=world.step(.02,pose.horizontal(),null,true);
            check(s.visible()&&s.position().equals(fixed)&&!s.moving(),"visionless fixed pet disappeared or moved");
            check(!f.fresh(now),"unexpected vision");
        }
        System.out.println("PASS fixed pet remains visible and fixed with no visual reference");
        // A genuine visual correction for a delayed camera image must not consume
        // the steps which happened after that frame.
        f.reset(1.10);f.update(ZERO,1000*MS);
        check(f.observe(new AnchoredPose.Pose(new Vec2(.10,0),1.20),ZERO,1010*MS,1100*MS,12),"valid observation");
        LivePoseFusion.Pose p=null;
        for(int i=0;i<40;i++)p=f.update(new Vec2(.25,0),(1100+i*20)*MS);
        near(p.horizontal().x(),.10+.25*.58,.002);near(p.height(),1.20,.002);
        System.out.println("PASS delayed visual correction preserves later step displacement and vertical correction");
        // Losing visual evidence retains the correction already applied, then continues with sensors.
        f.loseVision();
        var before=p;
        p=f.update(new Vec2(.25,0),2000*MS);
        near(p.horizontal().distance(before.horizontal()),0,1e-8);
        p=f.update(new Vec2(.95,0),2020*MS);
        check(p.horizontal().x()>before.horizontal().x(),"lost step after fallback");
        check(p.horizontal().distance(before.horizontal())<=.035001,"instantaneous stride after loss");
        check(world.step(.02,p.horizontal(),null,true).visible(),"lost vision hid pet");
        System.out.println("PASS loss and disabling vision retain world offset without teleport");
        check(f.observe(new AnchoredPose.Pose(new Vec2(.2,0),1.15),new Vec2(.95,0),2050*MS,2100*MS,18),"reacquisition rejected");
        Vec2 prev=p.horizontal();
        p=f.update(new Vec2(.95,0),2120*MS);
        check(p.horizontal().distance(prev)<=.147001,"reacquisition snapped");
        check(!f.observe(new AnchoredPose.Pose(ZERO,1.10),ZERO,2010*MS,2200*MS,18),"out of order accepted");
        check(!f.observe(new AnchoredPose.Pose(ZERO,1.10),ZERO,2150*MS,5000*MS,18),"stale result accepted");
        check(!f.observe(new AnchoredPose.Pose(ZERO,1.10),ZERO,5050*MS,5100*MS,2),"weak result accepted");
        System.out.println("PASS visual reacquisition bounded; stale and weak estimates rejected");
        // Repeated manual placements modify only the companion coordinates.
        Vec2 raw=new Vec2(.95,0);
        var unchanged=f.at(raw);
        for(int i=0;i<120;i++){
            Vec2 chosen=new Vec2(.2*Math.sin(i),-1.3);
            check(world.placeFixed(chosen,raw,p0->true),"repeated placement failed");
            check(world.step(0,raw,null,true).position().equals(chosen),"wrong touch destination");
            near(f.at(raw).horizontal().distance(unchanged.horizontal()),0,1e-8);
        }
        System.out.println("PASS repeated touches do not reset camera pose");
        world.setMovementEnabled(true);
        boolean moved=false;
        for(int i=0;i<200;i++){
            var s=world.step(.05,new Vec2(0,2.1),null,true);
            moved|=s.moving();
        }
        check(moved,"free mode did not continue when vision unavailable");
        near(PetTuning.RADIUS,2,1e-8);near(PetTuning.DIAMETER,.48,1e-8);
        System.out.println("PASS free-mode catch-up remains available without vision");
        CameraRecovery r=new CameraRecovery();r.opened(1000*MS);
        check(!r.shouldRestart(2000*MS,-1),"early restart");
        check(!r.shouldRestart(5000*MS,4500*MS),"healthy camera restarted");
        check(r.shouldRestart(8100*MS,4500*MS)&&r.restarting(),"stalled camera not recovered");
        check(!r.shouldRestart(9000*MS,4500*MS),"parallel restart");
        r.opened(8500*MS);
        check(r.shouldRestart(12100*MS,4500*MS),"second attempt missing");
        r.opened(12500*MS);
        check(!r.shouldRestart(16500*MS,4500*MS)&&r.exhausted(),"unbounded restart loop");
        check(!r.shouldRestart(17000*MS,16900*MS)&&!r.exhausted(),"healthy image didn't restore recovery budget");
        r.reset();check(!r.shouldRestart(100000*MS,-1),"watchdog continued after pause");
        System.out.println("PASS camera watchdog bounded retries, no restart on visual loss, stop on pause");
        System.out.println("Unified Lite fallback contracts: 7 passed");
    }
}
