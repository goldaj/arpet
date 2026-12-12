package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Camera-independent view of the region around a fixed floor point.
 * Sample a square in metres, not an axis-aligned rectangle on the screen.
 * This is a short-lived luma grid from before the pet and UI were drawn.
 * Only the scene worker builds and compares grids. No pixels go in logs. */
final class ContactPatch {
    static final int N=48;
    static final double STEP=.019, MID=(N-1)*.5;
    static final class Scratch {
        ContactSearch wide;
        final double[] scores=new double[13*13];
        final float[] scaled=new float[N*N];
        final float[] current=new float[N*N];
    }
    final float[] pixels;
    final Vec2 target;
    final long time;
    final int valid;
    final boolean usable;
    final double contrast;
    record Fit(Vec2 shift,double scale,double support,double margin,long key){}

    static double sample(GroundFlow.Frame f,double x,double z,double h){
        var m=f.view();
        double d=m[6]*h-m[2]*x-m[10]*z;
        if(d<.20||d>h*2.7)return -1;
        double u=((m[0]*x-m[4]*h+m[8]*z)/(f.crop().tanX()*d)+1)*f.width()*.5-.5;
        double v=((m[1]*x-m[5]*h+m[9]*z)/(f.crop().tanY()*d)+1)*f.height()*.5-.5;
        if(u<0||u>=f.width()-1||v<0||v>=f.height()-1)return -1;
        int i=(int)u,j=(int)v;
        u-=i;v-=j;
        return (1-v)*((1-u)*f.at(i,j)+u*f.at(i+1,j))+v*((1-u)*f.at(i,j+1)+u*f.at(i+1,j+1));
    }

    ContactPatch(Vec2 at,GroundFlow.Frame frame,LivePoseFusion.Pose p,float[] storage){
        pixels=storage;
        target=at;time=frame.time();
        int n=0;
        double sum=0,square=0;
        Vec2 local=at.minus(p.horizontal());
        double h=p.height(),b=.3*STEP;
        // Integrate over a small footprint to reduce aliasing as the
        // distance, camera heading and projected texel size change.
        for(int j=0;j<N;j++)for(int i=0;i<N;i++){
            double x=local.x()+(i-MID)*STEP,z=local.z()+(j-MID)*STEP;
            double m=sample(frame,x,z,h);
            if(m>=0){
                double a=sample(frame,x-b,z-b,h),c=sample(frame,x+b,z+b,h);
                double l=sample(frame,x-b,z+b,h),r=sample(frame,x+b,z-b,h);
                if(a>=0&&c>=0&&l>=0&&r>=0)m=(a+c+l+r+m)*.20;
                sum+=m;square+=m*m;n++;
            }
            pixels[j*N+i]=(float)m;
        }
        valid=n;
        contrast=n<2?0:Math.sqrt(Math.max(0,(square-sum*sum/n)/n));
        usable=visible();
    }
    // Require texture in two directions. A single stripe constrains
    // motion across its edge, but not motion along the edge.
    private boolean visible(){
        if(valid<=.58*N*N||contrast<=3.5)return false;
        double xx=0,xz=0,zz=0;
        for(int j=1;j<N-1;j++)for(int i=1;i<N-1;i++){
            int k=j*N+i;
            if(pixels[k+1]<0||pixels[k-1]<0||pixels[k-N]<0||pixels[k+N]<0)continue;
            double x=pixels[k+1]-pixels[k-1],z=pixels[k+N]-pixels[k-N];
            xx+=x*x;xz+=x*z;zz+=z*z;
        }
        return xx*zz-xz*xz>.008*(xx+zz)*(xx+zz);
    }
    private double score(ContactPatch other,double sx,double sy,double scale,int step){
        double r=0,t=0,rr=0,tt=0,rt=0;
        double ax=MID*(1-scale)+sx,ay=MID*(1-scale)+sy;
        int n=0;
        for(int j=3;j<N-3;j+=step){
            double v=ay+j*scale;
            if(v<0||v>=N-1)continue;
            int y=(int)v;
            v-=y;
            for(int i=3;i<N-3;i+=step){
                double a=pixels[j*N+i];
                if(a<0)continue;
                double u=ax+i*scale;
                if(u<0||u>=N-1)continue;
                int x=(int)u,off=y*N+x;
                u-=x;
                double a0=other.pixels[off],b0=other.pixels[off+1],a1=other.pixels[off+N],b1=other.pixels[off+N+1];
                if(a0<0||a1<0||b0<0||b1<0)continue;
                double b=(1-v)*(a0+u*(b0-a0))+v*(a1+u*(b1-a1));
                r+=a;t+=b;
                rr+=a*a;tt+=b*b;rt+=a*b;
                n++;
            }
        }
        if(n*step*step<840)return -1;
        double ra=rr-r*r/n,ta=tt-t*t/n;
        if(ra<8*n||ta<8*n)return -1;
        return (rt-r*t/n)/Math.sqrt(ra*ta);
    }
    private void zoom(float[] dest,double scale){
        for(int j=0;j<N;j++)for(int i=0;i<N;i++){
            int k=j*N+i;
            double u=(i-MID)*scale+MID,v=(j-MID)*scale+MID;
            dest[k]=-1;
            if(u<0||u>=N-1||v<0||v>=N-1)continue;
            int x=(int)u,y=(int)v,off=y*N+x;
            double a=pixels[off],b=pixels[off+1],c=pixels[off+N],d=pixels[off+N+1];
            if(a<0||b<0||c<0||d<0)continue;
            v-=y;u-=x;
            dest[k]=(float)((1-v)*(a+u*(b-a))+v*(c+u*(d-c)));
        }
    }
    private double coarse(float[] other,int x,int y){
        int shift=x+y*N,n=0;
        double r=0,t=0,rr=0,tt=0,rt=0;
        for(int j=3;j<N-3;j+=3){
            if(j+y<0||j+y>=N)continue;
            for(int i=3;i<N-3;i+=3){
                if(i+x<0||i+x>=N)continue;
                double a=pixels[j*N+i],b=other[j*N+i+shift];
                if(a<0||b<0)continue;
                r+=a;t+=b;
                rr+=a*a;tt+=b*b;rt+=a*b;
                n++;
            }
        }
        if(n*9<840)return -1;
        double ra=rr-r*r/n,ta=tt-t*t/n;
        if(ra<8*n||ta<8*n)return -1;
        return (rt-r*t/n)/Math.sqrt(ra*ta);
    }
    /** Maximise normalized cross-correlation with an explicit scale.
     * Reject alternate peaks on repetitive patterns at the call site. */
    Fit fit(ContactPatch other,Scratch scratch){
        if(!usable||!other.usable||!target.equals(other.target)||time>=other.time)return null;
        double peak=-1,dx=0,dz=0,scale=1;
        double[] scores=scratch.scores;
        float[] scaled=scratch.scaled;
        java.util.Arrays.fill(scores,-1);
        for(int s=-1;s<=1;s++){
            if(Thread.currentThread().isInterrupted())return null;
            double ratio=1+.07*s;
            if(s!=0)other.zoom(scaled,ratio);
            int k=0;
            for(int z=-6;z<=6;z++)for(int x=-6;x<=6;x++){
                double hit=coarse(s==0?other.pixels:scaled,x,z);
                if(hit>peak){peak=hit;dx=x*ratio;dz=z*ratio;scale=ratio;}
                scores[k]=Math.max(scores[k],hit);
                k++;
            }
        }
        double second=-1;
        for(int j=0;j<scores.length;j++){
            double a=dx+6-j%13,b=dz+6-j/13;
            if(a*a+b*b>9)second=Math.max(second,scores[j]);
        }
        if(peak<.51)return null;
        // Refine to a fraction of a cell around the unique candidate.
        peak=score(other,dx,dz,scale,2);
        for(double rate=.5;rate>.06;rate*=.5){
            for(int axis=0;axis<3;axis++){
                double ax=axis==0?rate:0,az=axis==1?rate:0,as=axis==2?.07*rate:0;
                double left=score(other,dx-ax,dz-az,scale-as,2);
                double right=score(other,dx+ax,dz+az,scale+as,2);
                if(peak>=left&&peak>=right)continue;
                double sign=left>right?-1:1;
                dx+=ax*sign;dz+=az*sign;scale+=as*sign;peak=Math.max(left,right);
            }
        }
        return new Fit(new Vec2(dx*STEP,dz*STEP),scale,peak,peak-second,time);
    }
}
