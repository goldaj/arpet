package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Paired fusion trials at a known map position. Only views strictly
 * BEFORE each pair contribute to the map. Reference depths score the
 * height of the points after fusion and never enter the tracker. */
public final class SupportPlaneReplay {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final long LAG=24_000_000L;

    private static GroundFlow.Frame local(GroundFlow.Frame f,double base){
        var view=f.view().clone();
        for(int i=0;i<3;i++)view[12+i]=(float)(-base*view[4+i]);
        return new GroundFlow.Frame(f.width(),f.height(),f.grey(),view,f.crop(),base,f.time(),ZERO);
    }

    private static VisualWorker.Measurement send(TrackingLoop loop,GroundFlow.Frame frame)throws InterruptedException{
        long t=frame.time();
        loop.offer(frame,loop.fusion.at(ZERO));
        VisualWorker.Measurement m=null;
        for(int j=0;j<3500&&(m=loop.poll(t+LAG))==null;j++)Thread.sleep(1);
        if(m==null)throw new AssertionError("worker failed");
        return m;
    }

    // Centre only the geometry used by this test at the known first pose.
    // Avoid feeding any measured second translation to either variant.
    private static SurfaceAtlas.Model centre(SurfaceAtlas.Model model,Vec2 origin){
        if(model.shelves().isEmpty())return SurfaceAtlas.Model.EMPTY;
        var cloud=new ArrayList<SurfaceAtlas.Surfel>();
        var patches=new ArrayList<SurfaceAtlas.Patch>();
        var shift=new SceneTriangulation.V(origin.x(),0,origin.z());
        for(var p:model.cloud())cloud.add(new SurfaceAtlas.Surfel(
            p.point().minus(shift),p.label(),p.hits(),p.seen(),p.floor()));
        for(var p:model.shelves())patches.add(new SurfaceAtlas.Patch(p.centre().minus(origin),p.axis(),
            p.span(),p.depth(),p.height(),p.label(),p.points(),p.seen()));
        return new SurfaceAtlas.Model(model.time(),cloud,List.of(),List.of(),patches,0,0,0);
    }

    private record Trial(LivePoseFusion.Pose pose,LocalGroundAnchor.Fit fit,SupportPlane.Evidence plane){}
    private static Trial run(TrackingLoop loop,GroundFlow.Frame a,GroundFlow.Frame b,SurfaceAtlas.Model model)
            throws InterruptedException{
        loop.reset(a.heightMetres());
        if(model!=null)loop.room.terrain.update(model);
        send(loop,a);
        loop.fusion.update(ZERO,a.time(),a.time()+LAG);
        var m=send(loop,b);
        var fit=m.local()!=null?m.local().fit():m.anchor()==null?null:m.anchor().fit();
        return new Trial(loop.accepted?loop.sampledPose:null,fit,loop.surface);
    }
    private static double distance(LivePoseFusion.Pose p,Vec2 shift,double height){
        return p==null?Double.NaN:Math.hypot(shift.distance(p.horizontal()),height-p.height());
    }
    private static double support(RgbdReplay.Sample sample,LocalGroundAnchor.Fit fit){
        int n=0;
        double height=0;
        var camera=sample.camera();
        for(var pair:fit.pairs()){
            if(pair.oldPoint().distance(fit.translation().plus(pair.newPoint().times(fit.heightRatio())))>.043)continue;
            double d=sample.depth(pair.oldX(),pair.oldY());
            if(d<.05)continue;
            n++;
            height+=camera.centre().y()+camera.ray(pair.oldX(),pair.oldY()).y()*d;
        }
        return n<5?Double.NaN:height/n;
    }

    private static SceneObjects.Mask read(DataInputStream in,GroundFlow.Frame frame)throws IOException{
        if(in==null)return null;
        if(in.readLong()!=frame.time()||in.readInt()!=Arrays.hashCode(frame.grey()))throw new IOException("Images différentes");
        int size=frame.width()*frame.height();
        byte[] labels=new byte[size],weights=new byte[size];
        in.readFully(labels);in.readFully(weights);
        return SceneObjects.components(frame.width(),frame.height(),labels,weights);
    }

    private static void score(Path path,Path masks)throws Exception{
        var all=RgbdReplay.read(Files.newInputStream(path));
        int pairs=0,proposed=0,old=0,current=0,oldBad=0,currentBad=0,extra=0,lost=0,worse=0;
        var before=new ArrayList<Double>();var after=new ArrayList<Double>();
        var atlas=new SurfaceAtlas();var sweep=new DepthSweep();
        var loop=new TrackingLoop(()->0L);loop.worker.start();
        try(var in=masks==null?null:new DataInputStream(new BufferedInputStream(Files.newInputStream(masks)))){
            if(in!=null&&(in.readInt()!=0x41504d31||in.readInt()!=all.size()))throw new IOException("Format APM1 attendu");
            var model=SurfaceAtlas.Model.EMPTY;
            for(int i=1;i<all.size();i++){
                var a=all.get(i-1);var b=all.get(i);
                var u=a.camera().centre();var v=b.camera().centre();
                if(u.y()>=.55&&v.y()>=.55&&v.minus(u).norm()<=.30){
                    pairs++;
                    var shift=new Vec2(v.x()-u.x(),v.z()-u.z());
                    var one=local(a.view().image(),u.y());var two=local(b.view().image(),u.y());
                    var base=run(loop,one,two,null);
                    var trial=run(loop,one,two,centre(model,new Vec2(u.x(),u.z())));
                    double x=distance(base.pose(),shift,v.y()),y=distance(trial.pose(),shift,v.y());
                    if(base.pose()!=null){old++;if(x>.05)oldBad++;}
                    if(trial.pose()!=null){current++;if(y>.05)currentBad++;}
                    if(base.pose()==null&&trial.pose()!=null)extra++;
                    if(base.pose()!=null&&trial.pose()==null)lost++;
                    if(trial.plane()!=null){
                        proposed++;
                        if(base.pose()!=null&&trial.pose()!=null){
                            before.add(100*x);after.add(100*y);
                            if(y>x)worse++;
                        }
                        System.out.printf(Locale.ROOT,"plane %d before=%.5f after=%.5f estimated=%.3f measured=%.3f verified=%d hits=%d%n",
                            i,x,y,trial.plane().height(),support(a,trial.fit()),trial.plane().verified(),trial.plane().count());
                    }else if(!java.util.Objects.equals(base.pose(),trial.pose()))throw new AssertionError("pose changed without surface");
                }
                var view=new DepthSweep.View(a.view().image(),a.camera(),read(in,a.view().image()));
                model=atlas.update(a.camera(),sweep.measure(view,4),List.of());
            }
            read(in,all.get(all.size()-1).view().image());
        }finally{loop.worker.stop();}
        System.out.printf(Locale.ROOT,"%s pairs=%d proposed=%d accepted=%d->%d >5cm=%d->%d extra=%d lost=%d comparable=%d worsened=%d p50cm=%.3f->%.3f%n",
            path.getFileName(),pairs,proposed,old,current,oldBad,currentBad,extra,lost,before.size(),worse,
            median(before),median(after));
    }
    private static double median(ArrayList<Double> x){
        if(x.isEmpty())return Double.NaN;
        Collections.sort(x);
        return .5*(x.get((x.size()-1)/2)+x.get(x.size()/2));
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0)throw new IllegalArgumentException("sequence.apd [classes.bin] ...");
        for(int i=0;i<args.length;i++){
            Path path=Path.of(args[i]);
            Path labels=i+1<args.length&&args[i+1].endsWith(".bin")?Path.of(args[++i]):null;
            score(path,labels);
        }
    }
}
