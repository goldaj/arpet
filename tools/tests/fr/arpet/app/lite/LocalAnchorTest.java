package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import fr.arpet.core.PetPose;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Regression: a seated owner moves the phone by centimetres without taking steps.
 * The pet coordinates stay locked; the estimated camera position must follow
 * the scene, not cancel those small real motions. */
public final class LocalAnchorTest {
    private static final long MS=1_000_000L;
    private static final int W=128,H=192;
    private static final double HEIGHT=1.10;
    private static final Vec2 ZERO=new Vec2(0,0),SPAWN=new Vec2(0,-1.30);
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.62,.82,90);
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static void near(double a,double b,double e){check(Math.abs(a-b)<=e,"Expected "+b+", got "+a);}
    private static GroundFlow.Frame f(byte[] image,long time,Vec2 steps){
        float[] v=new float[16];LiteGeometry.view(new float[]{1,0,0,0,1,0,0,0,1},0,ZERO,HEIGHT,v);
        return new GroundFlow.Frame(W,H,image,v,CROP,HEIGHT,time,steps);
    }
    private static byte[] image(int seed){byte[] a=new byte[W*H];new Random(seed).nextBytes(a);return a;}
    private static byte[] shift(byte[] original,int dx,int dy){
        byte[] out=new byte[original.length];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int sx=x-dx,sy=y-dy;
            if(sx>=0&&sx<W&&sy>=0&&sy<H)out[y*W+x]=original[sy*W+sx];
        }
        return out;
    }
    private static List<LocalGroundAnchor.Pair> geometry(Vec2 t,double scale,boolean outliers){
        List<LocalGroundAnchor.Pair> pairs=new ArrayList<>();
        for(int z=0;z<4;z++)for(int x=0;x<5;x++){
            Vec2 current=new Vec2((x-2)*.24,-.35-z*.31);
            pairs.add(new LocalGroundAnchor.Pair(t.plus(current.times(scale)),current));
        }
        if(outliers)for(int i=0;i<5;i++){
            Vec2 b=new Vec2(-.3+i*.15,-.6);
            pairs.add(new LocalGroundAnchor.Pair(b.plus(new Vec2(.4,.25)),b));
        }
        return pairs;
    }
    private static LocalGroundAnchor.Fit known(Vec2 t,double s){return new LocalGroundAnchor.Fit(t,s,18,20,.003);}
    private static final LivePoseFusion fusion=new LivePoseFusion();
    private static LivePoseFusion.Pose settle(AnchoredPose p,Vec2 raw,long start){
        check(fusion.observe(p.observationPose(),raw,start,start,18),"live fusion rejected reference");
        LivePoseFusion.Pose pose=null;
        for(int i=0;i<=30;i++)pose=fusion.update(raw,start,start+i*10*MS);
        return pose;
    }
    public static void main(String[] args){
        Vec2 actual=new Vec2(.024,-.017);
        var fit=LocalGroundAnchor.fit(geometry(actual,1.05,true));
        check(fit!=null,"small translation with height change rejected");
        near(fit.translation().distance(actual),0,1e-7);
        near(fit.heightRatio(),1.05,1e-7);check(fit.inliers()==20,"outliers retained");
        System.out.println("PASS centimetre translation and relative camera height with outliers");
        var line=new ArrayList<LocalGroundAnchor.Pair>();
        for(int i=0;i<12;i++){
            Vec2 p=new Vec2(.2*i,-1);line.add(new LocalGroundAnchor.Pair(p.plus(actual),p));
        }
        check(LocalGroundAnchor.fit(line)==null,"collinear floor observations accepted");
        check(LocalGroundAnchor.fit(geometry(ZERO,1.8,false))==null,"implausible height accepted");
        System.out.println("PASS reject poorly distributed points and implausible scale");
        byte[] texture=image(1928);
        var ref=f(texture,1000*MS,ZERO);
        var reference=LocalGroundAnchor.reference(ref);
        double metresPerPixel=2*CROP.tanX()*HEIGHT/W;
        for(int dx=1;dx<=8;dx++){
            var current=f(shift(texture,-dx,0),(1000+dx*120)*MS,ZERO);
            var measured=LocalGroundAnchor.estimate(reference,current,ZERO,1);
            check(measured!=null,"pixel motion "+dx+" not registered");
            near(measured.translation().x(),dx*metresPerPixel,.008);
            near(measured.translation().z(),0,.008);
            near(measured.heightRatio(),1,.012);
        }
        System.out.println("PASS real pixel pairs: cumulative 1-8 pixel motion without step events");
        var returned=LocalGroundAnchor.estimate(reference,f(texture,2300*MS,ZERO),new Vec2(.08,0),1);
        check(returned!=null,"original view not recovered");near(returned.translation().length(),0,.001);
        check(LocalGroundAnchor.estimate(reference,f(new byte[W*H],2420*MS,ZERO),ZERO,1)==null,"blank scene matched");
        System.out.println("PASS exact return to reference and rejection of missing texture");
        var tracker=new AnchorTrack();
        var seed=tracker.observe(ref);check(seed!=null&&seed.seed(),"reference seed");
        var moved=tracker.observe(f(shift(texture,-3,0),1120*MS,ZERO));
        check(moved.fit()!=null&&!moved.renew(),"small motion replaced anchor");
        var lost=tracker.observe(f(new byte[W*H],1240*MS,ZERO));
        check(lost.fit()==null&&!lost.seed(),"failed match replaced reference");
        var recovered=tracker.observe(f(texture,1360*MS,ZERO));
        check(recovered.referenceId()==seed.referenceId()&&recovered.fit()!=null,"brief loss discarded anchor");
        near(recovered.fit().translation().length(),0,.001);
        System.out.println("PASS keyframe retained across brief loss and small hand movements");
        AnchoredPose pose=new AnchoredPose();
        fusion.reset(HEIGHT);fusion.update(ZERO,1000*MS);
        pose.accept(new AnchorTrack.Observation(1,true,null,false),ref,ZERO,HEIGHT,1000*MS);
        for(int i=1;i<=5;i++){
            long now=(1000+i*400)*MS;
            Vec2 absolute=new Vec2(i*.02,0);
            pose.accept(new AnchorTrack.Observation(1,false,known(absolute,1),false),
                f(texture,now,ZERO),ZERO,HEIGHT,now);
            var p=settle(pose,ZERO,now);
            near(p.horizontal().x(),absolute.x(),.001);
        }
        // Repeat the same measurement many times, not an incremental delta.
        for(int i=0;i<15;i++){
            long now=(3200+i*350)*MS;
            pose.accept(new AnchorTrack.Observation(1,false,known(new Vec2(.10,0),1),false),f(texture,now,ZERO),ZERO,HEIGHT,now);
            near(settle(pose,ZERO,now).horizontal().x(),.10,.001);
        }
        pose.accept(new AnchorTrack.Observation(1,false,known(ZERO,1),false),ref,ZERO,HEIGHT,9000*MS);
        near(settle(pose,ZERO,9000*MS).horizontal().length(),0,.001);
        System.out.println("PASS full small-motion correction, no cumulative drift, return to origin");
        pose.accept(new AnchorTrack.Observation(1,false,known(new Vec2(.12,0),1.10),true),ref,ZERO,HEIGHT,9500*MS);
        var p=settle(pose,ZERO,9500*MS);near(p.height(),1.21,.002);near(p.horizontal().x(),.12,.001);
        pose.addReference(2,pose.observationPose());
        pose.accept(new AnchorTrack.Observation(2,false,known(new Vec2(.02,0),1),false),ref,ZERO,HEIGHT,10000*MS);
        p=settle(pose,ZERO,10000*MS);near(p.horizontal().x(),.142,.002);near(p.height(),1.21,.002);
        var atLoss=fusion.update(ZERO,11000*MS);
        near(atLoss.horizontal().distance(p.horizontal()),0,1e-8);
        var fallback=fusion.update(new Vec2(.1,0),11100*MS);
        check(fallback.horizontal().x()>p.horizontal().x()&&fallback.horizontal().x()<p.horizontal().x()+.1,"unbounded fallback");
        System.out.println("PASS exact reference handoff, height continuity and no fallback teleport");
        var world=new LiteWorld(new Random(5));
        world.step(0,ZERO,SPAWN,true);world.setMovementEnabled(false);
        pose.reset();fusion.reset(HEIGHT);fusion.update(ZERO,12000*MS);
        pose.accept(new AnchorTrack.Observation(1,true,null,false),ref,ZERO,HEIGHT,12000*MS);
        for(int i=0;i<60;i++){
            long now=(12000+i*400)*MS;
            Vec2 expected=new Vec2(.08*Math.sin(i*.2),.04*Math.cos(i*.2));
            pose.accept(new AnchorTrack.Observation(1,false,known(expected,1+.03*Math.sin(i*.2)),false),ref,ZERO,HEIGHT,now);
            p=settle(pose,ZERO,now);
            var snapshot=world.step(.1,p.horizontal(),null,true);
            check(snapshot.position().equals(SPAWN)&&!snapshot.moving(),"companion moved with camera");
            near(PetPose.from(snapshot).elevation(),0,1e-8);
            near(p.horizontal().distance(expected),0,.002);
        }
        System.out.println("PASS fixed pet remains anchored while camera translates without steps");
        System.out.println("Lite V4.2 local-anchor contracts: 8 passed");
    }
}
