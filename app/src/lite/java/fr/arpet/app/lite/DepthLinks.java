package fr.arpet.app.lite;

import java.util.Arrays;

/** Join independently supported spans only within continuous image regions.
 * Retain the more distant bound with an additional margin. Do not copy the near edge onto a more distant object,
 * a moving contour, a visible ground ray or a low-confidence floor. */
final class DepthLinks {
    private int[] votes=new int[0];
    private byte[] far;
    private static final ThreadLocal<DepthLinks> WORK=ThreadLocal.withInitial(DepthLinks::new);
    static int join(DepthSweep.View view,byte[] field){
        return WORK.get().fill(view,field);
    }
    private int fill(DepthSweep.View view,byte[] field){
        var f=view.image();int w=f.width(),h=f.height();
        if(votes.length<field.length){votes=new int[field.length];far=new byte[field.length];}
        else Arrays.fill(votes,0);
        for(int i=0;i<field.length;i++)if(field[i]!=0){
            int x=i%w,y=i/w;
            if(x<w-2&&field[i+1]==0)span(view,field,i,1,Math.min(w-1-x,22));
            if(y>=h-2)continue;
            if(field[i+w]==0)span(view,field,i,w,Math.min(h-1-y,20));
            if(x<w-2&&field[i+w+1]==0)span(view,field,i,w+1,Math.min(Math.min(w-1-x,h-1-y),15));
            if(x>1&&field[i+w-1]==0)span(view,field,i,w-1,Math.min(Math.min(x,h-1-y),15));
        }
        int count=0;var cam=view.camera();
        for(int i=0;i<field.length;i++)if(votes[i]>=2){
            double dy=cam.forward().y()+cam.right().y()*(i%w-cam.cx())/cam.fx()+cam.up().y()*(i/w-cam.cy())/cam.fy();
            if(cam.centre().y()+dy*(far[i]&255)*DepthMatte.STEP<.14)continue;
            field[i]=far[i];count++;
        }
        return count;
    }
    private void span(DepthSweep.View view,byte[] field,int start,int stride,int max){
        byte[] grey=view.image().grey();var mask=view.mask();
        int a=field[start]&255,g=grey[start]&255,lo=g,hi=g,w=view.image().width();
        if(a>157)return;
        for(int j=1,k=start+stride;j<=max;j++,k+=stride){
            int v=grey[k]&255;
            if(Math.abs(v-g)>30||mask!=null&&SceneObjects.moving(mask.label(k%w,k/w)))return;
            lo=Math.min(lo,v);hi=Math.max(hi,v);g=v;
            if(hi-lo>45)return;
            int b=field[k]&255;
            if(b==0)continue;
            if(Math.abs(a-b)>4+Math.min(a,b)/10)return;
            int d=Math.max(a,b)+2+Math.min(a,b)/20;
            for(int t=start+stride;t<k;t+=stride){
                if(votes[t]++==0||d>(far[t]&255))far[t]=(byte)d;
            }
            return;
        }
    }
}
