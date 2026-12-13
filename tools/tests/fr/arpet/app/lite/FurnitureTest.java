package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Random;

public final class FurnitureTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static final Vec2 start=new Vec2(.61,-1.23),owner=new Vec2(0,0),under=new Vec2(0,-1.47);
    private static RoomMap map(){
        var ground=new RoomMap(new ObstacleMemory());
        var atlas=new SurfaceAtlas();
        for(int i=0;i<4;i++)ground.terrain.update(SurfaceAtlasTest.table(atlas,i,.835,true,false));
        return ground;
    }
    private static ObjectRanges.Range walker(Vec2 at){
        return new ObjectRanges.Range(new SceneObjects.Shape(1,SceneObjects.PERSON,1200,12,23,72,102,.92),
            1.4,.15,.87,at,.48,ObjectRanges.Source.FEET,0);
    }
    public static void main(String[] args){
        var m=map();
        check(m.familiarity(under)>.6&&m.familiarity(owner)==0,"positive floor evidence");
        check(m.refuge(start,p->true)!=null&&m.refuge(start,p->false)==null,"route to shelter");
        int visited=0;
        for(int i=0;i<24;i++){
            var world=new LiteWorld(new Random(i));
            world.step(.02,owner,start,true,m);
            for(int j=0;j<600&&world.visits()==0;j++){
                Vec2 old=world.snapshot().position();
                var s=world.step(.025,owner,start,true,m);
                check(s.position().distance(old)<.057,"jump");
            }
            if(world.visits()>0){
                visited++;
                check(world.snapshot().position().distance(under)<.04&&world.snapshot().state()==PetController.State.REST
                    &&world.refuge().kind()==Ground.Navigation.Shelter.UNDER_TABLE,"rest");
            }
            world.setMovementEnabled(false);
            var fixed=world.snapshot();
            for(int j=0;j<16;j++)world.step(.025,start,under,true,m);
            check(fixed.position().equals(world.snapshot().position())&&fixed.heading()==world.snapshot().heading()
                    &&world.refuge()==null,"fixed");
        }
        check(visited>20,"shelter not actually used "+visited);
        m.terrain.objects(1_600_000_000L,List.of(walker(new Vec2(-.33,-1.4))));
        m.terrain.objects(1_810_000_000L,List.of(walker(new Vec2(-.02,-1.4))));
        check(!m.canOccupy(under)&&!m.canOccupy(new Vec2(.69,-1.4)),"predicted path");
        check(!m.supportsSegment(new Vec2(-1,-1.3),new Vec2(1,-1.3)),"walking through a person");
        check(m.refuge(start,p->true)==null,"occupied shelter");
        m.expire(2_520_000_000L);
        check(m.canOccupy(under)&&m.refuge(start,p->true)!=null,"expired person but retained surface");
        m.expire(4_000_000_000L);
        check(m.refuge(start,p->true)==null&&m.familiarity(under)==0,"lost topology");
        var chair=new Vec2(.8,-1.35);
        var side=new Vec2(.28,-1.35);
        m.terrain.update(new SurfaceAtlas.Model(5_000_000_000L,List.of(),List.of(side,side),
            List.of(new SurfaceAtlas.Block(chair,.12,0,.49,9,5_000_000_000L)),List.of(),0,0,0));
        var spot=m.refuge(new Vec2(-.19,-1.35),p->true);
        check(spot!=null&&spot.at().distance(side)<.03&&spot.kind()==Ground.Navigation.Shelter.BY_SEAT,"flank");
        System.out.println("Abri rejoint "+visited+"/24 · pied, personne, disparition, canapé et verrou contrôlés");
    }
}
