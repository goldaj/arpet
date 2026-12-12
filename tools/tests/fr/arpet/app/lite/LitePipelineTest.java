package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Random;

/** Exercise the same worker, acceptance, fused translation and placement as LiteRenderer.
 * Times are simulated. The worker runs on its real thread. No claim about phone latency. */
public final class LitePipelineTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final double H=1.10;
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static void time(){
        CaptureTiming clock=new CaptureTiming();
        check(clock.capture(500*MS,600*MS,true)==500*MS,"lost common clock");
        check(clock.capture(500*MS,900*MS,true)==500*MS,"duplicate refreshed");
        check(clock.capture(420*MS,910*MS,true)<0,"old producer");
        check(clock.capture(600*MS,999*MS,true)<0,"old capture");
        check(clock.capture(1024*MS,1000*MS,true)==1000*MS,"small preview skew");
        check(clock.capture(1024*MS,1400*MS,true)==1000*MS,"skewed duplicate refreshed");
        check(clock.capture(1460*MS,1400*MS,true)<0,"large future timestamp accepted");
        clock.reset();
        check(clock.capture(5500*MS,1000*MS,false)==1000*MS,"unknown clock origin");
        check(clock.capture(5600*MS,1170*MS,false)==1100*MS,"delay passed as motion");
        check(clock.capture(5700*MS,1180*MS,false)==1180*MS,"new clock bound");
        float[] a={1,0,0,0,1,0,0,0,1},b={0,-1,0,1,0,0,0,0,1};
        var r=CaptureTiming.interpolate(a,b,.5);
        check(Math.abs(r[0]-Math.sqrt(.5))<1e-6&&Math.abs(r[3]+r[1])<1e-6&&
            Math.abs(r[8]-1)<1e-6,"rotation interpolation");
        System.out.println("PASS delayed, repeated and unordered frames, unknown clock and interpolated rotation");
    }
    private static void placement(){
        var v=WorldAnchorTest.basis(Math.PI/4);
        var crop=WorldAnchorTest.f(null,v,0).crop();
        var world=new LiteWorld(new Random(34));world.setMovementEnabled(false);
        var image=new PlacementView(v,crop,ZERO,H,1000*MS,4);
        check(image.place(world,FixedPlacement.CENTRE,x->true,1100*MS,4),"placement");
        Vec2 at=world.snapshot().position();
        var point=new FixedPlacement.Target(.63,.62);
        check(!image.place(world,point,x->true,1200*MS,5),"obsolete stream");
        check(!image.place(world,point,x->true,1310*MS,4),"stale tap");
        check(world.snapshot().position().equals(at),"tap moved anchor");
        var flat=WorldAnchorTest.basis(0);
        check(LiteGeometry.outside(flat,crop,new Vec2(0,-1),3).equals("plus haut"),"up");
        check(LiteGeometry.outside(flat,crop,new Vec2(0,-1),0).equals("plus bas"),"down");
        check(LiteGeometry.outside(flat,crop,new Vec2(-2,-1),H).equals("à gauche"),"left");
        check(LiteGeometry.outside(flat,crop,new Vec2(2,-1),H).equals("à droite"),"right");
        check(LiteGeometry.outside(flat,crop,new Vec2(0,1),H).equals("derrière toi"),"behind");
        var o=LiteGeometry.cameraOptics(1600,900,90,true,6.4,4.8,4,.8,.8,true);
        check(o.calibrated()&&Math.abs(o.tanX()-.64)<1e-6&&Math.abs(o.tanY()-.36)<1e-6,"active optics");
        check(!LiteGeometry.cameraOptics(1600,900,90,false,0,0,0,1,1,true).calibrated(),"unknown optics");
        System.out.println("PASS calibration, independent view lifetime, invalid taps and five off-screen directions");
    }
    private static void movement(){
        var centre=new WalkingCentre();
        centre.update(ZERO,0,1000*MS);
        check(centre.update(new Vec2(.18,0),0,1050*MS).equals(ZERO),"hand moved pedestrian");
        check(centre.update(new Vec2(.18,0),1,1100*MS).x()>0,"step ignored by centre");
        var f=new LivePoseFusion();f.reset(H);f.update(ZERO,1000*MS);
        Vec2 forward=new Vec2(0,-.7);
        check(f.observe(new AnchoredPose.Pose(ZERO,H),ZERO,1010*MS,1050*MS,12),"first fix");
        f.update(forward,1110*MS);
        check(f.observe(new AnchoredPose.Pose(new Vec2(.1,0),H),forward,1160*MS,1200*MS,12),"sideways");
        check(!f.observe(new AnchoredPose.Pose(new Vec2(1,0),H),forward,1180*MS,1200*MS,12),"jump");
        LivePoseFusion.Pose p=null;
        for(int i=0;i<42;i++)p=f.update(forward,(1200+i*20)*MS);
        check(p.horizontal().x()>.09&&p.horizontal().x()<.20&&Math.abs(p.horizontal().z())<1e-7,"stride counted twice");
        check(!f.fresh(2030*MS),"sticky confidence");
        Vec2 base=p.horizontal();
        for(int i=0;i<20;i++)p=f.update(forward.times(2),(2050+i*20)*MS);
        check(p.horizontal().x()>base.x()+.25&&Math.abs(p.horizontal().z())<1e-7,"lost sideways direction");
        f.restartStream();
        check(f.update(forward.times(3),4000*MS).horizontal().equals(p.horizontal()),"restart released a stride");
        System.out.println("PASS optical direction, no duplicate stride, expiry, bounded fallback and hand movement");
    }
    private static void sparse(){
        LivePoseFusion f=new LivePoseFusion();f.reset(H);f.update(ZERO,950*MS);
        check(f.observe(new AnchoredPose.Pose(ZERO,H),ZERO,1000*MS,1020*MS,18),"origin");
        var left=new AnchoredPose.Pose(new Vec2(-.18,0),H);
        var right=new AnchoredPose.Pose(new Vec2(.18,0),H);
        check(!f.observe(left,ZERO,1100*MS,1120*MS,8),"isolated sparse movement");
        check(!f.observe(right,ZERO,1200*MS,1220*MS,16,.021),"inconsistent noisy movement");
        check(f.update(ZERO,1230*MS).horizontal().equals(ZERO),"weak pose released");
        check(f.observe(right,ZERO,1300*MS,1320*MS,9),"second consistent sparse view");
        LivePoseFusion.Pose p=null;
        for(int i=0;i<20;i++)p=f.update(ZERO,(1320+i*20)*MS);
        check(p.horizontal().x()>.175&&p.horizontal().x()<=.18,"sparse movement not recovered or overshot");
        System.out.println("PASS conflicting sparse estimates rejected, confirmed movement retained without overshoot");
    }
    private static void poll(TrackingLoop loop,long now)throws InterruptedException{
        for(int i=0;i<5000;i++){
            loop.poll(now);
            if(loop.worker.canCapture())return;
            Thread.sleep(1);
        }
        throw new AssertionError("no analysis received");
    }
    private static void orbit(int sign)throws InterruptedException{
        TrackingLoop loop=new TrackingLoop();loop.reset(H);loop.worker.start();
        LiteWorld world=new LiteWorld(new Random(22));world.setMovementEnabled(false);
        Vec2 fixed=new Vec2(0,-H);
        check(world.placeFixed(fixed,ZERO,x->true),"fixed");
        double heading=world.snapshot().heading(),worst=0,worstScreen=0;
        var camera=loop.fusion.update(ZERO,900*MS);
        try{
            for(int i=-1;i<=90;i++){
                double angle=Math.toRadians(4*sign*Math.max(0,i));
                float c=(float)Math.cos(angle),s=(float)Math.sin(angle),q=(float)Math.sqrt(.5);
                float[] rotation={c,-s*q,s*q,s,c*q,-c*q,0,q,q},v=new float[16];
                LiteGeometry.view(rotation,0,ZERO,H,v);
                Vec2 real=new Vec2(H*Math.sin(angle),H*(Math.cos(angle)-1));
                long time=(1200L+i*150L)*MS;
                var frame=WorldAnchorTest.f(WorldAnchorTest.scene(v,real,1),v,time);
                Vec2 raw=new Vec2(0,-.7*Math.max(0,i/4)); // intentionally wrong direction
                var current=new GroundFlow.Frame(frame.width(),frame.height(),frame.grey(),v,frame.crop(),H,time,raw);
                loop.offer(current,camera);poll(loop,time+50*MS);
                check(i<0||loop.fusion.fresh(time+50*MS)&&loop.fusion.ageMillis(time+50*MS)==50,"missed pose "+i);
                for(int j=0;j<6;j++){
                    long display=time+j*25*MS;
                    camera=loop.fusion.update(raw,display,display+50*MS);
                    var owner=loop.owner(camera,Math.max(0,i/4),display+50*MS);
                    var pet=world.step(.025,owner,null,true,loop.obstacles);
                    check(pet.visible()&&pet.position().equals(fixed)&&pet.heading()==heading,"fixed anchor or heading drift");
                    if(i>=0&&j==0){
                        worst=Math.max(worst,camera.horizontal().distance(real));
                        var screen=GroundFlow.project(current,fixed.minus(camera.horizontal()));
                        check(screen!=null,"target behind lens");
                        worstScreen=Math.max(worstScreen,Math.abs((screen.x()+.5)/frame.width()-.5));
                    }
                }
            }
            System.out.printf("PASS fused orbit %+d, capture-time samples, worst %.3f m, horizontal screen error %.2f%%%n",
                sign,worst,worstScreen*100);
            check(worst<.085&&worstScreen<.045,"excessive rendered drift");
            loop.restart("test");
            var v=WorldAnchorTest.basis(Math.PI/4);
            var fresh=WorldAnchorTest.f(WorldAnchorTest.scene(v,ZERO,1),v,16000*MS);
            loop.offer(fresh,camera);poll(loop,16060*MS);
            check(loop.fusion.fresh(16060*MS)&&loop.worker.referenceIds().contains(1L),"failed recovery");
            var late=WorldAnchorTest.f(fresh.grey(),v,16300*MS);
            loop.offer(late,camera);poll(loop,16800*MS);
            check(!loop.fusion.fresh(16800*MS)&&loop.cause().equals("analyse tardive"),"stale worker result");
        }finally{loop.worker.stop();}
    }
    public static void main(String[] args)throws InterruptedException{
        time();placement();movement();sparse();orbit(1);orbit(-1);
        System.out.println("Lite pipeline contracts: 6 passed");
    }
}
