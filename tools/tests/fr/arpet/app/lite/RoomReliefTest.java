package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.List;

public final class RoomReliefTest {
    private static RoomMemory.Dot point(double x,double y,double z,boolean weak,boolean disputed){
        return new RoomMemory.Dot(new V(x,y,z),0,RoomMemory.Kind.SURFACE,.75,weak?0:.4,weak?1:3,0,1,disputed,0);
    }
    private static RoomRelief.Model build(List<RoomMemory.Dot> samples){
        return RoomRelief.build(new RoomMemory.Preview(0,samples,new RoomMemory.Summary(samples.size(),0,0,0,0,0)));
    }
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    public static void main(String[] args){
        var points=new ArrayList<RoomMemory.Dot>();
        require(build(points).tiles().isEmpty(),"empty room");
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            if(Math.abs(x)<2&&Math.abs(z)<2)continue;
            points.add(point(.16*x,0,.16*z,false,false));
        }
        for(int x=-3;x<=3;x++)for(int z=-2;z<=2;z++)points.add(point(x*.14,.55,z*.14,true,false));
        for(int x=-5;x<=5;x++)for(int y=1;y<=6;y++)points.add(point(.15*x,.14*y,-1.2,false,false));
        points.add(point(1.5,1.1,1.5,false,true));
        var m=build(points);int floor=0,shelf=0,wall=0;
        for(var f:m.faces()){
            var a=points.get(f.a());var b=points.get(f.b());var c=points.get(f.c());
            require(!a.disputed()&&!b.disputed()&&!c.disputed(),"changed samples stay out");
            if(f.ground()){
                floor++;require(a.point().y()==0&&b.point().y()==0&&c.point().y()==0,"no riser");
                var centre=a.point().plus(b.point()).plus(c.point()).times(1./3);
                require(Math.abs(centre.x())>.18||Math.abs(centre.z())>.18,"no roof over hole");
            }else if(f.vertical())wall++;
            else{require(!f.firm(),"weak surface shown as such");shelf++;}
        }
        require(floor>60&&shelf==48&&wall==100,"three surfaces");
        require(m.captions().isEmpty(),"uncertain surface is not identified");
        for(int known:new int[]{0,2,35}){
            var labelled=new ArrayList<RoomMemory.Dot>();
            for(int x=-3;x<=3;x++)for(int z=-2;z<=2;z++){
                int label=labelled.size()<known?SceneObjects.TABLE:0;
                labelled.add(new RoomMemory.Dot(new V(x*.14,.55,z*.14),label,RoomMemory.Kind.FURNITURE,.8,.44,3,0,1,false,38));
            }
            var part=build(labelled).captions();require(part.size()==1,"one supported surface");
            require(part.get(0).text().equals(known>2?"Table ? · 55 cm":"Surface · 55 cm"),"geometry and semantics");
        }
        require(m.missing()>=1&&m.weak()>0&&m.targets().get(0).need()==RoomRelief.Need.CHANGE,"uncertainty");
        require(m.tiles().stream().anyMatch(t->t.need()==RoomRelief.Need.HOLE&&t.point().norm()<.05),"unseen centre");
        require(m.points().size()==points.size(),"no artificial points");
        var isolated=build(List.of(point(0,0,0,true,false),point(1,0,0,true,false)));
        require(isolated.faces().isEmpty()&&isolated.missing()==0,"no imaginary room boundary");
        var orbit=new RoomOrbit();orbit.size(700,900);orbit.reset(m,false);
        double extent=0;
        for(var dot:m.points()){
            float a=orbit.u(dot.point()),b=orbit.v(dot.point());
            require(a>0&&a<700&&b>0&&b<900,"all measurements in frame");
            extent=Math.max(extent,Math.max(Math.abs(a/350-1),Math.abs(b/450-1)));
        }
        require(extent>.75,"use available viewport");
        V at=points.get(8).point();
        var u=orbit.u(at);var v=orbit.v(at);
        orbit.move(u,v,u+22,v-15,2.7);
        require(Math.abs(orbit.u(at)-u-22)<.01&&Math.abs(orbit.v(at)-v+15)<.01,"zoom around fingers");
        orbit.turn(20,30);require(orbit.top(),"top");
        orbit.focus(at);require(Math.abs(orbit.u(at)-350)<1&&Math.abs(orbit.v(at)-450)<1,"focus");
        orbit.reset(m,true);require(orbit.magnification()==1&&orbit.top(),"reset");
        // In the top view six heights can project to one column. Each
        // numbered label should still take the user to its own 3D cell.
        var column=new java.util.ArrayList<RoomRelief.Tile>();
        for(int i=0;i<6;i++)column.add(new RoomRelief.Tile(new V(0,.70*i,0),RoomRelief.Need.ANGLE,1,0,1));
        var markers=new RoomMarkers(column.size());
        markers.place(column,orbit,700,900,2);
        for(int i=0;i<column.size();i++){
            float x=markers.x(i),y=markers.y(i);
            require(markers.pick(x,y,2)==i,"target tap");
            for(int j=0;j<i;j++)require(Math.hypot(x-markers.x(j),y-markers.y(j))>=50,"separate labels");
        }
        orbit.move(350,450,1250,1450,1);
        markers.place(column,orbit,700,900,2);
        require(markers.pick(350,398,2)<0,"no hidden target");
        System.out.printf("Relief · sol %d · plateau %d · paroi %d · lacunes %d%n",floor,shelf,wall,m.missing());
    }
}
