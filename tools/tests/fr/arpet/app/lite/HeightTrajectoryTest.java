package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Locale;

/** Exercise the camera delivered to the renderer. The same measured pairs
 * drive both tracks, including delayed velocity continuations after a rebase. */
public final class HeightTrajectoryTest {
    private static final long START=1_000_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static final class Path {
        final RapidTrack rapid=new RapidTrack();
        final LivePoseFusion fusion=new LivePoseFusion();
        final boolean checked;
        double peak;
        int linked;

        Path(boolean checked,double h){
            this.checked=checked;
            fusion.reset(h);
            fusion.updateImage(ZERO,START,START);
            rapid.anchor(START,new LivePoseFusion.Pose(ZERO,h));
        }
        void render(DirectFloor.Delta d,ForegroundMotion.Step carry,VerticalMotion v,double height){
            long now=d.time();
            if(checked)rapid.review(now,d,carry,v,fusion.height());
            else rapid.add(now,d,carry);
            var optical=rapid.display(now,fusion.motion,v);
            if(optical!=null)linked++;
            var camera=fusion.updateImage(ZERO,now,now,optical);
            peak=Math.max(peak,Math.abs(camera.height()-height));
        }
    }
    private static final double PERIOD=1.44;
    private static double exercise(int hz,int sign,boolean real,boolean rebase){
        double start=real?(sign<0?1.67:.67):1.42;
        var before=new Path(false,start);
        var after=new Path(true,start);
        var v=new VerticalMotion();
        int n=(int)Math.floor(PERIOD*hz),trigger=Math.max(4,hz/4),sample=-2;
        long from=START,origin=START;
        double previous=start;
        for(int i=1;i<=n;i++){
            double t=i/(double)hz;
            long at=START+Math.round(t*1e9);
            while(sample<=Math.ceil(t*100)){
                double acceleration=real?sign*.5*Math.pow(Math.PI/PERIOD,2)*Math.cos(Math.PI*sample*.01/PERIOD):0;
                v.sample(START+10_000_000L*sample,9.80665+acceleration+.058*Math.sin(sample*1.17));
                sample++;
            }
            double truth=real?start+sign*.5*(1-Math.cos(Math.PI*t/PERIOD)):start;
            if(rebase&&i==hz*4/5){
                // A new independent reference must not authenticate an
                // inertial velocity inherited from the earlier bad pair.
                var fixed=new LivePoseFusion.Pose(ZERO,real?previous:start);
                before.rapid.anchor(from,fixed);after.rapid.anchor(from,fixed);
            }
            if(i==trigger)origin=at;
            double reported=!real&&i>=trigger?previous+sign*.76/hz:truth;
            var raw=new DirectFloor.Delta(from,at,ZERO,reported/previous,240,12,.98,.15,.01);
            var carry=!real&&i>trigger?new ForegroundMotion.Step(from,at,ZERO,reported/previous,"inertia",
                at-origin,1,.1,0,0,null,false,9.80665):null;
            before.render(raw,carry,v,truth);
            after.render(raw,carry,v,truth);
            previous=reported;from=at;
        }
        if(real){
            check(after.linked==n&&before.linked==n,"legitimate crouch interrupted at "+hz);
            check(after.peak<.01&&Math.abs(after.peak-before.peak)<1e-10,"real flexion distorted");
        }else{
            check(before.peak>.30,"weak corrupt run");
            check(after.peak<.001&&after.linked==trigger-1,"false vertical velocity persisted at "+hz);
        }
        return real?after.peak:before.peak-after.peak;
    }
    public static void main(String[] args){
        double minimum=10,peak=0;int tests=0;
        for(int hz:new int[]{15,24,25,30,50,60})for(int sign:new int[]{-1,1})for(boolean rebase:new boolean[]{false,true}){
            peak=Math.max(peak,exercise(hz,sign,true,rebase));
            minimum=Math.min(minimum,exercise(hz,sign,false,rebase));
            tests+=2;
        }
        System.out.printf(Locale.ROOT,"PASS %d height trajectories, crouch peak %.3f cm, false excursion reduced by at least %.1f cm%n",
                tests,100*peak,100*minimum);
    }
}
