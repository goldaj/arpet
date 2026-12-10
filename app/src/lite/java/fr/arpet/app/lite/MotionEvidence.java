package fr.arpet.app.lite;

import java.util.ArrayDeque;

/** Short accelerometer history. Quiet evidence is not a proof of zero translation.
 * No accelerometer integration into position; this is solely a false-motion guard.
 */
final class MotionEvidence {
    enum State { QUIET, MOVING, UNKNOWN }
    private record Reading(long time,double deviation){}
    private final ArrayDeque<Reading> readings=new ArrayDeque<>();
    private long last=-1;
    private double baseline=9.81;
    synchronized void reset(){readings.clear();last=-1;baseline=9.81;}
    synchronized void observe(long time,double magnitude){
        if(time<0||!Double.isFinite(magnitude)||magnitude<0||magnitude>35||time<=last)return;
        if(last<0||time-last>1_000_000_000L){
            readings.clear();baseline=magnitude;last=time;
            readings.add(new Reading(time,0));return;
        }
        double dt=(time-last)*1e-9;last=time;
        double deviation=Math.abs(magnitude-baseline);
        baseline+=(magnitude-baseline)*(1-Math.exp(-dt/.85));
        readings.addLast(new Reading(time,deviation));
        while(!readings.isEmpty()&&(time-readings.peekFirst().time()>3_200_000_000L||readings.size()>350))
            readings.removeFirst();
    }
    synchronized State at(long time){
        int count=0,large=0;long earliest=Long.MAX_VALUE,latest=-1;double peak=0,sum=0;
        for(Reading r:readings){
            if(r.time()<time-650_000_000L||r.time()>time+60_000_000L)continue;
            count++;earliest=Math.min(earliest,r.time());latest=Math.max(latest,r.time());
            peak=Math.max(peak,r.deviation());sum+=r.deviation()*r.deviation();
            if(r.deviation()>.35)large++;
        }
        if(count<8||latest-earliest<350_000_000L||time-latest>170_000_000L)return State.UNKNOWN;
        if(large>=2||peak>.65)return State.MOVING;
        if(peak<=.35&&Math.sqrt(sum/count)<=.17)return State.QUIET;
        return State.UNKNOWN;
    }
}
