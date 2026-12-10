package fr.arpet.app.lite;

/** Foreground-only watchdog. One bounded restart at a time; no restart on taps
 * or visual tracking loss. The clock comes from actual camera image delivery. */
final class CameraRecovery {
    static final long STALL_NS=3_500_000_000L;
    private long started=-1,lastObserved=-1;
    private int attempts;
    private boolean restarting;
    void reset(){started=lastObserved=-1;attempts=0;restarting=false;}
    void opened(long now){started=now;restarting=false;}
    boolean shouldRestart(long now,long lastImage){
        if(restarting||started<0)return false;
        if(lastImage>=started&&lastImage>lastObserved){lastObserved=lastImage;attempts=0;}
        long baseline=Math.max(started,lastObserved);
        if(attempts>=2||now-baseline<STALL_NS)return false;
        attempts++;restarting=true;return true;
    }
    void manual(){attempts=0;restarting=true;}
    void failed(long now){restarting=false;started=now;}
    boolean restarting(){return restarting;}
    boolean exhausted(){return attempts>=2;}
}
