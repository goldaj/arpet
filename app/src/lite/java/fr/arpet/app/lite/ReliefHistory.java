package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import java.util.ArrayDeque;

/** Short-lived static layers only. Revalidate each original measurement
 * against the new image. Reprojected pixels never re-enter this history. */
final class ReliefHistory {
    private static final long LIFE=610_000_000L;
    private static final int CAP=3;
    // The mask stores a conservative upper bound. Undo the typical
    // uncertainty margin for projection, retain it for the depth test.
    private static final double[] RANGES=ranges();
    private static double[] ranges(){
        double[] table=new double[256];
        for(int i=1;i<table.length;i++){
            double f=i*DepthMatte.STEP-.115;
            table[i]=f<=1.039?f/1.039:2*f/(.939+Math.sqrt(.939*.939+.4*f));
        }
        return table;
    }
    private record Entry(View view,byte[] field){}
    private final ArrayDeque<Entry> layers=new ArrayDeque<>(CAP);
    private int restored;
    int restored(){return restored;}
    void clear(){layers.clear();restored=0;}

    byte[] merge(View now,byte[] measured){
        restored=0;
        var f=now.image();
        var c=now.camera();
        long t=c.time();
        while(!layers.isEmpty()&&t-layers.getLast().view.camera().time()>LIFE)layers.removeLast();
        if(!layers.isEmpty()&&t<=layers.getFirst().view.camera().time())clear();
        byte[] depth=measured;
        int w=f.width(),h=f.height();
        for(var previous:layers){
            var old=previous.view.image();
            var a=previous.view.camera();
            var delta=a.centre().minus(c.centre());
            if(!f.crop().equals(old.crop())||old.width()!=w||old.height()!=h||a.forward().dot(c.forward())<.90
                    ||delta.norm()>.37)continue;
            var map=new RayTransfer(a,c);
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int level=previous.field[y*w+x]&255;
                if(level==0)continue;
                double d=RANGES[level],z=map.depth(x,y,d);
                if(z<.2||d<.2)continue;
                double u=map.x(x,y,d,z);
                double v=map.y(x,y,d,z);
                if(!(u>=0&&u<w-1&&v>=0&&v<h-1))continue;
                int i=(int)(u+.5),j=(int)(v+.5),k=j*w+i;
                if(depth!=null&&depth[k]!=0||now.mask()!=null&&SceneObjects.moving(now.mask().label(i,j)))continue;
                if(Math.abs(f.at(i,j)-old.at(x,y))>18)continue;
                if(w%4==0&&h%4==0&&f.chroma()!=null&&old.chroma()!=null&&f.chroma().length==w*h/8&&old.chroma().length==w*h/8){
                    int a0=2*((y/4)*(w/4)+x/4),b0=2*((j/4)*(w/4)+i/4);
                    var p=old.chroma();var q=f.chroma();
                    if(Math.abs((p[a0]&255)-(q[b0]&255))+Math.abs((p[a0+1]&255)-(q[b0+1]&255))>23)continue;
                }
                double far=z+(level*DepthMatte.STEP-d)+.05;
                double up=c.forward().y()+(i-c.cx())*c.right().y()/c.fx()+(j-c.cy())*c.up().y()/c.fy();
                if(far>=255*DepthMatte.STEP||c.centre().y()+far*up<.105)continue;
                if(depth==measured)depth=measured==null?new byte[w*h]:measured.clone();
                depth[k]=(byte)Math.ceil(far/DepthMatte.STEP);
                restored++;
            }
        }
        if(measured!=null){
            if(layers.size()>=CAP)layers.removeLast();
            layers.addFirst(new Entry(now,measured));
        }
        return depth;
    }
}
