package fr.arpet.app.lite;

import java.util.Arrays;
import java.util.Locale;

/** Local, bounded timings only. No raw image, position or device identifiers. */
final class TrackingStats {
    private static final class Window {
        final long[] values=new long[64], work=new long[64];
        int n, index;
        void add(long ns){
            values[index++%values.length]=Math.max(0,ns);
            n=Math.min(n+1,values.length);
            if(index==values.length)index=0;
        }
        double ms(double quantile){
            if(n==0)return 0;
            System.arraycopy(values,0,work,0,n);
            Arrays.sort(work,0,n);
            return work[(int)Math.ceil(n*quantile)-1]*1e-6;
        }
    }
    private final Window image=new Window(),analysis=new Window(),read=new Window(),draw=new Window(),age=new Window();
    private long last=-1, missingSince=-1, maxGap;
    private int misses, accepted;
    private double readCost,hiddenSeconds;
    void proximity(boolean hidden,double dt){if(hidden)hiddenSeconds+=dt;}
    void image(long received,long capture){
        if(last>0&&received>last)image.add(received-last);
        last=received;
        if(capture>0)age.add(received-capture);
    }
    private double renderCost;
    void render(long duration){draw.add(duration);renderCost+=.06*(duration-renderCost);}
    boolean strained(){return renderCost>26_000_000L||readCost>8_500_000L;}
    void read(long duration){read.add(duration);readCost=.75*readCost+.25*duration;}
    void tracking(long now,boolean enabled,boolean fresh){
        if(!enabled||fresh){missingSince=-1;return;}
        if(missingSince<0)missingSince=now;
        maxGap=Math.max(maxGap,now-missingSince);
    }
    void observation(long capture,long now,boolean solved){
        analysis.add(now-capture);
        if(solved)accepted++;else misses++;
    }
    long interval(){
        // Let the single worker provide back-pressure. Increase the interval
        // only if readback itself repeatedly steals the render budget.
        return readCost>12_000_000?135_000_000L:readCost>6_000_000?105_000_000L:75_000_000L;
    }
    double[] percentilesMs(){
        return new double[]{image.ms(.5),image.ms(.95),age.ms(.5),age.ms(.95),read.ms(.5),read.ms(.95),
            analysis.ms(.5),analysis.ms(.95),draw.ms(.5),draw.ms(.95)};
    }
    int accepted(){return accepted;}
    int misses(){return misses;}
    long maxGapNs(){return maxGap;}
    double hiddenSeconds(){return hiddenSeconds;}
    String report(){
        return String.format(Locale.FRANCE,
            "ms méd./p95 · image %.0f/%.0f · âge %.0f/%.0f\nlecture %.0f/%.0f · pose %.0f/%.0f · GL %.0f/%.0f\n%d poses · %d ratées · perte max %.1f s\nRetrait pour chevauchement %.2f s",
            image.ms(.5),image.ms(.95),age.ms(.5),age.ms(.95),read.ms(.5),read.ms(.95),
            analysis.ms(.5),analysis.ms(.95),draw.ms(.5),draw.ms(.95),accepted,misses,maxGap*1e-9,hiddenSeconds);
    }
}
