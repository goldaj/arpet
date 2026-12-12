package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.function.Consumer;
import java.util.function.LongFunction;

/** Reconcile the live acceleration stream with batched step notifications.
 * A delayed hardware event can corroborate an ongoing walk. Only a recent
 * acceleration pulse can move the camera in that case, never the old event. */
final class StepConfirmation {
    private static final long MS=1_000_000L;
    private static final long MAX_EVIDENCE=1500*MS, MAX_WAIT=600*MS, MAX_PULSE_AGE=160*MS;
    private record Notice(long sensor,long received,MotionEvidence.State motion){}
    record Decision(long sensor,long received,long effective,long resolved,MotionEvidence.State motion,
                    Vec2 heading,String trigger,String reason){
        boolean accepted(){return "ok".equals(reason);}
    }

    private final StepOdometer odometer;
    private final LongFunction<Vec2> headingAt;
    private final Consumer<Decision> output;
    private final StepPulseDetector detector=new StepPulseDetector();
    private final MotionEvidence motion=new MotionEvidence();
    private final HardwareStepGate cadence=new HardwareStepGate();
    private long epoch,lastPulse=-1;
    private Notice waiting;

    StepConfirmation(StepOdometer odometer,LongFunction<Vec2> headingAt,Consumer<Decision> output){
        this.odometer=odometer;this.headingAt=headingAt;this.output=output;
    }

    void reset(long now){
        discard(now,"interrupted");
        epoch=now;lastPulse=-1;
        detector.reset();motion.reset();cadence.reset();
    }

    void acceleration(long sensor,long now,double magnitude,boolean hardware){
        if(sensor<epoch||sensor>now)return;
        motion.observe(sensor,magnitude);
        expire(now);
        if(waiting!=null&&motion.at(sensor)==MotionEvidence.State.QUIET)discard(now,"quiet");
        long[] peaks=detector.accept(sensor,magnitude);
        if(peaks.length==0)return;
        // A newly confirmed pair includes its first peak. It is history.
        long current=peaks[peaks.length-1];
        if(!hardware){
            apply(new Notice(current,now,motion.at(current)),current,now,"accelerometer");
        }else{
            lastPulse=current;
            match(now);
        }
    }

    void hardware(long sensor,long now){
        expire(now);
        Notice n=new Notice(sensor,now,motion.at(sensor));
        if(sensor<epoch||sensor>now){reject(n,now,"clock");return;}
        if(now-sensor>MAX_EVIDENCE){reject(n,now,"stale");return;}
        if(!cadence.accept(sensor,n.motion)){
            if(n.motion==MotionEvidence.State.QUIET)discard(now,"quiet");
            reject(n,now,"gate");return;
        }
        // A batch may replace unspent evidence, never queue up displacements.
        discard(now,"superseded");
        if(now-sensor<=StepOdometer.MAX_DELAY_NS){
            lastPulse=-1;
            apply(n,sensor,now,"hardware");
        }else if(motion.at(now)==MotionEvidence.State.QUIET)reject(n,now,"quiet");
        else if(n.motion==MotionEvidence.State.MOVING){
            waiting=n;
            match(now);
        }else reject(n,now,"no_acceleration");
    }

    private void expire(long now){
        if(waiting!=null&&(now-waiting.sensor>MAX_EVIDENCE||now-waiting.received>MAX_WAIT))
            discard(now,"no_live_pulse");
    }
    private void match(long now){
        if(waiting==null||lastPulse<waiting.sensor||lastPulse>now||now-lastPulse>MAX_PULSE_AGE||
                motion.at(lastPulse)!=MotionEvidence.State.MOVING)return;
        Notice n=waiting;
        long pulse=lastPulse;
        waiting=null;lastPulse=-1;
        apply(n,pulse,now,"live_pulse");
    }
    private void apply(Notice n,long effective,long now,String trigger){
        Vec2 heading=headingAt.apply(effective);
        Vec2 earlier=effective==n.sensor?heading:headingAt.apply(n.sensor);
        String reason;
        if(heading==null||earlier==null)reason="orientation";
        else if(effective!=n.sensor&&!consistent(earlier,heading))reason="turn";
        else reason=odometer.recordStep(effective,now,heading);
        output.accept(new Decision(n.sensor,n.received,effective,now,n.motion,heading,trigger,reason));
    }
    private static boolean consistent(Vec2 earlier,Vec2 current){
        // During a large pivot the phone's forward axis is an especially
        // unreliable estimate of the pedestrian's direction.
        return earlier.x()*current.x()+earlier.z()*current.z()>=Math.sqrt(.5);
    }
    private void discard(long now,String reason){
        if(waiting!=null){reject(waiting,now,reason);waiting=null;}
    }
    private void reject(Notice n,long now,String reason){
        output.accept(new Decision(n.sensor,n.received,-1,now,n.motion,null,"hardware",reason));
    }
}
