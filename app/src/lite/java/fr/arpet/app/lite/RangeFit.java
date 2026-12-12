package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayDeque;
/**
 * Estimate the metric distance from the lens to a dominant horizontal
 * plane using optical motion and changes of velocity. The unknown current
 * velocity is the intercept. Centring eliminates that intercept. The
 * ratio of centred RMS speeds gives the scale, without assuming that
 * either sensor is noiseless. Reject the unobservable constant-speed
 * case and require agreement of the three velocity components together.
 */
final class RangeFit {
    private record Sample(DirectFloor.Delta delta,Vec2 impulse,double up,Vec2 distance,double rise){}
    record Fit(double depth,Vec2 velocity,double rise,double correlation,double rms,long span){}
    private final ArrayDeque<Sample> samples=new ArrayDeque<>(28);
    void reset(){samples.clear();}
    Fit add(DirectFloor.Delta d,Vec2 dv,double up,Vec2 dist,double rise){
        if(d==null){reset();return null;}
        if(!samples.isEmpty()&&samples.peekLast().delta.time()!=d.from())reset();
        while(samples.size()>=26)samples.removeFirst();
        samples.addLast(new Sample(d,dv,up,dist,rise));
        if(samples.size()<8)return null;
        var it=samples.descendingIterator();
        double ratio=1,vx=0,vy=0,vz=0,x=0,y=0,z=0,a=0,b=0,c=0,xx=0,xy=0,yy=0;
        int n=0;
        // Keep only the longest consistent span and allocate one fit.
        double length=0,dx=0,dz=0,lift=0,score=0,error=0;long period=0;
        while(it.hasNext()){
            Sample s=it.next();
            var link=s.delta;
            double dt=(link.time()-link.from())*1e-9;
            long span=d.time()-link.from();
            ratio*=link.ratio();
            if(ratio<.37||ratio>2.7||span>865_000_000L)break;
            // i,j,k are optical velocities per metre of *current*
            // clearance. u,v,w are interval mean inertial velocities
            // relative to the final instantaneous velocity.
            vx-=s.impulse.x();vy-=s.up;vz-=s.impulse.z();
            double i=link.motion().x()/(ratio*dt),j=(link.ratio()-1)/(ratio*dt),k=link.motion().z()/(ratio*dt);
            double u=vx+s.distance.x()/dt,v=vy+s.rise/dt,w=vz+s.distance.z()/dt;
            x+=i;y+=j;z+=k;a+=u;b+=v;c+=w;
            xx+=i*i+j*j+k*k;xy+=i*u+j*v+k*w;yy+=u*u+v*v+w*w;n++;
            if(n<8||span<250_000_000L)continue;
            double first=xx-(x*x+y*y+z*z)/n,second=yy-(a*a+b*b+c*c)/n,cross=xy-(x*a+y*b+z*c)/n;
            if(first<.00075*n||second<.0033*n||cross<=0)continue;
            double corr=cross/Math.sqrt(first*second);
            if(corr<.81)continue;
            double depth=Math.sqrt(second/first),res=Math.sqrt(Math.max(0,2*(second-depth*cross)/n));
            if(depth<.09||depth>2.4||res>.127)continue;
            length=depth;dx=(x*depth-a)/n;dz=(z*depth-c)/n;
            lift=(y*depth-b)/n;score=corr;error=res;period=span;
        }
        return period==0?null:new Fit(length,new Vec2(dx,dz),lift,score,error,period);
    }
}
