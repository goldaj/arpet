package fr.arpet.app.lite;

import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.Vec2;
import java.util.Collections;
import java.util.Random;

/** Regression for a stationary seated owner with the companion locked and vision enabled. */
public final class StationaryTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0),SPAWN=new Vec2(0,-1.30);
    private static final int W=128,H=192;
    private static final double HEIGHT=1.10;
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.62,.82,90);
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static void near(double a,double b,double e){check(Math.abs(a-b)<=e,"Expected "+b+", got "+a);}
    private static GroundFlow.Frame f(byte[] image,long time,Vec2 steps){
        float[] v=new float[16];LiteGeometry.view(new float[]{1,0,0,0,1,0,0,0,1},0,ZERO,HEIGHT,v);
        return new GroundFlow.Frame(W,H,image,v,CROP,HEIGHT,time,steps);
    }
    private static GroundFlow.Result measured(double x,double z){
        return new GroundFlow.Result(new Vec2(x,z),18,15,.02,Collections.emptyList());
    }
    private static byte[] image(int seed){byte[] a=new byte[W*H];new Random(seed).nextBytes(a);return a;}
    public static void main(String[] args){
        MotionEvidence evidence=new MotionEvidence();
        for(int i=0;i<100;i++)evidence.observe(i*20*MS,9.81+.025*Math.sin(i));
        check(evidence.at(1900*MS)==MotionEvidence.State.QUIET,"rest not recognized");
        check(evidence.at(3000*MS)==MotionEvidence.State.UNKNOWN,"stale sensor accepted");
        HardwareStepGate steps=new HardwareStepGate();
        for(int i=0;i<5;i++)check(!steps.accept((1000+i*500)*MS,MotionEvidence.State.QUIET),"quiet false step accepted");
        System.out.println("PASS seated motion evidence rejects phantom hardware steps");

        for(int i=100;i<160;i++)evidence.observe(i*20*MS,9.81+1.4*Math.sin(i*.65));
        check(evidence.at(3100*MS)==MotionEvidence.State.MOVING,"walking not recognized");
        check(!steps.accept(3200*MS,MotionEvidence.State.MOVING),"isolated first step credited");
        check(steps.accept(3700*MS,MotionEvidence.State.MOVING),"confirmed cadence rejected");
        check(!steps.accept(3800*MS,MotionEvidence.State.MOVING),"duplicate fast pulse");
        check(!steps.accept(5500*MS,MotionEvidence.State.UNKNOWN),"isolated step after pause credited");
        check(steps.accept(6000*MS,MotionEvidence.State.UNKNOWN),"hardware fallback cadence");
        System.out.println("PASS walking confirmation and no isolated stride jump");

        StepOdometer o=new StepOdometer();
        check(o.accept(1000*MS,1000*MS,new Vec2(1,0)),"step 1");
        Vec2 earlier=o.position(1110*MS);near(earlier.x(),.35,1e-8);
        check(o.accept(1500*MS,1500*MS,new Vec2(0,-1)),"step 2");
        near(o.position(1110*MS).x(),.35,1e-8);near(o.position(1110*MS).z(),0,1e-8);
        near(o.position(900*MS).length(),0,1e-8);
        near(o.position(1720*MS).distance(new Vec2(.70,-.70)),0,1e-8);
        System.out.println("PASS historical camera-frame position does not borrow future steps");

        byte[] floor=image(22),brighter=floor.clone();
        for(int i=0;i<brighter.length;i++)brighter[i]=(byte)Math.min(255,(floor[i]&255)+5);
        var a=f(floor,1000*MS,ZERO);var b=f(brighter,1160*MS,ZERO);
        check(VisualMotionGate.sameImage(a,b),"minor exposure change treated as motion");
        VisualOdometry visual=new VisualOdometry();
        Vec2 pos=visual.owner(ZERO,1000*MS);
        for(int i=0;i<300;i++){
            long now=(1000+(i+1)*160)*MS;
            var old=f(floor,now-160*MS,ZERO);var next=f(brighter,now,ZERO);
            visual.accept(old,next,measured(.045,.018),true);
            pos=visual.owner(ZERO,now);
            near(pos.length(),0,1e-8);check(visual.stillGuard(),"stationary guard not active");
        }
        System.out.println("PASS identical stationary scene does not accumulate optical drift");

        visual.reset();visual.owner(ZERO,1000*MS);
        for(int i=0;i<100;i++){
            long t=(1000+i*160)*MS;
            visual.accept(f(image(i),t,ZERO),f(image(i+1),t+160*MS,ZERO),
                measured((i%2==0?1:-1)*.025,.012),true);
            near(visual.owner(ZERO,t+160*MS).length(),0,1e-8);
        }
        System.out.println("PASS small apparent translations at rest do not move pose");
        visual.reset();visual.owner(ZERO,1000*MS);
        var prior=f(image(1),1000*MS,ZERO);
        for(int i=1;i<=3;i++){
            var next=f(image(i+1),(1000+i*160)*MS,ZERO);
            visual.accept(prior,next,measured(.09,0),true);prior=next;
            pos=visual.owner(ZERO,next.time());
            if(i<3)near(pos.length(),0,1e-8);
        }
        check(pos.x()>0&&pos.x()<=.06+.00001,"coherent visual-only translation not applied or too fast");
        check(!visual.stillGuard(),"coherent movement still suppressed");
        System.out.println("PASS coherent visual-only motion still corrects pose without step evidence");

        visual.reset();visual.owner(ZERO,1000*MS);
        for(int i=0;i<20;i++)visual.correct(new Vec2(.65,0),ZERO);
        pos=visual.owner(ZERO,1100*MS);
        check(pos.length()<=.050001,"visual correction rate exceeded");
        for(int i=1;i<=100;i++)pos=visual.owner(ZERO,(1100+i*20)*MS);
        check(pos.length()<=.350001,"unbounded pending correction");
        visual.correct(new Vec2(.65,0),ZERO);Vec2 stopped=pos;visual.lose();
        near(visual.owner(ZERO,4000*MS).distance(stopped),0,1e-8);
        System.out.println("PASS bounded pending correction and no late movement after disabling vision");

        visual.reset();
        var world=new LiteWorld(new Random(5));
        world.step(0,ZERO,SPAWN,true);world.setMovementEnabled(false);
        for(int i=0;i<300;i++){
            long t=(5000+i*160)*MS;
            visual.accept(f(floor,t,ZERO),f(brighter,t+160*MS,ZERO),measured(.05,.01),true);
            Vec2 owner=visual.owner(ZERO,t+160*MS);
            var snapshot=world.step(.1,owner,null,true);
            near(owner.length(),0,1e-8);check(snapshot.position().equals(SPAWN)&&!snapshot.moving(),"locked anchor moved");
            near(PetPose.from(snapshot).elevation(),0,1e-8);
        }
        world.setMovementEnabled(true);
        var s=world.step(.1,new Vec2(0,3),null,true);
        check(s.state()==PetController.State.CATCH_UP,"unlock no follow");
        System.out.println("PASS 30 simulated seconds in fixed mode at 1.10 m height and 0.70 m stride");
        System.out.println("Lite V4.1 stationary contracts: 8 passed");
    }
}
