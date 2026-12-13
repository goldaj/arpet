package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;

/** Match a moving region between two semantic inferences. Reproject a sparse
 * appearance template through the camera motion before estimating independent
 * subject motion. No identity, skeleton or persistent trajectory is needed.
 * All work buffers are bounded and reused on the renderer thread. */
final class SilhouetteMotion {
    private static final int CAP=64;
    private final int[] px=new int[CAP],py=new int[CAP],luma=new int[CAP],cb=new int[CAP],cr=new int[CAP];
    private int count,w,h;
    private boolean colour;
    int x,y;

    boolean follow(DepthMatte.Layer layer,SceneObjects.Shape shape,Camera to,GroundFlow.Frame recent,V delta){
        if(shape.pixels()<150||shape.width()<8||shape.height()<10)return false;
        var source=layer.view().image();
        var old=layer.view().camera();
        w=source.width();h=source.height();
        colour=source.chroma()!=null&&recent.chroma()!=null&&source.chroma().length==w*h/8
            &&recent.chroma().length==w*h/8&&w%4==0&&h%4==0;
        count=0;
        int strideX=Math.max(2,shape.width()/7),strideY=Math.max(2,shape.height()/10);
        int lo=255,hi=0;
        for(int v=shape.bottom()+strideY/2;v<=shape.top()&&count<CAP;v+=strideY)
            for(int u=shape.left()+strideX/2;u<=shape.right()&&count<CAP;u+=strideX){
                int i=v*w+u;
                if(layer.moving()[i]!=shape.id()||layer.distances()[i]==0)continue;
                double z=(layer.distances()[i]&255)*DepthMatte.STEP;
                V dir=delta.plus(old.ray(u,v).times(z));
                double depth=dir.dot(to.forward());
                if(depth<.18)continue;
                int a=(int)Math.round(to.cx()+to.fx()*dir.dot(to.right())/depth);
                int b=(int)Math.round(to.cy()+to.fy()*dir.dot(to.up())/depth);
                px[count]=a;py[count]=b;
                int q=source.at(u,v);
                lo=Math.min(lo,q);hi=Math.max(hi,q);luma[count]=q;
                if(colour){
                    int j=2*((v>>2)*(w>>2)+(u>>2));
                    cb[count]=source.chroma()[j]&255;cr[count]=source.chroma()[j+1]&255;
                }
                count++;
            }
        if(count<12||hi-lo<18)return false;
        long age=(to.time()-old.time())/1_000_000L;
        int extent=age<=95?20:age<=190?36:48;
        int up=age<=150?12:20;
        int best=cost(recent,0,0),second=Integer.MAX_VALUE;
        int dx=0,dy=0;
        if(best>6*count){
            for(int j=-up;j<=up;j+=4)for(int i=-extent;i<=extent;i+=4){
                if(i==0&&j==0)continue;
                int value=cost(recent,i,j);
                if(value<best){best=value;dx=i;dy=j;}
            }
            int u=dx,v=dy;
            for(int j=v-3;j<=v+3;j++)for(int i=u-3;i<=u+3;i++){
                int value=cost(recent,i,j);
                if(value<best){best=value;dx=i;dy=j;}
            }
            if(best>20*count)return false;
            for(int j=-up;j<=up;j+=8)for(int i=-extent;i<=extent;i+=8){
                if(Math.abs(i-dx)+Math.abs(j-dy)<12)continue;
                second=Math.min(second,cost(recent,i,j));
            }
            if(second-best<2*count&&best>11*count)return false;
        }
        x=dx;y=dy;
        return true;
    }

    private int cost(GroundFlow.Frame frame,int u,int v){
        int sum=0,seen=0,hits=0;
        for(int i=0;i<count;i++){
            int a=px[i]+u,b=py[i]+v;
            if(a<0||b<0||a>=w||b>=h){sum+=20;continue;}
            seen++;
            int diff=Math.abs(luma[i]-frame.at(a,b));
            if(colour){
                int j=2*((b>>2)*(w>>2)+(a>>2));
                diff+=(Math.abs(cb[i]-(frame.chroma()[j]&255))+Math.abs(cr[i]-(frame.chroma()[j+1]&255)))/2;
            }
            sum+=Math.min(40,diff);
            if(diff<=20)hits++;
        }
        if(2*seen<count||100*hits<57*seen)return 100*count;
        return sum+(Math.abs(u)+Math.abs(v))*count/45;
    }
}
