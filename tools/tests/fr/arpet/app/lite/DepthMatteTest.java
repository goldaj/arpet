package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.core.Vec2;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public final class DepthMatteTest {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static final int W=128,H=192;
    private static final long T=1_000_000_000L;
    private static final DepthSweep.Result EMPTY=new DepthSweep.Result(List.of(),0,0,0,0);
    private static DepthSweep.View sample(int label,int offset,long t,int bottom,double cameraX){
        var a=DepthSweepTest.view(0,0,0,0,0,.52);
        byte[] l=new byte[W*H],s=new byte[W*H],g=new byte[W*H];
        Arrays.fill(s,(byte)249);Arrays.fill(g,(byte)32);
        var random=new Random(4711);
        for(int y=bottom;y<151;y++)for(int x=46;x<83;x++){
            if(y<bottom+20&&x>=61&&x<=67)continue;
            int k=y*W+x+offset;
            l[k]=(byte)label;
            g[k]=(byte)(60+random.nextInt(166));
        }
        var pose=new AnchoredPose.Pose(new Vec2(cameraX,0),1.37);
        var f=new GroundFlow.Frame(W,H,g,a.image().view(),a.image().crop(),1.37,t,pose.horizontal());
        return new DepthSweep.View(f,Camera.from(f,pose),SceneObjects.components(W,H,l,s));
    }
    private static double at(DepthMatte.Frame frame,int x,int y){
        int i=(y*W+x)*2;
        if(frame==null||frame.texture().get(i+1)==0)return Double.POSITIVE_INFINITY;
        return (frame.texture().get(i)&255)*DepthMatte.STEP;
    }
    public static void main(String[] args){
        var matte=new DepthMatte(W,H);
        var human=sample(SceneObjects.PERSON,0,T,14,0);
        var range=ObjectRanges.solve(human,EMPTY,SurfaceAtlas.Model.EMPTY);
        check(range.size()==1&&range.get(0).source()==ObjectRanges.Source.FEET,"contact estimate");
        var layer=DepthMatte.build(human,EMPTY,range);
        var first=matte.project(layer,human.camera(),human.image());
        check(first!=null&&first.pixels()>3200,"coverage");
        check(at(first,64,78)<1.9&&at(first,64,78)>1,"front versus behind");
        check(at(first,64,19)>100&&at(first,54,19)<1.6,"hole between feet");
        var now=sample(SceneObjects.PERSON,6,T+250_000_000L,14,0);
        var moved=matte.project(layer,now.camera(),now.image());
        check(moved!=null&&moved.shifted()==1&&at(moved,48,70)>50&&at(moved,86,70)<2,"moving person reprojection");
        Arrays.fill(now.image().grey(),(byte)22);
        check(matte.project(layer,now.camera(),now.image())==null,"left the frame");
        var stale=sample(SceneObjects.PERSON,0,T+650_000_000L,14,0);
        check(matte.project(layer,stale.camera(),stale.image())==null,"expired person");
        var cropped=sample(SceneObjects.PERSON,0,T,0,0);
        check(ObjectRanges.solve(cropped,EMPTY,SurfaceAtlas.Model.EMPTY).get(0).source()==
            ObjectRanges.Source.CROPPED,"person upper range bound");
        var noFoot=sample(SceneObjects.CHAIR,0,T,0,0);
        check(!ObjectRanges.solve(noFoot,EMPTY,SurfaceAtlas.Model.EMPTY).get(0).usable(),"cropped chair");
        var chair=sample(SceneObjects.CHAIR,0,T,27,0);
        var r=ObjectRanges.solve(chair,EMPTY,SurfaceAtlas.Model.EMPTY);
        var cl=DepthMatte.build(chair,EMPTY,r);
        var same=matte.project(cl,chair.camera(),chair.image());
        check(at(same,64,28)>100&&at(same,56,28)<2.1,"chair legs");
        var offset=sample(SceneObjects.CHAIR,0,T+50_000_000L,27,.112);
        var rotated=matte.project(cl,offset.camera(),offset.image());
        check(at(rotated,78,80)>10&&at(rotated,42,80)<2.1,"lens movement");
        var old=sample(SceneObjects.CHAIR,0,T+900_000_000L,27,0);
        check(matte.project(cl,old.camera(),old.image())==null,"stale furniture");
        // Adjacent measured points can occlude without any label, but the
        // discontinuity to a distant wall is not itself a solid surface.
        var points=new java.util.ArrayList<DepthSweep.Point>();
        for(int x:new int[]{22,28,34})for(int y:new int[]{16,22}){
            double z=x==34?3:1.55;
            points.add(new DepthSweep.Point(x,y,new SceneTriangulation.V(0,.35,-z),z,.96,0,true));
        }
        var mesh=DepthMatte.build(chair,new DepthSweep.Result(points,6,6,.22,0),List.of());
        check(mesh.geometry()==36&&mesh.distances()[18*W+25]!=0&&mesh.distances()[18*W+30]==0,"no bridging");
        System.out.println("Occlusion · silhouette, perspective, déplacement, expiration et discontinuité contrôlés");
    }
}
