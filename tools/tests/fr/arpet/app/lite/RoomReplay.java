package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.Random;

/** Reproducible, generated parquet. Simulated image times, actual Lite
 * registration, scene and rapid solvers. Truth is used only for the camera
 * raster, inertial samples and measurements, never as an optical update. */
public final class RoomReplay {
    private static final long MS=1000000L;
    // Budget time must not depend on JIT warm-up or the load on CI.
    // 35 ms triggers contact throttling and the search budget branches.
    static java.util.function.LongSupplier budgetClock(){
        long step=MS*Long.getLong("arpet.replay.stepMs",3);
        var timer=ThreadLocal.withInitial(()->new long[1]);
        return ()->timer.get()[0]+=step;
    }
    static final Vec2 ZERO=new Vec2(0,0);
    static final double H=1.56,D=1.47;
    static final int W=128,B=192;
    private static final LiteGeometry.Crop CROP=MotionFixture.CROP;
    private static final byte[] WOOD=new byte[512*512];
    static{new Random(1159).nextBytes(WOOD);}
    static double grain(double x,double y){
        int i=(int)Math.floor(x),j=(int)Math.floor(y);
        double fx=x-i,fy=y-j;
        int a=(j&511)<<9,b=((j+1)&511)<<9;
        i&=511;int r=(i+1)&511;
        return (WOOD[a+i]*(1-fx)+WOOD[a+r]*fx)*(1-fy)+(WOOD[b+i]*(1-fx)+WOOD[b+r]*fx)*fy;
    }
    static double smooth(double t){
        if(t<=0)return 0;if(t>=1)return 1;
        return .5-.5*Math.cos(t*Math.PI);
    }
    record Projection(double foot,double size){}
    // Identical lens, orientation and pixel scale for the local and assisted views.
    static Projection project(Camera c,LivePoseFusion.Pose p,GroundFlow.Frame frame){
        var target=new Vec2(0,-D);
        var view=frame.view();
        var truth=MotionFixture.orientation(c.yaw(),c.tilt(),c.roll());
        double ux=target.x()-c.pos().x(),uz=target.z()-c.pos().z();
        double x=target.x()-p.horizontal().x(),z=target.z()-p.horizontal().z();
        double d=c.height()*truth[6]-ux*truth[2]-uz*truth[10];
        double s=p.height()*view[6]-x*view[2]-z*view[10];
        double lx=(ux*truth[0]+uz*truth[8]-c.height()*truth[4])/d;
        double ly=(ux*truth[1]+uz*truth[9]-c.height()*truth[5])/d;
        double rx=(x*view[0]+z*view[8]-p.height()*view[4])/s;
        double ry=(x*view[1]+z*view[9]-p.height()*view[5])/s;
        double px=Math.hypot(lx-rx,ly-ry)*2176/(2*CROP.tanY());
        return new Projection(px,Math.abs((d-.24*truth[6])/(s-.24*view[6])-1));
    }
    record Camera(Vec2 pos,double height,double yaw,double tilt,double roll){}
    // Independent sensor profile. Select with --alt on the furniture replay.
    // Avoid tuning only for one sign of the offsets, phase or sensor delay.
    static Camera at(double t,int route){return at(t,route,false);}
    // Additional handheld trial. This perturbs the camera path, the
    // orientation measurement time and the duration of the exposure.
    // Optional optical fits may run at half rate on a busy phone.
    // Inject only scheduling, with the original captured frames intact.
    static final boolean HALF=Boolean.getBoolean("arpet.replay.half");
    static final boolean HAND=Boolean.getBoolean("arpet.handheld");
    static Camera at(double t,int route,boolean shake){
        double bend=smooth((t-1.6)/1.52)-smooth((t-4.2)/1.58);
        double h=H-.73*bend;
        double angle=.098*Math.sin(1.34*t)*bend+.72*(smooth((t-6.1)/2.35)-smooth((t-9.08)/2.6));
        if(route==1||route>=3)angle=(route==3||route==5||route==7?-1:1)*2*Math.PI*smooth((t-1.2)/15.);
        if(route==4||route==5){bend=0;h=H;}
        if(route==6||route==7){bend*=.56;h=H-.73*bend;}
        if(route==2)angle=0;
        if(route==8){
            // Deliberately slow approach, stop while low, then lift.
            bend=smooth((t-.97)/5.65)-smooth((t-8.3)/6.7);
            h=H-.55*bend;
            angle=.23*Math.sin(t*.60)*bend;
        }
        double r=D-.65*bend;
        Vec2 p=new Vec2(Math.sin(angle)*r,Math.cos(angle)*r-D);
        if(shake){
            double amplitude=smooth((t-.72)/.8)-smooth((t-14.9)/1.7);
            p=p.plus(new Vec2(.009*Math.sin(t*8.6),.007*Math.cos(t*7.7)).times(amplitude));
            h+=amplitude*.014*Math.sin(t*10.1);
            angle+=.004*amplitude*Math.sin(t*9.4);
        }
        if(shake&&HAND){
            double f=smooth((t-.8)/.83)-smooth((t-14.9)/1.44);
            p=p.plus(new Vec2(.015*Math.sin(t*6.92),.024*Math.sin(t*4.77)).times(f));
            h+=.026*Math.cos(t*6.42)*f;
            angle+=.10*Math.sin(t*2.9)*f;
            return new Camera(p,h,angle+.057*Math.cos(t*1.29),
                Math.atan2(h-.158,r)+.098*Math.sin(t*2.42)+.029*Math.sin(5.5*t)*f,
                .104*Math.sin(1.95*t)+.021*Math.sin(8.1*t)*f);
        }
        return new Camera(p,h,angle+.045*Math.sin(t*1.52),Math.atan2(h-.105,r)+.054*Math.sin(t*1.86),.074*Math.sin(1.71*t));
    }
    static long stamp(int i){return (3000L+33L*i)*MS;}
    static GroundFlow.Frame image(int i,Camera c,double yawFix,int scene){
        return image(i,c,yawFix,scene,null);
    }
    static GroundFlow.Frame image(int i,Camera c,double yawFix,int scene,RoomOcclusion box){
        double t=i*.033;
        var truth=MotionFixture.orientation(c.yaw(),c.tilt(),c.roll());
        var basis=MotionFixture.orientation(c.yaw()-.0011*t-yawFix,c.tilt()+.0017*Math.cos(t*2.7),c.roll());
        LiteGeometry.viewFromBasis(basis,ZERO,H,basis);
        Random noise=new Random(519+i);
        byte[] grey=new byte[W*B];
        // Change seam direction, width, contrast and the presence of seams.
        // Scene 8 is a continuous texture. The distant part is a moving
        // background that violates the planar model in every scene.
        double grainAngle=switch(scene){case 1,4->1.13;case 5,8->-.45;case 6,9->.07;case 7->2.28;default->.30;};
        double a=Math.cos(grainAngle),b=Math.sin(grainAngle);
        double pitch=scene>=7?.177:scene==6?.107:.138;
        for(int y=0;y<B;y++)for(int x=0;x<W;x++){
            double nx=(2*(x+.5)/W-1)*CROP.tanX(),ny=(2*(y+.5)/B-1)*CROP.tanY();
            double q=truth[6]-truth[4]*nx-truth[5]*ny;
            double px=c.pos().x()+c.height()*(truth[0]*nx+truth[1]*ny-truth[2])/q;
            double pz=c.pos().z()+c.height()*(truth[8]*nx+truth[9]*ny-truth[10])/q;
            double u=px*a-pz*b,v=px*b+pz*a;
            double d=(v+.019)/pitch,gap=Math.abs(d-Math.rint(d))*pitch;
            double row=Math.floor(d);
            double j=(u+.427*row)/1.17,side=Math.abs(j-Math.rint(j))*1.17;
            double edge=Math.exp(-Math.min(gap*gap,side*side)/.000092);
            double texture=.115*grain(u*7,v*42)+.074*grain(u*13,v*68)+.047*grain(u*54,v*42);
            double shade=143+13*Math.cos(t*1.4)+9*Math.sin(row*13.9)-43*edge+texture*(scene==2||scene==4||scene==5||scene==9?.25:1);
            if(scene==8)shade=138+texture+10*Math.sin(px*23+pz*3)+5*Math.sin(16*pz);
            if(q<.31||pz<-3.04)shade=88+25*Math.sin((x+i*.20)*.074)+16*Math.cos(.53*y);
            if(scene==3&&x<18+12*Math.sin(2.2*t)&&y>40)shade=94+noise.nextDouble()*81;
            if(scene==3&&(i==72||i==73||i==74))shade=138;
            if(box!=null)shade=box.shade(c,nx,ny,truth,q,shade);
            grey[y*W+x]=(byte)Math.round(shade+(noise.nextDouble()-.5)*5);
        }
        return new GroundFlow.Frame(W,B,grey,basis,CROP,H,stamp(i),ZERO);
    }
    static GroundFlow.Frame exposure(int i,Camera c,double yawFix,int scene,RoomOcclusion box,int route){
        var mid=image(i,c,yawFix,scene,box);
        if(!HAND||box==null||!box.sensors)return mid;
        double t=i*.033;
        var first=image(i,at(t-.010,route,true),yawFix,scene,box);
        var last=image(i,at(t+.010,route,true),yawFix,scene,box);
        byte[] l=mid.grey(),a=first.grey(),b=last.grey();
        for(int p=0;p<l.length;p++)l[p]=(byte)(((a[p]&255)+(l[p]&255)+(b[p]&255)+1)/3);
        // Exercise both signs of orientation timing error.
        var sensed=at(t+(box.alt?.004:-.006),route,true);
        var basis=MotionFixture.orientation(sensed.yaw()-.0011*t-yawFix,
            sensed.tilt()+.0017*Math.cos(t*2.7),sensed.roll());
        LiteGeometry.viewFromBasis(basis,ZERO,H,basis);
        return new GroundFlow.Frame(W,B,l,basis,CROP,H,stamp(i),ZERO);
    }
    static final class Sensors {
        private final Random random;
        private final boolean alt;
        private final boolean shake;
        Sensors(){this(false);}
        Sensors(boolean shake){this(shake,false);}
        Sensors(boolean shake,boolean alt){
            this.shake=shake;this.alt=alt;
            random=new Random(alt?1903:429);
        }
        private int sample=-22;
        void sensors(int route,TrackingLoop loop,int ms){
            for(;sample<=ms+87;sample+=shake?19:11){
                double t=sample*.001-(shake?(alt?.014:.008):0);
                var a=RoomReplay.at(t-.008,route,shake);
                var b=RoomReplay.at(t,route,shake);
                var c=RoomReplay.at(t+.008,route,shake);
                double k=1/(.008*.008);
                Vec2 accel=c.pos().plus(a.pos()).minus(b.pos().times(2)).times(k);
                long time=RoomReplay.stamp(0)+sample*MS;
                if(shake&&alt){
                    loop.fusion.motion.sample(time,accel.x()+.184*random.nextGaussian()-.058+.05*Math.sin(t*1.6),
                        accel.z()+.162*random.nextGaussian()+.036+.072*Math.cos(t*1.93));
                    loop.vertical.sample(time,9.80665+(c.height()-2*b.height()+a.height())*k+
                        .138*random.nextGaussian()-.073-.014*Math.sin(t*2.9));
                    continue;
                }
                if(shake){
                    loop.fusion.motion.sample(time,accel.x()+.164*random.nextGaussian()+.055+.064*Math.sin(t*1.7),
                        accel.z()+.151*random.nextGaussian()-.042+.048*Math.cos(t*1.3));
                    loop.vertical.sample(time,9.80665+(c.height()-2*b.height()+a.height())*k+
                        .117*random.nextGaussian()+.109+.025*Math.cos(t*2.7));
                    continue;
                }
                loop.fusion.motion.sample(time,accel.x()+.07*random.nextGaussian()+.027,accel.z()+.06*random.nextGaussian()-.031);
                loop.vertical.sample(time,9.80665+(c.height()-2*b.height()+a.height())*k+.046*random.nextGaussian()+.015);
            }
        }
    }
    record Stats(double peak,double rms,double height,double p95,double scale,int solved,int direct,int pattern,double peakPx,int conflicts,int corrections){}
    static Stats run(boolean rapid,boolean grid,int route,int scene,boolean trace)throws Exception{
        return run(rapid,grid,route,scene,trace,1,false);
    }
    // At low display rates the camera can still supply every exposure.
    // Compare both paths with exactly the same displayed frames, full
    // registration cadence, sensor bias and acquisition delay.
    static Stats run(boolean rapid,boolean grid,int route,int scene,boolean trace,int stride,boolean early)throws Exception{
        return run(rapid,grid,route,scene,trace,stride,early,null);
    }
    static Stats run(boolean rapid,boolean grid,int route,int scene,boolean trace,int stride,boolean early,
                     RoomAssist assist)throws Exception{
        return run(rapid,grid,route,scene,trace,stride,early,assist,false);
    }
    static Stats run(boolean rapid,boolean grid,int route,int scene,boolean trace,int stride,boolean early,
                     RoomAssist assist,boolean contact)throws Exception{
        return run(rapid,grid,route,scene,trace,stride,early,assist,contact,assist!=null,assist!=null);
    }
    static Stats run(boolean rapid,boolean grid,int route,int scene,boolean trace,int stride,boolean early,
                     RoomAssist assist,boolean contact,boolean sensors,boolean bridge)throws Exception{
        return run(rapid,grid,route,scene,trace,stride,early,assist,contact,sensors,bridge,null);
    }
    static Stats run(boolean rapid,boolean grid,int route,int scene,boolean trace,int stride,boolean early,
                     RoomAssist assist,boolean contact,boolean sensors,boolean bridge,RoomOcclusion box)throws Exception{
        boolean shake=box!=null&&box.sensors;
        Sensors imu=sensors?new Sensors(shake,box!=null&&box.alt):null;
        int gaps=0;
        int interval=stride==1?5:6;
        int delay=stride==1?2:stride;
        var loop=new TrackingLoop(budgetClock());loop.reset(H);
        if(grid&&contact)loop.contact.place(new Vec2(0,-D));
        var align=new DirectFloor();
        var error=new ArrayList<Double>();
        double peakPx=0;
        int conflicts=0,corrections=0;
        double worst=0,height=0,total=0,maxSize=0;
        int n=route==1||route>=3?541:369,solved=0,quick=0,pattern=0;
        var p=new LivePoseFusion.Pose(ZERO,H);
        DirectFloor.Delta delta=null;
        long directAt=-1;
        loop.worker.start();
        if(grid)loop.scene.start();
        try{
            for(int i=0;i<n;i++){
                double t=i*.033;
                long stamp=stamp(i),now=stamp+87*MS;
                if(assist!=null)assist.pace(now);
                var c=at(t,route,shake);
                if(imu!=null)imu.sensors(route,loop,i*33);
                if(rapid&&directAt>0){
                    if(box!=null&&box.guard)box.count(loop.directResult(directAt,delta,align.close(),align.probe()));
                    else loop.rapid.add(directAt,delta);
                    directAt=-1;
                }
                if(i%stride!=0){
                    if(rapid&&early){
                        delta=align.track(exposure(i,c,loop.floor.yaw(),scene,box,route));directAt=stamp;
                    }
                    continue;
                }
                if(i%interval==delay){
                    // Wall-clock watchdog only. The simulated sensor and
                    // worker budgets remain deterministic on a busy host.
                    long deadline=System.nanoTime()+10_000*MS;
                    while(grid&&loop.scene.peek(stamp(i-delay))==null&&System.nanoTime()<deadline)Thread.sleep(1);
                    while(loop.poll(now)==null){
                        if(System.nanoTime()>deadline)throw new AssertionError("Mesure manquante "+i);
                        Thread.sleep(1);
                    }
                    if(assist!=null)assist.observe(loop,stamp(i-delay),now);
                    if(loop.accepted)solved++;
                    if(box!=null&&loop.contact.recovered)box.returns++;
                    if(loop.rapidCheck!=null&&loop.rapidCheck.conflict()&&!loop.accepted)conflicts++;
                    if(loop.spacing!=null)pattern++;
                    if(loop.contact.decision.equals("corrected"))corrections++;
                    if(grid)loop.pollScene(now);
                }
                var e=!rapid?null:bridge?loop.rapid.display(stamp,loop.fusion.motion,loop.vertical):
                    loop.rapid.estimate(stamp,true);
                if(e!=null&&e.gap()!=null)gaps++;
                if(e!=null)quick++;
                p=loop.fusion.updateImage(ZERO,stamp,now,e);
                var frame=exposure(i,c,loop.floor.yaw(),scene,box,route);
                if(i==0){
                    var reference=GroundFlow.ground(frame,64,96);
                    var centre=reference==null?null:GroundFlow.project(frame,reference);
                    if(centre==null||Math.hypot(centre.x()-64,centre.y()-96)>.001)
                        throw new AssertionError("Projection de la caméra de test");
                }
                if(rapid){
                    align.allowLayers=!HALF||(i&1)==0;
                    delta=align.track(frame);directAt=stamp;
                }
                if(i%interval==0)loop.offer(frame,p);
                double dh=p.height()-c.height();
                double dx=p.horizontal().distance(c.pos());
                double drift=Math.hypot(dh,dx);
                total+=drift*drift;
                worst=Math.max(worst,drift);height=Math.max(height,Math.abs(dh));
                var projection=project(c,p,frame);
                double px=projection.foot();
                if(assist!=null)assist.grade(loop,p,c,stamp,now,frame);
                if(box!=null)box.grade(c,-c.pos().x(),-D-c.pos().z(),px);
                error.add(px);
                peakPx=Math.max(peakPx,px);
                maxSize=Math.max(maxSize,projection.size());
                if(trace&&i%10==0)System.out.printf(Locale.US,"%d t%.1f ref(%.2f %.2f %.2f) got(%.2f %.2f %.2f) d%.2f px%.0f period%.3f dy%.3f q%b %s%n",
                    i,t,c.pos().x(),c.height(),c.pos().z(),p.horizontal().x(),p.height(),p.horizontal().z(),
                    drift,px,loop.floor.spacing(),loop.spacing==null?0:loop.spacing.delta(),e!=null,loop.cause());
            }
        }finally{loop.worker.stop();if(grid)loop.scene.stop();}
        Collections.sort(error);
        var result=new Stats(worst,Math.sqrt(total/error.size()),height,error.get(error.size()*95/100),maxSize,solved,quick,pattern,peakPx,conflicts,corrections);
        System.out.printf(Locale.US,"Room %d/%d rapid=%b grid=%b RMS %.1fcm peak %.1fcm height %.1fcm foot P95 %.0fpx size %.1f%% full %d rapid %d lines %d peakFoot %.0fpx conflicts %d contact %d imu %d%n",
            route,scene,rapid,grid,result.rms*100,worst*100,height*100,result.p95,maxSize*100,solved,quick,pattern,peakPx,conflicts,corrections,gaps);
        return result;
    }
    public static void main(String[] args)throws Exception{
        int cases=args.length>0?Integer.parseInt(args[0]):0;
        int route=cases/10,scene=cases%10;
        boolean contact=java.util.Arrays.asList(args).contains("contact");
        if(java.util.Arrays.asList(args).contains("load"))
            System.setProperty("arpet.replay.stepMs","35");
        if(java.util.Arrays.asList(args).contains("imu")){
            for(boolean enabled:new boolean[]{false,true})
                run(true,true,route,scene,false,1,false,null,contact,true,enabled);
            return;
        }
        if(java.util.Arrays.asList(args).contains("assist")){
            try(var service=new RoomAssist()){
                run(true,true,route,scene,false,1,false,service,contact);
                service.report();
            }
            return;
        }
        if(java.util.Arrays.asList(args).contains("slow")){
            run(true,true,route,scene,false,3,false,null,contact);
            run(true,true,route,scene,false,3,true,null,contact);
            return;
        }
        if(args.length==1||args.length==0){
            run(false,false,route,scene,false);
            run(true,false,route,scene,false);
        }
        run(true,true,route,scene,args.length>1&&!contact,1,false,null,contact);
    }
}
