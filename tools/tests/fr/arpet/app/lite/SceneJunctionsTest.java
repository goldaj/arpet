package fr.arpet.app.lite;

import java.util.ArrayList;
import java.util.List;

public final class SceneJunctionsTest {
    private static SceneEdges.Segment line(double x,double y,double u,double v){
        return new SceneEdges.Segment(x,y,u,v,.65);
    }
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static void expect(List<SceneJunctions.Corner> corners,double x,double y,boolean tee){
        long count=corners.stream().filter(c->c.tee()==tee&&Math.hypot(c.x()-x,c.y()-y)<1).count();
        check(count==1,"Missing or duplicate junction at "+x+","+y+" among "+corners);
    }
    private static void types(){
        var a=line(4,50,80,50);
        var b=line(81,52,101,92);
        var c=line(39,47,39,12);
        var corners=SceneJunctions.find(List.of(a,b,c));
        check(corners.size()==2,"Expected a corner and a tee");
        expect(corners,80,50,false);
        expect(corners,39,50,true);
        for(var vertex:corners){
            check(vertex.first()==0,"First index");
            check(vertex.second()==(vertex.tee()?2:1),"Second index");
        }
        var reverse=SceneJunctions.find(List.of(line(39,12,39,47),line(80,50,4,50),b));
        expect(reverse,80,50,false);
        expect(reverse,39,50,true);
    }
    private static void reject(){
        var a=line(10,45,65,45);
        for(var b:List.of(
                line(60,45,107,45),  // collinear
                line(65,45,110,57),  // grazing
                line(40,20,40,120),  // X, both lines cross
                line(74,45,74,130),  // separated
                line(65,45,65,49),   // too short
                line(15,77,15,77)))  // point
            check(SceneJunctions.find(List.of(a,b)).isEmpty(),"Spurious vertex "+b);
    }
    private static void bounded(){
        var weak=new SceneEdges.Segment(35,52,35,90,.16);
        var best=line(37,50,37,90);
        var corners=SceneJunctions.find(List.of(line(10,50,100,50),weak,best));
        check(corners.size()==1&&corners.get(0).second()==2,"Keep the best support");
        var lines=new ArrayList<SceneEdges.Segment>();
        for(int i=0;i<30;i++)lines.add(line(60,4+i*6,110,4+i*6));
        lines.add(line(60,1,60,189));
        corners=SceneJunctions.find(lines);
        check(corners.size()==24&&corners.equals(SceneJunctions.find(lines)),"Bound and order");
    }
    private static void contours(){
        int w=128,h=192;
        byte[] image=new byte[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int value=x<62?40:y<82?138:192;
            if(x>=10&&x<=44&&y>=119&&y<=164)value=108;
            image[y*w+x]=(byte)value;
        }
        var lines=SceneEdges.detect(new GroundFlow.Frame(w,h,image,null,null,Double.NaN,0,null));
        var corners=SceneJunctions.find(lines);
        expect(corners,61.5,81.5,true);
        for(double x:new double[]{9.5,44.5})for(double y:new double[]{118.5,164.5})
            expect(corners,x,y,false);
    }
    public static void main(String[] args){
        types();reject();bounded();contours();
        System.out.println("Lite image corners and tees passed");
    }
}
