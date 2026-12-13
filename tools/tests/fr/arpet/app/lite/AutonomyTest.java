package fr.arpet.app.lite;

import fr.arpet.core.Attention;
import fr.arpet.core.PetController;
import fr.arpet.core.RoamRange;
import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Random;

public final class AutonomyTest {
    private static final Vec2 OWNER=new Vec2(0,0), ORIGIN=new Vec2(0,-1.1);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static RoomMap map(Vec2 point){
        var m=new RoomMap(new ObstacleMemory());
        if(point==null)return m;
        var line=new SceneTracks.Line(1,2,6,6,.45,new double[]{point.x(),.04,point.z(),point.x(),.62,point.z()});
        for(int i=1;i<=3;i++)
            m.observe(150_000_000L*i,new AnchoredPose.Pose(new Vec2(i*.12,0),1.2),List.of(line));
        return m;
    }
    private static void freedom(int hz){
        double dt=1./hz;
        var world=new LiteWorld(new Random(25));
        var m=map(null);
        world.radius(5.5);
        world.setMovementEnabled(false);
        var far=new Vec2(0,-4.75);
        world.placeFixed(far,OWNER,m);
        var anchor=world.snapshot();
        world.radius(1.5);
        for(int i=0;i<4*hz;i++){
            var frame=world.step(dt,new Vec2(1,.1),null,true,m);
            check(far.equals(frame.position())&&frame.heading()==anchor.heading(),"radius moved fixed pet");
        }
        world.setMovementEnabled(true);
        var old=far;
        for(int i=0;i<7*hz;i++){
            var frame=world.step(dt,OWNER,null,true,m);
            var point=frame.position();
            check(frame.visible()&&old.distance(point)<2.251*dt,"jump or distance mask");
            if(old.length()>1.5)check(point.length()<=old.length(),"moving away");
            old=point;
        }
        check(old.length()<=1.5&&old.length()>.89,"missed range");
        world.radius(5);
        double max=0;
        for(int i=0;i<180*hz;i++){
            var frame=world.step(dt,OWNER,null,true,m);
            max=Math.max(max,frame.position().length());
            check(frame.visible()&&frame.position().length()>.89,"comfort");
        }
        check(max>2&&max<=5,"no extra room "+max);
    }
    private static void busy(int hz){
        var world=new LiteWorld(new Random(13));
        Vec2 feature=new Vec2(.94,-1.10);
        var room=map(feature);
        double dt=1./hz;
        var crop=new LiteGeometry.Crop(1,1,.42,.80,90);
        var view=WorldAnchorTest.basis(.67);
        LiteGeometry.viewFromBasis(view,OWNER,1.25,view);
        world.step(0,OWNER,ORIGIN,true,room);
        int facing=0,still=0,walking=0,visits=0,discover=0;
        for(int i=0;i<90*hz;i++){
            Vec2 old=world.snapshot().position();
            if(world.encounter.update(old,OWNER,OWNER,1.25,1.25,view,crop,
                    1_000_000_000L+Math.round(dt*i*1e9)))visits++;
            var frame=world.step(dt,OWNER,null,true,room);
            check(room.supportsSegment(old,frame.position()),"cut through furniture");
            check(frame.position().length()<=2&&frame.visible(),"range");
            if(frame.moving())walking++;
            else{still++;if(WalkReplay.facing(frame.position(),frame.heading(),OWNER))facing++;}
            if(world.attention().focus()==Attention.Focus.DISCOVERY)discover++;
        }
        check(walking>hz*3&&facing<still*.76&&visits>0&&discover>0,
            "permanent greeting or no exploration "+walking+" "+facing+"/"+still+" "+visits+" "+discover);
        world.attend();world.together.play();
        for(int i=0;i<2*hz;i++)world.step(dt,OWNER,null,true,room);
        check(world.attention().observer()>.95,"interaction lost");
        check(WalkReplay.facing(world.snapshot().position(),world.snapshot().heading(),OWNER),"ignored game");
    }
    private static void obstruction(){
        var world=new LiteWorld(new Random(18));
        var m=map(null);
        world.step(0,OWNER,ORIGIN,true,m);
        var points=map(new Vec2(.49,-1.15));
        check(points.room(ORIGIN,new Vec2(0,-1.25))<.10,"clearance");
        check(points.interest(ORIGIN,null)!=null,"interest");
        check(!points.supportsSegment(ORIGIN,new Vec2(.4,-1.1)),"expected obstacle");
        var range=RoamRange.DEFAULT;
        check(range.metres()==2&&range.follow()==1.75&&range.initial()==1.65,"default");
        check(RoamRange.at(-1).metres()==1.5&&RoamRange.at(40).metres()==6,"limits");
        check(new RoamRange(Double.NaN).metres()==2,"invalid radius");
        for(int i=0;i<=RoamRange.LAST;i++){
            var r=RoamRange.at(i);
            check(r.index()==i&&r.initial()<=r.preferred()&&r.preferred()<r.follow()&&r.follow()<r.metres()
                &&r.settle()>=.90&&r.settle()<r.follow(),"thresholds");
        }
    }
    public static void main(String[] args){
        obstruction();
        for(int hz:new int[]{15,30,60,90}){freedom(hz);busy(hz);}
        System.out.println("PASS range, approach, initiative, attention, observed obstacles and active play");
    }
}
