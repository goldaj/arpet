package fr.arpet.app.lite;
import java.nio.ByteBuffer;

/** Low frequency indirect light from the live scene. Ignore saturated pixels
 * and use a bounded, slow colour adaptation. No pixel or sample leaves Lite. */
final class SceneLighting {
    private static final int COLS=6,ROWS=8;
    record Sample(double warmth,double blue,double side,int colors,double top,double contrast,byte[] zones){}
    private long time=-1;
    private double level=1,red,blue,dx,dz,contrast=.32,ambient=.5;
    private double u=-1,v=-1;
    float intensity(){return (float)level;}
    float red(){return (float)(1+red);}
    float green(){return (float)(1-.26*red-.16*blue);}
    float blue(){return (float)(1+blue);}
    float keyX(){return (float)(-.25+dx);}
    float keyZ(){return (float)( .31+dz);}
    float contrast(){return (float)contrast;}
    float ambient(){return (float)ambient;}
    void reset(){time=-1;level=1;red=blue=dx=dz=0;contrast=.32;ambient=.5;u=v=-1;}

    /** Project the contact into the uncomposited camera. All sampling is
     * bottom-up. A hidden or off-screen patch falls back to global exposure. */
    void focus(float[] view,LiteGeometry.Crop crop,fr.arpet.core.Vec2 at,double height){
        u=v=-1;
        if(at==null||view==null||crop==null)return;
        double depth=-(view[2]*at.x()+view[6]*height+view[10]*at.z()+view[14]);
        if(depth<.12)return;
        u=.5+.5*(view[0]*at.x()+view[4]*height+view[8]*at.z()+view[12])/(depth*crop.tanX());
        v=.5+.5*(view[1]*at.x()+view[5]*height+view[9]*at.z()+view[13])/(depth*crop.tanY());
    }
    private double local(byte[] zones,double fallback){
        if(zones==null||!(u>=0&&u<=1&&v>=0&&v<=1))return fallback;
        double sum=0,weights=0;
        for(int i=0;i<zones.length;i++){
            double x=i%COLS+.5-u*COLS,y=i/COLS+.5-v*ROWS;
            double weight=Math.max(0,3.8-x*x-y*y);
            sum+=weight*(zones[i]&255);weights+=weight;
        }
        return weights>0?sum/weights:fallback;
    }
    void observe(long now,double luma,Sample sample,float[] view){
        if(now<=time||!Double.isFinite(luma)||sample==null)return;
        double dt=time<=0?.08:Math.min(.2,(now-time)*1e-9);time=now;
        double speed=1-Math.exp(-dt/.73),slow=1-Math.exp(-dt/1.26);
        double local=local(sample.zones(),luma);
        double light=.55*luma+.45*local;
        level+=speed*(Math.max(.73,Math.min(1.20,.706+light*.00267))-level);
        ambient+=speed*(Math.min(1,Math.max(0,local/225.))-ambient);
        contrast+=slow*(sample.contrast()-contrast);
        double confidence=Math.min(1,sample.colors()/18.);
        red+=slow*(sample.warmth()*confidence-red);
        blue+=slow*(sample.blue()*confidence-blue);
        // Back-project the directional brightness gradient into the ground
        // plane. Turning the camera rotates the basis as well as the gradient.
        dx+=slow*(2.95*(view[0]*sample.side()+view[1]*sample.top())-dx);
        dz+=slow*(2.95*(view[8]*sample.side()+view[9]*sample.top())-dz);
    }
    private static double clip(double value,double limit){return Math.max(-limit,Math.min(limit,value));}
    static Sample sample(byte[] grey,int width,ByteBuffer u,int uStride,int uPixel,ByteBuffer v,int vStride,int vPixel,
                         int sensorWidth,int sensorHeight){
        int left=0,right=0,n=0;
        for(int i=0;i<grey.length;i+=width*12)for(int j=8;j<width/2;j+=13){
            left+=grey[i+j]&255;right+=grey[i+width-1-j]&255;n++;
        }
        double side=clip((right-left)/Math.max(1.,n*210.),.20);
        int height=grey.length/width;
        byte[] zones=new byte[COLS*ROWS];
        double mean=0,energy=0,top=0;
        for(int j=0;j<ROWS;j++)for(int i=0;i<COLS;i++){
            int sum=0;
            for(int y=1;y<8;y+=2)for(int x=1;x<8;x+=2){
                int px=(8*i+x)*width/(COLS*8),py=(8*j+y)*height/(ROWS*8);
                sum+=Math.max(12,Math.min(236,grey[py*width+px]&255));
            }
            int value=(sum+8)/16;
            zones[j*COLS+i]=(byte)value;
            mean+=value;energy+=value*value;
            top+=j>=ROWS/2?value:-value;
        }
        mean/=zones.length;
        double contrast=Math.min(1,Math.sqrt(Math.max(0,energy/zones.length-mean*mean))/70.);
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
            clip(blue/(Math.max(1,kept)*155.),.10),side,kept,clip(top/(zones.length*120.),.18),contrast,zones);
    }
}
