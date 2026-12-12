package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Random;

/** Repeated, flat, noisy, underexposed and unrelated views of a floor. */
public final class LowContrastTest {
    private static final int W=128,H=192;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static GroundFlow.Frame view(byte[] image,int i){
        return WorldAnchorTest.f(image,WorldAnchorTest.basis(Math.PI/4),(1000L+150*i)*1_000_000L);
    }

    private static void negative(){
        for(int size=2;size<=6;size++)for(int depth:new int[]{4,8,12,16,24,48})
            for(int jitter:new int[]{1,3,5}){
                byte[] pattern=new byte[W*H];
                Random noise=new Random(8);
                for(int y=0;y<H;y++)for(int x=0;x<W;x++)
                    pattern[y*W+x]=(byte)(24+depth*((x/size+y/size)%2)+noise.nextInt(jitter));
                if(new AnchorTrack().observe(view(pattern,0))!=null)
                    throw new AssertionError("repetitive floor accepted "+size+" "+depth+" "+jitter);
            }
        for(int n=0;n<12;n++){
            byte[] noise=new byte[W*H];
            Random random=new Random(n);
            for(int i=0;i<noise.length;i++)noise[i]=(byte)(20+random.nextInt(7));
            if(new AnchorTrack().observe(view(noise,0))!=null)
                throw new AssertionError("noise accepted "+n);
            for(int y=0;y<H;y++)for(int x=0;x<W;x++)noise[y*W+x]+=(byte)((x+y)/2+(y>70?16:0));
            if(new AnchorTrack().observe(view(noise,0))!=null)
                throw new AssertionError("noise on an illumination gradient accepted "+n);
        }
    }
    // Independent dim texture with a one-pixel optical blur and new sensor noise.
    private static GroundFlow.Frame grey(int seed,int exposure,int i){
        byte[] field=new byte[W*H],grey=new byte[W*H];
        Random floor=new Random(seed),noise=new Random(i);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int k=y*W+x;
            field[k]=y%2==1?field[k-W]:x%2==1?field[k-1]:(byte)floor.nextInt(10);
        }
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int k=y*W+x;
            int s=4*field[k]+field[x>0?k-1:k]+field[x+1<W?k+1:k]
                +field[y>0?k-W:k]+field[y+1<H?k+W:k];
            grey[k]=(byte)(exposure+(s+4)/8+noise.nextInt(3));
        }
        return view(grey,i);
    }

    private static void stationary(){
        var old=grey(82,40,0);
        var key=LocalGroundAnchor.reference(old);
        if(!key.enhanced())throw new AssertionError("dim stationary scene not enhanced");
        for(int i=1;i<=6;i++){
            var next=grey(82,40+i,i);
            var fit=LocalGroundAnchor.estimate(key,next,ZERO,1);
            if(fit==null||fit.translation().length()>.02||Math.abs(fit.heightRatio()-1)>.02)
                throw new AssertionError("stationary camera reported motion "+fit);
            var other=grey(82+i,40+i,i);
            if(LocalGroundAnchor.estimate(key,other,ZERO,1)!=null)
                throw new AssertionError("unrelated dim scene accepted");
        }
    }

    private static void translation(){
        float[] down=WorldAnchorTest.basis(Math.PI/2);
        var old=WorldAnchorTest.f(grey(119,28,0).grey(),down,1_000_000_000L);
        var key=LocalGroundAnchor.reference(old);
        int dx=5;
        byte[] source=grey(119,32,1).grey(),moved=new byte[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++)
            moved[y*W+x]=source[y*W+Math.min(W-1,x+dx)];
        var next=WorldAnchorTest.f(moved,down,1_150_000_000L);
        var fit=LocalGroundAnchor.estimate(key,next,ZERO,1);
        Vec2 actual=new Vec2(dx*2*old.heightMetres()*old.crop().tanX()/W,0);
        if(fit==null||fit.translation().distance(actual)>.008||Math.abs(fit.heightRatio()-1)>.01)
            throw new AssertionError("dim lateral motion lost "+fit);
    }

    public static void main(String[] args){
        negative();
        stationary();
        translation();
        System.out.println("PASS dim translation, stationary floor, exposure changes, unrelated, periodic and noisy images");
        System.out.println("Lite low contrast contracts: 3 passed");
    }
}
