package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.HashMap;

public final class RoomPartsTest {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static long patch(RoomMemory m,HashMap<Long,MetricView.Sample> hits,double x,int instance,int label){
        long root=0;
        for(int i=0;i<8;i++){
            var p=new V(x+i%4*.14,.52,-1-i/4*.15);
            long k=RoomMemory.key(p);
            if(i==0)root=k;
            var s=new MetricView.Sample(p,label,.95,instance);
            hits.put(k,s);
            var c=m.cells.computeIfAbsent(k,z->new RoomMemory.Cell(p));
            c.confirm(s,1,1,1);c.confirm(s,1,2,2);
        }
        return root;
    }
    public static void main(String[] args){
        var m=new RoomMemory();
        var hits=new HashMap<Long,MetricView.Sample>();
        var a=patch(m,hits,0,1,SceneObjects.TABLE);
        var b=patch(m,hits,.70,2,SceneObjects.TABLE);
        RoomParts.assign(m,hits);
        long first=m.cells.get(a).entity,second=m.cells.get(b).entity;
        check(first!=0&&first!=second&&second!=0,"neighbours despite proximity");
        hits.clear();
        var d=patch(m,hits,-.14,6,SceneObjects.TABLE);
        RoomParts.assign(m,hits);
        check(m.cells.get(d).entity==first,"same tabletop from another side");
        hits.clear();patch(m,hits,0,4,SceneObjects.TABLE);patch(m,hits,.70,4,SceneObjects.TABLE);
        RoomParts.assign(m,hits);
        check(m.cells.get(b).entity==second,"merged mask never joins independent objects");
        hits.clear();
        long unknown=patch(m,hits,2,0,0);
        RoomParts.assign(m,hits);
        check(m.cells.get(unknown).entity!=0,"unclassified shape");
        var cell=m.cells.get(a);
        check(RoomMemory.Cell.read(cell.encode()).entity==first,"stable identity");
        var cover=new MetricView.Sample(cell.p,SceneObjects.CHAIR,.97,2);
        cell.confirm(cover,2,4,3);
        check(cell.label==SceneObjects.TABLE,"one dubious label");
        cell.confirm(cover,2,8,4);cell.confirm(cover,2,16,5);
        check(cell.label==SceneObjects.CHAIR&&cell.revision>0&&cell.entity!=first,"local change");
        check(m.cells.get(d).entity==first,"base remains");
        var dots=new ArrayList<RoomMemory.Dot>();
        for(int i=1;i<=3;i++){
            for(int j=0;j<5;j++)dots.add(new RoomMemory.Dot(new V(i+j*.12,.56,-1),SceneObjects.TABLE,
                RoomMemory.Kind.FURNITURE,.8,.67,3,1,1,i==1,i));
            if(i>1)check(RoomParts.summarize(dots).possibleMoves()==(i==2?1:0),"ambiguous relocation");
        }
        System.out.println("Parties voisines, angle, remplacement et déplacement incertain vérifiés");
    }
}
