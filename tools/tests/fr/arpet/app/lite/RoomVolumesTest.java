package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;

public final class RoomVolumesTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static SurfaceAtlas.Model gate(boolean floor,boolean closed){
        var points=new ArrayList<SurfaceAtlas.Surfel>();
        var tiles=new ArrayList<Vec2>();
        for(int i=-12;i<=12;i++){
            if(!closed&&Math.abs(i)<4)continue;
            for(int j=1;j<=9;j++)points.add(new SurfaceAtlas.Surfel(new V(.145*i,.135*j,-1.45),0,3,200,false));
        }
        if(floor)for(int j=-4;j<=4;j++)for(int x=-2;x<=2;x++)tiles.add(new Vec2(x*.115,-1.45+j*.12));
        return new SurfaceAtlas.Model(200,points,tiles,List.of(),List.of(),0,0,0);
    }
    private static RoomTerrain under(double top,boolean clear,boolean leg){
        var atlas=new SurfaceAtlas();var terrain=new RoomTerrain();
        for(int j=0;j<4;j++)terrain.update(SurfaceAtlasTest.table(atlas,j,top,clear,leg));
        return terrain;
    }
    public static void main(String[] args){
        var terrain=new RoomTerrain();var m=gate(true,false);
        check(m.layout().faces().size()==2,"two supported faces");
        check(m.layout().openings().size()==1&&m.layout().openings().get(0).floor(),"floor in opening");
        check(!gate(false,false).layout().openings().get(0).floor(),"unknown not a verified passage");
        var a=new Vec2(0,-.7);var b=new Vec2(0,-2.14);
        terrain.update(gate(false,false));
        check(terrain.room(a,b)<0&&!terrain.outward(a,b),"unverified opening");
        check(terrain.room(a,new Vec2(0,-1.15))>0,"approach unknown gap");
        terrain.update(m);
        check(terrain.room(a,b)>0&&terrain.room(new Vec2(1,-.7),new Vec2(1,-2))<0,"open door vs wall");
        terrain.update(gate(true,true));
        check(terrain.room(a,b)<0,"door closed");
        check(under(.82,true,false).room(a,b)>0,"clear high table");
        check(under(.82,false,false).room(a,b)<0,"no ground under table");
        check(under(.82,true,true).room(a,b)<0,"leg in path");
        check(under(.59,true,false).room(a,b)<0,"plateau at jump height");
        var high=new SurfaceAtlas.Block(new Vec2(0,-1.4),.15,1.3,1.6,0,20);
        terrain.update(new SurfaceAtlas.Model(201,List.of(),List.of(),List.of(high),List.of(),0,0,0));
        check(terrain.room(a,b)>0,"high volume");
        System.out.println("Passage, paroi, pied et dégagement vérifiés");
    }
}
