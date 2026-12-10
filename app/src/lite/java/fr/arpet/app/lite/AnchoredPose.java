package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/** A single local world; every retained camera reference has a known pose in it.
 * A matched image and its solved pose can be rendered together, without lag from
 * a later sensor sample. Raw steps are available only as an explicit degraded mode. */
final class AnchoredPose {
    record Pose(Vec2 horizontal,double height){}
    private final Map<Long,Pose> references=new LinkedHashMap<>();
    private Pose solved,displayed;
    private Vec2 fallbackOffset;
    private double height;
    private long lastMatch=-1,lastUpdate=-1;
    private int inliers;
    private boolean registered,wasLocked;
    private static final long FRESH_NS=550_000_000L;
    void reset(){references.clear();solved=displayed=null;fallbackOffset=null;height=0;
        lastMatch=lastUpdate=-1;inliers=0;registered=wasLocked=false;}
    /** A temporary loss invalidates the displayed match, not its world reference. */
    void invalidate(){registered=false;inliers=0;lastMatch=-1;if(displayed!=null)wasLocked=true;}
    void lose(){invalidate();}
    void recalibrate(double metres){
        reset();height=metres;
    }
    boolean accept(AnchorTrack.Observation observation,GroundFlow.Frame frame,Vec2 fallback,double fallbackHeight,long now){
        if(observation==null)return false;
        if(observation.seed()){
            if(!references.isEmpty())return false; // never invent a second origin
            Pose seed=new Pose(fallback,height>0?height:fallbackHeight);
            references.put(observation.referenceId(),seed);
            solved=seed;height=seed.height();lastMatch=now;registered=true;inliers=0;
            return true;
        }
        LocalGroundAnchor.Fit fit=observation.fit();
        Pose reference=references.get(observation.referenceId());
        if(fit==null||reference==null)return false;
        double scale=reference.height()/frame.heightMetres();
        Vec2 target=reference.horizontal().plus(fit.translation().times(scale));
        double targetHeight=reference.height()*fit.heightRatio();
        if(targetHeight<.40||targetHeight>2.40)return false;
        solved=new Pose(target,targetHeight);height=targetHeight;
        lastMatch=now;registered=true;inliers=fit.inliers();
        return true;
    }
    void addReference(long id,Pose pose){if(id>=0&&pose!=null)references.put(id,pose);}
    void transferReference(long id){addReference(id,solved);}
    void retainReferences(List<Long> ids){references.keySet().retainAll(ids);}
    Pose observationPose(){return solved;}
    Vec2 observationWorld(Vec2 fallback){return solved==null?fallback:solved.horizontal();}
    Pose pose(Vec2 raw,Vec2 fallback,double fallbackHeight,long now){
        boolean fresh=locked(now);
        if(!fresh&&wasLocked&&displayed!=null)fallbackOffset=displayed.horizontal().minus(raw);
        wasLocked=fresh;
        Vec2 target=fresh?solved.horizontal():(fallbackOffset==null?fallback:raw.plus(fallbackOffset));
        double targetHeight=fresh?solved.height():(height>0?height:fallbackHeight);
        if(displayed==null){displayed=new Pose(target,targetHeight);lastUpdate=now;return displayed;}
        double dt=lastUpdate<0?0:Math.max(0,Math.min(.10,(now-lastUpdate)/1e9));lastUpdate=now;
        if(fresh){
            double blend=1-Math.exp(-dt*30);
            Vec2 delta=target.minus(displayed.horizontal());
            double amount=Math.min(delta.length()*blend,2.4*dt);
            Vec2 p=delta.length()>1e-8?displayed.horizontal().plus(delta.times(amount/delta.length())):target;
            displayed=new Pose(p,displayed.height()+(targetHeight-displayed.height())*blend);
        }else displayed=new Pose(target,targetHeight);
        return displayed;
    }
    boolean locked(long now){return registered&&lastMatch>=0&&now>=lastMatch&&now-lastMatch<=FRESH_NS;}
    int inliers(){return inliers;}
    boolean seeded(){return !references.isEmpty();}
}
