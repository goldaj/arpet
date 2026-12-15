package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** From camera exposure to unique points on a single, continuously tracked
 * visit. Depth reference is held aside until the estimated samples are read. */
public final class DensityReplay {
    private static final class Stats {
        int n,near,bad,empty,views,missing,raw;
        final ArrayList<Double> error=new ArrayList<>();
        long tile(double x,double y,double z){
            return (Math.round(x/.06)&0xffffffL)<<40|(Math.round(z/.06)&0xffffffL)<<16|(Math.round(y/.06)&65535);
        }
        final HashSet<Long> touched=new HashSet<>();
        final HashSet<Long> good=new HashSet<>();
        void score(RgbdReplay.Sample sample,MetricView.Sample[] points){
            var eye=sample.camera();
            views++;raw+=points.length;if(points.length==0)empty++;
            for(var p:points){
                var d=p.p().minus(eye.centre());
                double z=d.dot(eye.forward());
                int x=(int)Math.round(eye.cx()+d.dot(eye.right())*eye.fx()/z);
                int y=(int)Math.round(eye.cy()+d.dot(eye.up())*eye.fy()/z);
                if(x<0||y<0||x>=128||y>=192)throw new AssertionError("outside camera");
                var v=p.p();long cell=tile(v.x(),v.y(),v.z());touched.add(cell);
                double ref=sample.depth(x,y);
                if(ref<.1){missing++;continue;}
                double diff=Math.abs(z-ref);
                n++;error.add(diff*100);
                if(diff<.1*ref){near++;good.add(cell);}
                if(diff>.25*ref)bad++;
            }
        }
        String report(){
            Collections.sort(error);
            return String.format(Locale.ROOT,"frames %d empty %d raw %d tiles %d accurateTiles %d valid %d near %d gross %d p50 %.2f p90 %.2f",
                views,empty,raw,touched.size(),good.size(),n,near,bad,
                n==0?0:error.get(n/2),n==0?0:error.get(n*9/10));
        }
    }
    private static void run(List<RgbdReplay.Sample> samples,int index)throws Exception{
        var sweep=new DepthSweep();var recent=new MetricWindow();var memory=new RoomMemory();
        var rows=new ArrayList<byte[]>();var bits=new ArrayList<long[]>();
        var stats=new Stats();var later=new Stats();
        var window=new RoomBurst<Integer>();var helper=new DepthSweep();
        var extra=new byte[samples.size()][];
        int passes=0,recovered=0;long passCost=0;
        int stride=Integer.getInteger("arpet.stride",1);
        long period=Long.getLong("arpet.periodMs",0)*1_000_000L,available=0;
        int i=0;
        for(var item:samples){
            var view=item.view();
            var stereo=sweep.measure(view,stride);
            var shot=recent.add(MetricView.capture(1,view,stereo,item.print()));
            if(shot==null)throw new AssertionError("exposure");
            stats.score(item,shot.samples());
            var work=window.add(1,i,view,shot.samples().length,view.camera().time()>=available);
            if(work!=null){
                available=view.camera().time()+period;
                long begin=System.nanoTime();passes++;
                var result=work.measure(helper,Integer.getInteger("arpet.second",1));
                var bytes=RoomBurst.encode(work,result);
                passCost+=System.nanoTime()-begin;
                if(bytes!=null){
                    int id=work.id();extra[id]=bytes;
                    var rays=new ArrayList<MetricView.Sample>();
                    if(!RoomBurst.read(bytes,work.target().camera(),(p,label,q,x,y)->rays.add(new MetricView.Sample(p,label,q))))
                        throw new AssertionError("packet");
                    var pts=rays.toArray(new MetricView.Sample[0]);
                    later.score(samples.get(id),pts);
                    if(MetricView.decode(rows.get(id)).samples().length==0)recovered++;
                }
            }
            memory.add(shot,Rigid.ID,1,1000+i);i++;
            bits.add(shot.features().usable()?PlaceBook.sketch(shot.features()):null);
            rows.add(shot.encode());
        }
        var map=memory.preview(0,Rigid.ID,null,0,5000);
        var atlas=new RoomAtlas();
        var history=new RoomAtlas();
        var excluded=new HashSet<Long>();
        for(var e:memory.cells.entrySet())if(e.getValue().unstable())excluded.add(e.getKey());
        atlas.source(1,rows.size(),map,excluded);
        history.source(1,rows.size(),map,excluded);
        String output=System.getProperty("arpet.preview");
        if(output!=null&&index==1){
            // Optional instrumentation fixture, prepared from a public
            // benchmark only. No raw photos, depth truth or user scans.
            try(var out=new java.io.DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(
                    Path.of(output),java.nio.file.StandardOpenOption.CREATE_NEW)))){
                out.writeInt(rows.size());int pos=0;
                for(var row:rows){
                    out.writeInt(row.length);out.write(row);
                    var added=extra[pos++];out.writeInt(added==null?0:added.length);
                    if(added!=null)out.write(added);
                }
            }
        }
        for(int j=0;j<rows.size();j++){
            byte[] data=rows.get(j);
            var f=MetricView.forPlan(data);
            atlas.capture(1L+j,1,1,1,Rigid.ID,f,bits.get(j),data,extra[j]);
            history.capture(1L+j,1,1,1,Rigid.ID,f,bits.get(j),data);
        }
        var plan=atlas.assemble();
        var shape=RoomRelief.build(plan.map(),plan.edges());
        var previous=history.assemble();
        int old=0;
        for(var dot:previous.map().dots())if(!dot.detail()&&!dot.replayed())old++;
        // Optimistic consistency check: is a reference surface within
        // 6 cm in ANY projected view? No visibility or completeness claim.
        int historical=previous.map().dots().size();
        int fine=0,tracks=0,delayed=0,near=0,far=0,unknown=0,oldFar=0,oldUnknown=0,laterFar=0;
        for(var dot:shape.points()){
            if(dot.detail())fine++;
            if(dot.replayed())tracks++;
            if(dot.later())delayed++;
            double distance=Double.POSITIVE_INFINITY;
            for(var item:samples){
                var eye=item.camera();var d=dot.point().minus(eye.centre());
                double z=d.dot(eye.forward());if(z<.2)continue;
                int x=(int)Math.round(eye.cx()+d.dot(eye.right())*eye.fx()/z);
                int y=(int)Math.round(eye.cy()+d.dot(eye.up())*eye.fy()/z);
                if(x<0||y<0||x>=128||y>=192)continue;
                double ref=item.depth(x,y);if(ref<.1)continue;
                distance=Math.min(distance,d.minus(eye.ray(x,y).times(ref)).norm());
                if(distance<.06)break;
            }
            if(distance<.06)near++;
            boolean prior=!dot.detail()&&!dot.replayed()&&!dot.later();
            if(!Double.isFinite(distance)){unknown++;if(prior)oldUnknown++;}
            else if(distance>.25){
                far++;
                if(prior)oldFar++;
                if(dot.later())laterFar++;
            }
        }
        if(plan.frames()!=rows.size()||historical<old)throw new AssertionError("missing exposure");
        if(later.n>0&&later.bad>.15*later.n)throw new AssertionError("excessive outliers");
        System.out.printf(Locale.ROOT,"%d recheck %d restored %d %s secondMs %.1f%n",
            index,passes,recovered,later.report(),passCost*1e-6);
        System.out.printf(Locale.ROOT,"%d %s cells %d base %d history %d points %d faces %d occupied %d detail %d tracks %d delayed %d nearScene %d farScene %d noRef %d oldFar %d oldNoRef %d laterFar %d%n",
            index,stats.report(),memory.cells.size(),old,historical,shape.points().size(),shape.faces().size(),shape.tiles().size(),fine,tracks,delayed,near,far,unknown,oldFar,oldUnknown,laterFar);
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0)throw new IllegalArgumentException("Expected APD files");
        int idx=0;
        for(var s:args)try(var in=Files.newInputStream(Path.of(s))){run(RgbdReplay.read(in),++idx);}
    }
}
