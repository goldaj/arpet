package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.core.Vec2;

/** Plain doors with their floor contact off screen, and freestanding
 * posts with nothing between them. The poses are supplied. */
public final class UprightSweepTest {
    private static final int W=128,H=192;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}

    private record Scene(View view,boolean[] front){}
    private enum Target{PANEL,POSTS,FRAME,GAP,PERSON,SLOTS,SMOOTH,WINDOW}
    private static Scene view(int i,Target target,boolean jitter,boolean turn,double back,double frequency){
        double x=turn?0:.104*(i-4),height=1.5;
        var pose=new AnchoredPose.Pose(new Vec2(x,0),height);
        var grey=new byte[W*H];
        var basis=MotionFixture.orientation(turn?.045*(i-4):-.43*x,.24,.055);
        var image=new GroundFlow.Frame(W,H,grey,basis,MotionFixture.CROP,height,
            1_000_000_000L+160_000_000L*i,pose.horizontal());
        var eye=SceneTriangulation.Camera.from(image,pose);
        boolean[] front=new boolean[W*H];
        byte[] kinds=new byte[W*H],confidence=new byte[W*H];
        for(int y=0;y<H;y++)for(int u=0;u<W;u++){
            int k=y*W+u;
            var ray=eye.ray(u,y);var face=eye.centre().plus(ray.times(-1.75/ray.z()));
            double at=Math.abs(face.x());
            boolean door=at<.31&&face.y()>=0&&face.y()<2.3;
            boolean post=door&&at>.245;
            boolean wall=target==Target.WINDOW||target==Target.GAP||target==Target.FRAME;
            boolean slot=target==Target.SLOTS&&face.y()>.78&&face.y()<1.32;
            front[k]=switch(target){
                case POSTS,FRAME -> post;
                case GAP,WINDOW -> !door;
                case PERSON -> false;
                default -> door&&!slot;
            };
            boolean fill=target==Target.PERSON?door:front[k];
            grey[k]=(byte)((fill?62:wall?198:156)+(jitter?i%3*3:0));
            if(fill&&(target==Target.PANEL||target==Target.SLOTS))
                grey[k]+=(byte)(8*Math.sin(face.x()*28)+5*Math.cos(face.y()*9));
            if(!fill&&target==Target.WINDOW){
                var beyond=eye.centre().plus(ray.times(-back/ray.z()));
                grey[k]+=(byte)(8*Math.sin(beyond.x()*frequency)+5*Math.cos(beyond.y()*9));
            }
            if(target==Target.PERSON&&door){kinds[k]=(byte)SceneObjects.PERSON;confidence[k]=(byte)255;}
        }
        if(jitter)eye=SceneTriangulation.Camera.from(image,
            new AnchoredPose.Pose(new Vec2(x+.013*Math.sin(i),0),height+.02*Math.cos(i)));
        return new Scene(new View(image,eye,target==Target.PERSON?
            SceneObjects.components(W,H,kinds,confidence):null),front);
    }

    private static int[] measure(Target target,boolean jitter,boolean turn,double back,double frequency){
        int good=0,bad=0,total=0;
        var sweep=new UprightSweep();
        var views=new View[9];
        for(int i=0;i<9;i++){
            var frame=view(i,target,jitter,turn,back,frequency);views[i]=frame.view;
            if(i<2)continue;
            var checks=new View[4];int n=0;
            for(int j=Math.max(0,i-5);j<i;j++)if(j!=i-2)checks[n++]=views[j];
            var layer=sweep.extend(frame.view,views[i-2],checks,n,null);
            var stats=sweep.latest();
            check(stats.time()==frame.view.camera().time(),"old review");
            int painted=0;
            for(int j=0;j<W*H;j++){
                if(frame.front[j])total++;
                if(layer==null||layer[j]==0)continue;
                painted++;
                double z=(layer[j]&255)*DepthMatte.STEP;
                if(z>=2.65)continue;
                if(frame.front[j])good++;else bad++;
            }
            check(painted==stats.pixels(),"review size");
            if(painted>0)check(stats.panels()>0&&stats.spans().length>=8,"missing edges");
        }
        sweep.clear();
        check(sweep.latest().time()==0,"stale edges on reset");
        return new int[]{good,bad,total};
    }

    public static void main(String[] args){
        for(var t:Target.values()){
            for(boolean jitter:new boolean[]{false,true}){
                var a=measure(t,jitter,false,3.45,28);
                var b=measure(t,jitter,true,3.45,28);
                check(a[1]==0,"covered a gap or a moving body: "+t);
                check(b[0]+b[1]==0,"pure rotation");
                if(t==Target.SLOTS||t==Target.PANEL)
                    check(a[0]>a[2]/10,"missing confirmed panel: "+t);
                else check(a[0]==0,"unsupported interior: "+t);
                System.out.printf("%s jitter=%s good=%d/%d bad=%d rotation=%d%n",t,jitter,a[0],a[2],a[1],b[0]+b[1]);
            }
        }
        int trials=0;
        for(int frequency=14;frequency<=74;frequency+=10){
            for(int dm=22;dm<=50;dm+=4){
                for(boolean jitter:new boolean[]{false,true}){
                    var a=measure(Target.WINDOW,jitter,false,dm*.1,frequency);
                    check(a[0]+a[1]==0,"false panel at "+dm+" dm · pattern "+frequency);
                    trials++;
                }
            }
        }
        System.out.printf("Open frames against repeated patterns · %d tests%n",trials);
    }
}
