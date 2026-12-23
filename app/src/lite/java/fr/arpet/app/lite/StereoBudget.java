package fr.arpet.app.lite;

/** Adjust correspondence density to measured work. This never changes the
 * key lifetime, the camera solver, the verification rules or the render loop. */
final class StereoBudget {
    private static final long MS=1_000_000L;
    private static final long MAX_INTERVAL=920*MS;
    private int stride,light;
    void reset(){stride=light=0;}

    /** A slow dispatch must not add another full throttle window. Keep
     * the short, normal wait relative to actual work, with a hard cap
     * relative to the exposure. The caller still rejects stale inputs. */
    static long nextMeasurement(long capture,long started,long average,boolean strained){
        // A healthy tracker already supplies a solved pose about every
        // 100 ms. Honour a five-times work interval, but do not discard
        // every other exposure solely because the preceding one was quick.
        long interval=Math.max((strained?230:86)*MS,Math.min(MAX_INTERVAL,average*5));
        return Math.min(capture+MAX_INTERVAL,started+interval);
    }

    /** The first pair has no third view to confirm depth. Calibrate on a
     * subset to avoid paying full matching cost before any timing is known. */
    int choose(boolean strained,long elapsed,long inference,boolean warming,boolean firstPair){
        if(stride==0&&warming)return 8;
        return Math.max(firstPair?4:1,choose(strained,elapsed,inference));
    }

    int choose(boolean strained,long elapsed,long inference){
        if(elapsed>390*MS||stride==0&&inference>280*MS)return 8;
        if(elapsed>250*MS||stride==0&&inference>180*MS)return Math.max(4,stride);
        return Math.max(strained?2:1,stride);
    }

    void observe(int used,long cost,boolean strained){
        if(used==0||cost<=0)return;
        long target=(strained?44:70)*MS;
        if(cost>target*5/4){
            // A cold CPU can be an order of magnitude slower than steady state.
            int next=used;
            while(next<8&&cost>target){next*=2;cost/=2;}
            stride=next;light=0;
        }else if(cost<target/2){
            if(stride==0)stride=used;
            if(++light>=2){stride=Math.max(1,stride/2);light=0;}
        }else{
            light=0;
            if(stride==0)stride=used;
        }
    }
}
