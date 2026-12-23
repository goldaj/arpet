package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.core.Vec2;

/** A low vertical surface, a matching rug and negative controls. Check the
 * base contour pass in isolation so an existing depth cannot hide a spill. */
public final class BaseContourTest {
    private static final int W=128,H=192,SIZE=W*H;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private record Scene(View view,boolean[] front,float[] depth){}
    private enum Target { PANEL,SLOT,PERSON,RUG,STRIPES,TILES,FLOAT,THIN,LOW,FLAT }

    private static Scene view(int i,double height,Target t,boolean light,boolean jitter,boolean turn){
        double x=turn?0:.104*(i-4),z=turn?0:.025*(i-4);
        var pose=new AnchoredPose.Pose(new Vec2(x,z),height);
        var grey=new byte[SIZE];
        double yaw=turn?.05*(i-4):-.36*x,pitch=Math.atan2(height-.28,1.66);
        var orientation=MotionFixture.orientation(yaw,pitch,.024);
        var image=new GroundFlow.Frame(W,H,grey,orientation,MotionFixture.CROP,height,
            1_000_000_000L+160_000_000L*i,pose.horizontal());
        var eye=SceneTriangulation.Camera.from(image,pose);
        boolean[] front=new boolean[SIZE];
        float[] depth=new float[SIZE];
        byte[] kinds=new byte[SIZE],confidence=new byte[SIZE];
        for(int y=0;y<H;y++)for(int u=0;u<W;u++){
            int k=y*W+u;
            var ray=eye.ray(u,y);
            double distance=ray.y()<-.01?-height/ray.y():9;
            var floor=eye.centre().plus(ray.times(distance));
            depth[k]=(float)((-1.35-z)/ray.z());
            var face=eye.centre().plus(ray.times(depth[k]));
            boolean rug=Math.abs(floor.x())<.29&&floor.z()<-1.35&&floor.z()>-2.22;
            boolean panel=Math.abs(face.x())<.29&&face.y()>=0&&face.y()<=.64;
            boolean body=switch(t){
                case PANEL,PERSON -> panel;
                case LOW -> panel&&face.y()<.39;
                case SLOT -> panel&&(face.y()<.21||face.y()>.32||Math.abs(face.x())>.125);
                case FLOAT -> panel&&face.y()>.25;
                case THIN -> panel&&face.y()<.055;
                default -> false;
            };
            boolean fill=switch(t){
                case RUG,FLAT -> rug;
                case STRIPES -> rug&&Math.cos(30*floor.x())>0;
                case TILES -> floor.z()<-.65&&floor.z()>-2.4
                    &&Math.sin(17*floor.x())*Math.cos(18*floor.z())>0;
                default -> body;
            };
            grey[k]=(byte)((fill==light?196:42)+(jitter?i%3*3+(k*97+i*23)%11-5:0));
            if(t==Target.LOW||t==Target.FLAT)
                grey[k]=(byte)((fill==light?123:59)+(jitter?i%3*3+(k*97+i*23)%11-5:0));
            if(t==Target.PERSON&&body){
                kinds[k]=(byte)SceneObjects.PERSON;confidence[k]=(byte)255;
            }else front[k]=body;
        }
        if(jitter){
            var estimate=new AnchoredPose.Pose(new Vec2(x+.018*Math.sin(i),z+.013*Math.cos(2*i)),
                height+.02*Math.cos(i));
            var basis=MotionFixture.orientation(yaw+.004*Math.cos(i),pitch+.004*Math.sin(i),.024);
            var perceived=new GroundFlow.Frame(W,H,grey,basis,MotionFixture.CROP,estimate.height(),
                image.time(),estimate.horizontal());
            eye=SceneTriangulation.Camera.from(perceived,estimate);
        }
        return new Scene(new View(image,eye,t==Target.PERSON?
            SceneObjects.components(W,H,kinds,confidence):null),front,depth);
    }

    private static int[] measure(double h,Target t,boolean light,boolean jitter,boolean turn){
        int good=0,bad=0,total=0;
        var sweep=new BaseContour();
        var views=new View[9];
        for(int i=0;i<9;i++){
            var frame=view(i,h,t,light,jitter,turn);views[i]=frame.view;
            if(i<2)continue;
            var checks=new View[4];int n=0;
            for(int j=Math.max(0,i-5);j<i;j++)if(j!=i-2)checks[n++]=views[j];
            var layer=sweep.extend(frame.view,views[i-2],checks,n,null);
            var review=sweep.latest();
            check(review.time()==frame.view.camera().time(),"stale review");
            check(review.tried()<=168&&review.rechecks()<=4800&&review.spans().length<=384,"cost cap");
            int pixels=0;
            for(int k=0;k<SIZE;k++){
                if(frame.front[k])total++;
                if(layer==null||layer[k]==0)continue;
                pixels++;
                if(frame.front[k]){
                    good++;
                    check((layer[k]&255)*DepthMatte.STEP>=frame.depth[k]-.01,"occlusion in front of panel");
                }else bad++;
            }
            check(pixels==review.pixels(),"review size");
            check(pixels==0||review.columns()>0&&review.spans().length>=6,"missing diagnostic");
            if(pixels>0){
                byte[] occupied=new byte[SIZE];
                java.util.Arrays.fill(occupied,(byte)24);
                var result=sweep.extend(frame.view,views[i-2],checks,n,occupied);
                check(result==occupied&&sweep.latest().pixels()==0,"overwrote a prior measurement");
                for(byte d:occupied)check(d==24,"replaced depth");
            }
        }
        sweep.begin();
        check(sweep.latest()==BaseContour.Review.EMPTY,"reset");
        return new int[]{good,bad,total};
    }

    public static void main(String[] args){
        for(var t:Target.values()){
            int good=0,bad=0,total=0,rotation=0;
            for(var h:new double[]{.62,1.12,1.46,1.8})for(boolean light:new boolean[]{false,true}){
                for(boolean jitter:new boolean[]{false,true}){
                    var a=measure(h,t,light,jitter,false);
                    var b=measure(h,t,light,jitter,true);
                    good+=a[0];bad+=a[1];total+=a[2];rotation+=b[0]+b[1];
                }
            }
            check(bad==0&&rotation==0,"gap, floor, moving mask or pure rotation: "+t);
            if(t==Target.PANEL||t==Target.SLOT)check(good>total/10,"missing vertical surface: "+t);
            if(t==Target.LOW)check(good>total/12,"low contrast panel");
            if(t==Target.THIN)check(good==0,"ignored ground margin");
            System.out.printf("%s confirmed=%d/%d spill=%d turn=%d%n",t,good,total,bad,rotation);
        }
    }
}
