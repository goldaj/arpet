package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

/** Synthetic sensor and reception clocks. No camera, device data or Android SDK. */
public final class HardwareLatencyTest {
    private static final long MS=1_000_000L;
    private static final Vec2 NORTH=new Vec2(0,-1), EAST=new Vec2(1,0);
    private final StepOdometer odometer=new StepOdometer();
    private final List<StepConfirmation.Decision> decisions=new ArrayList<>();
    private final StepConfirmation steps;
    private long nextSample;
    HardwareLatencyTest(){this(t->NORTH);}
    HardwareLatencyTest(LongFunction<Vec2> heading){
        steps=new StepConfirmation(odometer,heading,decisions::add);
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private void samples(long until,long lastPeak,boolean hardware){
        for(;nextSample+16<=until;nextSample+=20){
            double magnitude=9.81+.03*Math.sin(nextSample*.13);
            if(nextSample>0&&nextSample<=lastPeak&&nextSample%500==0)magnitude+=1.8;
            steps.acceleration(nextSample*MS,(nextSample+16)*MS,magnitude,hardware);
        }
    }
    private void hardware(long sensor,long now){steps.hardware(sensor*MS,now*MS);}
    private void expect(int count,int notices){
        check(odometer.steps()==count,"unexpected step count "+odometer.steps());
        check(decisions.size()==notices,"a notice was lost or counted twice");
        long previous=-1;
        for(var d:decisions)if(d.accepted()){
            long age=d.resolved()-d.effective();
            check(age>=0&&age<=StepOdometer.MAX_DELAY_NS,"stale step applied");
            check(previous<0||d.effective()-previous>=StepOdometer.MIN_STEP_NS,"duplicate pulse");
            previous=d.effective();
        }
    }

    public static void main(String[] args){
        HardwareLatencyTest walk=new HardwareLatencyTest();
        for(int i=1;i<=5;i++){
            long time=i*500L;
            walk.samples(time+750,2500,true);
            walk.hardware(time,time+750);
        }
        walk.samples(6000,2500,true);
        walk.expect(2,5);
        for(var d:walk.decisions)if(d.accepted()){
            check(d.trigger().equals("live_pulse"),"late event used as motion");
            check(d.effective()>d.sensor()&&d.resolved()-d.effective()==16*MS,"wrong pulse clock");
        }
        check(walk.odometer.position(2016*MS).length()==0,"step appeared before live confirmation");
        check(walk.odometer.position(2750*MS).equals(walk.odometer.position(8000*MS)),"post-stop motion");
        System.out.println("PASS delayed walk uses recent pulses only and stops despite late reports");

        HardwareLatencyTest batch=new HardwareLatencyTest();
        batch.samples(2100,2000,true);
        batch.hardware(1000,2100);batch.hardware(1500,2100);batch.hardware(2000,2100);
        batch.samples(5000,2000,true);
        batch.expect(1,3);
        check(batch.decisions.get(2).reason().equals("duplicate"),"duplicate not identified in journal");
        check(batch.odometer.position(2099*MS).length()==0,"batch changed past frames");
        check(Math.abs(batch.odometer.position(2400*MS).length()-.70)<1e-8,"batch doubled displacement");
        System.out.println("PASS delayed batch and timely notification cannot reuse a pulse");

        HardwareLatencyTest rest=new HardwareLatencyTest();
        for(int i=1;i<=20;i++){
            rest.samples(i*500+700,0,true);
            rest.hardware(i*500,i*500+700);
        }
        rest.samples(20000,20000,true); // continuous manipulation without hardware evidence
        rest.expect(0,20);
        System.out.println("PASS no drift from quiet hardware reports or accelerometer motion alone");

        HardwareLatencyTest stopped=new HardwareLatencyTest();
        stopped.samples(1760,1000,true);
        stopped.hardware(500,1760);stopped.hardware(1000,1760);
        stopped.samples(2400,2000,true); // isolated bump after a quiet interval
        stopped.expect(0,2);
        System.out.println("PASS a bump after coming to rest cannot revive an old walk");

        HardwareLatencyTest restart=new HardwareLatencyTest();
        restart.samples(1760,2000,true);
        restart.hardware(500,1760);restart.hardware(1000,1760);
        restart.steps.reset(1770*MS);
        restart.samples(2800,3000,true);
        restart.hardware(1500,2800);
        restart.samples(4000,4000,true);
        restart.expect(0,3);
        check(restart.decisions.stream().anyMatch(d->d.reason().equals("interrupted")),"pending report survived pause");
        System.out.println("PASS stale delivery and pending evidence cannot cross a pause");

        HardwareLatencyTest turn=new HardwareLatencyTest(t->t<1500*MS?NORTH:EAST);
        turn.samples(1760,2000,true);
        turn.hardware(500,1760);turn.hardware(1000,1760);
        turn.samples(2500,2000,true);
        turn.expect(0,2);
        check(turn.decisions.get(1).reason().equals("turn"),"old cadence assigned to a new heading");
        System.out.println("PASS delayed hardware cannot drive a stride across a large pivot");

        HardwareLatencyTest direct=new HardwareLatencyTest();
        direct.hardware(500,520);direct.hardware(1000,1020);
        direct.hardware(1000,1025);direct.hardware(1000,4000);
        direct.expect(1,4);
        check(direct.decisions.get(3).reason().equals("stale"),"stale hardware reason lost");
        HardwareLatencyTest fallback=new HardwareLatencyTest();
        fallback.samples(5000,1500,false);
        fallback.expect(2,2);
        check(fallback.odometer.position(1016*MS).length()==0,"first peak replayed");
        System.out.println("PASS timely detector and accelerometer-only fallback still work independently");
    }
}
