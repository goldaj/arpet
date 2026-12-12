package fr.arpet.app.lite;
import java.nio.ByteBuffer;

/** Low frequency indirect light from the live scene. Ignore saturated pixels
 * and use a bounded, slow colour adaptation. No pixel or sample leaves Lite. */
final class SceneLighting {
    record Sample(double warmth,double blue,double side,int colors){}
    private long time=-1;
    private double level=1,red,blue,dx,dz;
    float intensity(){return (float)level;}
    float red(){return (float)(1+red);}
    float green(){return (float)(1-.26*red-.16*blue);}
    float blue(){return (float)(1+blue);}
    float keyX(){return (float)(-.48+dx);}
    float keyZ(){return (float)( .62+dz);}
    void reset(){time=-1;level=1;red=blue=dx=dz=0;}
    void observe(long now,double luma,Sample sample,float[] view){
        if(now<=time||!Double.isFinite(luma)||sample==null)return;
        double dt=time<=0?.08:Math.min(.2,(now-time)*1e-9);time=now;
        double speed=1-Math.exp(-dt/.73),slow=1-Math.exp(-dt/1.26);
        level+=speed*(Math.max(.78,Math.min(1.20,.74+luma*.00232))-level);
        double confidence=Math.min(1,sample.colors()/18.);
        red+=slow*(sample.warmth()*confidence-red);
        blue+=slow*(sample.blue()*confidence-blue);
        dx+=slow*(view[0]*sample.side()-dx);
        dz+=slow*(view[8]*sample.side()-dz);
    }
    private static double clip(double value,double limit){return Math.max(-limit,Math.min(limit,value));}
    static Sample sample(byte[] grey,int width,ByteBuffer u,int uStride,int uPixel,ByteBuffer v,int vStride,int vPixel,
                         int sensorWidth,int sensorHeight){
        int left=0,right=0,n=0;
        for(int i=0;i<grey.length;i+=width*12)for(int j=8;j<width/2;j+=13){
            left+=grey[i+j]&255;right+=grey[i+width-1-j]&255;n++;
        }
        double side=clip((right-left)/Math.max(1.,n*210.),.20);
        int red=0,blue=0,kept=0;
        // On some devices U and V are interleaved with unequal positions.
        // Never assume a shared buffer, pixel stride or last row padding.
        if(u!=null&&v!=null)for(int y=1;y<=6;y++)for(int x=1;x<=8;x++){
            int i=x*sensorWidth/18,j=y*sensorHeight/14;
            int up=u.position()+j*uStride+i*uPixel,vp=v.position()+j*vStride+i*vPixel;
            if(up<u.position()||up>=u.limit()||vp<v.position()||vp>=v.limit())continue;
            int cb=(u.get(up)&255)-128,cr=(v.get(vp)&255)-128;
            if(cb*cb+cr*cr>54*54)continue;
            blue+=cb;red+=cr;kept++;
        }
        return new Sample(clip(red/(Math.max(1,kept)*190.),.092),
            clip(blue/(Math.max(1,kept)*155.),.10),side,kept);
    }
}
