package fr.arpet.app.lite;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Analytic image-space contours independent of floor projection or sensors. */
public final class SceneEdgesTest {
    private static final int W=128,H=192;

    private static List<SceneEdges.Segment> detect(byte[] grey){
        // Deliberately omit the orientation, intrinsics and ground estimate.
        return SceneEdges.detect(frame(grey));
    }

    private static GroundFlow.Frame frame(byte[] grey){
        return new GroundFlow.Frame(W,H,grey,null,null,Double.NaN,0,null);
    }

    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private static byte[] scene(int noise){
        byte[] image=new byte[W*H];
        Random random=new Random(87);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int light=42;
            if(x>=15&&x<56&&y>=88&&y<175)light=115;
            if(x>=24&&x<49&&y>=124&&y<165)light=87;
            if(y>32+.23*x)light+=20;
            if(x>=80&&x<97&&y>=106&&y<184)light+=12;
            image[y*W+x]=(byte)(light+random.nextInt(2*noise+1)-noise);
        }
        return image;
    }

    private static void verify(List<SceneEdges.Segment> lines){
        check(lines.size()<=36,"Too many segments");
        double previous=1;
        for(var line:lines){
            check(line.strength()>0&&line.strength()<=previous,"Order or invalid strength");
            previous=line.strength();
            for(double x:new double[]{line.x0(),line.x1()})check(x>=0&&x<W,"x");
            for(double y:new double[]{line.y0(),line.y1()})check(y>=0&&y<H,"y");
            check(Math.hypot(line.x1()-line.x0(),line.y1()-line.y0())>=15,"Short contour");
        }
    }

    private static boolean border(SceneEdges.Segment s,double x,double y,double dx,double dy){
        double length=Math.hypot(dx,dy),u=s.x0()-x,v=s.y0()-y,a=s.x1()-x,b=s.y1()-y;
        if(Math.abs(dx*v-dy*u)>length||Math.abs(dx*b-dy*a)>length)return false;
        double t0=(u*dx+v*dy)/length,t1=(a*dx+b*dy)/length;
        return Math.min(length,Math.max(t0,t1))-Math.max(0,Math.min(t0,t1))>.72*length;
    }

    private static void expect(List<SceneEdges.Segment> lines,double x,double y,double dx,double dy){
        long count=lines.stream().filter(s->border(s,x,y,dx,dy)).count();
        check(count==1,"Expected one border from "+x+","+y+" by "+dx+","+dy+" got "+lines);
    }

    private static void room(){
        byte[] image=scene(4),copy=image.clone();
        var lines=detect(image);
        verify(lines);
        expect(lines,14.5,88,0,86);
        expect(lines,55.5,88,0,86);
        expect(lines,15,174.5,40,0);
        expect(lines,15,87.5,40,0);
        expect(lines,79.5,106,0,77);
        expect(lines,0,32,W-1,.23*(W-1));
        check(Arrays.equals(image,copy)&&detect(copy).equals(lines),"Mutation or non-determinism");
    }

    private static void angles(){
        for(int angle=0;angle<180;angle++){
            double c=Math.cos(Math.toRadians(angle)),s=Math.sin(Math.toRadians(angle));
            byte[] image=new byte[W*H];
            Random random=new Random(120+angle);
            for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                double normal=(y-95.5)*c-(x-63.5)*s;
                double edge=Math.max(0,Math.min(1,.5+normal/1.6));
                image[y*W+x]=(byte)(32+Math.round(edge*8)+random.nextInt(7)-3);
            }
            var lines=detect(image);
            verify(lines);
            expect(lines,63.5-50*c,95.5-50*s,100*c,100*s);
        }
    }

    private static void rejects(){
        byte[] image=new byte[W*H];
        Arrays.fill(image,(byte)130);
        check(detect(image).isEmpty(),"Uniform field");
        for(int k=0;k<image.length;k++)image[k]=(byte)((k%W)*2);
        check(detect(image).isEmpty(),"Smooth brightness gradient");
        for(int i=0;i<8;i++){
            Random noise=new Random(i);
            if(i%2==0)noise.nextBytes(image);
            else for(int j=0;j<image.length;j++)image[j]=(byte)(64+noise.nextInt(13));
            check(detect(image).isEmpty(),"Random field "+i);
        }
    }

    private static void stripes(){
        byte[] image=new byte[W*H];
        Arrays.fill(image,100*W,image.length,(byte)153);
        var single=detect(image);
        check(single.size()==1&&Math.abs(single.get(0).y0()-99.5)<.01
            &&Math.abs(single.get(0).y1()-99.5)<.01,"Half pixel boundary");
        for(int k=0;k<image.length;k++)image[k]=(byte)((k/W/4%2)*100);
        var lines=detect(image);
        verify(lines);
        check(lines.size()==36,"Did not fill bounded result on 47 long edges");
        Arrays.fill(image,(byte)0);
        for(int x=8;x<120;x++)image[130*W+x]=(byte)195;
        lines=detect(image);
        check(lines.size()==1,"Both sides of the same thin line "+lines);
        check(Math.abs(lines.get(0).y0()-130)<.1,"Off-centre stroke");
        Random sensor=new Random(18);
        for(int i=0;i<8;i++){
            for(int k=0;k<image.length;k++)image[k]=(byte)(sensor.nextInt(9)+25);
            for(int x=8;x<120;x++)image[130*W+x]=(byte)(sensor.nextInt(9)+130);
            lines=detect(image);
            check(lines.size()==1&&Math.abs(lines.get(0).y0()-130)<.15
                    &&Math.abs(lines.get(0).y1()-130)<.15,"Flicker on thin stroke");
        }
    }

    /** A high-contrast screen of slats, straight, tilted or split in two.
     * The two small rectangles and the oblique edge on its right are weaker
     * than every slat. Variant zero contains only a single repeated pattern. */
    private static byte[] slats(int seed,int variant){
        Random random=new Random(seed);
        byte[] image=new byte[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int light=99;
            if(variant==0||x<82){
                int rise=variant>=2?x/8:0;
                light=48+((y+rise)/4%2)*104;
                if(variant==3&&x>=34&&x<43)light=95;
            }else{
                if(x>92&&x<112&&y>10&&y<52)light=117;
                if(x>=103&&x<117&&y>64&&y<108)light=84;
                if(y>118+(x-82)*1.25)light=123;
            }
            image[y*W+x]=(byte)(light+(seed==0?0:random.nextInt(7)-3));
        }
        return image;
    }

    private static void diversity(){
        for(int variant=0;variant<4;variant++)for(int seed=0;seed<12;seed++){
            byte[] image=slats(seed,variant);
            var result=SceneEdges.detectDetailed(frame(image));
            var lines=result.segments();
            verify(lines);
            check(lines.size()==36&&result.alternatives()>=result.promoted(),"Invalid reserve");
            check(detect(image).equals(lines),"Inconsistent selections between both APIs");
            if(variant==0){
                check(result.promoted()==0&&lines.get(35).strength()>.72,"Weakened a single pattern");
                continue;
            }
            check(result.promoted()>=5&&result.promoted()<=12,"Missing other contours");
            for(int i=0;i<24;i++){
                var line=lines.get(i);
                check(Math.max(line.x0(),line.x1())<84&&line.strength()>.48,"Lost a dominant slat");
            }
            expect(lines,92.5,11,0,40);
            expect(lines,111.5,11,0,40);
            expect(lines,102.5,64,0,43);
            expect(lines,116.5,64,0,43);
            expect(lines,82,118,42,52.5);
        }
        // Rotation of the same pixels changes the dominant direction. The
        // benefit must not rely on a built-in preference for vertical edges.
        byte[] image=slats(2,2),rotated=new byte[image.length];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++)rotated[x*H+H-1-y]=image[y*W+x];
        var lines=SceneEdges.detect(new GroundFlow.Frame(H,W,rotated,null,null,Double.NaN,0,null));
        expect(lines,H-1-11,92.5,-40,0);
        expect(lines,H-1-64,116.5,-43,0);
    }

    private static void benchmark(String name,byte[] image){
        long[] times=new long[300];
        int total=0,corners=0;
        var clock=java.lang.management.ManagementFactory.getThreadMXBean();
        long cpu=0;
        for(int i=-120;i<times.length;i++){
            if(i==0)cpu=clock.getCurrentThreadCpuTime();
            long start=System.nanoTime();
            var lines=detect(image);
            total+=lines.size();
            corners+=SceneJunctions.find(lines).size();
            if(i>=0)times[i]=System.nanoTime()-start;
        }
        cpu=clock.getCurrentThreadCpuTime()-cpu;
        Arrays.sort(times);
        System.out.printf("%s 128x192 JVM median %.3f ms, p95 %.3f ms, CPU %.3f ms/frame (%d segments, %d corners)%n",name,
            times[times.length/2]*1e-6,times[times.length*95/100]*1e-6,cpu*1e-6/times.length,
            total/(times.length+120),corners/(times.length+120));
    }

    public static void main(String[] args){
        room();angles();rejects();stripes();diversity();
        System.out.println("Lite image segments passed");
        if(args.length>0&&args[0].equals("--measure")){
            benchmark("room",scene(4));
            benchmark("slats",slats(2,3));
        }
    }
}
