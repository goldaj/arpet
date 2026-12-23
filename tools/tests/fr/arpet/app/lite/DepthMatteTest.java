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
    // A few close points on one side of an uncertain chair should not
    // pull the full silhouette forward through a more distant floor contact.
    private static void uncertainSeat(){
        var reference=sample(SceneObjects.CHAIR,0,T,27,0);
        var c=reference.camera();
        double floor=-c.centre().y()/c.ray(64,27).y(),near=floor-.43;
        byte[] kinds=new byte[W*H],confidence=new byte[W*H];
        for(int i=0;i<kinds.length;i++){
            if(reference.mask().groups()[i]!=0){
                kinds[i]=(byte)SceneObjects.CHAIR;
                confidence[i]=(byte)((i%W>73)?228:181);
            }
        }
        var view=new DepthSweep.View(reference.image(),c,SceneObjects.components(W,H,kinds,confidence));
        var points=new java.util.ArrayList<DepthSweep.Point>();
        for(int i=0;i<5;i++){
            int y=50+7*i;
            points.add(new DepthSweep.Point(54,y,c.centre().plus(c.ray(54,y).times(near)),
                near,.96,SceneObjects.CHAIR,true));
        }
        var stereo=new DepthSweep.Result(points,points.size(),points.size(),.24,0);
        var ranges=ObjectRanges.solve(view,stereo,SurfaceAtlas.Model.EMPTY);
        var range=ranges.get(0);
        check(range.source()==ObjectRanges.Source.BOTH&&range.far()>floor,"reconcile floor and sparse points");
        var matte=DepthMatte.build(view,stereo,ranges);
        check(matte.distances()[W*63+66]==0&&matte.distances()[W*63+77]!=0,"uncertain edges");
    }

    private static double at(DepthMatte.Frame frame,int x,int y){
        int i=(y*W+x)*2;
        if(frame==null||frame.texture().get(i+1)==0)return Double.POSITIVE_INFINITY;
        return (frame.texture().get(i)&255)*DepthMatte.STEP;
    }
    private static DepthSweep.View upperBody(boolean merged,boolean arm){
        var pose=new AnchoredPose.Pose(new Vec2(0,0),1.37);
        var f=new GroundFlow.Frame(W,H,new byte[W*H],MotionFixture.orientation(0,.15,0),
            new LiteGeometry.Crop(1,1,.257,.457,0),1.37,T,pose.horizontal());
        var data=new byte[W*H];var weights=new byte[W*H];
        Arrays.fill(weights,(byte)238);
        for(int y=0;y<165;y++)for(int x=0;x<W;x++){
            if(merged&&y>35&&x>51&&x<75)continue;
            if(Math.abs(x-64)<=(arm&&y<90&&y>80?63:y<138?44:22))data[y*W+x]=15;
        }
        return new DepthSweep.View(f,Camera.from(f,pose),SceneObjects.components(W,H,data,weights));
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
        var crossing=sample(SceneObjects.PERSON,24,T+175_000_000L,14,0);
        var fast=matte.project(layer,crossing.camera(),crossing.image());
        check(fast!=null&&fast.shifted()==1&&at(fast,54,70)>20&&at(fast,92,70)<2,"wide motion");
        check(matte.project(layer,crossing.camera(),null)==null,"no stale motion without a live image");
        var body=ObjectRanges.solve(upperBody(false,false),EMPTY,SurfaceAtlas.Model.EMPTY).get(0);
        var arm=ObjectRanges.solve(upperBody(false,true),EMPTY,SurfaceAtlas.Model.EMPTY).get(0);
        var group=ObjectRanges.solve(upperBody(true,false),EMPTY,SurfaceAtlas.Model.EMPTY).get(0);
        check(body.source()==ObjectRanges.Source.SILHOUETTE&&body.at()==null&&body.far()<1.9,
            "partial person can mask but cannot steer");
        check(arm.source()==body.source()&&Math.abs(body.depth()-arm.depth())<DepthMatte.STEP,"brief outstretched arm");
        check(group.source()!=ObjectRanges.Source.SILHOUETTE,"do not fuse two people into one scale");
        var terrain=new RoomTerrain();
        terrain.objects(T,List.of(body));
        check(terrain.immediate().isEmpty(),"no unlocated person on the map");
        Arrays.fill(now.image().grey(),(byte)22);
        check(matte.project(layer,now.camera(),now.image())==null,"left the frame");
        var stale=sample(SceneObjects.PERSON,0,T+650_000_000L,14,0);
        check(matte.project(layer,stale.camera(),stale.image())==null,"expired person");
        var cropped=sample(SceneObjects.PERSON,0,T,0,0);
        check(ObjectRanges.solve(cropped,EMPTY,SurfaceAtlas.Model.EMPTY).get(0).source()==
            ObjectRanges.Source.CROPPED,"person upper range bound");
        var noFoot=sample(SceneObjects.CHAIR,0,T,0,0);
        check(!ObjectRanges.solve(noFoot,EMPTY,SurfaceAtlas.Model.EMPTY).get(0).usable(),"cropped chair");
        // RC7 on the phone: the label frequently arrives after the depth job.
        // Match an unlabelled interior against the exact silhouette, not its box.
        var late=new java.util.ArrayList<DepthSweep.Point>();
        for(int x:new int[]{54,72})for(int y:new int[]{55,76}){
            double z=1.44;
            var hit=noFoot.camera().centre().plus(noFoot.camera().ray(x,y).times(z));
            late.add(new DepthSweep.Point(x,y,hit,z,.98,0,true));
        }
        var measured=new DepthSweep.Result(late,4,4,.26,0);
        var recovered=ObjectRanges.solve(noFoot,measured,SurfaceAtlas.Model.EMPTY);
        check(recovered.get(0).source()==ObjectRanges.Source.STEREO,"same exposure with delayed class");
        check(DepthMatte.build(noFoot,measured,recovered).covered()>500,"furniture cover");
        var elsewhere=sample(SceneObjects.CHAIR,32,T,0,0);
        check(!ObjectRanges.solve(elsewhere,measured,SurfaceAtlas.Model.EMPTY).get(0).usable(),"unrelated geometry");
        uncertainSeat();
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
        var lens=chair.camera();
        var closer=new Camera(T+45_000_000L,lens.centre().plus(lens.forward().times(.32)),lens.right(),
            lens.up(),lens.forward(),lens.cx(),lens.cy(),lens.fx(),lens.fy());
        byte[] plate=new byte[W*H];
        for(int y=74;y<119;y++)for(int x=17;x<45;x++)if(x<29||x>33)plate[y*W+x]=40;
        var panels=new DepthMatte.Layer(chair,plate,new byte[W*H],1035,1035,0);
        var enlarged=matte.project(panels,closer,chair.image());
        check(enlarged!=null&&matte.magnified>45&&at(enlarged,16,96)>100,"approach preserves opening");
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
