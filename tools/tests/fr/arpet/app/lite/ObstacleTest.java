package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Random;

public final class ObstacleTest {
    private static final long S=1_000_000_000L;
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static void near(double a,double b){check(Math.abs(a-b)<.00001,"Expected "+b+", got "+a);}
    public static void main(String[] args){
        Vec2 baseline=new Vec2(.15,0),foot=new Vec2(.7,-1.2);
        double height=1.25,raised=.5,scale=height/(height-raised);
        var hit=ObstacleInference.infer(baseline,baseline.times(scale),foot.times(scale),height,.02);
        check(hit!=null,"raised point not recognized");
        near(hit.heightMetres(),raised);near(hit.relativeFootprint().distance(foot),0);
        check(ObstacleInference.infer(baseline,baseline,foot,height,.01)==null,"floor classified as obstacle");
        check(ObstacleInference.infer(ORIGIN,ORIGIN,foot,height,.01)==null,"no baseline accepted");
        check(ObstacleInference.infer(baseline,new Vec2(.25,.2),foot,height,.01)==null,"unrelated motion accepted");
        check(ObstacleInference.infer(baseline,baseline.times(scale),foot.times(scale),height,.3)==null,"bad patch accepted");
        System.out.println("PASS raised-point parallax geometry and rejection of unreliable evidence");
        ObstacleMemory memory=new ObstacleMemory();
        Vec2 point=new Vec2(0,-1.2);
        var observation=new ObstacleInference.Observation(point,.4);
        memory.observe(ORIGIN,List.of(observation,observation),S);
        check(memory.confirmed()==0&&memory.pending()==1,"same-pair duplicates confirmed");
        memory.observe(new Vec2(.15,0),List.of(new ObstacleInference.Observation(point.minus(new Vec2(.15,0)),.4)),S+200_000_000L);
        check(memory.confirmed()==1,"independent observations failed");
        check(!memory.canOccupy(point),"obstacle traversable");
        check(!memory.canOccupy(point.plus(new Vec2(.45,0))),"avatar footprint ignored");
        check(memory.canOccupy(point.plus(new Vec2(.8,0))),"unnecessarily excluded far point");
        check(!memory.supportsSegment(new Vec2(-.8,-1.2),new Vec2(.8,-1.2)),"path crossed obstacle");
        check(memory.supports(point),"ground support falsely lost");
        memory.expire(12*S);check(memory.confirmed()==0&&memory.canOccupy(point),"stale obstacle persisted");
        System.out.println("PASS independent obstacle confirmations, footprint, segment clearance and expiration");
        memory.observe(ORIGIN,List.of(observation),20*S);
        memory.clear();check(memory.confirmed()==0&&memory.pending()==0,"reset retained evidence");
        System.out.println("PASS no obstacle evidence retained across explicit reset");
        Ground free=p->true;
        LiteWorld world=new LiteWorld(new Random(25));
        Vec2 spawn=new Vec2(0,-1.3);
        world.step(0,ORIGIN,spawn,true,free);
        world.setMovementEnabled(false);
        double age=world.snapshot().age();
        for(int i=0;i<100;i++){
            var s=world.step(.1,new Vec2(i*.10,0),null,true,free);
            check(s.position().equals(spawn)&&!s.moving()&&s.visible(),"fixed mode translated or hid by range");
            near(PetPose.from(s).elevation(),0);
        }
        check(world.snapshot().age()>age+9,"fixed mode stopped animations");
        var hidden=world.step(.1,ORIGIN,null,false,free);
        check(!hidden.visible()&&hidden.position().equals(spawn),"tracking loss moved anchor");
        world.setMovementEnabled(true);
        var released=world.step(.1,new Vec2(0,2.1),null,true,free);
        check(released.state()==PetController.State.CATCH_UP,"unlock did not resume follow");
        check(released.position().distance(spawn)<=PetTuning.FAST_SPEED*.1+1e-8,"unlock teleported");
        System.out.println("PASS fixed anchor, animations, tracking loss and resume without teleport");
        var controller=new PetController(new Random(5));
        check(controller.spawnAt(ORIGIN,spawn,free),"spawn");
        // Only a tiny spot is navigable. A new obstacle map doesn't invalidate the floor.
        Ground confined=new Ground(){
            public boolean supports(Vec2 p){return true;}
            public boolean canOccupy(Vec2 p){return p.distance(spawn)<.025;}
        };
        for(int i=0;i<250;i++){
            var s=controller.tick(.1,ORIGIN,confined);
            check(!s.moving()&&s.visible(),"confined companion hopped or vanished");
            check(s.position().equals(spawn),"no space but moved");
        }
        boolean waiting=false;
        for(int i=0;i<30;i++){
            var s=controller.tick(.1,new Vec2(0,2.2),confined);
            check(!s.moving()&&s.visible(),"blocked catch-up should remain visible without hops");
            waiting|=controller.blocked();
        }
        check(waiting,"blocked catch-up missing");
        var clear=controller.tick(.1,new Vec2(0,2.2),free);
        for(int i=0;i<20&&!clear.moving();i++)clear=controller.tick(.1,new Vec2(0,2.2),free);
        check(clear.moving(),"retry never recovered after path cleared");
        System.out.println("PASS narrow-space idle, blocked catch-up and delayed recovery");
        controller=new PetController(new Random(9));
        check(controller.spawnAt(ORIGIN,spawn,free),"spawn bypass");
        Vec2 barrier=new Vec2(0,-.8),owner=new Vec2(0,1.3);
        Ground route=new Ground(){
            public boolean supports(Vec2 p){return true;}
            public boolean canOccupy(Vec2 p){return p.distance(barrier)>=.30;}
        };
        boolean sidestep=false;
        for(int i=0;i<75;i++){
            Vec2 old=controller.position();
            var s=controller.tick(.05,owner,route);
            check(route.canOccupy(s.position()),"entered obstacle");
            if(s.moving())check(route.supportsSegment(old,s.position()),"crossed obstacle");
            sidestep|=Math.abs(s.position().x())>.12;
        }
        check(sidestep,"no local bypass attempted");
        System.out.println("PASS obstacle detour never intersects forbidden footprint");
        for(int hz:new int[]{15,30,60,90}){
            var pet=new PetController(new Random(9));
            pet.setMovementEnabled(false);
            check(pet.placeFixed(spawn,owner,free),"diagnostic placement");
            pet.setMovementEnabled(true);
            ObstacleMemory field=new ObstacleMemory();
            Vec2 centre=new Vec2(0,-.60);
            field.observe(ORIGIN,List.of(new ObstacleInference.Observation(centre,.4)),1);
            field.observe(owner,List.of(new ObstacleInference.Observation(centre.minus(owner),.4)),200_000_001);
            check(field.confirmed()==1,"missing confirmed obstacle");
            boolean reached=false;
            for(int i=1;i<=8*hz;i++){
                Vec2 old=pet.position();
                var s=pet.tick(1d/hz,owner,field);
                check(s.visible()&&!pet.blocked(),"blocked or disappeared at "+hz);
                check(field.supportsSegment(old,s.position()),"cutting a corner at "+hz);
                check(s.position().distance(old)<=PetTuning.FAST_SPEED/hz+1e-8,"jump at "+hz);
                reached|=s.position().distance(owner)<=PetTuning.RELEASE_AT;
            }
            check(reached&&pet.position().distance(owner)<=PetTuning.PREFERRED_MAX,"failed to return at "+hz);
        }
        System.out.println("PASS detour and release with confirmed obstacle at 15, 30, 60 and 90 Hz");
        Ground wall=new Ground(){
            public boolean supports(Vec2 q){return true;}
            public boolean canOccupy(Vec2 q){return q.z()<-.4;}
        };
        for(int hz:new int[]{15,30,60,90}){
            var pet=new PetController(new Random(9));
            pet.spawnAt(ORIGIN,spawn,free);
            for(int i=1;i<=8*hz;i++){
                var s=pet.tick(1d/hz,owner,wall);
                check(wall.canOccupy(s.position()),"crossed solid wall");
                if(i>=2*hz)check(pet.blocked()&&!s.moving()&&s.pose().elevation()==0,
                        "restless while blocked at "+hz);
            }
            for(int i=0;i<2*hz;i++)pet.tick(1d/hz,owner,free);
            check(!pet.blocked()&&pet.position().distance(owner)<=PetTuning.PREFERRED_MAX,"failed to resume at "+hz);
        }
        System.out.println("PASS solid wall, no repeated sidesteps, release when clear");
        System.out.println("Lite obstacle and fixed-mode contracts: 8 passed");
    }
}
