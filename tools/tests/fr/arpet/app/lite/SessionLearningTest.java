package fr.arpet.app.lite;

import java.util.Arrays;
import java.util.Random;
import fr.arpet.app.lite.SessionLearning.Task;

public final class SessionLearningTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static SessionLearning.Trial predict(SessionLearning model,Task k,double x){
        return model.predict(k,.48,x,0,0,0,0,0,0,0);
    }
    public static void main(String[] args){
        var from=new fr.arpet.core.Vec2(0,0);
        var goal=new fr.arpet.core.Vec2(0,-.6);
        var floor=java.util.List.of(
            new SurfaceAtlas.Surfel(new SceneTriangulation.V(0,0,-.2),0,3,200,true,40,200),
            new SurfaceAtlas.Surfel(new SceneTriangulation.V(0,0,-.4),0,3,200,true,40,200));
        check(RoomMap.evidence(floor,200,from,goal)==0,"a prediction cannot confirm its own trip");
        check(RoomMap.evidence(floor,160,from,goal)==1,"later ground");
        var room=new RoomMap(new ObstacleMemory());var walks=new SessionLearning();walks.begin();room.learning=walks;
        var empty=java.util.List.<fr.arpet.core.Vec2>of();
        room.terrain.update(new SurfaceAtlas.Model(50,java.util.List.of(),empty,java.util.List.of(),java.util.List.of(),0,0,0));
        room.travel(160,from,goal,true,false);
        var end=new fr.arpet.core.Vec2(0,-.34);
        room.travel(280_000_000L,end,null,false,false);
        check(room.waitingTrips()==1&&walks.audit(Task.ROUTE).walks()==0,"no proof at the stop");
        room.terrain.update(new SurfaceAtlas.Model(340_000_000L,floor,empty,java.util.List.of(),java.util.List.of(),0,0,0));
        room.travel(360_000_000L,end,null,false,false);
        room.travel(400_000_000L,end,null,false,false);
        check(room.waitingTrips()==0&&walks.audit(Task.ROUTE).completed()==1&&room.delayed==1,"one later answer");
        room.travel(500_000_000L,from,goal,true,false);
        room.travel(820_000_000L,end,null,false,false);
        room.terrain.update(new SurfaceAtlas.Model(1_000_000_000L,floor,empty,java.util.List.of(),java.util.List.of(),0,0,0));
        room.travel(1_080_000_000L,end,null,false,false);
        room.travel(2_900_000_000L,end,null,false,false);
        check(walks.audit(Task.ROUTE).walks()==1&&room.expiredTrips==1,"stale evidence is not a label");
        var m=new SessionLearning();m.begin();
        for(Task task:Task.values()){
            check(m.score(task).examples()==0,"independent heads");
            Random random=new Random(31);
            for(int i=0;i<420;i++){
                double x=random.nextBoolean()?1:-1;
                var t=predict(m,task,x);
                if(i<24)check(t.used()==t.base(),"shadow first");
                m.observe(t,x>0);
            }
            var s=m.score(task);
            var audit=m.audit(task);
            check(audit.outcomes()==420&&audit.usedLoss()<audit.baseLoss()&&audit.applied()==s.applied(),"as used "+task);
            check(s.examples()==420&&s.candidate()<s.baseline()&&s.applied()>20,"score future outcomes "+task);
            check(predict(m,task,1).used()>.68&&predict(m,task,-1).used()<.30,"rank "+task);
        }
        byte[] copy=m.encode();
        var other=new SessionLearning();
        check(copy.length<600&&other.restore(copy)&&Arrays.equals(other.encode(),copy),"compact state");
        copy[50]^=33;
        check(!other.restore(copy)&&!other.restore(new byte[16])&&Arrays.equals(m.encode(),other.encode()),"invalid does not replace state");
        var q=predict(other,Task.ROUTE,1);other.enable(false);
        check(!other.observe(q,true)&&predict(other,Task.ROUTE,1)==null,"disabled");
        other.enable(true);check(!other.observe(q,true),"stale response");
        other.begin();check(other.sessions()==2,"distinct visits");
        for(int i=0;i<2200;i++){
            int sign=(i&1)==0?1:-1;
            other.observe(predict(other,Task.TRACK,sign),sign<0);
        }
        check(predict(other,Task.TRACK,-1).used()>.68,"relearn reversed reliability");
        var trip=predict(other,Task.ROUTE,1);check(other.walk(trip,true),"walk observed");
        var seen=other.audit(Task.ROUTE);
        check(seen.walks()==1&&seen.completed()==1&&!other.walk(predict(other,Task.PLACE,1),true),"walk separated");
        var expired=predict(other,Task.TRACK,1);other.begin();
        check(!other.observe(expired,true)&&other.audit(Task.ROUTE).walks()==0,"no crossing sessions");
        var stale=predict(other,Task.DETECT,1);
        other.reset();
        check(!other.observe(stale,true)&&Arrays.equals(other.encode(),new SessionLearning().encode()),"forget");
        var a=new VisualForecast();a.learning=other;
        for(int i=0;i<20;i++)a.observe(1_000_000_000L+160_000_000L*i,i%3==0,7,10,.015,.04,1,16,true,8,14,.01);
        check(other.score(Task.TRACK).examples()==19,"next observation only");
        a.observe(8_000_000_000L,true,7,10,.015,.04,1,16,true,8,14,.01);
        check(other.score(Task.TRACK).examples()==19,"gap not a label");
        var learner=new SpatialLearning(other);
        var engine=new DepthSweep();var atlas=new SurfaceAtlas();atlas.learning=learner;
        var prior=SurfaceAtlas.Model.EMPTY;
        for(int i=0;i<9;i++){
            var view=DepthSweepTest.view(i,0);
            var depth=engine.measure(view);
            learner.observe(view,depth,prior);
            if(i==0)check(other.score(Task.DETECT).examples()==0,"no immediate feedback");
            prior=atlas.update(view.camera(),depth,java.util.List.of(),view.image());
        }
        check(other.score(Task.DETECT).examples()>0,"independent confirmation");
        System.out.println("Modèles par session · "+copy.length+" octets");
    }
}
