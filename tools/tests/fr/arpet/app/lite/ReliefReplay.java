package fr.arpet.app.lite;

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

/** Independent depth error and usable foreground, including empty frames.
 * A virtual plane across the entire image overestimates the area the
 * creature could occupy. No reference depth is passed to the predictor. */
public final class ReliefReplay {
    private static final int W=128,H=192,SIZE=W*H;
    private static final class Quality {
        final List<Double> errors=new ArrayList<>(),costs=new ArrayList<>();
        final List<Double> contactTimes=new ArrayList<>();
        int extended,limited,pixels;
        void contacts(BaseContour.Review contact){
            if(contact.elapsed()==0)return;
            contactTimes.add(contact.elapsed()*1.e-6);
            if(contact.limited())limited++;
            if(contact.pixels()>0)extended++;
            pixels+=contact.pixels();
        }
        final MatteReplay.Counts[] bins={new MatteReplay.Counts(1.5),new MatteReplay.Counts(2),new MatteReplay.Counts(2.5)};
        int views,confirmed,floors,blocks,shelves,masked,outliers,ground,empty,labels,objects;
        int furniture,usable;
        long bodyTests,foreground,maskedBody,appliedBody,behindBody,groundBody;
        void evaluate(RgbdReplay.Sample item,DepthSweep.Result stereo,SurfaceAtlas.Model model,
                      DepthMatte.Layer layer,List<ObjectRanges.Range> ranges){
            views++;
            if(stereo.checked()>0)confirmed++;
            if(!model.floor().isEmpty())floors++;
            if(!model.blocks().isEmpty())blocks++;
            if(!model.shelves().isEmpty())shelves++;
            if(layer.covered()>0)masked++;
            for(var r:ranges){
                labels++;
                if(r.usable())objects++;
                if(SceneObjects.furniture(r.shape().label())){furniture++;if(r.usable())usable++;}
            }
            for(var p:stereo.points())if(p.checked()){
                double z=item.depth(p.x(),p.y());
                if(z<=.1)continue;
                double e=Math.abs(z-p.depth());
                errors.add(100*e);
                if(e>.25*z)outliers++;
            }
            var c=item.camera();
            for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                int k=y*W+x;
                double z=item.depth(x,y);
                double d=(layer.distances()[k]&255)*DepthMatte.STEP;
                // Approximate height above the recorded origin. Exclude
                // ground from recall, but count any accidental masking of it.
                double slope=c.ray(x,y).y(),up=c.centre().y()+z*slope;
                if(z<.15){if(d>0)empty++;continue;}
                // Restrict the virtual test to possible heights of the
                // companion. Multiple virtual depths per pixel are possible.
                for(int q=4;q<=12;q++){
                    double plane=q*.25,height=c.centre().y()+plane*slope;
                    if(height<0||height>.66)continue;
                    bodyTests++;
                    boolean hides=up>=.09&&z<plane-.1;
                    if(hides)foreground++;
                    if(d==0||d>=plane)continue;
                    appliedBody++;
                    if(hides)maskedBody++;
                    if(z>plane+.1)behindBody++;
                    if(up<.09)groundBody++;
                }
                if(up<.09){if(d>0&&d<2)ground++;continue;}
                for(var b:bins)b.add(d,z);
            }
        }
        private double q(List<Double> values,double p){
            return values.isEmpty()?Double.NaN:values.get((int)(p*(values.size()-1)));
        }
        void report(){
            Collections.sort(errors);Collections.sort(costs);
            Collections.sort(contactTimes);
            System.out.printf("contacts=%d étendus=%d pixels=%d plafonds=%d · durée PC ms p50=%.3f p95=%.3f%n",
                contactTimes.size(),extended,pixels,limited,q(contactTimes,.5),q(contactTimes,.95));
            System.out.printf("vues=%d confirmées=%d sol=%d obstacles=%d plateaux=%d masque=%d · objets=%d/%d mobilier=%d/%d%n",
                views,confirmed,floors,blocks,shelves,masked,objects,labels,usable,furniture);
            System.out.printf("erreur cm p50=%.2f p95=%.2f · >25%%=%d/%d · durée PC ms p50=%.2f p95=%.2f%n",
                q(errors,.5),q(errors,.95),outliers,errors.size(),q(costs,.5),q(costs,.95));
            System.out.printf("sol masqué à 2m=%d · masqué sans référence=%d",ground,empty);
            for(var b:bins)b.report();
            System.out.println();
            System.out.printf("corps essais=%d bien=%d/%d (%.2f%%) derrière=%d/%d (%.2f%%) sol=%d%n",
                bodyTests,maskedBody,foreground,100.*maskedBody/Math.max(1,foreground),
                behindBody,appliedBody,100.*behindBody/Math.max(1,appliedBody),groundBody);
        }
    }

    public static void main(String[] args)throws Exception{
        Locale.setDefault(Locale.ROOT);
        int stride=1;
        if(args.length>0&&args[args.length-1].startsWith("--stride=")){
            stride=Integer.parseInt(args[args.length-1].substring("--stride=".length()));
            args=Arrays.copyOf(args,args.length-1);
        }
        if((args.length!=1&&args.length!=2)||(stride!=1&&stride!=2&&stride!=4&&stride!=8))
            throw new IllegalArgumentException("sequence.apd [etiquettes.bin] [--stride=1|2|4|8]");
        var origin=RgbdReplay.read(Files.newInputStream(Path.of(args[0])));
        var sweep=new DepthSweep();
        var atlas=new SurfaceAtlas();
        var report=new Quality();
        var online=System.getProperty("arpet.learning");
        var learner=new SessionLearning();
        if(online!=null){
            if(Files.exists(Path.of(online))&&!learner.restore(Files.readAllBytes(Path.of(online))))throw new IOException("État invalide");
            learner.begin();atlas.learning=new SpatialLearning(learner);
        }
        var prior=SurfaceAtlas.Model.EMPTY;
        int skip=Integer.getInteger("arpet.skip",1),number=0,aux=0,total=0,realigned=0,detail=0,tried=0,later=0,vetoed=0;
        double noise=Integer.getInteger("arpet.noiseMM",0)*.001;
        var extra=new java.util.ArrayDeque<DepthSweep.View>();
        String save=System.getProperty("arpet.samples");
        try(var samples=save==null?null:new java.io.DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(Path.of(save))));
            var in=args.length==1?null:new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[1]))))){
            if(in!=null&&(in.readInt()!=0x41504d31||in.readInt()!=origin.size()))throw new IOException("Format APM1 attendu");
            for(var item:origin){
                var frame=item.view().image();
                var camera=item.camera();
                if(noise>0){
                    var shift=new SceneTriangulation.V(noise*Math.sin(1.7*number),noise*Math.sin(2.5*number),noise*Math.cos(.68*number));
                    camera=new SceneTriangulation.Camera(camera.time(),camera.centre().plus(shift),
                        camera.right(),camera.up(),camera.forward(),camera.cx(),camera.cy(),camera.fx(),camera.fy());
                }
                SceneObjects.Mask mask=null;
                if(in!=null){
                    if(in.readLong()!=camera.time()||in.readInt()!=Arrays.hashCode(frame.grey()))throw new IOException("Images différentes");
                    byte[] labels=new byte[SIZE],weights=new byte[SIZE];
                    in.readFully(labels);in.readFully(weights);
                    mask=SceneObjects.components(W,H,labels,weights);
                }
                long start=System.nanoTime();
                var view=new DepthSweep.View(frame,camera,mask);
                if(number++%skip!=0){
                    if(Boolean.getBoolean("arpet.witness")){
                        if(extra.size()>=6)extra.removeFirst();
                        extra.addLast(new DepthSweep.View(view.image(),view.camera(),null));
                    }
                    continue;
                }
                var result=sweep.measure(view,stride,new ArrayList<>(extra));
                realigned+=sweep.alignment.fits;
                aux+=sweep.extraSamples();total+=result.checked();
                report.contacts(sweep.contacts());
                if(atlas.learning!=null)atlas.learning.observe(view,result,prior);
                var model=atlas.update(camera,result,List.of(),frame);prior=model;
                var ranges=ObjectRanges.solve(view,result,model);
                var matte=DepthMatte.build(view,result,ranges,model);
                detail+=sweep.detailPoints;later+=sweep.laterPoints;tried+=sweep.laterTrials;
                if(result.challenge()!=null)vetoed+=result.challenge().vetoed;
                sweep.snapshot(matte);
                report.costs.add((System.nanoTime()-start)*1e-6);
                report.evaluate(item,result,model,matte,ranges);
                if(samples!=null){
                    samples.writeLong(camera.time());
                    samples.writeInt(result.checked());
                    for(var p:result.points())if(p.checked()){
                        samples.writeByte(p.x());samples.writeByte(p.y());samples.writeFloat((float)p.depth());
                    }
                    samples.write(matte.distances());
                }
            }
            if(in!=null&&in.read()!=-1)throw new IOException("Fin de masques attendue");
        }
        report.report();
        System.out.printf("Paires recalées %d · profondeur vérifiée %d%n",realigned,total);
        System.out.printf("Détails %d · différés %d/%d · sol préservé %d%n",detail,later,tried,vetoed);
        if(skip>1)System.out.printf("Appuis %d dont auxiliaires %d%n",total,aux);
        if(online!=null){
            Files.write(Path.of(online),learner.encode());
            for(var k:SessionLearning.Task.values())if(k!=SessionLearning.Task.TRACK){
                var s=learner.score(k);
                System.out.printf("modèle %s %d/%d %.4f / %.4f → %.4f actifs %d%n",k,s.yes(),s.examples(),s.baseline(),s.blind(),s.candidate(),s.applied());
            }
        }
    }
}
