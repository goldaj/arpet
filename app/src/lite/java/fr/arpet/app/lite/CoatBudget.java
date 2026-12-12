package fr.arpet.app.lite;
import fr.arpet.app.render.FurQuality;

/** Measure actual delivery intervals, including driver stalls, rather than
 * mistaking submission time for GPU time. Two good windows are required for
 * promotion. A slow window falls back immediately with a long cooldown. */
final class CoatBudget {
    private static final long MS=1_000_000L;
    private FurQuality wanted=FurQuality.LOW;
    private boolean automatic=true;
    private long start,last,retry;
    private int frames,late,good;
    void reset(){start=last=retry=0;frames=late=good=0;wanted=FurQuality.LOW;}
    void automatic(boolean value){automatic=value;reset();}
    FurQuality observe(long now,boolean available){
        if(!automatic)return FurQuality.LOW;
        if(!available||last<=0||now<=last||now-last>700*MS){
            frames=late=good=0;start=last=now;
            return wanted;
        }
        long dt=now-last;last=now;
        if(dt>=48*MS)late++;
        frames++;
        long duration=now-start;
        if(duration>=2200*MS){
            double average=duration*1e-6/frames;
            double misses=(double)late/frames;
            if(average>=31||misses>=.17){
                if(wanted==FurQuality.MEDIUM)retry=now+18_000*MS;
                wanted=FurQuality.LOW;good=0;
            }else if(average<=23.5&&misses<.055&&now>=retry){
                if(++good>=2)wanted=FurQuality.MEDIUM;
            }else good=0;
            start=now;frames=late=0;
        }
        return wanted;
    }
}
