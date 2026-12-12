package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayDeque;
/** Each measured direction removes two degrees of freedom from the
 * velocity. Use the accelerometer to transport these constraints to the
 * same date. A turn is needed to recover the speed along the current ray. */
final class BearingWindow {
    private static final long MS=1_000_000L;
    private record Sample(long start,PairDirection.Estimate direction,Vec2 impulse,double up,Vec2 mean,double rise){}
    record Fit(Vec2 velocity,double rise,double error,double rank,int count,long span){}
    private final ArrayDeque<Sample> samples=new ArrayDeque<>(36);
    private long last;
    void reset(){samples.clear();last=0;}
    void add(long from,long at,PairDirection.Estimate dir,Vec2 impulse,double up,Vec2 distance,double rise){
        if(from!=last)reset();
        if(at<=from){reset();return;}
        while(!samples.isEmpty()&&(samples.size()>=38||at-samples.peekFirst().start>1160*MS))samples.removeFirst();
        double dt=(at-from)*1e-9;
        samples.addLast(new Sample(from,dir,impulse,up,distance.times(1/dt),rise/dt));
        last=at;
    }
    Fit fit(Vec2 v,double rise){
        if(samples.size()<9||samples.peekLast().direction==null)return null;
        var iterator=samples.descendingIterator();
        double x=0,y=0,z=0;
        double xx=0,xy=0,xz=0,yy=0,yz=0,zz=0,bx=0,by=0,bz=0,ww=0,sq=0;
        int n=0;
        long span=0;
        while(iterator.hasNext()){
            Sample s=iterator.next();
            x-=s.impulse.x();y-=s.up;z-=s.impulse.z();
            if(s.direction==null)continue;
            double a=s.direction.axis().x(),b=s.direction.up(),c=s.direction.axis().z();
            double i=x+s.mean.x(),j=y+s.rise,k=z+s.mean.z();
            // V is the velocity at the latest endpoint. i,j,k are
            // the older interval mean relative to V, from acceleration.
            // Project (V + relative) orthogonally to the observed unit
            // axis with P=I-aa'. Sum P V = -P relative, down-weighting
            // directions in conflict with the current velocity estimate.
            double dot=i*a+j*b+k*c;
            i-=a*dot;j-=b*dot;k-=c*dot;
            double r=v.x()+i,t=rise+j,u=v.z()+k;
            double d=a*r+b*t+c*u;
            double residual=r*r+t*t+u*u-d*d;
            if(d+dot<.14||residual>.11)continue;
            double w=Math.min(1,s.direction.count()/35.)/(1+residual/.0144);
            xx+=w*(1-a*a);xy-=w*a*b;xz-=w*a*c;yy+=w*(1-b*b);yz-=w*b*c;zz+=w*(1-c*c);
            bx-=w*i;by-=w*j;bz-=w*k;ww+=w;
            sq+=w*(i*i+j*j+k*k);
            n++;
            span=last-s.start;
        }
        if(ww<6||n<8||span<350*MS)return null;
        double a=yy*zz-yz*yz,b=xz*yz-xy*zz,c=xy*yz-xz*yy;
        double d=xx*zz-xz*xz,e=xy*xz-xx*yz,f=xx*yy-xy*xy;
        double det=xx*a+xy*b+xz*c;
        // Normalized inverse trace of the covariance. Parallel axes
        // leave longitudinal speed undetermined.
        double rank=det/((a+d+f)*ww);
        if(!(rank>.013))return null;
        double i=(a*bx+b*by+c*bz)/det,j=(b*bx+d*by+e*bz)/det,k=(c*bx+e*by+f*bz)/det;
        double error=Math.sqrt(Math.max(0,(sq-i*bx-j*by-k*bz)/ww));
        if(!(error<.082))return null;
        return new Fit(new Vec2(i,k),j,error,rank,n,span);
    }
}
