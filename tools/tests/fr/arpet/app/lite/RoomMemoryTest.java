package fr.arpet.app.lite;

import java.util.Arrays;
import java.util.Random;
import java.util.List;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.core.Vec2;

public final class RoomMemoryTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static final V ZERO=new V(0,0,0);
    private static final long T=1_000_000_000L;
    private static MetricView landmarks(int frame,Rigid t,boolean repetitive){
        var c=DepthSweepTest.view(frame,0).camera();
        var r=t.apply(ZERO);
        var cam=new Camera(c.time(),t.apply(c.centre()),t.apply(c.right()).minus(r),t.apply(c.up()).minus(r),
            t.apply(c.forward()).minus(r),c.cx(),c.cy(),c.fx(),c.fy());
        var keys=new PlacePrint.Feature[36];double[] depths=new double[keys.length];var rng=new Random(19);
        for(int i=0;i<keys.length;i++){
            int u=20+(i%6)*18,v=32+(i/6)*19;
            keys[i]=new PlacePrint.Feature(u,v,repetitive?0:rng.nextLong(),repetitive?0:rng.nextLong());
            depths[i]=1.06+.037*i;
        }
        return new MetricView(1,cam,MotionFixture.CROP,.038,new PlacePrint.Signature(keys),depths,new MetricView.Sample[0]);
    }
    private static MetricView wall(long t,V eye,V p,int label){
        var source=DepthSweepTest.view(0,0).camera();
        var c=new Camera(t,eye,source.right(),source.up(),source.forward(),source.cx(),source.cy(),source.fx(),source.fy());
        return new MetricView(2,c,MotionFixture.CROP,.04,new PlacePrint.Signature(new PlacePrint.Feature[0]),new double[0],
            new MetricView.Sample[]{new MetricView.Sample(p,label,.95)});
    }
    public static void main(String[] args)throws Exception{
        var stationary=new VisitContinuity();
        var reference=landmarks(3,Rigid.ID,false);
        stationary.reset(reference);
        for(int i=1;i<=28;i++){
            var eye=reference.camera();
            var still=new Camera(eye.time()+i*220_000_000L,eye.centre(),eye.right(),eye.up(),eye.forward(),
                eye.cx(),eye.cy(),eye.fx(),eye.fy());
            var blank=new MetricView(1,still,reference.crop(),.137,reference.features(),new double[36],new MetricView.Sample[0]);
            check(stationary.advance(blank),"pause with consistent bearings");
        }
        check(!stationary.advance(landmarks(48,Rigid.ID,false)),"unsupported jump");
        var rigid=new Rigid(Math.cos(.64),Math.sin(.64),1.3,-.88);
        var original=landmarks(3,Rigid.ID,false);
        var later=MetricView.decode(landmarks(3,rigid,false).encode());
        check(later.time()==original.time()&&later.generation()==1&&later.localized()==36,"metadata");
        later.depth()[4]+=1;later.depth()[12]=0;later.depth()[13]=0;
        var fit=RoomRegistration.fit(later,original);
        check(fit!=null&&fit.measured()>=30&&fit.transform().near(rigid.inverse(),later.camera().centre(),.006,.006),"rigid fit");
        var repeated=landmarks(3,Rigid.ID,true);
        check(RoomRegistration.fit(repeated,repeated)==null,"repeating pattern");
        var changed=new java.util.HashSet<Long>();
        for(int i=0;i<original.depth().length;i++)changed.add(RoomMemory.key(original.point(i)));
        var excluded=new RoomRegistration.Search(later);
        excluded.consider(4,2,original,Rigid.ID,changed);
        excluded.consider(4,3,original,Rigid.ID,changed);
        check(excluded.best()==null,"retired observations cannot localize");
        var restored=new RoomRegistration();
        var match=new RoomRegistration.Match(4,51,fit);
        check(restored.confirm(later,match)==null,"need another exposure");
        var other=landmarks(5,rigid,false);
        check(restored.confirm(other,match)==null,"need another saved view");
        check(restored.confirm(other,new RoomRegistration.Match(4,56,fit))!=null,"baseline");
        var closure=new LoopClosure();
        var correction=new LoopClosure.Return(T,new Vec2(.12,0),.02,9,7,.034);
        var pose=new AnchoredPose.Pose(new Vec2(0,0),1.60);
        closure.offer(correction);
        var next=closure.correct(pose,T+200_000_000L,true);
        check(Math.abs(next.horizontal().x()-.018)<1e-6&&next.height()==pose.height(),"gradual camera-only shift");
        closure.offer(correction);check(closure.correct(pose,T+400_000_000L,true)==pose,"no double correction");
        closure.clear();closure.offer(correction);
        check(closure.correct(pose,T*2,true)==pose,"stale return");
        var base=DepthSweepTest.view(2,0);
        var bad=new DepthSweep.View(base.image(),DepthSweepTest.view(3,0).camera(),null);
        check(MetricView.capture(0,bad,new DepthSweep.Result(List.of(),0,0,0,-1),null)==null,"same exposure");
        var map=new RoomMemory();
        V surface=new V(.1,.45,-1.30),eye=new V(0,1.35,0);
        for(int i=0;i<40;i++)map.add(wall(T+i,eye,surface,SceneObjects.TABLE),Rigid.ID,1,1);
        var cell=map.cells.get(RoomMemory.key(surface));
        check(cell.yes<1&&cell.strength()==0,"no reinforcement by burst");
        map.add(wall(T+50,new V(.94,1.2,-.25),surface,SceneObjects.TABLE),Rigid.ID,1,1);
        map.add(wall(T+52,new V(-.84,1.2,-.25),surface,SceneObjects.TABLE),Rigid.ID,1,1);
        check(cell.strength()>.4&&cell.kind()==RoomMemory.Kind.FURNITURE,"multi-angle");
        check(map.preview(T,Rigid.ID,eye,5,1,1).dots().isEmpty(),"never present the current visit as history");
        check(map.preview(T,Rigid.ID,eye,5,1,2).dots().size()==1,"prior view");
        check(map.beforeReturn(1,7_999).isEmpty(),"recent points cannot predict themselves");
        var prior=map.beforeReturn(1,9_000);
        check(map.preview(T,Rigid.ID,eye,5,9_000,1,prior).thisVisit()==1,"earlier passage after a verified loop");
        var copy=RoomMemory.Cell.read(cell.encode());check(Arrays.equals(copy.encode(),cell.encode()),"materialized state");
        double weight=cell.strength();
        map.add(wall(T+54,eye,surface.plus(eye).times(.5),0),Rigid.ID,1,1);
        map.add(wall(T+55,eye,surface,SceneObjects.PERSON),Rigid.ID,2,2);
        check(cell.strength()==weight&&map.cells.size()==2,"occlusion is not disappearance");
        for(int i=0;i<3;i++){
            var view=new V((i-1)*.84,1.00,-.25);
            V beyond=surface.plus(surface.minus(view).times(.70));
            map.add(wall(2*T+i,view,beyond,0),Rigid.ID,2,2);
            check(cell.strength()==0,"a measured contradiction suspends prediction");
            check(map.preview(T,Rigid.ID,eye,5,9_500,1,prior).thisVisit()==0,"no resurrection after a change");
        }
        check(cell.revision>0&&cell.probability()<.5,"learn removal");
        check(map.preview(2*T,Rigid.ID,eye,4,2).dots().isEmpty(),"no invented obstacle");
        for(int i=0;i<4;i++)map.add(wall(3*T+i,new V((i-1)*.78,1.1,-.28),surface,SceneObjects.TABLE),Rigid.ID,3,3);
        check(cell.strength()>0&&cell.probability()>.5,"learn reappearance");
        System.out.printf("Carte · %d accords · %.4f m · %d versions%n",fit.inliers(),fit.rms(),cell.revision+1);
    }
}
