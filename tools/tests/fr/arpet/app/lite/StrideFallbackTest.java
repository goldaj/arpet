package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Delayed direction changes while the last optical fix is expiring. */
public final class StrideFallbackTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0),EAST=new Vec2(1,0);
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    private static AnchoredPose.Pose fix(double x){return new AnchoredPose.Pose(new Vec2(x,0),1.25);}

    private static LivePoseFusion start(){
        var f=new LivePoseFusion();
        f.reset(1.25);
        f.updateImage(ZERO,900*MS,980*MS);
        check(f.observe(fix(0),ZERO,1000*MS,1120*MS,16),"origin");
        f.updateImage(ZERO,1470*MS,1550*MS);
        return f;
    }

    private static void interpolatedStride(){
        var f=start();
        var steps=new StepOdometer();
        check(steps.accept(1470*MS,1470*MS,EAST),"step rejected");
        int limited=0;
        double travel=0;
        Vec2 before=ZERO;
        for(int i=1;i<=25;i++){
            long frame=(1470+i*20)*MS;
            Vec2 raw=steps.position(frame);
            var pose=f.updateImage(raw,frame,frame+80*MS);
            double delta=pose.horizontal().distance(before);
            check(delta<=.010001,"accelerated between increments");
            travel+=delta;
            if(f.fallbackLimited())limited++;
            check(Math.abs(f.fallbackTravelM()-travel)<1e-8,"wrong cumulative length");
            check(pose.equals(f.updateImage(raw,frame,frame+90*MS)),"same texture moved");
            before=pose.horizontal();
        }
        check(limited>0&&travel>.15&&travel<=.250001,"unbounded or lost step");
        var p=f.updateImage(steps.position(1990*MS),1990*MS,2070*MS);
        check(p.horizontal().x()>before.x()&&p.horizontal().x()-before.x()<.012,"abrupt end of slow phase");
    }

    private static void delayedReturn(){
        var f=start();
        Vec2 step=EAST.times(.7);
        f.updateImage(step,1500*MS,1600*MS);
        var before=f.updateImage(step,1540*MS,1710*MS);
        check(f.fallbackLimited()&&before.horizontal().x()<=.035001,"capture time ignored");
        check(f.observe(fix(-.025),step,1500*MS,1720*MS,19),"optical return");
        check(f.updateImage(step,1540*MS,1730*MS).equals(before),"fix moved a repeated texture");
        for(int i=0;i<35;i++){
            long t=(1580+i*20)*MS;
            var p=f.updateImage(step,t,t+160*MS);
            check(p.horizontal().x()<=before.horizontal().x(),"step applied twice");
            check(!f.fallbackLimited()&&f.fallbackTravelM()==0,"stale fallback counters");
        }
        check(Math.abs(f.at(step).horizontal().x()+.025)<1e-5,"fix not applied");
    }

    private static void noVision(){
        var f=start();
        f.updateImage(EAST,1500*MS,1580*MS);
        f.loseVision();
        check(!f.fallbackLimited()&&f.fallbackTravelM()==0,"counters survived stream break");
        f.reset(1.25);
        f.update(ZERO,2500*MS);
        var untracked=f.update(EAST,2520*MS);
        check(Math.abs(untracked.horizontal().x()-.035)<1e-8&&!f.fallbackLimited(),"sensor-only stride reduced");
        var expired=start();
        expired.updateImage(ZERO,2550*MS,2630*MS);
        var resumed=expired.updateImage(EAST,2570*MS,2650*MS);
        check(Math.abs(resumed.horizontal().x()-.035)<1e-8&&!expired.fallbackLimited(),"prolonged loss still capped");
    }

    public static void main(String[] args){
        interpolatedStride();delayedReturn();noVision();
        System.out.println("Stride fallback checks: 3 passed");
    }
}
