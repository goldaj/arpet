package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Random;

/** Static multiscale texture in world coordinates. Independent of optical flow,
 * reference selection and display pose, with an optional moving foreground. */
final class MotionFixture {
    static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(.88,1,.359,.723,90);
    static final int W=128,H=192;
    private static final byte[] GRAIN=new byte[512*512];
    static{new Random(125).nextBytes(GRAIN);}
    private static double grain(double x,double z){
        int i=(int)Math.floor(x),j=(int)Math.floor(z);
        double fx=x-i,fy=z-j;
        int a=(j&511)<<9,b=((j+1)&511)<<9;
        i&=511;
        int r=(i+1)&511;
        return (GRAIN[a+i]*(1-fx)+GRAIN[a+r]*fx)*(1-fy)+(GRAIN[b+i]*(1-fx)+GRAIN[b+r]*fx)*fy;
    }
    static float[] orientation(double yaw,double tilt,double roll){
        double c=Math.cos(tilt),s=Math.sin(tilt),x=Math.sin(yaw),z=Math.cos(yaw);
        double a=Math.cos(roll),b=Math.sin(roll);
        float[] v=new float[16];
        v[0]=(float)(z*a-x*s*b);v[4]=(float)(c*b);v[8]=(float)(-x*a-z*s*b);
        v[1]=(float)(-z*b-x*s*a);v[5]=(float)(c*a);v[9]=(float)(x*b-z*s*a);
        v[2]=(float)(x*c);v[6]=(float)s;v[10]=(float)(z*c);v[15]=1;
        return v;
    }
    static GroundFlow.Frame image(long time,Vec2 origin,double h,float[] view,float[] sensed,int scene){
        Random noise=new Random(time);
        byte[] grey=new byte[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double u=(2*(x+.5)/W-1)*CROP.tanX(),v=(2*(y+.5)/H-1)*CROP.tanY();
            double dy=view[6]-view[4]*u-view[5]*v;
            double depth=h/Math.max(.05,dy);
            double a=origin.x()+depth*(view[0]*u+view[1]*v-view[2]);
            double b=origin.z()+depth*(view[8]*u+view[9]*v-view[10]);
            double light=118+9*Math.sin(time*1.6e-9);
            double tone=grain(a*12,b*12)*.15+grain(a*34,b*34)*.21+grain(a*69,b*69)*.09;
            if(scene==1&&x<24+13*Math.sin(time*3e-9)&&y>45)tone=grain((x+time*1e-8)*.21,y*.32)*.65+14;
            if(scene==2)tone=.19*grain(a*6,b*44)+.11*grain(a*27,b*42)+9*Math.sin(a*38);
            if(scene==3)tone=4*Math.sin(a*16)+grain(a*6,b*20)*.012;
            if(scene==4)tone=34*Math.sin(a*35);
            if(scene==5)tone=0;
            if(scene==6)tone=100*(noise.nextDouble()-.5);
            if(scene==7)tone=.22*grain(a*4,b*5)+.035*grain(a*29,b*31);
            if(scene==8)tone=grain(a*9,b*10)*.24+.12*grain(a*22,b*23)+.07*grain(a*62,b*55);
            double signal=light+tone+(scene==4||scene==5?0:4*(noise.nextDouble()-.5));
            grey[y*W+x]=(byte)Math.max(0,Math.min(255,Math.round(signal)));
        }
        return new GroundFlow.Frame(W,H,grey,sensed,CROP,1.58,time,new Vec2(0,0));
    }
}
