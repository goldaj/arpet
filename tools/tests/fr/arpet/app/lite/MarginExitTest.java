package fr.arpet.app.lite;

import fr.arpet.core.PetController;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class MarginExitTest {
    private static final Vec2 ORIGIN=new Vec2(0,0),START=new Vec2(0,-1.25);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static PetController pet(){
        var pet=new PetController(new Random(34));
        check(pet.spawnAt(ORIGIN,START,p->true),"spawn");
        return pet;
    }
    static void confirm(RoomMap map,long ms,Vec2... posts){
        var lines=new ArrayList<SceneTracks.Line>();
        for(Vec2 p:posts)lines.add(new SceneTracks.Line(0,lines.size(),6,6,.45,
            new double[]{p.x(),.04,p.z(),p.x(),.65,p.z()}));
        for(int i=0;i<2;i++)map.observe((ms+150*i)*1_000_000L,
            new AnchoredPose.Pose(new Vec2(i*.14,0),1.25),lines);
    }
    private static void leave(int hz,Vec2 owner,Vec2... posts){
        var map=new RoomMap(new ObstacleMemory());
        var pet=pet();
        confirm(map,100,posts);
        check(map.confirmed()==posts.length&&!map.canOccupy(START),"bad setup");
        double dt=1d/hz;
        for(int i=0;i<hz*7&&map.exits()==0;i++){
            Vec2 old=pet.position();
            var s=pet.tick(dt,owner,map);
            Vec2 next=s.position();
            check(s.visible()&&next.distance(owner)>=PetTuning.PERSONAL_SPACE
                &&next.distance(owner)<=PetTuning.RADIUS,"owner or bounds");
            check(old.distance(next)<=PetTuning.NORMAL_SPEED*dt+1e-8,"teleport");
            if(i<hz*2)check(next.equals(START),"post forced an idle move");
            if(next.equals(old))continue;
            check(s.moving()&&!pet.blocked(),"movement state");
            for(Vec2 p:posts)if(old.distance(p)<RoomMap.RADIUS){
                Vec2 radial=old.minus(p),move=next.minus(old);
                check(radial.x()*move.x()+radial.z()*move.z()>0,"crossed a post");
            }else check(!ObstacleMemory.crosses(old,next,p,RoomMap.RADIUS),"entered a second margin");
        }
        check(map.exits()==1&&map.exitSteps()>1&&map.canOccupy(pet.position()),"no controlled exit");
        check(!map.supportsSegment(START,pet.position()),"ordinary route got an exemption");
        map.clear();
        check(map.exits()==0&&map.exitSteps()==0&&map.exitWaits()==0,"stale statistics");
    }
    private static void trapped(Vec2... posts){
        var map=new RoomMap(new ObstacleMemory());
        var pet=pet();
        confirm(map,100,posts);
        for(int i=0;i<90;i++)pet.tick(.08,ORIGIN,map);
        check(pet.blocked()&&map.exitWaits()>0&&map.exits()==0&&pet.position().equals(START),
            "escaped through a body or opposing margins");
        map.expire(3_000_000_000L);
        pet.tick(.01,ORIGIN,map);
        check(!pet.blocked(),"stale blockage after expiry");
    }
    private static void interruption(){
        var points=new ObstacleMemory();
        var map=new RoomMap(points);
        var pet=pet();
        confirm(map,100,START.plus(new Vec2(.35,0)));
        pet.setMovementEnabled(false);
        for(int i=0;i<90;i++)pet.tick(.08,ORIGIN,map);
        check(pet.position().equals(START)&&map.exitSteps()==0,"moved a fixed anchor");
        pet.setMovementEnabled(true);
        for(int i=0;i<400&&!pet.snapshot().moving();i++)pet.tick(.02,ORIGIN,map);
        Vec2 at=pet.position();
        check(!at.equals(START),"did not start");
        var evidence=List.of(new ObstacleInference.Observation(at,.34));
        points.observe(ORIGIN,evidence,400_000_000L);
        points.observe(ORIGIN,evidence,600_000_000L);
        for(int i=0;i<40;i++)pet.tick(.02,ORIGIN,map);
        check(pet.position().equals(at)&&map.exits()==0&&pet.blocked(),"ignored new evidence");
        check(ObstacleMemory.crosses(new Vec2(-.02,.4319),new Vec2(.02,.4319),ORIGIN,.432),
            "missed grazing contact between samples");
    }
    private static void changingOwner(){
        var map=new RoomMap(new ObstacleMemory());
        var pet=new PetController(new Random(34){
            int calls;
            @Override public double nextDouble(){return calls++==2?.25:.50;}
        });
        check(pet.spawnAt(ORIGIN,START,map),"spawn");
        for(int i=0;i<800&&pet.snapshot().state()!=PetController.State.WANDER;i++)pet.tick(.05,ORIGIN,map);
        check(pet.snapshot().state()==PetController.State.WANDER,"no test wander");
        // The companion stays inside the preferred distance, while the
        // intended 48 cm step to its right would now end outside it.
        pet.tick(.01,new Vec2(-.76,-.07),map);
        check(!pet.blocked(),"owner movement reported an obstacle on clear ground");
        check(pet.snapshot().state()==PetController.State.IDLE,"wander target never invalidated");
    }
    public static void main(String[] args){
        for(int hz:new int[]{15,30,60,90}){
            leave(hz,ORIGIN,START.plus(new Vec2(.361,0)));
            leave(hz,new Vec2(0,-.32),START.plus(new Vec2(0,-.361)));
            leave(hz,ORIGIN,START.plus(new Vec2(.34,.14)),START.plus(new Vec2(.34,-.14)));
            leave(hz,ORIGIN,START.plus(new Vec2(.36,0)),START.plus(new Vec2(-.48,0)));
        }
        trapped(START.plus(new Vec2(.267,0)));
        trapped(START.plus(new Vec2(.36,0)),START.plus(new Vec2(-.36,0)));
        interruption();changingOwner();
        System.out.println("PASS progressive map exit, no forced motion, blocking and release at four rates");
    }
}
