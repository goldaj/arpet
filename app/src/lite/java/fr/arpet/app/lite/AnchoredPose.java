package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Render-side absolute local registration. A retained reference has a fixed
 * world position and height. Successive fits replace the target rather than
 * accumulating errors. Raw pedestrian steps are used only outside valid registration. */
final class AnchoredPose {
    record Pose(Vec2 horizontal,double height){}
    private long referenceId=-1;
    private Vec2 referenceWorld;
    private double referenceHeight;
    private Vec2 visualWorld,rawAtMatch;
    private double height;
    private long lastMatch=-1,lastUpdate=-1;
    private Pose displayed;
    private int inliers;
    private boolean registered;
    private static final long FRESH_NS=550_000_000L;
    void reset(){referenceId=-1;referenceWorld=visualWorld=rawAtMatch=null;referenceHeight=height=0;
        lastMatch=lastUpdate=-1;displayed=null;inliers=0;registered=false;}
    void lose(){
        referenceId=-1;referenceWorld=null;registered=false;inliers=0;
        // Hold the displayed pose; a later fallback keeps its offset instead of jumping to raw steps.
        if(displayed!=null)visualWorld=displayed.horizontal();
        lastMatch=-1;
    }
    boolean accept(AnchorTrack.Observation observation,GroundFlow.Frame frame,Vec2 fallback,double fallbackHeight,long now){
        if(observation==null)return false;
        if(observation.seed()){
            referenceId=observation.referenceId();
            // The new reference belongs to this image, not to the subsequent render frame.
            referenceWorld=visualWorld==null?fallback:predict(frame.steps());
            referenceHeight=height>0?height:fallbackHeight;
            if(referenceHeight<=0)referenceHeight=frame.heightMetres();
            if(visualWorld==null){visualWorld=referenceWorld;rawAtMatch=frame.steps();height=referenceHeight;}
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
    private Vec2 predict(Vec2 raw){
        return visualWorld==null||rawAtMatch==null?raw:visualWorld.plus(raw.minus(rawAtMatch));
    }
    Pose pose(Vec2 raw,Vec2 fallback,double fallbackHeight,long now){
        boolean fresh=locked(now);
        // A matched visual pose is authoritative in the small local scene.
        // Do not blend in a fraction of each real displacement or future steps.
        Vec2 target=fresh?visualWorld:(visualWorld==null?fallback:predict(raw));
        double targetHeight=height>0?height:fallbackHeight;
        if(displayed==null){displayed=new Pose(target,targetHeight);lastUpdate=now;return displayed;}
        double dt=lastUpdate<0?0:Math.max(0,Math.min(.10,(now-lastUpdate)/1e9));lastUpdate=now;
        if(fresh){
            // Short visual lag only; no permanent attenuation. Limit big corrections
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
