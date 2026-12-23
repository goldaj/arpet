package fr.arpet.app.lite;

/** Confirm a walking sequence before crediting a hardware step.
 * An isolated event is deliberately not replayed as a sudden full-stride jump.
 * Trade-off: the first step of a bout may be missed; visual odometry can help.
 */
final class HardwareStepGate {
    private long previous=-1;
    void reset(){previous=-1;}
    boolean accept(long time,MotionEvidence.State evidence){
        if(time<0||(previous>=0&&time<=previous))return false;
        if(evidence==MotionEvidence.State.QUIET){reset();return false;}
        long gap=previous<0?Long.MAX_VALUE:time-previous;
        if(gap<StepOdometer.MIN_STEP_NS)return false;
        previous=time;
        return gap<=1_250_000_000L;
    }
}
