package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.*;
import static fr.arpet.app.lite.RoomReplay.*;
import static fr.arpet.app.lite.PaperScene.*;

public final class PaperSurfaceTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void run(int route,int kind,int step){
        var h=new ArrayList<Double>();var pos=new ArrayList<Double>();var pix=new ArrayList<Double>();var ang=new ArrayList<Double>();
        var timing=new ArrayList<Double>();var solver=new PaperSurface();
        int max=0,streak=0;
        for(int i=1;i<=525;i+=step){
            var c=at(i*.033,route,true);
            var f=sheet(i,c,.0041*Math.sin(i*.041),.008*Math.cos(i*.083),kind);
            long start=System.nanoTime();
            var d=solver.find(f);
            timing.add((System.nanoTime()-start)*1e-6);
            if(d==null){max=Math.max(max,++streak);continue;}
            streak=0;
            h.add(Math.abs(d.height()-c.height())*100);
            var r=new Vec2(0,-D).minus(c.pos());
            pos.add(d.at(d.height()).distance(r)*100);
            var exact=MotionFixture.orientation(c.yaw(),c.tilt(),c.roll());
            LiteGeometry.viewFromBasis(exact,ZERO,H,exact);
            var raw=GroundFlow.project(new GroundFlow.Frame(W,B,f.grey(),exact,f.crop(),H,0,ZERO),r.times(H/c.height()));
            pix.add(Math.hypot((d.x()-(raw.x()+.5)/W)*1080,(d.y()-(raw.y()+.5)/B)*2176));
            ang.add(Math.toDegrees(Math.abs(Math.IEEEremainder(d.angle()-.44,Math.PI))));
        }
        for(var a:List.of(h,pos,pix,ang,timing))Collections.sort(a);
        System.out.printf(Locale.US,"Case %d/%d %d/%d gap%d",route,kind,h.size(),timing.size(),max);
        for(var a:List.of(h,pos,pix,ang,timing))if(!a.isEmpty())System.out.printf(Locale.US," %.2f/%.2f/%.2f",a.get(a.size()/2),a.get(a.size()*95/100),a.get(a.size()-1));
        System.out.println();
        if(kind<=5){
            check(h.size()>=timing.size()*.94&&max<=2,"Détections manquantes "+kind);
            check(h.get(h.size()*95/100)<3&&pix.get(pix.size()*95/100)<1.9,"Échelle ou centre "+kind);
        }else if(kind!=7)check(h.isEmpty(),"Faux repère "+kind);
    }
    public static void main(String[] args)throws Exception{
        for(int code:new int[]{0,1,2,3,4,5,6,7,8,9,10,11,12,20,21,22,23,24,28})run(1,code,5);
    }
}
