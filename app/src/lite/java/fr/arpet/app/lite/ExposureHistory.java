package fr.arpet.app.lite;

/** Link Camera2 metadata to the acquired texture in the producer clock.
 * Centered crop, so the middle row starts at half the rolling shutter skew.
 * A late capture result can use the preceding exposure, never a future one. */
final class ExposureHistory {
    private static final long MS=1_000_000L;
    private static final int CAPACITY=16;
    record Sample(long start,long midpointOffset){}
    private final Sample[] history=new Sample[CAPACITY];
    private int index;
    synchronized void clear(){java.util.Arrays.fill(history,null);index=0;}
    synchronized void add(Long stamp,Long exposure,Long skew){
        if(stamp==null||stamp<=0||exposure==null||exposure<=0||exposure>150*MS)return;
        long readout=skew!=null&&skew>=0&&skew<=100*MS?skew:0;
        history[index]=new Sample(stamp,(exposure+readout)/2);
        index=(index+1)%CAPACITY;
    }
    synchronized Sample lookup(long stamp){
        Sample best=null;
        for(var sample:history){
            if(sample==null||sample.start()>stamp||stamp-sample.start()>140*MS)continue;
            if(sample.start()==stamp)return sample;
            if(best==null||best.start()<sample.start())best=sample;
        }
        return best;
    }
}
