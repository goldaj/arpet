package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.core.Vec2;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** TUM replay. Only RGB-derived luminance reaches PlacePrint. DepthSweep
 * uses ground-truth camera transforms to isolate correspondence errors.
 * Reference depths are only accessed after prediction, for scoring. */
public final class RgbdReplay {
    private static final int W=128,H=192,SIZE=W*H;
    private static final long SECOND=1_000_000_000L;
    record Sample(DepthSweep.View view,PlacePrint.Signature print,short[] reference){
        Camera camera(){return view.camera();}
        double depth(int x,int y){return (reference[y*W+x]&0xffff)/5000.;}
    }
    static List<Sample> read(InputStream source)throws IOException{
        var samples=new ArrayList<Sample>();
        try(var in=new DataInputStream(new BufferedInputStream(source))){
            int kind=in.readInt();
            if(kind!=0x41504431&&kind!=0x41504432)throw new IOException("Format APD1/2 attendu");
            int count=in.readInt(),width=in.readInt();
            if(count<10||count>3600||width<120||width>640)throw new IOException("Taille de séquence");
            var crop=new LiteGeometry.Crop(1,1,width/1050.,480/1050.,0);
            for(int i=0;i<count;i++){
                long time=in.readLong();
                double x=in.readDouble(),height=in.readDouble(),z=in.readDouble();
                var pose=new AnchoredPose.Pose(new Vec2(x,z),height);
                float[] view=new float[16];view[15]=1;
                for(int axis=0;axis<3;axis++)for(int k=0;k<3;k++)view[axis+4*k]=(float)in.readDouble();
                byte[] grey=new byte[SIZE];in.readFully(grey);
                byte[] uv=null;
                if(kind==0x41504432){uv=new byte[SIZE/8];in.readFully(uv);}
                var frame=new GroundFlow.Frame(W,H,grey,view,crop,height,time,pose.horizontal(),0,uv);
                Camera camera=Camera.from(frame,pose);
                if(camera==null)throw new IOException("Base caméra");
                short[] truth=new short[SIZE];
                for(int j=0;j<SIZE;j++)truth[j]=in.readShort();
                samples.add(new Sample(new DepthSweep.View(frame,camera,null),PlacePrint.extract(frame,null),truth));
            }
        }
        return samples;
    }

    private static void stereo(List<Sample> samples){
        var sweep=new DepthSweep();
        var atlas=new SurfaceAtlas();
        int raw=0,checked=0,tested=0,used=0,missing=0;
        var errors=new ArrayList<Double>();
        var timings=new ArrayList<Double>();
        int aligned=0,gross=0,cloud=0,patches=0,blocks=0,ground=0;
        double height=0;
        for(var scene:samples){
            long start=System.nanoTime();
            var result=sweep.measure(scene.view);
            var map=atlas.update(scene.camera(),result,Collections.emptyList());
            timings.add(1e-6*(System.nanoTime()-start));
            tested+=result.tested();raw+=result.points().size();checked+=result.checked();
            height+=scene.camera().centre().y();
            cloud=Math.max(cloud,map.cloud().size());ground=Math.max(ground,map.floor().size());
            patches=Math.max(patches,map.shelves().size());blocks=Math.max(blocks,map.blocks().size());
            if(result.checked()>0)used++;
            for(var p:result.points())if(p.checked()){
                double z=scene.depth(p.x(),p.y());
                if(z<=.1){missing++;continue;}
                double error=Math.abs(z-p.depth());
                errors.add(error*100);
                if(error<.1*z)aligned++;
                if(error>.25*z)gross++;
            }
        }
        Collections.sort(errors);Collections.sort(timings);
        System.out.printf("frames %d · centre Y %.3f m · %.1f%% vues vérifiées · testé %d brut %d confirmé %d sans profondeur %d%n",
            samples.size(),height/samples.size(),100.*used/samples.size(),tested,raw,checked,missing);
        System.out.printf("profondeur |erreur| en cm p50 %.2f p90 %.2f p95 %.2f · <10%% %d/%d · >25%% %d/%d · coût PC p50 %.2f p95 %.2f ms%n",
            q(errors,.5),q(errors,.9),q(errors,.95),aligned,errors.size(),gross,errors.size(),q(timings,.5),q(timings,.95));
        System.out.printf("maxima carte %d points · %d sol · %d blocs · %d plateaux%n",cloud,ground,blocks,patches);
    }
    private static double q(List<Double> values,double p){
        return values.isEmpty()?Double.NaN:values.get((int)(p*(values.size()-1)));
    }
    // Approximate mutual visibility by projecting an independent sparse
    // grid of reference depths. A backwards view can share a camera centre.
    private static double overlap(Sample a,Sample b){
        var u=a.camera();var v=b.camera();
        int valid=0,seen=0;
        for(int y=6;y<H;y+=12)for(int x=5;x<W;x+=11){
            double z=a.depth(x,y);
            if(!(z>.18&&z<6))continue;
            valid++;
            var p=u.centre().plus(u.ray(x,y).times(z)).minus(v.centre());
            double d=p.dot(v.forward());
            if(d<=.12)continue;
            int i=(int)Math.round(v.cx()+v.fx()*p.dot(v.right())/d);
            int j=(int)Math.round(v.cy()+v.fy()*p.dot(v.up())/d);
            if(i<0||i>=W||j<0||j>=H)continue;
            if(Math.abs(b.depth(i,j)-d)<.08+.035*d)seen++;
        }
        return valid>=70?(double)seen/valid:-1;
    }

    private static void places(List<Sample> refs,List<Sample> queries){
        int near=0,found=0,apart=0,wrong=0,partial=0,proposed=0,success=0,valid=0;
        int available=0,adjacent=0,top=0;
        long last=0;
        for(var b:queries){
            if(b.print.usable())valid++;
            int high=0;double bestOverlap=0,possible=0;
            for(var a:refs){
                long gap=b.camera().time()-a.camera().time();
                if(queries==refs&&gap<=0)continue;
                int score=PlacePrint.consensus(a.print,b.print);
                double l=overlap(a,b),r=overlap(b,a);
                if(l<0||r<0)continue;
                double common=(l+r)/2;
                if(refs==queries&&gap<SECOND){
                    if(gap<=450_000_000L&&common>=.60){
                        adjacent++;if(score>=7)success++;
                    }
                    continue;
                }
                if(score>high){high=score;bestOverlap=common;}
                possible=Math.max(possible,common);
                if(common>=.60){near++;if(score>=7)found++;}
                else if(common<.02){apart++;if(score>=7)wrong++;}
                else if(common>=.35){partial++;if(score>=7)proposed++;}
            }
            if(possible>=.60){available++;if(high>=7&&bestOverlap>=.35)top++;}
            if(b.camera().time()<=last)throw new AssertionError("non-monotonic");
            last=b.camera().time();
        }
        System.out.printf("lieux · signatures %d/%d · courtes %d/%d · même vue %d/%d · partielles %d/%d · disjointes %d/%d · premier choix utile %d/%d%n",
            valid,queries.size(),success,adjacent,found,near,proposed,partial,wrong,apart,top,available);
    }

    // This second check follows the real six-view capacity and the two
    // confirmations required after reopening. Do not equate retrieval from
    // all prior frames with recognition by a single user registration.
    private static void reopen(List<Sample> a,List<Sample> b)throws IOException{
        int started=0,recognised=0,registered=0,views=0;
        long minimum=Long.MAX_VALUE,maximum=0;
        for(int offset=0;offset<=12;offset+=3){
            var book=new PlaceBook();
            long first=a.get(0).camera().time()+offset*SECOND;
            book.remember("A",first);
            started++;
            long tick=0;
            for(var item:a){
                long t=item.camera().time();
                if(t<first||t-tick<300_000_000L)continue;
                tick=t;
                if(!book.observe(item.print,t).learning())break;
            }
            if(book.size()==0)continue;
            views+=book.views();registered++;
            var restored=PlaceBook.decode(book.encode());
            tick=0;
            for(var q:b){
                long t=q.camera().time();
                if(t-tick<300_000_000L)continue;
                tick=t;
                if(restored.observe(q.print,t).known()){
                    long delay=t-b.get(0).camera().time();
                    minimum=Math.min(minimum,delay);maximum=Math.max(maximum,delay);
                    recognised++;break;
                }
            }
        }
        System.out.printf("livre rouvert · inscriptions %d/%d · vues %d · nouvelle visite %d/%d",
            registered,started,views,recognised,registered);
        if(recognised>0)System.out.printf(" · délai %.2f à %.2f s",minimum*1e-9,maximum*1e-9);
        System.out.println();
    }

    private static void distract(List<Sample> a,List<Sample> b)throws IOException{
        int pairs=0,proposed=0;
        for(var x:a)for(var y:b){
            pairs++;
            if(PlacePrint.consensus(x.print,y.print)>=7)proposed++;
        }
        System.out.printf("autre décor · candidats %d/%d · ",proposed,pairs);
        reopen(a,b);
    }

    public static void main(String[] args)throws Exception{
        Locale.setDefault(Locale.ROOT);
        if(args.length>3)throw new IllegalArgumentException("[sequence.apd] [seconde-prise.apd] [autre-decor.apd]");
        var first=read(args.length==0?System.in:Files.newInputStream(Path.of(args[0])));
        stereo(first);places(first,first);
        if(args.length>=2){
            var other=read(Files.newInputStream(Path.of(args[1])));
            stereo(other);places(other,other);
            System.out.print("entre prises du même lieu · ");places(first,other);
            reopen(first,other);reopen(other,first);
            if(args.length==3){
                var distinct=read(Files.newInputStream(Path.of(args[2])));
                distract(first,distinct);distract(other,distinct);
            }
        }
    }
}
