package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Vision is an optional observation, not a visibility gate.
 * The current pedestrian pose plus a continuous world offset is always usable
 * when sensor orientation is available. Loss never changes the world origin. */
final class LivePoseFusion {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final long FRESH_NS=1_200_000_000L;
    record Pose(Vec2 horizontal,double height){}
    private Vec2 offset=ZERO,targetOffset=ZERO;
    private double height=1.25,targetHeight=1.25;
    private long lastUpdate=-1,lastObservation=-1,lastCapture=-1;
    private int inliers;
    void reset(double h){
        offset=targetOffset=ZERO;height=targetHeight=h;
        lastUpdate=lastObservation=lastCapture=-1;inliers=0;
    }
    void loseVision(){targetOffset=offset;targetHeight=height;lastObservation=-1;inliers=0;}
    void calibrate(double h){loseVision();height=targetHeight=h;}
    boolean observe(AnchoredPose.Pose visual,Vec2 rawAtCapture,long capture,long now,int points){
        if(visual==null||rawAtCapture==null||capture<=lastCapture||capture>now||
            now-capture>1_500_000_000L||points<8)return false;
        Vec2 desired=visual.horizontal().minus(rawAtCapture);
        if(!Double.isFinite(desired.x())||!Double.isFinite(desired.z())||
            !Double.isFinite(visual.height())||visual.height()<.40||visual.height()>2.40)return false;
        targetOffset=desired;targetHeight=visual.height();
        lastCapture=capture;lastObservation=now;inliers=points;return true;
    }
    Pose update(Vec2 raw,long now){
        double dt=lastUpdate<0?0:Math.max(0,Math.min(.10,(now-lastUpdate)/1e9));lastUpdate=now;
        if(!fresh(now)){targetOffset=offset;targetHeight=height;}
        Vec2 d=targetOffset.minus(offset);
        double n=d.length(),a=Math.min(n*(1-Math.exp(-dt*12)),1.6*dt);
        if(n>1e-8)offset=offset.plus(d.times(a/n));
        double h=targetHeight-height;
        height+=Math.copySign(Math.min(Math.abs(h)*(1-Math.exp(-dt*12)),.80*dt),h);
        return at(raw);
    }
    Pose at(Vec2 raw){return new Pose(raw.plus(offset),height);}
    boolean fresh(long now){return lastObservation>=0&&now>=lastObservation&&now-lastObservation<=FRESH_NS;}
    int inliers(){return inliers;}
}
