package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;

public final class DepthSweepTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static V intersect(Camera c,V ray){
        V o=c.centre();
        double floor=ray.y()<-.001?-o.y()/ray.y():999,wall=(-3.0-o.z())/ray.z();
        double top=ray.y()<-.001?(.68-o.y())/ray.y():999;
        V shelf=o.plus(ray.times(top));
        if(Math.abs(shelf.x())>.59||shelf.z()<=-2.12||shelf.z()>=-1.42)top=999;
        return o.plus(ray.times(Math.min(Math.min(floor,top),wall)));
    }
    static DepthSweep.View view(int index,int mode){
        return view(index,mode,-.42+.105*index,0,0,.50);
    }
    static DepthSweep.View view(int index,int mode,double x,double z,double yaw,double tilt){
        var pose=new AnchoredPose.Pose(new Vec2(x,z),1.37);
        int w=128,h=192;
        var grey=new byte[w*h];
        var f=new GroundFlow.Frame(w,h,grey,MotionFixture.orientation(yaw,tilt,.0),MotionFixture.CROP,
            1.37,1_000_000_000L+index*220_000_000L,pose.horizontal(),mode==3?36:0);
        var c=Camera.from(f,pose);
        byte[] labels=new byte[w*h],weights=new byte[w*h];
        Arrays.fill(weights,(byte)240);
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            int p=j*w+i;
            V spot=intersect(c,c.ray(i,j));
            double a=spot.x(),b=spot.y()*.9+spot.z();
            if(Math.abs(spot.y()-.68)<.00001&&spot.z()>-2.9)labels[p]=SceneObjects.TABLE;
            double v=127+25*Math.sin(a*98+b*7)+33*Math.cos(b*67-a*28)+
                24*Math.sin(a*b*79+14*b)+31*Math.cos(a*142+b*152)+9*Math.sin(a*b*355);
            if(mode==1)v=116;
            if(mode==2)v=127+45*Math.cos(a*106);
            if(mode==4&&i>26&&i<96){
                labels[p]=SceneObjects.PERSON;
                v=127+100*Math.sin(i+j+index*.8);
            }
            grey[p]=(byte)Math.max(0,Math.min(255,(int)v));
        }
        return new DepthSweep.View(f,c,SceneObjects.components(w,h,labels,weights));
    }

    public static void main(String[] args){
        DepthSweep stereo=new DepthSweep();
        ArrayList<Double> error=new ArrayList<>();
        int count=0,shelf=0,floor=0,wall=0;
        long cost=0;
        for(int i=0;i<=8;i++){
            var frame=view(i,0);
            long start=System.nanoTime();
            var cloud=stereo.measure(frame);
            cost+=System.nanoTime()-start;
            for(var p:cloud.points()){
                if(!p.checked())continue;
                var truth=intersect(frame.camera(),frame.camera().ray(p.x(),p.y()));
                error.add(truth.minus(p.world()).norm());
                if(Math.abs(truth.y())<.01)floor++;
                else if(p.label()==SceneObjects.TABLE)shelf++;
                else wall++;
                count++;
            }
        }
        Collections.sort(error);
        check(count>90&&shelf>20&&wall>8&&floor>15,"few points "+count+" shelf "+shelf+" wall "+wall+" floor "+floor);
        double median=error.get(count/2),p90=error.get((int)(.9*count));
        System.out.printf(java.util.Locale.ROOT,"Stereo %d checked, floor %d, tabletop %d, wall %d, median %.3f m / p90 %.3f m, %.2f ms/view%n",
            count,floor,shelf,wall,median,p90,cost/9e6);
        check(median<.055&&p90<.155,"depth error");
        stereo.clear();
        for(int i=0;i<5;i++)check(stereo.measure(view(i,0,0,0,i*.05,.48)).points().isEmpty(),"rotation only");
        for(int mode=1;mode<=4;mode++){
            stereo.clear();int found=0;
            for(int i=0;i<6;i++)for(var p:stereo.measure(view(i,mode)).points()){
                if(mode==4)check(p.x()<=26||p.x()>=96,"dynamic person entered static cloud");
                found++;
            }
            if(mode==2)check(found<count*.30,"repeated pattern "+found);
            else if(mode!=4)check(found==0,"flat or blurred");
        }
        stereo.clear();
        check(stereo.measure(view(9,0)).points().isEmpty(),"stale views");
        stereo.clear();
        var mid=view(2,0);
        var extra=stereo.measure(view(4,0),2,Arrays.asList(view(1,0),mid,mid));
        check(stereo.extraEyes()==2&&stereo.extraSamples()>0&&extra.checked()>0,"intermediate confirmation");
        stereo.clear();
        var f=mid.image();
        var other=new GroundFlow.Frame(f.width(),f.height(),f.grey(),f.view(),new LiteGeometry.Crop(1,1,.36,.72,90),
            f.heightMetres(),f.time(),f.steps(),0);
        var invalid=Arrays.asList(view(6,0),view(-7,0),view(1,3),new DepthSweep.View(other,mid.camera(),null),
            view(2,0,0,0,.05,.48));
        check(stereo.measure(view(4,0),1,invalid).points().isEmpty()&&stereo.extraEyes()==0,
            "future, stale, blur, crop or pure rotation");
    }
}
