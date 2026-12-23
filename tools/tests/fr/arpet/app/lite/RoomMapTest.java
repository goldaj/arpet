package fr.arpet.app.lite;

import fr.arpet.core.PetController;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Random;

public final class RoomMapTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ORIGIN=new Vec2(0,0),POST=new Vec2(0,-.6);
    private static AnchoredPose.Pose at(double dx){return new AnchoredPose.Pose(new Vec2(dx,0),1.35);}
    private static SceneTracks.Line line(double... xyz){
        return new SceneTracks.Line(0,1,6,6,.45,xyz);
    }
    private static final SceneTracks.Line UPRIGHT=line(0,.08,-.6,.02,.68,-.58);
    private static final SceneTracks.Line FLOOR=line(-.5,0,-.6,.35,.01,-.6);
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static RoomMap map(){
        var map=new RoomMap(new ObstacleMemory());
        map.observe(100*MS,at(0),List.of(UPRIGHT,UPRIGHT));
        map.observe(220*MS,at(0),List.of(UPRIGHT));
        map.observe(220*MS,at(.2),List.of(UPRIGHT));
        check(map.confirmed()==0&&map.pending()==1&&map.canOccupy(POST),"duplicates or rotation");
        map.observe(320*MS,at(.12),List.of(UPRIGHT));
        check(map.confirmed()==1&&!map.canOccupy(POST)&&map.added()==1,"missing post");
        return map;
    }
    public static void main(String[] args){
        var m=map();
        for(int i=1;i<=12;i++)m.observe(i*1000*MS,at(i*.1),List.of());
        check(!m.canOccupy(POST),"out of view");
        m.observe(13000*MS,at(.1),List.of(FLOOR));
        check(!m.canOccupy(POST),"single apparent contradiction");
        m.observe(13200*MS,at(.28),List.of(FLOOR));
        check(m.canOccupy(POST)&&m.contradicted()==1,"contradicted post");
        m=map();m.expire(2400*MS);
        check(m.expired()==1&&m.canOccupy(POST),"stale world");
        m=map();for(int i=1;i<=15;i++)m.observe(i*1000*MS,at(0),List.of(shelf()));
        check(m.expired()==1&&m.canOccupy(POST),"stale footprint");
        m=map();m.clear();
        for(int i=1;i<6;i++)m.observe(i*150*MS,at(i*.1),List.of(FLOOR,shelf(),
            line(0,0,-1,.3,.36,-1),line(.2,.2,-1,.6,.2,-1),
            new SceneTracks.Line(1,2,6,7,1.4,UPRIGHT.xyz()),new SceneTracks.Line(2,3,2,7,.1,UPRIGHT.xyz())));
        check(m.pending()==0&&m.confirmed()==0,"floor, floating or uncertain line blocked a route");
        var loop=new TrackingLoop();
        loop.room.observe(100*MS,at(0),List.of(UPRIGHT));
        loop.room.observe(250*MS,at(.2),List.of(UPRIGHT));
        check(loop.room.confirmed()==1,"integration");
        loop.calibrate(1.43);
        check(loop.room.confirmed()==0,"calibration");
        for(int hz:new int[]{15,30,60,90}){
            m=map();
            var pet=new PetController(new Random(9));
            Vec2 owner=new Vec2(0,1.3);
            pet.setMovementEnabled(false);
            check(pet.placeFixed(new Vec2(0,-1.3),owner,p->true),"place");
            Vec2 initial=pet.position();
            for(int i=0;i<60;i++)pet.tick(.02,owner,m);
            check(pet.position().equals(initial),"map moved fixed pet");
            pet.setMovementEnabled(true);
            for(int i=1;i<=hz*8;i++){
                Vec2 old=pet.position();
                var s=pet.tick(1d/hz,owner,m);
                check(s.visible()&&m.supportsSegment(old,s.position()),"crossed remembered post");
                check(old.distance(s.position())<=PetTuning.FAST_SPEED/hz+1e-8,"teleport");
            }
            check(m.checks()>0&&owner.distance(pet.position())<=PetTuning.PREFERRED_MAX,"no bypass");
        }
        checkEdge();
        System.out.println("Room map, expiry, contradictory ground, fixed/free detour and pose confirmation passed");
    }
    private static SceneTracks.Line shelf(){return line(.1,.62,-1,.1,1.2,-1);}
    private static void checkEdge(){
        var estimate=new SceneSupport.Estimate(new Vec2(.081,.01),6,1.3,.16);
        var baseline=new LivePoseFusion();baseline.reset(1.35);
        check(baseline.observe(at(0),ORIGIN,100*MS,200*MS,16),"seed");
        check(!baseline.observe(at(.08),ORIGIN,240*MS,360*MS,9,.014,false,null),"weak fix alone");
        var fusion=new LivePoseFusion();fusion.reset(1.35);
        fusion.observe(at(0),ORIGIN,100*MS,200*MS,16);
        check(fusion.observe(at(.08),ORIGIN,240*MS,360*MS,9,.014,false,estimate)&&fusion.edgeConfirmed,"independent support");
        check(fusion.target().equals(at(.08).horizontal()),"edges replaced the optical position");
        check(!SceneSupport.confirms(estimate,at(-.08),ORIGIN,1.35,140*MS,10,.014),"wrong direction");
        check(!SceneSupport.confirms(estimate,at(.08),ORIGIN,1.25,140*MS,10,.014),"bad height");
        check(!SceneSupport.confirms(estimate,at(.08),ORIGIN,1.35,420*MS,10,.014),"stale");
        var noise=new SceneSupport.Estimate(new Vec2(.08,0),6,1.4,.85);
        check(!SceneSupport.confirms(noise,at(.08),ORIGIN,1.35,140*MS,10,.014),"poor projection");
    }
}
