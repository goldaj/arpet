package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Private room samples are never fixtures. These independent synthetic
 * exposures have too few matching corners for any single-frame fit. */
public final class RoomAtlasTest {
    private static void require(boolean valid,String message){if(!valid)throw new AssertionError(message);}
    private static final V P=new V(1,.4,-1);
    private static final Rigid A=new Rigid(0,1,.6,-1.2),B=new Rigid(0,-1,.3,1.8);
    private static void graph(){
        var graph=new RoomGraph();
        var mass=Map.of(1L,4L,2L,2L,3L,8L,4L,1L);
        graph.link(1,2,A);graph.link(2,3,B);
        var poses=graph.locate(mass);
        require(poses.get(1L).root()==3&&poses.get(4L).root()==4,"only connected measurements");
        require(poses.get(1L).toRoot().apply(P).minus(B.apply(A.apply(P))).norm()<1e-8,"composition");
        graph.link(1,3,B.after(A));require(graph.locate(mass).get(1L).root()==3,"consistent path");
        var bad=new RoomGraph();
        bad.link(1,2,A);bad.link(2,3,B);bad.link(1,3,A);
        bad.link(4,3,Rigid.ID);
        var split=bad.locate(mass);
        require(split.get(1L).root()!=split.get(3L).root()&&split.get(4L).root()==3&&bad.rejected()==3,
            "contradictory cycle cannot erase unrelated branch");
    }
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.4,.6,0);
    private static RoomTimeline.Capture sample(long id,long visit,long gen,int seconds,Rigid pose){
        return new RoomTimeline.Capture(id,visit,gen,seconds*1_000_000_000L,new V(.06*seconds,1.3,0),new V(0,0,-1),CROP,pose,0);
    }
    private static void timeline(){
        var path=new RoomTimeline();
        path.add(sample(1,1,1,1,A));path.add(sample(2,1,1,6,B));
        path.add(sample(3,1,2,10,B));path.add(sample(4,2,2,15,B));
        path.add(sample(5,2,2,16,B));path.add(sample(6,2,2,17,B));
        require(path.joins.size()==1,"reset, other visit and explicit conflict");
        var poses=path.joins.locate(Map.of(1L,4L,2L,9L));
        require(poses.get(1L).toRoot().apply(A.apply(P)).minus(B.apply(P)).norm()<1e-8,"local sensor axes");
    }
    private static RoomTimeline.Capture calibrate(long id,int gen,int at,double x,double h,long basis){
        return new RoomTimeline.Capture(id,1,gen,at*1_000_000_000L,new V(x,h,-.5),new V(0,0,-1),CROP,A,basis);
    }
    private static void height(){
        var old=new RoomTimeline();
        old.add(calibrate(1,7,10,1.3,1.07,0));old.add(calibrate(0,7,12,1.45,.88,0));
        old.add(calibrate(0,8,15,1.45,1.85,0));old.add(calibrate(2,8,16,1.46,1.81,0));
        require(old.recoveredHeight==1&&old.joins.size()==1,"legacy height calibration through empty observations");
        old.add(calibrate(3,9,22,.3,1.0,0));old.add(calibrate(4,11,26,.3,1.6,0));
        require(old.joins.size()==1,"reset or unseen generation");
        var now=new RoomTimeline();
        now.add(calibrate(1,1,1,0,1.7,30));now.add(calibrate(2,2,2,0,1.75,30));
        now.add(calibrate(3,3,7,0,1.65,70));now.add(calibrate(4,4,9,0,1.6,70));
        now.interrupt();now.add(calibrate(5,4,13,0,1.6,70));
        require(now.joins.size()==2&&now.recoveredHeight==0,"explicit preserved axes, resets and unreadable frames");
    }
    private static void sparse(){
        var from=new ArrayList<RoomLandmarks.Mark>();var to=new ArrayList<RoomLandmarks.Mark>();
        var random=new Random(64);
        for(int i=0;i<15;i++){
            int frame=i/3;
            var point=new V((i%5)*.49,.18+(i%3)*.2,(i/5)*.63-2);
            var desc=new PlacePrint.Feature(28,64,random.nextLong(),random.nextLong());
            var eye=new V(.135*frame,1.32,0);
            from.add(new RoomLandmarks.Mark(1,frame,eye,point,desc));
            to.add(new RoomLandmarks.Mark(2,frame+20,A.apply(eye),A.apply(point),desc));
        }
        var fit=RoomLandmarks.match(from,to);
        require(fit!=null&&fit.near(A,P,.001,.001),"sparse views");
        var duplicates=new ArrayList<>(to);
        for(var m:to)duplicates.add(new RoomLandmarks.Mark(m.source(),m.frame()+40,m.eye(),
            m.point().plus(new V(1,0,0)),m.bit()));
        require(RoomLandmarks.match(from,duplicates)==null,"repeated motif");
        var sameEye=new ArrayList<RoomLandmarks.Mark>();
        for(var m:from)sameEye.add(new RoomLandmarks.Mark(m.source(),m.frame(),P,m.point(),m.bit()));
        require(RoomLandmarks.match(sameEye,to)==null,"same viewpoint burst");
    }
    private static RoomRays.Eye bearing(long frame,V eye,V point,boolean depth){
        return new RoomRays.Eye(frame,eye,point.minus(eye).unit(),depth?point:null,depth?RoomMemory.key(point):0);
    }
    private static void bearings(){
        var hits=new ArrayList<RoomRays.Hit>();
        var missing=new ArrayList<RoomRays.Hit>();
        var inconsistent=new ArrayList<RoomRays.Hit>();
        for(int i=0;i<15;i++){
            var eye=new V(i*.08,1.42,.3);var other=new V(i*.065,1.47,.05);
            for(int j=0;j<4;j++){
                var p=new V(.2*(i%5),.18+j*.09,-.8-.2*(i/5)-.26*j);
                var a=bearing(i,eye,p,j!=0);var b=bearing(i,A.apply(other),A.apply(p),j!=1);
                hits.add(new RoomRays.Hit(a,b,j));
                missing.add(new RoomRays.Hit(a,bearing(i,A.apply(other),A.apply(p),false),j));
                var pose=i%3==0?B:A;
                inconsistent.add(new RoomRays.Hit(a,bearing(i,pose.apply(other),pose.apply(p),j!=1),j));
            }
        }
        var fit=RoomRays.solve(hits);
        require(fit!=null&&fit.near(A,P,.001,.001),"held-out ray agreement");
        require(RoomRays.solve(missing)==null,"no measured witness on the second side");
        require(RoomRays.solve(inconsistent)==null,"withheld angles disprove a plausible pose");
    }
    public static void main(String[] args){
        graph();timeline();height();sparse();bearings();
        System.out.println("Pièce · origine, chaîne, boucle incohérente, 15 points répartis, motif répété");
    }
}
