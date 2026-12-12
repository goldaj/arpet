package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Locate two distinct translational speeds in the same pair of exposures.
 * For a horizontal foreground surface at altitude a and camera height h,
 * the floor moves by (h-a)/h of the recovered foreground translation.
 * A second mode is only a hypothesis. The accelerometer must agree before
 * it can affect the view. Scratch arrays belong to the direct worker. */
final class ParallaxProfile {
    // Each bit corresponds to a source cell in an 8 by 8 bottom-up grid.
    // Motion and rise, when measured, use units of the old camera height.
    record Layer(double factor,double support,double main,long cells,Vec2 motion,double rise){}
    private final double[] selected=new double[64];
    private final double[][] loss=new double[64][12];
    private final double[] information=new double[64];
    private final int[] counts=new int[64];
    private final double[] hist=new double[12];
    Layer measure(GroundFlow.Frame old,byte[] source,float[] next,byte[] dest,
                  double bx,double by,double bz,double bias){
        int w=old.width(),h=old.height();
        float[] a=old.view(),b=next;
        double fx=w/(2*old.crop().tanX()),fy=h/(2*old.crop().tanY());
        double cx=(w-1)*.5,cy=(h-1)*.5;
        int n=hist.length,m=loss.length;
        for(var c:loss)java.util.Arrays.fill(c,0);
        java.util.Arrays.fill(information,0);
        java.util.Arrays.fill(counts,0);
        java.util.Arrays.fill(hist,0);
        // Project each ray under pure rotation. Along the line of motion,
        // compare the same pixel at 12 possible translation factors with
        // a bounded photometric loss and the exposure offset already fitted.
        for(int j=2;j<h-2;j+=4){
            double ny=(j-cy)/fy;
            for(int i=2;i<w-2;i+=4){
                int cell=8*(8*j/h)+8*i/w;
                double nx=(i-cx)/fx;
                double q=a[6]-a[4]*nx-a[5]*ny;
                if(q<.4)continue;
                double rx=a[0]*nx+a[1]*ny-a[2],rz=a[8]*nx+a[9]*ny-a[10];
                double d=-b[2]*rx-b[10]*rz+q*b[6];
                if(d<.45)continue;
                double u=(b[0]*rx+b[8]*rz-q*b[4])/d;
                double v=(b[1]*rx+b[9]*rz-q*b[5])/d;
                double x=cx+u*fx,y=cy+v*fy;
                double dx=-fx*q*(bx+u*bz)/d,dy=-fy*q*(by+v*bz)/d;
                int r=j*w+i;
                double ix=.5*((source[r+1]&255)-(source[r-1]&255));
                double iy=.5*((source[r+w]&255)-(source[r-w]&255));
                double slope=ix*dx+iy*dy;
                if(Math.abs(slope)<2.6||x<2||y<2||x>=w-3||y>=h-3||
                        x+1.9*dx<1||y+1.9*dy<1||x+1.9*dx>=w-2||y+1.9*dy>=h-2)continue;
                // Projected motion is monotone as long as depth
                // stays positive. Bound the exact far endpoint as well.
                double max=1.2/(1+1.2*bz*q/d);
                if(!(max>0&&x+max*dx>=1&&y+max*dy>=1&&x+max*dx<w-2&&y+max*dy<h-2))continue;
                counts[cell]++;
                double ref=(source[r]&255)+bias;
                double fac=1/(1.65+.045*(ix*ix+iy*iy));
                information[cell]+=Math.min(64,slope*slope*fac);
                double perspective=bz*q/d;
                for(int l=0;l<n;l++){
                    double scale=(l+1)*.1;
                    double f=scale/(1+scale*perspective);
                    double xx=x+f*dx,yy=y+f*dy;
                    int k=(int)yy*w+(int)xx;
                    double sx=xx-(int)xx,sy=yy-(int)yy;
                    double p00=dest[k]&255,p10=dest[k+1]&255,p01=dest[k+w]&255,p11=dest[k+w+1]&255;
                    double observed=(1-sy)*(p00+sx*(p10-p00))+sy*(p01+sx*(p11-p01));
                    double z=observed-ref;
                    double sq=z*z*fac;
                    loss[cell][l]+=sq/(1+sq/5);
                }
            }
        }
        // One vote at most per textured cell. Reject flat or truncated
        // minima. Interpolate the winning ratio into adjacent bins.
        for(int c=0;c<m;c++){
            selected[c]=0;
            if(counts[c]<4||information[c]<44)continue;
            double[] v=loss[c];
            int best=0;
            for(int i=1;i<n;i++)if(v[i]<v[best])best=i;
            if(v[best]>.9*counts[c]||best==0||best==n-1)continue;
            double val=v[best],l=v[best-1]-val,r=v[best+1]-val;
            double signal=Math.min(v[Math.max(0,best-3)]-val,v[Math.min(n-1,best+3)]-val);
            if(signal<.16*counts[c])continue;
            double sub=best+.5*(l-r)/Math.max(.0000001,r+l);
            selected[c]=(sub+1)*.1;
            int i=(int)sub;
            double weight=Math.min(1,signal/10)*Math.min(1,counts[c]/7.);
            hist[i]+=weight*(1-(sub-i));hist[i+1]+=weight*(sub-i);
        }
        // Require independent support at the original rate and at a
        // slower peak, with a valley separating them.
        double main=hist[8]+hist[9]+hist[10];
        if(main<4.2)return null;
        int idx=1;
        for(int i=2;i<=6;i++)if(hist[i]>hist[idx])idx=i;
        double l=hist[idx-1],r=hist[idx+1],support=l+hist[idx]+r;
        if(support<4.1||hist[idx]<r||hist[idx]<l||hist[idx]<1.9||
            hist[idx]<1.95*Math.min(hist[7],hist[8]))return new Layer(1,0,main,0,null,0);
        double factor=(idx+1+(r-l)/support)*.1;
        long cells=0;
        for(int i=0;i<m;i++)if(selected[i]>0&&Math.abs(selected[i]-factor)<.105)cells|=1L<<i;
        return new Layer(factor,support,main,cells,null,0);
    }
}
