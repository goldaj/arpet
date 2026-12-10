package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Render-side absolute local registration. Successive keyframe fits replace
 * the target, rather than accumulating fractional frame-to-frame corrections.
 * Fallback uses a continuous offset to the pedestrian pose, not a snap. */
final class AnchoredPose {
    record Pose(Vec2 horizontal,double height){}
    private long referenceId=-1;
    private Vec2 referenceWorld,visualWorld,rawAtMatch,fallbackOffset;
    private double referenceHeight,height;
    private long lastMatch=-1,lastUpdate=-1;
    private Pose displayed;
    private int inliers;
    private boolean registered,wasLocked;
    private static final long FRESH_NS=550_000_000L;
    void reset(){referenceId=-1;referenceWorld=visualWorld=rawAtMatch=fallbackOffset=null;referenceHeight=height=0;
        lastMatch=lastUpdate=-1;displayed=null;inliers=0;registered=wasLocked=false;}
    void lose(){
        referenceId=-1;referenceWorld=null;registered=false;inliers=0;lastMatch=-1;
        // The next raw sample is the fallback origin. Never apply old unobserved steps.
        if(displayed!=null)wasLocked=true;
    }
    void recalibrate(double metres){
        lose();height=metres;
        if(displayed!=null)displayed=new Pose(displayed.horizontal(),metres);
    }
    boolean accept(AnchorTrack.Observation observation,GroundFlow.Frame frame,Vec2 fallback,double fallbackHeight,long now){
        if(observation==null)return false;
        if(observation.seed()){
            referenceId=observation.referenceId();
            // The new reference belongs to this image. If registration was lost,
            // preserve the current continuous fallback frame rather than raw coordinates.
            referenceWorld=displayed==null?fallback:
                (fallbackOffset!=null?frame.steps().plus(fallbackOffset):displayed.horizontal());
            referenceHeight=height>0?height:fallbackHeight;
            if(referenceHeight<=0)referenceHeight=frame.heightMetres();
            return true;
        }
        LocalGroundAnchor.Fit fit=observation.fit();
        if(referenceId!=observation.referenceId()||fit==null||referenceWorld==null)return false;
        double scale=referenceHeight/frame.heightMetres();
        Vec2 target=referenceWorld.plus(fit.translation().times(scale));
        double targetHeight=referenceHeight*fit.heightRatio();
        if(targetHeight<.45||targetHeight>2.25)return false;
        visualWorld=target;rawAtMatch=frame.steps();height=targetHeight;
        lastMatch=now;registered=true;inliers=fit.inliers();
        return true;
    }
    void transferReference(long id){
        if(id<0||visualWorld==null)return;
        referenceId=id;referenceWorld=visualWorld;referenceHeight=height;
    }
    Vec2 observationWorld(Vec2 fallback){return visualWorld==null?fallback:visualWorld;}
    Pose pose(Vec2 raw,Vec2 fallback,double fallbackHeight,long now){
        boolean fresh=locked(now);
        if(!fresh&&wasLocked&&displayed!=null){
            fallbackOffset=displayed.horizontal().minus(raw);
        }
        wasLocked=fresh;
        Vec2 target=fresh?visualWorld:(fallbackOffset==null?fallback:raw.plus(fallbackOffset));
        double targetHeight=height>0?height:fallbackHeight;
        if(displayed==null){displayed=new Pose(target,targetHeight);lastUpdate=now;return displayed;}
        double dt=lastUpdate<0?0:Math.max(0,Math.min(.10,(now-lastUpdate)/1e9));lastUpdate=now;
        if(fresh){
            // Short visual lag, no permanent attenuation. Limit big corrections
            // while allowing centimetre motion to settle in tens of milliseconds.
            double blend=1-Math.exp(-dt*30);
            Vec2 delta=target.minus(displayed.horizontal());
            double amount=Math.min(delta.length()*blend,2.4*dt);
            Vec2 p=delta.length()>1e-8?displayed.horizontal().plus(delta.times(amount/delta.length())):target;
            double h=displayed.height()+(targetHeight-displayed.height())*blend;
            displayed=new Pose(p,h);
        }else displayed=new Pose(target,targetHeight);
        return displayed;
    }
    boolean locked(long now){return registered&&lastMatch>=0&&now>=lastMatch&&now-lastMatch<=FRESH_NS;}
    int inliers(){return inliers;}
    boolean seeded(){return referenceId>=0;}
}
