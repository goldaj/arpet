package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Read-only reconstruction for one coordinate system. Old archives
 * include localized corners even on exposures without surface samples.
 * Only draw a corner if another view of it agrees. Never turn it into
 * a solid, a source of registration, a training label or a fresh date. */
final class RoomSurvey {
    private record Corner(V point,V eye,PlacePrint.Feature key){}
    private record Track(long visit,long epoch,int id){}
    private final HashMap<Track,RoomEdge> tracks=new HashMap<>();
    private final Set<Long> disputed=new HashSet<>();
    List<RoomEdge> edges(){return java.util.Collections.unmodifiableList(new ArrayList<>(tracks.values()));}
    final RoomDetail detail=new RoomDetail();
    private final Set<Long> occupied=new HashSet<>(),original=new HashSet<>();
    private final HashMap<Long,Corner> candidates=new HashMap<>();
    private final ArrayList<RoomMemory.Dot> recovered=new ArrayList<>();
    RoomSurvey(List<RoomMemory.Dot> measured,Set<Long> retired){
        if(retired!=null){occupied.addAll(retired);disputed.addAll(retired);}
        for(var d:measured){
            long k=RoomMemory.key(d.point());occupied.add(k);original.add(k);if(d.disputed())disputed.add(k);
        }
    }
    void add(MetricView frame,Rigid toZone,long visit){
        for(var raw:frame.edges()){
            var key=new Track(visit,frame.generation(),raw.track());
            var prev=tracks.get(key);
            if(prev!=null&&prev.quality()>raw.quality())continue;
            var edge=raw.transform(toZone);
            if(!edge.excluded(disputed))tracks.put(key,edge);
        }
        if(!frame.reliable())return;
        detail.samples(frame,toZone,original,disputed);
        if(!frame.features().usable())return;
        V eye=toZone.apply(frame.camera().centre());
        for(int i=0;i<frame.depth().length;i++){
            double z=frame.depth()[i];if(z<.32||z>4.0)continue;
            var p=toZone.apply(frame.point(i));
            if(p.y()<-.065||p.y()>3.3)continue;
            long k=RoomMemory.key(p);
            if(occupied.contains(k))continue;
            var feature=frame.features().points()[i];
            var prior=candidates.get(k);
            if(prior==null){candidates.put(k,new Corner(p,eye,feature));continue;}
            if(prior.eye.minus(eye).norm()<.145)continue;
            if(prior.point.minus(p).norm()>.076||prior.key.distance(feature)>28){
                candidates.put(k,new Corner(p,eye,feature));continue;
            }
            V ray=p.minus(eye).unit();
            if(ray.cross(prior.point.minus(prior.eye).unit()).norm()<.072)continue;
            var mid=p.plus(prior.point).times(.5);
            recovered.add(new RoomMemory.Dot(mid,0,RoomMemory.Kind.SURFACE,.5,0,2,0,-1,false,0));
            occupied.add(k);candidates.remove(k);
        }
    }
    boolean later(MetricView frame,Rigid t,byte[] data){
        if(frame.camera().centre().y()<.445||frame.camera().centre().y()>2.355)return false;
        return RoomBurst.read(data,frame.camera(),(point,label,quality,x,y)->{
            var p=t.apply(point);
            if(!disputed.contains(RoomMemory.key(p)))detail.later(p,label,quality);
        });
    }
    void track(V point){
        long k=RoomMemory.key(point);
        if(!disputed.contains(k))detail.track(point);
    }
    RoomMemory.Preview draw(RoomMemory.Preview original){
        if(recovered.isEmpty()&&detail.empty())return original;
        var dots=new ArrayList<>(original.dots());dots.addAll(recovered);
        detail.appendTo(dots);
        var s=original.stats();
        var summary=new RoomMemory.Summary(dots.size(),s.stable(),s.angles(),s.disputed(),s.revised(),s.sectors());
        return new RoomMemory.Preview(original.time(),java.util.Collections.unmodifiableList(dots),summary);
    }
}
