package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Worker-side local keyframe tracker. The current frame is registered against
 * a retained floor reference, not integrated from adjacent frames.
 * A new reference is requested only after a successfully matched displacement;
 * failed matches never silently replace the reference. */
final class AnchorTrack {
    record Observation(long referenceId,boolean seed,LocalGroundAnchor.Fit fit,boolean renew){}
    private LocalGroundAnchor.Reference reference;
    private long referenceId;
    private long lastSuccess=-1;
    private Vec2 lastTranslation=new Vec2(0,0);
    private double lastScale=1;
    Observation observe(GroundFlow.Frame frame){
        if(reference==null){
            LocalGroundAnchor.Reference candidate=LocalGroundAnchor.reference(frame);
            if(candidate.features().size()<8)return null;
            reference=candidate;referenceId++;lastTranslation=new Vec2(0,0);lastScale=1;lastSuccess=frame.time();
            return new Observation(referenceId,true,null,false);
        }
        // Predict from the last successful registration, not just from step events.
        LocalGroundAnchor.Fit fit=LocalGroundAnchor.estimate(reference,frame,lastTranslation,lastScale);
        if(fit==null){
            // Keep the old image through a brief occlusion/turn. After a longer loss,
            // acquire a new reference in the fallback world rather than invent a match.
            if(lastSuccess>=0&&frame.time()-lastSuccess>2_000_000_000L){reference=null;return observe(frame);}
            return new Observation(referenceId,false,null,false);
        }
        lastSuccess=frame.time();
        lastTranslation=fit.translation();lastScale=fit.heightRatio();
        boolean renew=fit.translation().length()>.25||Math.abs(fit.heightRatio()-1)>.14
            ||GroundFlow.dotAxis(reference.frame().view(),frame.view(),0)<.96
            ||GroundFlow.dotAxis(reference.frame().view(),frame.view(),2)<.96;
        return new Observation(referenceId,false,fit,renew);
    }
    /** Transfer the exact last registered frame, so no displacement is lost
     * between a successful match and the following reference. */
    long renew(GroundFlow.Frame frame){
        LocalGroundAnchor.Reference candidate=LocalGroundAnchor.reference(frame);
        if(candidate.features().size()<8)return -1;
        reference=candidate;lastTranslation=new Vec2(0,0);lastScale=1;lastSuccess=frame.time();
        return ++referenceId;
    }
}
