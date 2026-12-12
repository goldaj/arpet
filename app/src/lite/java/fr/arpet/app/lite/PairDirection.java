package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Translation direction without a flat-floor assumption. A static point can
 * be on a wall or a tabletop. After removing rotation, its 2D motion defines
 * an epipolar plane through the camera centre. Find the unit vector closest
 * to these planes. Distances and object identities remain unknown.
 *
 * One instance belongs to the direct worker. Reuse the same scratch arrays for
 * each pair. The result contains only direction, uncertainty and segments. */
final class PairDirection {
    record Estimate(Vec2 axis,double up,int count,double strength,double rms,float[] segments){
        boolean usable(){return count>=18&&strength>.023&&rms<.035;}
    }
    private final double[] ox=new double[48],oy=new double[48],ref=new double[48],
        ix=new double[48],iy=new double[48];
    private final double[] nx=new double[96],ny=new double[96],nz=new double[96],wt=new double[96];
    private final float[] uv=new float[96*4];
    Estimate measure(GroundFlow.Frame old,byte[] source,float[] next,byte[] dest,
                     double bx,double by,double bz,double bias){
        int w=old.width(),h=old.height();
        float[] a=old.view(),b=next;
        double fx=w/(2*old.crop().tanX()),fy=h/(2*old.crop().tanY());
        double cx=(w-1)*.5,cy=(h-1)*.5;
        int n=0;
        // Bound work to 96 patches and at most 48 samples per patch.
        // Each patch keeps the full rotation of the rays, and fits just
        // two components of residual displacement. The original solution
        // is only a starting value for the local texture search.
        for(int row=0;row<12;row++)for(int col=0;col<8;col++){
            int left=col*w/8,right=(col+1)*w/8,bottom=row*h/12,top=(row+1)*h/12;
            double u0=0,v0=0,q0=0;
            int k=0;
            for(int j=bottom+1;j<top-1;j+=3){
                double ty=(j-cy)/fy;
                for(int i=left+1;i<right-1&&k<48;i+=3){
                    double tx=(i-cx)/fx;
                    double q=a[6]-a[4]*tx-a[5]*ty;
                    if(q<.24)continue;
                    double rx=a[0]*tx+a[1]*ty-a[2],rz=a[8]*tx+a[9]*ty-a[10];
                    double d=-b[2]*rx-b[10]*rz+q*b[6];
                    if(d<.45)continue;
                    double u=(b[0]*rx+b[8]*rz-q*b[4])/d;
                    double v=(b[1]*rx+b[9]*rz-q*b[5])/d;
                    int r=j*w+i;
                    double gx=.5*((source[r+1]&255)-(source[r-1]&255));
                    double gy=.5*((source[r+w]&255)-(source[r-w]&255));
                    if(gx*gx+gy*gy<2.2)continue;
                    ox[k]=cx+fx*u;oy[k]=cy+fy*v;ref[k]=(source[r]&255)+bias;
                    ix[k]=gx;iy[k]=gy;u0+=u;v0+=v;q0+=q/d;k++;
                }
            }
            if(k<12)continue;
            u0/=k;v0/=k;q0/=k;
            double dx=-fx*q0*(bx+u0*bz)/(1+q0*bz),dy=-fy*q0*(by+v0*bz)/(1+q0*bz);
            boolean finalStep=false;
            for(int iter=0;iter<=5;iter++){
                double xx=0,xy=0,yy=0,xr=0,yr=0,error=0;
                int count=0;
                for(int p=0;p<k;p++){
                    double x=ox[p]+dx,y=oy[p]+dy;
                    if(x<1||x>=w-2||y<1||y>=h-2)continue;
                    int r=(int)y*w+(int)x;
                    double fxp=x-(int)x,fyp=y-(int)y;
                    double tl=dest[r]&255,tr=dest[r+1]&255,bl=dest[r+w]&255,br=dest[r+w+1]&255;
                    double observed=(1-fyp)*(tl+fxp*(tr-tl))+fyp*(bl+fxp*(br-bl));
                    double gx=.5*(ix[p]+(1-fyp)*(tr-tl)+fyp*(br-bl));
                    double gy=.5*(iy[p]+(1-fxp)*(bl-tl)+fxp*(br-tr));
                    double z=observed-ref[p],norm=gx*gx+gy*gy;
                    double e=z*z/(2+.15*norm);
                    double weight=1/((5+norm*.11)*(1+e*.27));
                    error+=e/(1+e*.20);count++;
                    xx+=gx*gx*weight;xy+=gx*gy*weight;yy+=gy*gy*weight;
                    xr-=gx*z*weight;yr-=gy*z*weight;
                }
                double det=xx*yy-xy*xy;
                double trace=xx+yy;
                if(count<12||det<trace*trace*.022||det<trace*1.6||trace<6)break;
                double du=(yy*xr-xy*yr)/det,dv=(xx*yr-xy*xr)/det;
                if(finalStep||iter==5){
                    double ux=dx/fx,uy=dy/fy;
                    if(error>1.18*count||du*du+dv*dv>.15||dx*dx+dy*dy<1.6)break;
                    // (ux,uy) is parallel to -(tx+u0*tz, ty+v0*tz)
                    // in the destination camera. Depth drops out.
                    double x=uy,y=-ux,z=u0*uy-v0*ux;
                    double length=Math.sqrt(x*x+y*y+z*z);
                    nx[n]=x/length;ny[n]=y/length;nz[n]=z/length;
                    wt[n]=Math.min(1,det/(trace*9))*Math.min(1,(dx*dx+dy*dy)*.08)/(1+error/count);
                    uv[4*n]=(float)((.5+cx+u0*fx)/w);
                    uv[4*n+1]=(float)(1-(.5+cy+v0*fy)/h);
                    uv[4*n+2]=(float)(uv[4*n]+dx/w);
                    uv[4*n+3]=(float)(uv[4*n+1]-dy/h);
                    n++;break;
                }
                double rate=Math.min(1,1.6/Math.max(.01,Math.hypot(du,dv)));
                dx+=du*rate;dy+=dv*rate;
                if(du*du+dv*dv<.0036)finalStep=true;
            }
        }
        if(n<10)return null;
        double len=Math.sqrt(bx*bx+by*by+bz*bz);
        if(len<.002)return null;
        double x=bx/len,y=by/len,z=bz/len;
        // Iteratively reweighted least squares on the unit sphere.
        // Inverse iteration recovers the smallest eigenvector of the
        // normal matrix. Reject collinear or inconsistent support.
        int count=0;
        double spread=0,rms=0;
        for(int iter=0;iter<5;iter++){
            double xx=0,xy=0,xz=0,yy=0,yz=0,zz=0,sw=0,e=0;
            double limit=iter==0?.21:iter==1?.11:.055;
            count=0;
            for(int i=0;i<n;i++){
                double p=nx[i],q=ny[i],r=nz[i];
                double d=x*p+y*q+z*r;
                double weight=1/(1+d*d/(limit*limit));
                if(weight>=.5)count++;
                weight*=weight*wt[i];sw+=weight;e+=d*d*weight;
                xx+=p*p*weight;xy+=p*q*weight;xz+=p*r*weight;
                yy+=q*q*weight;yz+=q*r*weight;zz+=r*r*weight;
            }
            if(count<9||sw<1)return null;
            rms=Math.sqrt(e/sw);
            xx+=.0002*sw;yy+=.0002*sw;zz+=.0002*sw;
            double a0=yy*zz-yz*yz,b0=xz*yz-xy*zz,c0=xy*yz-xz*yy;
            double d0=xx*zz-xz*xz,e0=xy*xz-xx*yz,f0=xx*yy-xy*xy;
            spread=(a0+d0+f0)/(sw*sw);
            double i=a0*x+b0*y+c0*z,j=b0*x+d0*y+e0*z,k=c0*x+e0*y+f0*z;
            double size=Math.sqrt(i*i+j*j+k*k);
            if(!(size>1e-5))return null;
            x=i/size;y=j/size;z=k/size;
        }
        double sx=b[0]*x+b[1]*y+b[2]*z,sy=b[4]*x+b[5]*y+b[6]*z,sz=b[8]*x+b[9]*y+b[10]*z;
        // Preserve only final inliers for the optional geometric overlay.
        // UV uses top-left origin, like the other logged guide layers.
        int size=0;
        for(int i=0;i<n;i++)if(Math.abs(nx[i]*x+ny[i]*y+nz[i]*z)<=.055){
            System.arraycopy(uv,4*i,uv,size,4);size+=4;
        }
        if(size<36)return null;
        return new Estimate(new Vec2(sx,sz),sy,size/4,spread,rms,java.util.Arrays.copyOf(uv,size));
    }
}
