package fr.arpet.app.lite;

import fr.arpet.core.Ground.Navigation.Refuge;
import fr.arpet.core.Ground.Navigation.Shelter;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/** Additional clearance tests for the Lite planner. All methods run on the
 * render thread, from immutable observations produced off that thread. */
final class RoomTerrain {
    private static final long MS=1_000_000L;
    private static final double BODY=RoomMap.BODY;
    private SurfaceAtlas.Model model=SurfaceAtlas.Model.EMPTY;
    private List<SurfaceAtlas.Block> barriers=Collections.emptyList();
    private List<ObjectRanges.Range> objects=Collections.emptyList();
    private long observed;
    private double familiar;
    void clear(){
        model=SurfaceAtlas.Model.EMPTY;barriers=Collections.emptyList();
        objects=Collections.emptyList();observed=0;familiar=0;
    }
    void expire(long time){
        if(time-model.time()>1800*MS)model=SurfaceAtlas.Model.EMPTY;
        if(time-observed>650*MS){barriers=Collections.emptyList();objects=Collections.emptyList();}
    }
    SurfaceAtlas.Model model(){return model;}
    List<SurfaceAtlas.Block> immediate(){return barriers;}
    void update(SurfaceAtlas.Model value){if(value.time()>=model.time())model=value;}
    void familiar(double confidence){familiar=Math.max(0,Math.min(1,confidence));}
    void objects(long time,List<ObjectRanges.Range> next){
        if(time<=observed)return;
        var extra=new ArrayList<SurfaceAtlas.Block>();
        for(var r:next){
            if(!r.usable()||r.at()==null||r.source()==ObjectRanges.Source.CROPPED)continue;
            int type=r.shape().label();
            if(r.mobile()){
                double width=Math.max(.15,Math.min(.43,.48*r.width()));
                extra.add(new SurfaceAtlas.Block(r.at(),width,0,1.8,type,time));
                // Intercept the *possible* crossing of a moving person for
                // only the next fraction of a second. No long-lived trail.
                double dt=(time-observed)*1e-9;
                if(dt<.10||dt>.65)continue;
                ObjectRanges.Range prior=null;int matches=0;
                for(var old:objects)if(old.usable()&&old.at()!=null&&old.shape().label()==type&&
                        old.at().distance(r.at())<1.6*dt&&old.source()!=ObjectRanges.Source.CROPPED){
                    prior=old;matches++;
                }
                if(matches==1){
                    Vec2 ahead=r.at().minus(prior.at()).times(.26/dt);
                    if(ahead.length()>=.09)extra.add(new SurfaceAtlas.Block(r.at().plus(ahead),width,0,1.8,type,time));
                }
            }else if((type==SceneObjects.SOFA||type==SceneObjects.CHAIR||type==SceneObjects.PLANT)
                    &&r.source()==ObjectRanges.Source.BOTH){
                extra.add(new SurfaceAtlas.Block(r.at(),Math.min(.38,.35*r.width()),0,.56,type,time));
            }
        }
        observed=time;barriers=Collections.unmodifiableList(extra);objects=next;
    }
    double familiarity(Vec2 at){return model.support(at)*(1+.25*familiar);}
    double room(Vec2 from,Vec2 to){
        for(var g:model.layout().openings())if(g.uncertain(from,to,model.floor()))return -.001;
        double gap=Double.POSITIVE_INFINITY;
        for(var b:model.layout().occupied())gap=Math.min(gap,distance(from,to,b));
        for(var b:barriers)gap=Math.min(gap,distance(from,to,b));
        return gap;
    }
    private double distance(Vec2 from,Vec2 to,SurfaceAtlas.Block obstacle){
        return ObstacleMemory.distance(from,to,obstacle.at())-BODY-obstacle.width();
    }
    boolean outward(Vec2 from,Vec2 to){
        for(var g:model.layout().openings())if(g.uncertain(from,to,model.floor()))return false;
        for(var b:model.layout().occupied())if(!clear(from,to,b))return false;
        for(var b:barriers)if(!clear(from,to,b))return false;
        return true;
    }
    private boolean clear(Vec2 from,Vec2 to,SurfaceAtlas.Block b){
        double r=BODY+b.width(),d=b.at().distance(from);
        if(d>=r)return distance(from,to,b)>=0;
        if(d<BODY||to.distance(b.at())<r)return false;
        return (from.x()-b.at().x())*(to.x()-from.x())+(from.z()-b.at().z())*(to.z()-from.z())>0;
    }
    Vec2 away(Vec2 from){
        Vec2 sum=new Vec2(0,0);
        for(var b:model.layout().occupied())if(from.distance(b.at())<BODY+b.width())sum=sum.plus(from.minus(b.at()).unit());
        for(var b:barriers)if(from.distance(b.at())<BODY+b.width())sum=sum.plus(from.minus(b.at()).unit());
        return sum;
    }
    double exitLength(Vec2 from,Vec2 dir){
        double d=0;
        for(var b:model.layout().occupied())d=Math.max(d,reach(from,dir,b));
        for(var b:barriers)d=Math.max(d,reach(from,dir,b));
        return d;
    }
    private double reach(Vec2 from,Vec2 dir,SurfaceAtlas.Block b){
        double dist=from.distance(b.at()),r=BODY+b.width();
        if(dist>=r)return 0;
        r+=.025;
        double proj=(from.x()-b.at().x())*dir.x()+(from.z()-b.at().z())*dir.z();
        return Math.sqrt(r*r-dist*dist+proj*proj)-proj;
    }

    Vec2 interest(Vec2 from,Vec2 previous){
        Vec2 found=null;double best=2.8;
        for(var p:model.shelves()){
            if(p.label()==0&&p.points()<10)continue;
            double score=cost(from,previous,p.centre());
            if(score<best){best=score;found=p.centre();}
        }
        // A visible passage or an unlabelled measured tabletop may pique
        // curiosity. The normal route checks still have final authority.
        for(var gate:model.layout().openings())if(gate.floor()){
            var p=gate.a().plus(gate.b()).times(.5);
            double score=cost(from,previous,p)+.16;
            if(score<best){best=score;found=p;}
        }
        for(var r:objects)if(r.usable()&&!r.mobile()&&r.at()!=null&&r.source()!=ObjectRanges.Source.BOUND&&r.shape().label()!=SceneObjects.SCREEN){
            double score=cost(from,previous,r.at());
            if(score<best){best=score;found=r.at();}
        }
        for(var b:model.layout().occupied()){
            double score=cost(from,previous,b.at())+(b.label()==0?.55:0);
            if(score<best){best=score;found=b.at();}
        }
        return found;
    }
    private double cost(Vec2 from,Vec2 previous,Vec2 at){
        return from.distance(at)+(previous!=null&&at.distance(previous)<.46?1.55:0);
    }
    Refuge refuge(Vec2 from,Predicate<Vec2> reachable){
        for(var p:model.shelves())if(model.shelter(p)&&reachable.test(p.centre()))
            return new Refuge(p.centre(),Shelter.UNDER_TABLE);
        // Curl up against a known seat. Stand off the actual measured flank,
        // never the centre of a screen-space rectangle.
        for(var b:model.layout().occupied())if(seat(b)){
            Vec2 dir=from.minus(b.at()).unit();
            Vec2 spot=b.at().plus(dir.times(BODY+b.width()+.09));
            if(model.support(spot)>.48&&reachable.test(spot))return new Refuge(spot,Shelter.BY_SEAT);
        }
        return null;
    }
    boolean present(Refuge spot){
        if(spot.kind()==Shelter.UNDER_TABLE){
            for(var p:model.shelves())if(p.includes(spot.at(),.16)&&model.shelter(p))return true;
        }else{
            for(var b:model.layout().occupied())if(seat(b)&&b.at().distance(spot.at())<.68&&model.support(spot.at())>.39)return true;
        }
        return false;
    }
    private static boolean seat(SurfaceAtlas.Block b){return b.label()==SceneObjects.CHAIR||b.label()==SceneObjects.SOFA;}
}
