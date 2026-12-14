package fr.arpet.app.lite;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.List;


/** Move a lens across an annotated tabletop. Repeat without any class,
 * with intermittent and delayed classification, and with lens errors.
 * No table is passed to the geometry solver as ground truth. */
public final class TableOcclusionTest {
    private static boolean hides(DepthMatte.Frame mask,DepthSweep.View view,V p){
        if(mask==null)return false;
        var c=view.camera();
        V d=p.minus(c.centre());double z=d.dot(c.forward());
        int x=(int)Math.round(c.cx()+c.fx()*d.dot(c.right())/z);
        int y=(int)Math.round(c.cy()+c.fy()*d.dot(c.up())/z);
        if(x<0||y<0||x>=mask.w()||y>=mask.h())return false;
        int n=(mask.texture().get((y*mask.w()+x)*2)&255);
        return n>0&&n*DepthMatte.STEP<z-.015;
    }
    public static void main(String[] args){
        // A plausible class and perfect camera poses over an entirely
        // uniform texture still provide no photometric depth.
        var uniform=new DepthSweep();
        for(int i=0;i<7;i++){
            var frame=DepthSweepTest.view(i,1);
            var result=uniform.measure(frame);
            if(result.challenge()!=null&&result.challenge().table(frame,frame.mask().objects().get(0))!=null)
                throw new AssertionError("texture uniforme");
        }
        for(int error=0;error<3;error++)for(int mode=0;mode<4;mode++){
            // 0: geometry only. 1: label every frame. 2: every fourth
            // exposure. 3: same rate, returned two exposures later.
            if(error>0&&mode==1)continue;
            var atlas=new SurfaceAtlas();var stereo=new DepthSweep();var display=new DepthMatte(128,192);
            DepthMatte.Layer last=null,late=null;
            DepthSweep.View pending=null;
            int fits=0,total=0,ok=0,front=0,ground=0,blocked=0,mid=0;
            for(int i=0;i<30;i++){
                double x=-.53+.066*(i<16?i:30-i);
                var raw=DepthSweepTest.view(i,0,x,0,-.08*x,.50);
                int stride=mode>=2?new int[]{1,2,1,1,1,2,1,1,4,1}[i%10]:1;
                // Per-axis errors up to 9 or 18 mm with small pitch/yaw offsets.
                double t=error*.009;
                var simulated=DepthSweepTest.view(i,0,x+t*Math.sin(1.7*i),t*Math.sin(i*.68),-.08*x+t*.37*Math.cos(2.6*i),.50+.33*t*Math.cos(i*.85));
                var opt=simulated.camera();
                var eye=new SceneTriangulation.Camera(opt.time(),opt.centre().plus(new V(0,t*Math.sin(2.5*i),0)),opt.right(),opt.up(),opt.forward(),opt.cx(),opt.cy(),opt.fx(),opt.fy());
                var view=new DepthSweep.View(raw.image(),eye,mode==1||mode==2&&i%4==0?raw.mask():null);
                var result=stereo.measure(view,stride);
                fits+=stereo.alignment.fits;
                var model=atlas.update(view.camera(),result,List.of(),view.image());
                var ranges=ObjectRanges.solve(view,result,model);
                var layer=DepthMatte.build(view,result,ranges,model);
                if(mode==3&&i%4==0){
                    pending=new DepthSweep.View(raw.image(),eye,raw.mask());
                    late=DepthMatte.build(pending,result,ObjectRanges.solve(pending,result,model),model);
                }
                if(mode==3&&i%4==2){
                    stereo.label(pending);
                    last=late;
                }else if(view.mask()!=null)last=layer;
                var mask=mode>=2&&last!=null?display.project(last,layer,view.camera(),view.image()):
                    display.project(layer,view.camera(),view.image());
                if(i<3)continue;
                if(hides(mask,view,new V(0,.24,-3)))mid++;
                if(hides(mask,view,new V(0,0,-3.15)))ground++;
                for(int j=-4;j<=4;j++)for(int k=0;k<8;k++){
                    double a=j*.05,b=.06*k+.025;
                    if(Math.hypot(a,b-.24)>.24)continue;
                    var p=new V(a,b,-2.91);
                    var ray=p.minus(view.camera().centre());
                    double z=ray.dot(eye.forward());
                    var trueRay=raw.camera().ray(eye.cx()+eye.fx()*ray.dot(eye.right())/z,
                        eye.cy()+eye.fy()*ray.dot(eye.up())/z);
                    var hit=DepthSweepTest.intersect(raw.camera(),trueRay);
                    boolean back=Math.abs(hit.y()-.68)<.01&&Math.abs(hit.z())<2.2;
                    if(back){total++;if(hides(mask,view,p))ok++;}
                    else if(hides(mask,view,p))blocked++;
                    if(hides(mask,view,new V(x*.68+a,b,-1.05)))front++;
                }
            }
            System.out.printf("Écart %d mm, mode %d, centre %d/27, ombre %d/27, corps %d/%d, devant %d, hors plateau %d%n",
                error*9,mode,mid,ground,ok,total,front,blocked);
            if(front>0||blocked>36)throw new AssertionError("découpe du premier plan");
            if(error==0&&(mid<12||ground<10||ok<total*.44))throw new AssertionError("plateau sans perturbation");
            if(error==1&&mode==3&&(mid<10||ground<10))throw new AssertionError("contour retardé");
            if(error==1&&mode==2&&(fits<8||mid<14||ground<14))throw new AssertionError("support intermittent");
        }
    }
}
