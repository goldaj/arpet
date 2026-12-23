package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.core.Vec2;

/** Plain cabinet and a flat rug in the same colour. Only the cabinet can
 * hide a virtual fragment above the floor. No texture or semantic hint. */
public final class ParallaxBoundTest {
    private static final int W=128,H=192;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}

    private record Scene(View view,boolean[] front){}
    private static Scene view(int i,double height,boolean panel,boolean bright,boolean jitter){
        double x=.123*(i-4);
        var pose=new AnchoredPose.Pose(new Vec2(x,0),height);
        var grey=new byte[W*H];
        var basis=MotionFixture.orientation(-.24*x,Math.atan2(height-.28,1.66),0);
        var image=new GroundFlow.Frame(W,H,grey,basis,MotionFixture.CROP,height,
            1_000_000_000L+160_000_000L*i,pose.horizontal());
        var eye=SceneTriangulation.Camera.from(image,pose);
        boolean[] front=new boolean[W*H];
        for(int y=0;y<H;y++)for(int u=0;u<W;u++){
            int k=y*W+u;
            var ray=eye.ray(u,y);
            double distance=ray.y()<-.01?-height/ray.y():9;
            var floor=eye.centre().plus(ray.times(distance));
            var face=eye.centre().plus(ray.times(-1.35/ray.z()));
            boolean rug=Math.abs(floor.x())<.29&&floor.z()<-1.35&&floor.z()>-2.22;
            front[k]=panel&&Math.abs(face.x())<.29&&face.y()>=0&&face.y()<=.64;
            boolean fill=panel?front[k]:rug;
            grey[k]=(byte)((fill==bright?210:48)+(jitter?i%3*3:0));
        }
        if(jitter)eye=SceneTriangulation.Camera.from(image,
            new AnchoredPose.Pose(new Vec2(x+.02*Math.sin(i),0),height+.02*Math.cos(i)));
        return new Scene(new View(image,eye,null),front);
    }

    private static int[] measure(double height,boolean panel,boolean bright,boolean jitter){
        int good=0,bad=0,total=0;
        var sweep=new DepthSweep();
        for(int i=0;i<9;i++){
            var frame=view(i,height,panel,bright,jitter);
            var result=sweep.measure(frame.view);
            for(int j=0;j<W*H;j++){
                if(frame.front[j])total++;
                if(result.field()==null||result.field()[j]==0)continue;
                double z=(result.field()[j]&255)*DepthMatte.STEP;
                if(z>=2.6)continue;
                if(frame.front[j])good++;else bad++;
            }
        }
        return new int[]{good,bad,total};
    }

    public static void main(String[] args){
        int hit=0,bleed=0,falseFloor=0,total=0;
        for(var h:new double[]{.62,1.12,1.46})for(var bright:new boolean[]{false,true}){
            for(var jitter:new boolean[]{false,true}){
                var a=measure(h,true,bright,jitter);
                var b=measure(h,false,bright,jitter);
                hit+=a[0];bleed+=a[1];total+=a[2];falseFloor+=b[1];
                check(a[0]>500,"no foreground h="+h+" bright="+bright+" jitter="+jitter);
            }
        }
        check(hit>.30*total,"insufficient support");
        check(bleed==0&&falseFloor==0,"mask crossed edge or covered flat rug");
        System.out.printf("Upright %d/%d spill=%d rug=%d%n",hit,total,bleed,falseFloor);
    }
}
