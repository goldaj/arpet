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

/** Replay only the transient mask. Public RGB-D data and masks produced by
 * WalkingSceneTest on Android remain outside the repo. No reference depth
 * is sent to the geometry or the matcher. Scores include unmatched frames. */
public final class MatteReplay {
    private static final int W=128,H=192,SIZE=W*H;
    private static final long MS=1_000_000L;
    private static final int[] DELAYS={0,65,125,200,300,415};
    private static final double[] PLANES={1.5,2.,2.5};
    private static final DepthSweep.Result EMPTY=new DepthSweep.Result(List.of(),0,0,0,0);
    private static class Counts {
        final double plane;
        int inFront,precedes,behind,applied,uncertain,noTruth;
        Counts(double z){plane=z;}
        void add(double far,double actual){
            if(actual<.15){noTruth++;return;}
            if(actual<plane-.1)inFront++;
            if(!(far>0&&far<plane))return;
            applied++;
            if(actual<plane-.1)precedes++;
            else if(actual>plane+.1)behind++;
            else uncertain++;
        }
        void report(){
            System.out.printf(" · %.1fm zone=%d proche=%d masqué=%d appliqué=%d erroné=%d (%.1f%%)",
                plane,noTruth,inFront,precedes,applied,behind,100.*behind/Math.max(1,applied));
        }
    }

    private static class Replay {
        final Counts[] stats=Arrays.stream(PLANES).mapToObj(Counts::new).toArray(Counts[]::new);
        final ArrayList<Double> cost=new ArrayList<>();
        int views,active,shifted;
        double age;
        void evaluate(DepthMatte matte,DepthMatte.Layer layer,RgbdReplay.Sample sample){
            long start=System.nanoTime();
            var out=matte.project(layer,sample.camera(),sample.view().image());
            cost.add((System.nanoTime()-start)*1e-6);
            views++;
            age+=(sample.camera().time()-layer.view().camera().time())*1e-6;
            if(out==null)return;
            active++;
            if(out.shifted()>0)shifted++;
            for(int j=0;j<SIZE;j++){
                if(out.texture().get(j*2+1)==0)continue;
                double z=(out.texture().get(j*2)&255)*DepthMatte.STEP;
                double actual=sample.depth(j%W,j/W);
                for(var s:stats)s.add(z,actual);
            }
        }
        void report(){
            if(views==0)return;
            Collections.sort(cost);
            System.out.printf("retard moyen %.0fms · conservé %d/%d · décalé %d · coût p50 %.2f p95 %.2fms",
                age/views,active,views,shifted,cost.get(views/2),cost.get(19*views/20));
            for(var s:stats)s.report();
            System.out.println();
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=3)throw new IllegalArgumentException("source.apd masques.apm intermediaire.apd");
        Locale.setDefault(Locale.ROOT);
        var origins=RgbdReplay.read(Files.newInputStream(Path.of(args[0])));
        var targets=RgbdReplay.read(Files.newInputStream(Path.of(args[2])));
        Replay[] checks=new Replay[DELAYS.length];
        Arrays.setAll(checks,i->new Replay());
        var matte=new DepthMatte(W,H);
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[1]))))){
            if(in.readInt()!=0x41504d31||in.readInt()!=origins.size())throw new IOException("Format APM1 attendu");
            for(var item:origins){
                long t=item.camera().time();
                var f=item.view().image();
                if(in.readLong()!=t||in.readInt()!=Arrays.hashCode(f.grey()))throw new IOException("Origine décalée");
                byte[] labels=new byte[SIZE],weights=new byte[SIZE];
                in.readFully(labels);in.readFully(weights);
                for(int i=0;i<SIZE;i++)if(labels[i]!=SceneObjects.PERSON)labels[i]=0;
                var mask=SceneObjects.components(W,H,labels,weights);
                if(mask.objects().isEmpty())continue;
                var view=new DepthSweep.View(f,item.camera(),mask);
                var ranges=ObjectRanges.solve(view,EMPTY,SurfaceAtlas.Model.EMPTY);
                var layer=DepthMatte.build(view,EMPTY,ranges);
                checks[0].evaluate(matte,layer,item);
                for(int i=1;i<checks.length;i++){
                    long goal=t+DELAYS[i]*MS;
                    for(var q:targets){
                        long ts=q.camera().time();
                        if(ts<goal-15*MS)continue;
                        if(ts<=goal+75*MS)checks[i].evaluate(matte,layer,q);
                        break;
                    }
                }
            }
            if(in.read()!=-1)throw new IOException("Fin de masques attendue");
        }
        for(var c:checks)c.report();
    }
}
