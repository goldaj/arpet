package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.*;

public final class RapidTrackTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static long stamp(int i){return (3000L+i*33)*MS;}
    private static CrouchTest.Camera scene(int i){return CrouchTest.scene(i*.033,12);}
    private static AnchoredPose.Pose truth(int i){
        var p=scene(i);
        return new AnchoredPose.Pose(new Vec2(0,-p.advance()),p.height());
    }
    private static double replay(int gapFrames,boolean use,boolean steps){
        LivePoseFusion fusion=new LivePoseFusion();
        fusion.reset(1.5);
        var chain=new RapidTrack();
        var align=new DirectFloor();
        DirectFloor.Delta last=null;
        double max=0,maxSize=0,maxPx=0,maxJump=0;
        int n=0;double sum=0;
        LivePoseFusion.Pose prev=null;
        for(int i=0;i<200;i++){
            long time=stamp(i),now=time+91*MS;
            if(i>0)chain.add(stamp(i-1),last);
            last=align.track(CrouchTest.image(scene(i),time,true));
            Vec2 raw=steps&&i>41?new Vec2(0,-.55):ZERO;
            int k=i-3; // 190 ms measurement latency including exposure
            if(k>=0&&k%5==0&&(k<40||k>=40+gapFrames)){
                var observation=truth(k);
                if(fusion.observe(observation,steps&&k>41?new Vec2(0,-.55):ZERO,stamp(k),now,18))
                    chain.anchor(stamp(k),new LivePoseFusion.Pose(observation.horizontal(),observation.height()));
            }
            var expected=truth(i);
            var quick=use?chain.estimate(time,true):null;
            if(quick!=null)n++;
            var camera=fusion.updateImage(raw,time,now,quick);
            if(!camera.equals(fusion.updateImage(raw,time,now+MS,quick)))throw new AssertionError("Double déplacement");
            double error=Math.hypot(expected.horizontal().distance(camera.horizontal()),camera.height()-expected.height());
            sum+=error*error;max=Math.max(max,error);
            var p=scene(i);
            double s=Math.sin(p.pitch()),c=Math.cos(p.pitch()),z=1.6+camera.horizontal().z();
            double d=s*camera.height()+c*z;
            double focal=2400/(2*.7);
            double actualSize=focal*.48/(d-.24*s);
            double trueSize=focal*.48/(s*(p.height()-.24)+c*(1.6-p.advance()));
            double actualY=focal*(camera.height()*c-z*s)/d;
            double trueY=focal*(p.height()*c-(1.6-p.advance())*s)/(s*p.height()+c*(1.6-p.advance()));
            maxPx=Math.max(maxPx,Math.hypot(actualY-trueY,focal*camera.horizontal().x()/d));
            maxSize=Math.max(maxSize,Math.abs(actualSize/trueSize-1));
            if(prev!=null)maxJump=Math.max(maxJump,Math.hypot(camera.horizontal().distance(prev.horizontal()),camera.height()-prev.height()));
            prev=camera;
        }
        System.out.printf(Locale.US,"Rapid %s step %b missing %d · %d frames · RMS %.2f cm peak %.2f cm contact %.1f px scale %.2f%% jump %.2f cm%n",
            use?"yes":"no",steps,gapFrames,n,100*Math.sqrt(sum/200),100*max,maxPx,100*maxSize,100*maxJump);
        return max;
    }
    private static void controls()throws Exception{
        var rapid=new RapidTrack();
        var frame=new LivePoseFusion.Pose(ZERO,1.);
        rapid.anchor(stamp(0),frame);
        for(int i=1;i<=16;i++)rapid.add(stamp(i),new DirectFloor.Delta(stamp(i-1),stamp(i),new Vec2(.01,0),1,400,9,.91,.30,.05));
        rapid.anchor(stamp(10),new LivePoseFusion.Pose(new Vec2(.14,0),1.));
        if(Math.abs(rapid.estimate(stamp(16),false).pose().horizontal().x()-.20)>1e-6)throw new AssertionError("Correction en retard");
        var exact=rapid.estimate(stamp(16),false);
        var wrong=new AnchoredPose.Pose(new Vec2(.61,0),1.);
        var normal=new AnchoredPose.Pose(new Vec2(.18,0),1.);
        var check=RapidTrack.compare(exact,wrong,stamp(16),false);
        if(check==null||!check.conflict()||Math.abs(check.horizontal()-.41)>.0001||
                RapidTrack.compare(exact,normal,stamp(16),false).conflict())throw new AssertionError("Décalage sur motif répété");
        var loose=new AnchoredPose.Pose(new Vec2(.325,0),1.);
        if(!RapidTrack.compare(exact,loose,stamp(16),false).conflict()||
                RapidTrack.compare(exact,loose,stamp(16),true).conflict()||
                !RapidTrack.compare(exact,wrong,stamp(16),true).conflict())
            throw new AssertionError("Marge de retour sur référence");
        var weak=new RapidTrack.Estimate(frame,stamp(10),stamp(16),5,.72);
        var late=new RapidTrack.Estimate(frame,stamp(1),stamp(16),15,.97);
        var single=new RapidTrack.Estimate(frame,stamp(15),stamp(16),1,.97);
        for(var e:new RapidTrack.Estimate[]{weak,late,single,null})
            if(RapidTrack.compare(e,wrong,stamp(16),false)!=null)throw new AssertionError("Veto sans chaîne vérifiée");
        if(RapidTrack.compare(rapid.estimate(stamp(17),true),wrong,stamp(17),false)!=null)
            throw new AssertionError("Veto d’une extrapolation");
        rapid.add(stamp(17),null);
        if(rapid.estimate(stamp(17),true)!=null||rapid.estimate(stamp(29),true)!=null)throw new AssertionError("Rejet ignoré");
        rapid.reset();
        if(rapid.estimate(stamp(12),false)!=null)throw new AssertionError("Changement de flux");
        var fusion=new LivePoseFusion();
        fusion.reset(1.50);fusion.updateImage(ZERO,stamp(0),stamp(0)+50*MS);
        fusion.observe(new AnchoredPose.Pose(ZERO,1.50),ZERO,stamp(1),stamp(1)+40*MS,16);
        for(int i=2;i<=8;i++){
            var seen=new LivePoseFusion.Pose(new Vec2(0,-i*.013),1.5-i*.018);
            fusion.updateImage(ZERO,stamp(i),stamp(i)+50*MS,new RapidTrack.Estimate(seen,stamp(1),stamp(i),i-1,.88));
        }
        var stop=fusion.at(ZERO);
        for(int i=9;i<=30;i++){
            var p=fusion.updateImage(ZERO,stamp(i),stamp(i)+50*MS);
            if(!p.equals(stop))throw new AssertionError("Retour à la vieille mesure après perte "+i);
        }
        var worker=new DirectWorker();
        worker.start();
        try{
            for(int i=0;i<4;i++){
                var f=CrouchTest.image(scene(i+28),stamp(i),false);
                if(!worker.offer(f)||worker.offer(f))throw new AssertionError("Doublon");
                long deadline=System.nanoTime()+5000*MS;
                DirectWorker.Result r;
                while((r=worker.poll())==null&&System.nanoTime()<deadline)Thread.sleep(1);
                if(r==null||r.failed()||r.time()!=stamp(i)||(r.delta()==null)!=(i%2==0))throw new AssertionError("Résultat direct "+i);
                if(i==1)worker.clear();
            }
        }finally{worker.stop();}
    }
    public static void main(String[] args)throws Exception{
        controls();
        for(int gap:new int[]{0,30,40}){
            double old=replay(gap,false,false),fast=replay(gap,true,false);
            if(fast>.021||fast>.30*old)throw new AssertionError("Perte de suivi en flexion");
            if(gap==40&&replay(gap,true,true)>.021)throw new AssertionError("Pas compté deux fois");
        }
    }
}
