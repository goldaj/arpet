package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import java.util.ArrayDeque;

/** Short-lived static layers only. Revalidate each original measurement
 * against the new image. Reprojected pixels never re-enter this history. */
final class ReliefHistory {
    private static final long LIFE=610_000_000L;
    private static final long HELD_LIMIT=12_000_000_000L,MAX_GAP=1_600_000_000L;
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
    private long checked,sourceAge;
    int restored(){return restored;}
    long sourceAge(){return sourceAge;}
    void clear(){layers.clear();restored=0;checked=sourceAge=0;}

    // The original samples are immutable after publication. Only the deque
    // and continuity clock belong to the separate stationary reviewer.
    ReliefHistory snapshot(){
        if(layers.isEmpty())return null;
        var result=new ReliefHistory();
        result.layers.addAll(layers);
        result.checked=checked;
        return result;
    }

    // Observations passed to a reviewer always keep their original exposure.
    // Copy fresh stereo pixels, never the projected history, a semantic
    // fill, an interpolated span or a result from a later classification.
    ReliefHistory snapshot(DepthMatte.Layer measured){
        if(measured==null||measured.fresh()==null||measured.view().camera().time()!=checked)return snapshot();
        var out=snapshot();
        if(out==null){out=new ReliefHistory();out.checked=checked;}
        byte[] field=measured.fresh();
        if(!out.layers.isEmpty()&&out.layers.getFirst().view.sameImage(measured.view())){
            byte[] original=out.layers.removeFirst().field;
            field=field.clone();
            for(int i=0;i<field.length;i++)if(original[i]!=0)field[i]=original[i];
        }
        if(out.layers.size()>=CAP)out.layers.removeLast();
        out.layers.addFirst(new Entry(measured.view(),field));
        return out;
    }

    // Keep a single *original* sample for the short pause at the end of a
    // camera move. Never keep a held/reprojected output, even indirectly.
    ReliefHistory strongest(long time,int minimum){
        var first=layers.peekFirst();
        if(first==null||first.view.camera().time()!=time||first.view.image().blurred())return null;
        int n=0;
        for(byte d:first.field)if(d!=0)n++;
        if(n<minimum)return null;
        var result=new ReliefHistory();
        result.checked=time;
        result.layers.add(first);
        result.samples=n;
        return result;
    }
    private int samples;
    int samples(){return samples;}
    long stamp(){return layers.isEmpty()?0:layers.getFirst().view.camera().time();}

    byte[] merge(View now,byte[] measured){
        if(measured!=null&&now.mask()!=null&&now.mask().hasMotion()){
            measured=measured.clone();
            now.mask().clearMoving(measured);
        }
        return validate(now,measured,false);
    }

    // The originals may be in use by the stationary reviewer. Replace a
    // matching entry without mutating any array it already received.
    int exclude(View labelled){
        var mask=labelled.mask();
        if(mask==null||!mask.hasMotion())return 0;
        int cleared=0;
        for(int i=layers.size();i>0;i--){
            var old=layers.removeFirst();
            if(old.view.sameImage(labelled)){
                var depth=old.field.clone();
                cleared+=mask.clearMoving(depth);
                old=new Entry(labelled,depth);
            }
            layers.addLast(old);
        }
        return cleared;
    }

    // Called only on visual AND inertial continuity. Recheck the original
    // static samples, never copy a semantic layer or start a new lifetime.
    byte[] held(View now){
        if(layers.isEmpty()||now.image().blurred()||now.camera().time()<=checked||
                now.camera().time()-checked>MAX_GAP){clear();return null;}
        var result=validate(now,null,true);
        if(restored<10){clear();return null;}
        return result;
    }

    byte[] pause(View now){
        if(layers.isEmpty()||now.image().blurred()||now.camera().time()<=checked||
            now.camera().time()-checked>MAX_GAP||now.camera().time()-stamp()>6_500_000_000L){
            clear();return null;
        }
        byte[] field=validate(now,null,true,true);
        // A few accidental colour matches after a change are not a surface.
        if(restored<Math.max(28,samples/6)){clear();return null;}
        return field;
    }

    // Compare at the fractional projection. Even a small pan moves the
    // high-contrast rim between pixels, where nearest-neighbour comparisons
    // reject the same physical edge. Test its centre and its surroundings.
    private static boolean appearance(GroundFlow.Frame f,GroundFlow.Frame old,int x,int y,double u,double v){
        int i=(int)u,j=(int)v,w=f.width();
        if(x<1||y<1||x>=w-1||y>=f.height()-1||i<1||j<1||i>=w-2||j>=f.height()-2)return false;
        int a=y*w+x,b=j*w+i;
        double dx=u-i,dy=v-j;
        var pixels=f.grey();var reference=old.grey();double error=0;
        for(int p=0;p<5;p++){
            int d=p==0?0:p==1?1:p==2?-1:p==3?w:-w;
            int k=b+d;
            double current=((pixels[k]&255)*(1-dx)+(pixels[k+1]&255)*dx)*(1-dy)+
                ((pixels[k+w]&255)*(1-dx)+(pixels[k+w+1]&255)*dx)*dy;
            double e=Math.abs(current-(reference[a+d]&255));
            if(e>(p==0?27:39))return false;
            error+=e;
        }
        return error<=83;
    }
    private byte[] validate(View now,byte[] measured,boolean held){
        return validate(now,measured,held,false);
    }
    private byte[] validate(View now,byte[] measured,boolean held,boolean pause){
        restored=0;sourceAge=0;
        var f=now.image();
        var c=now.camera();
        long t=c.time();
        long limit=held?HELD_LIMIT:LIFE;
        while(!layers.isEmpty()&&t-layers.getLast().view.camera().time()>limit)layers.removeLast();
        if(!layers.isEmpty()&&t<=layers.getFirst().view.camera().time())clear();
        checked=t;
        byte[] depth=measured;
        int w=f.width(),h=f.height();
        for(var previous:layers){
            var old=previous.view.image();
            var a=previous.view.camera();
            var delta=a.centre().minus(c.centre());
            if(!f.crop().equals(old.crop())||old.width()!=w||old.height()!=h||a.forward().dot(c.forward())<.90
                    ||delta.norm()>.37)continue;
            if(held){
                double limitCos=pause?.984:.9994;
                if(delta.norm()>(pause?.14:.065)||a.forward().dot(c.forward())<limitCos||a.up().dot(c.up())<limitCos)continue;
            }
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
                if(pause){
                    if(!appearance(f,old,x,y,u,v))continue;
                }else if(Math.abs(f.at(i,j)-old.at(x,y))>18)continue;
                if(held&&!pause){
                    if(x<1||y<1||x>=w-1||y>=h-1||i<1||j<1||i>=w-1||j>=h-1)continue;
                    int dx=(f.at(i+1,j)-f.at(i-1,j))-(old.at(x+1,y)-old.at(x-1,y));
                    int dy=(f.at(i,j+1)-f.at(i,j-1))-(old.at(x,y+1)-old.at(x,y-1));
                    if(Math.abs(dx)+Math.abs(dy)>41)continue;
                }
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
                sourceAge=Math.max(sourceAge,t-a.time());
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
