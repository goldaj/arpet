package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.*;

public final class DirectFloorTest {
    private static final long MS=1_000_000L;
    static void run(int interval,double tilt,boolean noise,boolean exposure){
        DirectFloor solve=new DirectFloor();
        double lost=0,maxMiss=0,maxError=0,se=0;
        int n=0,all=0;
        var accum=new LivePoseFusion.Pose(new Vec2(0,0),1.5);
        var prev=CrouchTest.scene(0,tilt);
        long total=0;
        double maxPath=0;
        for(int ms=0;ms<=6500;ms+=interval){
            var p=CrouchTest.scene(ms*.001,tilt);
            var im=CrouchTest.image(p,(2000L+ms)*MS,noise);
            if(exposure){
                int bright=(int)(14*Math.sin(ms*.003));
                for(int i=0;i<im.grey().length;i++)im.grey()[i]=(byte)Math.max(0,Math.min(255,bright+(im.grey()[i]&255)));
            }
            long start=System.nanoTime();
            var d=solve.track(im);
            total+=System.nanoTime()-start;
            if(ms==0){if(d!=null)throw new AssertionError();continue;}
            all++;
            if(d==null){
                lost+=interval;
                maxMiss=Math.max(maxMiss,lost);
                accum=new LivePoseFusion.Pose(accum.horizontal().plus(new Vec2(0,prev.advance()-p.advance())),
                    accum.height()+p.height()-prev.height());
            }else{
                lost=0;n++;
                var at=d.apply(new LivePoseFusion.Pose(new Vec2(0,-prev.advance()),prev.height()));
                accum=d.apply(accum);
                double error=Math.hypot(at.horizontal().distance(new Vec2(0,-p.advance())),at.height()-p.height());
                maxError=Math.max(error,maxError);se+=error*error;
                double net=Math.hypot(accum.horizontal().distance(new Vec2(0,-p.advance())),accum.height()-p.height());
                maxPath=Math.max(maxPath,net);
            }
            prev=p;
        }
        if(n<.97*all||maxMiss>120||maxError>.007||maxPath>.04)
            throw new AssertionError("Mouvement direct dégradé");
        System.out.printf(Locale.US,"Direct %d ms tilt %.0f noise %b exposure %b · %d/%d gap %.0f ms rms %.2f mm max %.2f mm net %.2f cm cost %.3f ms%n",
            interval,tilt,noise,exposure,n,all,maxMiss,1000*Math.sqrt(se/Math.max(1,n)),1000*maxError,maxPath*100,total/1e6/all);
    }
    private static void orbit(int scene){
        var track=new DirectFloor();
        var last=new Vec2(0,1.56);
        double h=1.5,max=0,rms=0;
        int n=0,miss=0,run=0;
        for(int i=0;i<=150;i++){
            double time=.033*i,u=Math.sin(Math.PI*i/150),yaw=i*.020;
            Vec2 point=new Vec2(Math.sin(yaw),Math.cos(yaw)).times(1.56-.50*u);
            double height=1.50-.66*u;
            var v=MotionFixture.orientation(yaw,Math.atan2(height-.21,point.length()),.07*Math.sin(2*time));
            var im=MotionFixture.image((2000L+i*33)*MS,point,height,v,v,scene);
            var d=track.track(im);
            if(i==0)continue;
            if(d!=null){
                run=0;
                var pose=d.apply(new LivePoseFusion.Pose(last,h));
                double error=Math.hypot(pose.horizontal().distance(point),pose.height()-height);
                rms+=error*error;max=Math.max(max,error);n++;
            }else miss=Math.max(miss,++run);
            last=point;h=height;
        }
        boolean poor=scene>=3&&scene<=6;
        if(poor&&n!=0||!poor&&(n<145||max>.008||miss>3))
            throw new AssertionError("Confiance ou précision de la scène "+scene);
        System.out.printf(Locale.US,"Orbit %d · %d/150 gap %d rms %.2f mm max %.2f mm%n",scene,n,miss,1000*Math.sqrt(rms/Math.max(1,n)),1000*max);
    }
    public static void main(String[] args){
        var floor=new DirectFloor();
        var cam=CrouchTest.scene(1,0);
        var start=CrouchTest.image(cam,1000*MS,false);
        floor.track(start);
        if(floor.track(start)!=null||floor.track(CrouchTest.image(cam,1290*MS,false))!=null)
            throw new AssertionError("Horloge sans source fiable");
        floor.reset();
        if(floor.track(start)!=null)throw new AssertionError("Paire à travers la reprise");
        for(int i=0;i<=8;i++)orbit(i);
        run(33,0,false,false);
        run(33,18,false,true);
        run(33,12,true,true);
        run(50,-15,true,true);
        run(66,10,false,true);
        run(83,0,false,false);
    }
}
