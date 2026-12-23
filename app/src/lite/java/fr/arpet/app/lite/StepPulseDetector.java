package fr.arpet.app.lite;

/** Accelerometer-magnitude fallback. Hysteresis, gravity baseline and cadence confirmation.
 * Deliberately conservative; not a medical pedometer or a true translation sensor.
 */
final class StepPulseDetector {
    private static final long MIN=280_000_000L,MAX=1_250_000_000L;
    private static final double HIGH=.85,LOW=.10;
    private static final long[] NONE=new long[0];
    private long lastSample=-1,lastPeak=-1;
    private double baseline=9.81;
    private boolean armed=true,confirmed;
    void reset(){lastSample=-1;lastPeak=-1;baseline=9.81;armed=true;confirmed=false;}
    long[] accept(long timestamp,double magnitude){
        if(timestamp<0||!Double.isFinite(magnitude)||magnitude<0||magnitude>35)return NONE;
        if(lastSample>=0&&timestamp<=lastSample)return NONE;
        if(lastSample<0||timestamp-lastSample>2_000_000_000L){
            lastSample=timestamp;baseline=magnitude;lastPeak=-1;armed=true;confirmed=false;return NONE;
        }
        double dt=(timestamp-lastSample)*1e-9;lastSample=timestamp;
        baseline+=(magnitude-baseline)*(1-Math.exp(-dt/.7));
        double signal=magnitude-baseline;
        if(signal<=LOW)armed=true;
        if(lastPeak>=0&&timestamp-lastPeak>MAX){lastPeak=-1;confirmed=false;}
        if(!armed||signal<HIGH)return NONE;
        armed=false;
        if(lastPeak>=0&&timestamp-lastPeak<MIN)return NONE;
        long previous=lastPeak;lastPeak=timestamp;
        if(previous<0)return NONE; // a single jerk is not a walking sequence
        if(!confirmed){confirmed=true;return new long[]{previous,timestamp};}
        return new long[]{timestamp};
    }
}
