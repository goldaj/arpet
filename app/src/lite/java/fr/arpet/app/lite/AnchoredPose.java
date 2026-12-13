package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.function.Predicate;

/** Associate a metric pose with each retained image. LivePoseFusion owns presentation and expiry. */
final class AnchoredPose {
    record Pose(Vec2 horizontal,double height){}
    private final Map<Long,Pose> references=new LinkedHashMap<>();
    private Pose solved;
    void reset(){references.clear();solved=null;}
    boolean accept(AnchorTrack.Observation observation,GroundFlow.Frame frame,Vec2 fallback,double fallbackHeight,long now){
        return accept(observation,frame,fallback,fallbackHeight,now,pose->true);
    }
    boolean accept(AnchorTrack.Observation observation,GroundFlow.Frame frame,Vec2 fallback,
                   double fallbackHeight,long now,Predicate<Pose> validate){
        return accept(observation,frame,fallback,fallbackHeight,now,0,validate);
    }
    boolean accept(AnchorTrack.Observation observation,GroundFlow.Frame frame,Vec2 fallback,
                   double fallbackHeight,long now,double surface,Predicate<Pose> validate){
        if(observation==null||now<frame.time())return false;
        if(observation.seed()){
            if(!references.isEmpty())return false; // never invent a second origin
            Pose seed=new Pose(fallback,fallbackHeight);
            if(fallback==null||!Double.isFinite(seed.height())||seed.height()<.40||seed.height()>2.40)return false;
            references.put(observation.referenceId(),seed);
            solved=seed;
            return true;
        }
        LocalGroundAnchor.Fit fit=observation.fit();
        Pose reference=references.get(observation.referenceId());
        if(fit==null||reference==null)return false;
        double clearance=reference.height()-surface;
        if(!(clearance>0)||surface<0)return false;
        double scale=clearance/frame.heightMetres();
        Vec2 target=reference.horizontal().plus(fit.translation().times(scale));
        double targetHeight=surface+clearance*fit.heightRatio();
        if(!Double.isFinite(targetHeight)||targetHeight<.40||targetHeight>2.40)return false;
        Pose candidate=new Pose(target,targetHeight);
        if(!validate.test(candidate))return false;
        solved=candidate;
        return true;
    }
    void addReference(long id,Pose pose){if(id>=0&&pose!=null)references.put(id,pose);}
    void retainReferences(List<Long> ids){references.keySet().retainAll(ids);}
    Pose observationPose(){return solved;}
}
