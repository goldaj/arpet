package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Paired replay at the recorded image cadence. One slow optical request
 * every three exposures, immediate delivery of the preceding rapid result.
 * Use only timestamps, light, orientation, accelerometer and first height.
 * Ground truth after the first frame is exclusively a scoring input. */
public final class InertialReplay {
    private static final long LAG=24_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private record Reading(long time,double x,double y,double z){}
    private static List<Reading> read(Path file)throws IOException{
        long size=Files.size(file);
        if(size%32!=0||size<120*32||size>18000*32)throw new IOException("Format IMU");
        var rows=new ArrayList<Reading>();
        long previous=-1;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
            for(long i=0;i<size/32;i++){
                var r=new Reading(in.readLong(),in.readDouble(),in.readDouble(),in.readDouble());
                if(r.time()<=previous||!Double.isFinite(r.x()+r.y()+r.z()))throw new IOException("Mesure IMU");
                previous=r.time();rows.add(r);
            }
        }
        return rows;
    }
    private static double q(List<Double> values,double p){
        if(values.isEmpty())return Double.NaN;
        Collections.sort(values);
        return values.get((int)(p*(values.size()-1)));
    }
    private static GroundFlow.Frame rebase(GroundFlow.Frame source,double initialHeight){
        var v=source.view().clone();
        for(int k=0;k<3;k++)v[12+k]=(float)(-initialHeight*v[4+k]);
        return new GroundFlow.Frame(source.width(),source.height(),source.grey(),v,source.crop(),
                initialHeight,source.time(),ZERO);
    }
    private static void run(String name,List<RgbdReplay.Sample> views,List<Reading> sensor,boolean enabled)
            throws InterruptedException{
        var first=views.get(0).camera().centre();
        double h=first.y();
        if(h<.40||h>2.40)throw new IllegalArgumentException("Hauteur initiale hors plage");
        var loop=new TrackingLoop(()->0L);
        if(!enabled)loop.rapid.planes.disable();
        loop.reset(h);loop.worker.start();
        var front=new DirectFloor();
        var errors=new ArrayList<Double>();var changes=new ArrayList<Double>();
        int j=0,large=0,skips=0,shallow=0,scaled=0,local=0;
        Vec2 prior=null;double rise=0,end=0;long stamp=0;
        try{
            for(int i=0;i<views.size();i++){
                var s=views.get(i);
                var frame=rebase(s.view().image(),h);
                long t=frame.time(),now=t+LAG;
                while(j<sensor.size()&&sensor.get(j).time()<=now){
                    var r=sensor.get(j++);
                    loop.fusion.motion.sample(r.time(),r.x(),r.z());
                    loop.vertical.sample(r.time(),r.y());
                }
                var d=front.track(frame);
                loop.directResult(t,d,front.close(),front.probe());
                if(loop.rapid.planes.applied&&loop.rapid.heightCheck.result==RapidHeightCheck.Result.NONE){
                    scaled++;if(front.probe()!=null)shallow++;
                }
                var rapid=loop.rapid.display(t,loop.fusion.motion,loop.vertical);
                var pose=loop.fusion.updateImage(ZERO,t,now,rapid);
                if(i%3==0){
                    loop.offer(frame,pose);
                    VisualWorker.Measurement measurement=null;
                    // Wall-clock watchdog only, the simulated clocks are constant.
                    for(int k=0;k<3500&&(measurement=loop.poll(now))==null;k++)Thread.sleep(1);
                    if(measurement==null)throw new AssertionError("Mesure absente");
                    if(loop.motionSurface!=null&&loop.accepted)local++;
                }
                var truth=s.camera().centre();
                Vec2 offset=pose.horizontal().minus(new Vec2(truth.x()-first.x(),truth.z()-first.z()));
                double height=pose.height()-truth.y();
                if(prior!=null){
                    if(t-stamp>105_000_000L)skips++;
                    else{
                        double error=100*Math.hypot(offset.distance(prior),height-rise);
                        changes.add(error);if(error>5)large++;
                    }
                }
                end=100*Math.hypot(offset.length(),height);
                errors.add(end);prior=offset;rise=height;stamp=t;
            }
        }finally{loop.worker.stop();}
        System.out.printf(Locale.ROOT,
            "%s enabled=%b n=%d scaled=%d shallow=%d local=%d gaps=%d p50cm=%.3f p95cm=%.3f endcm=%.3f delta50cm=%.3f delta95cm=%.3f over5=%d%n",
            name,enabled,errors.size(),scaled,shallow,local,skips,q(errors,.50),q(errors,.95),end,q(changes,.50),q(changes,.95),large);
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0||(args.length&1)!=0)throw new IllegalArgumentException("séquence.apd mesures.imu …");
        for(int i=0;i<args.length;i+=2){
            Path file=Path.of(args[i]);
            var all=RgbdReplay.read(Files.newInputStream(file));
            var imu=read(Path.of(args[i+1]));
            for(boolean enabled:new boolean[]{false,true})run(file.getFileName().toString(),all,imu,enabled);
        }
    }
}
