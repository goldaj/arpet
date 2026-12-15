package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomMemory.Dot;
import fr.arpet.app.lite.RoomMemory.Preview;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One instance per named room, for one immutable reading. Source coordinates
 * never reach a UI selector. The scene and its holes have no write path to
 * tracking, learning, collision tests, the exposure archive or place matching. */
final class RoomAtlas {
    // An explicit drawing adjustment is stored between two immutable
    // exposure IDs, never between transient source IDs. A later automatic
    // merge can change both local transforms without invalidating the edit.
    record Pin(long moving,long fixed,Rigid transform){}
    record Edit(long expectedLast,Pin pin){}
    record Reference(long frame,long source,Rigid transform){
        Reference in(long root,Rigid toRoot){return new Reference(frame,root,toRoot.after(transform));}
    }
    record Draft(Preview map,List<RoomEdge> edges,Reference moving,Reference fixed){
        Pin place(Rigid offset){
            return new Pin(moving.frame,fixed.frame,fixed.transform.inverse().after(offset).after(moving.transform));
        }
    }
    private final Map<Long,Reference> first=new HashMap<>();
    private final Map<Long,Reference> needed=new HashMap<>();
    private final List<Pin> pins=new ArrayList<>();
    private long latest;
    void adjustment(long id,Pin pin){
        pins.add(pin);needed.put(pin.moving,null);needed.put(pin.fixed,null);latest=Math.max(latest,id);
    }
    private static long best(Map<Long,Long> mass,long except){
        long root=0,score=-1;
        for(var e:mass.entrySet())if(e.getKey()!=except&&(e.getValue()>score||e.getValue()==score&&e.getKey()<root)){
            score=e.getValue();root=e.getKey();
        }
        return root;
    }
    private static Reference resolve(Reference ref,Map<Long,RoomGraph.Pose> origins,
                                     Map<Long,RoomGraph.Pose> common){
        if(ref==null)return null;
        var origin=origins.get(ref.source);if(origin==null)return null;
        var t=common.get(origin.root());return ref.in(t.root(),t.toRoot().after(origin.toRoot()));
    }
    record Plan(int visits,int frames,int situated,int empty,int waitingPoints,int waitingEdges,
                Preview map,List<RoomEdge> edges,int shared,int visual,int cloud,int rejected,
                Draft draft,long latestEdit,int manual){
        boolean hasShape(){return !map.dots().isEmpty()||!edges.isEmpty();}
        boolean pending(){return waitingPoints>0||waitingEdges>0;}
        int waiting(){return frames-situated-empty;}
    }
    private record Source(int frames,Preview base,RoomSurvey survey,Set<Long> retired){
        Source count(int delta){return new Source(frames+delta,base,survey,retired);}
    }
    private record Shot(long id,long source,long[] sketch,Rigid transform,byte[] encoded){}
    private final Map<Long,Source> sources=new LinkedHashMap<>();
    private final RoomTimeline timeline=new RoomTimeline();
    private final RoomTracks tracks=new RoomTracks();
    private final Map<Long,Rigid> positioned=new HashMap<>();
    Rigid relative(long from,long to){
        var a=positioned.get(from);var b=positioned.get(to);
        return a==null||b==null?null:b.inverse().after(a);
    }
    private final RoomLandmarks landmarks=new RoomLandmarks();
    private static final class Sample {
        final List<Shot> shots=new ArrayList<>();
        private int seen,stride=1;
        void add(Shot shot){
            if(seen++%stride!=0)return;
            if(shots.size()==1792){
                for(int j=0;j<896;j++)shots.set(j,shots.get(2*j));
                shots.subList(896,1792).clear();stride*=2;
            }
            shots.add(shot);
        }
        List<RoomMosaic.Key> keys(Map<Long,RoomGraph.Pose> origins,Map<Long,Shot> index){
            var keys=new ArrayList<RoomMosaic.Key>();
            for(var shot:shots){
                var origin=origins.get(shot.source);if(origin==null)continue;
                keys.add(new RoomMosaic.Key(shot.id,origin.root(),shot.sketch));
                index.put(shot.id,shot);
            }
            return keys;
        }
    }
    private final Sample deep=new Sample(),bearings=new Sample();
    int rayPairs,rayLinks;
    final RoomMosaic mosaic=new RoomMosaic();
    int eligible,unreadable,badDetail;
    int historicalLinks(){return timeline.recoveredHeight;}
    void interrupt(){unreadable++;timeline.interrupt();tracks.clear();}
    void source(long id,int frames,Preview base,Set<Long> retired){
        sources.put(id,new Source(frames,base,new RoomSurvey(base.dots(),retired),retired));
    }
    void capture(long id,long source,long visit,long basis,Rigid transform,MetricView frame,long[] sketch,byte[] bytes){
        capture(id,source,visit,basis,transform,frame,sketch,bytes,null);
    }
    void capture(long id,long source,long visit,long basis,Rigid transform,MetricView frame,long[] sketch,byte[] bytes,byte[] extra){
        var exposure=new RoomTimeline.Capture(source,visit,frame.generation(),frame.time(),frame.camera().centre(),
            frame.camera().forward(),frame.crop(),transform,basis);
        timeline.add(exposure);
        List<SceneTriangulation.V> rescued=null;
        if(source==0){
            if(extra!=null&&!RoomBurst.read(extra,frame.camera(),(p,label,q,x,y)->{})){
                extra=null;badDetail++;
            }
            if(extra==null&&frame.edges().isEmpty()&&(!frame.reliable()||frame.localized()==0)){
                // Keep bearings from before the first depth lock. Wait for
                // a complete track before giving anything a drawing origin.
                rescued=tracks.add(null,frame,Rigid.ID,visit);
                if(rescued.isEmpty())return;
            }
            var inferred=timeline.placeOrphan(id,exposure);
            source=inferred.source();transform=inferred.toSource();
            if(source<0&&!sources.containsKey(source)){
                var blank=new Preview(0,Collections.emptyList(),new RoomMemory.Summary(0,0,0,0,0,0));
                source(source,0,blank,Collections.emptySet());
            }
            // Transfer the frame count only inside this immutable snapshot.
            var pending=sources.get(0L);
            if(pending!=null)sources.put(0L,pending.count(-1));
            sources.computeIfPresent(source,(k,v)->v.count(1));
        }
        var s=sources.get(source);
        if(s==null)return;
        if(!first.containsKey(source)||needed.containsKey(id)){
            var ref=new Reference(id,source,transform);first.putIfAbsent(source,ref);
            if(needed.containsKey(id))needed.put(id,ref);
        }
        s.survey.add(frame,transform,visit);
        if(extra!=null&&!s.survey.later(frame,transform,extra))badDetail++;
        if(rescued==null)tracks.add(s.survey,frame,transform,visit).forEach(s.survey::track);
        else for(var point:rescued)s.survey.track(transform.apply(point));
        landmarks.add(source,id,frame,transform,s.retired);
        if(sketch==null||!frame.reliable()||frame.localized()<1)return;
        // Only the two search indices are thinned. Every exposure and
        // surface has already been processed for the model.
        var shot=new Shot(id,source,sketch,transform,bytes);
        bearings.add(shot);
        if(frame.localized()>=7){eligible++;deep.add(shot);}
    }
    private RoomGraph match(Map<Long,RoomGraph.Pose> origins,Map<Long,Long> weights)throws IOException{
        var graph=new RoomGraph();
        var index=new HashMap<Long,Shot>();
        RoomMosaic.Reader reader=id->{
            var shot=index.get(id);var origin=origins.get(shot.source);
            return new RoomMosaic.Exposure(MetricView.forMatch(shot.encoded),origin.toRoot().after(shot.transform),
                shot.transform,sources.get(shot.source).retired);
        };
        graph.link(mosaic.align(deep.keys(origins,index),reader));
        landmarks.align(origins,graph);
        // Keep strong links and any contradictory loop out of this
        // fallback. The collection of bearings is a read-only side input.
        var connected=graph.locate(weights);
        if(graph.rejected()==0&&
            connected.values().stream().map(RoomGraph.Pose::root).distinct().limit(2).count()>1){
            var rays=new RoomRays();
            var links=rays.align(bearings.keys(origins,index),reader,connected);
            rayLinks=links.size();rayPairs=rays.compared;
            links.forEach((p,t)->graph.link(p.from(),p.to(),t));
        }
        return graph;
    }
    Plan assemble()throws IOException{
        positioned.clear();
        var mass=new HashMap<Long,Long>();
        var maps=new LinkedHashMap<Long,Preview>();
        var wires=new HashMap<Long,List<RoomEdge>>();
        int frames=0,empty=0;
        for(var e:sources.entrySet()){
            var s=e.getValue();frames+=s.frames;
            long id=e.getKey();
            var map=s.survey.draw(s.base);
            var edges=s.survey.edges();
            maps.put(id,map);wires.put(id,edges);
            if(id==0||map.dots().isEmpty()&&edges.isEmpty())empty+=s.frames;
            if(id!=0)mass.put(id,map.dots().size()+edges.size()+4L*map.stats().stable());
        }
        var origins=timeline.joins.locate(mass);
        var weights=new HashMap<Long,Long>();
        for(var e:origins.entrySet())weights.merge(e.getValue().root(),mass.get(e.getKey()),Long::sum);
        var graph=weights.size()>1?match(origins,weights):new RoomGraph();
        var common=graph.locate(weights);
        var totals=new HashMap<Long,Long>();
        for(var e:common.entrySet())totals.merge(e.getValue().root(),weights.get(e.getKey()),Long::sum);
        // User placement is a final display transform. A measured match
        // inside one connected component always supersedes an old pin.
        var manual=new RoomGraph();
        for(var pin:pins){
            var a=resolve(needed.get(pin.moving),origins,common);
            var b=resolve(needed.get(pin.fixed),origins,common);
            if(a!=null&&b!=null&&a.source!=b.source)
                manual.link(a.source,b.source,b.transform.after(pin.transform).after(a.transform.inverse()));
        }
        var layout=manual.locate(totals);
        var massByPlan=new HashMap<Long,Long>();
        for(var e:layout.entrySet())massByPlan.merge(e.getValue().root(),totals.get(e.getKey()),Long::sum);
        // Prefer coverage across the entire connected room. An isolated
        // close-up with many frames must not win over several linked walks.
        long main=best(massByPlan,0),suggest=best(massByPlan,main);
        int situated=0,waiting=0,waitingEdges=0;
        var scene=new Scene();var ghost=new Scene();
        Reference fixed=null,moving=null;
        for(var e:maps.entrySet()){
            long id=e.getKey();if(id==0)continue;
            var map=e.getValue();var edges=wires.get(id);
            if(map.dots().isEmpty()&&edges.isEmpty())continue;
            var origin=origins.get(id);var pose=common.get(origin.root());
            var target=layout.get(pose.root());
            var transform=target.toRoot().after(pose.toRoot()).after(origin.toRoot());
            var ref=first.get(id);
            if(target.root()!=main){
                waiting+=map.dots().size();waitingEdges+=edges.size();
                if(target.root()==suggest){
                    ghost.place(map,edges,transform);
                    if(moving==null&&ref!=null)moving=ref.in(suggest,transform);
                }
                continue;
            }
            if(fixed==null&&ref!=null)fixed=ref.in(main,transform);
            situated+=sources.get(id).frames;positioned.put(id,transform);
            scene.place(map,edges,transform);
        }
        var draft=moving==null||fixed==null?null:new Draft(ghost.preview(),Collections.unmodifiableList(ghost.edges),moving,fixed);
        return new Plan(timeline.visits(),frames,situated,empty,waiting,waitingEdges,scene.preview(),
            Collections.unmodifiableList(scene.edges),timeline.joins.size(),graph.size(),landmarks.accepted,
            timeline.joins.rejected()+graph.rejected()+manual.rejected(),draft,latest,manual.size());
    }

    /** Fuse only for display. Keep actual measurements ahead of recovered
     * corners, never increase confidence by duplicating an observation. */
    private static final class Scene {
        final Map<Long,Dot> cells=new LinkedHashMap<>();
        final List<RoomEdge> edges=new ArrayList<>();
        final RoomDetail.Fine fine=new RoomDetail.Fine();
        private long nextEntity;
        private int sectors;
        private static boolean replace(Dot old,Dot next){
            if(old==null)return true;
            if(old.reconstructed()!=next.reconstructed())return old.reconstructed();
            if(old.seen()!=next.seen())return old.seen()<next.seen();
            if(old.disputed()!=next.disputed())return next.disputed();
            return next.weight()>old.weight();
        }
        void place(Preview input,List<RoomEdge> lines,Rigid pose){
            var identities=new HashMap<Long,Long>();
            for(var edge:lines)edges.add(edge.transform(pose));
            sectors=Math.max(sectors,input.stats().sectors());
            for(var d:input.dots()){
                var p=pose.apply(d.point());
                if(d.detail()||d.replayed()||d.later()){
                    fine.add(p,d.label(),d.probability(),d.directions(),d.seen());
                    continue;
                }
                long k=RoomMemory.key(p);
                if(!replace(cells.get(k),d))continue;
                // Entity labels are only local to the original evidence.
                long entity=d.entity()==0?0:identities.computeIfAbsent(d.entity(),id->++nextEntity);
                cells.put(k,new Dot(p,d.label(),d.kind(),d.probability(),d.weight(),d.directions(),
                    d.revision(),d.seen(),d.disputed(),entity));
            }
        }
        Preview preview(){
            int stable=0,angles=0,disputed=0,revised=0;
            var dots=new ArrayList<>(cells.values());
            fine.appendTo(dots);
            for(var d:dots){
                if(d.weight()>0)stable++;
                angles+=d.directions();if(d.disputed())disputed++;if(d.revision()>0)revised++;
            }
            return new Preview(0,Collections.unmodifiableList(dots),
                new RoomMemory.Summary(dots.size(),stable,angles,disputed,revised,sectors));
        }
    }
}
