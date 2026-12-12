package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Check a visual change of scale against the change in mean vertical
 * velocity observed over two adjacent intervals. No double integration,
 * no altitude from the IMU alone, no interpolation across an outage. */
final class VerticalMotion {
    private static final long MS=1_000_000L;
    private static final int CAPACITY=160;
    private final long[] times=new long[CAPACITY];
    private final double[] up=new double[CAPACITY];
    private int index,count;
    private double gravity=9.80665;
    record Integral(double dv,double distance,double gravity,double peak){}
    private long start=-1,end=-1;
    private double velocity;
    double observed=Double.NaN,expected=Double.NaN,correction;
    void reset(){start=end=-1;observed=expected=Double.NaN;velocity=correction=0;}
    synchronized void clearSamples(){count=index=0;gravity=9.80665;}
    synchronized void sample(long time,double acceleration){
        if(!Double.isFinite(acceleration)||Math.abs(acceleration)>25||time<=0)return;
        if(count>0&&time<=times[(index+CAPACITY-1)%CAPACITY])return;
        times[index]=time;up[index]=acceleration;
        index=(index+1)%CAPACITY;count=Math.min(CAPACITY,count+1);
    }
    // Estimate bias only from quiet, contiguous samples near gravity.
    // The correction is held during motion and lost on a sensor restart.
    synchronized void calibrateAtRest(long endTime){
        long previous=endTime;
        double sum=0,squares=0;
        int n=0;
        for(int i=1;i<=count;i++){
            int k=(index+CAPACITY-i)%CAPACITY;
            if(times[k]>endTime)continue;
            if(previous-times[k]>55*MS)return;
            if(endTime-times[k]>550*MS)break;
            previous=times[k];sum+=up[k];squares+=up[k]*up[k];n++;
        }
        if(n<10||endTime-previous<475*MS)return;
        double mean=sum/n;
        if(Math.abs(mean-9.80665)<.22&&squares/n-mean*mean<.045)
            gravity+=.35*(mean-gravity);
    }
    /** Integrate a bounded, already sampled interval in sensor time.
     * Each segment contributes its exact first moment for linear acceleration. */
    synchronized Integral integral(long from,long to){
        if(from<=0||to-from<35*MS||to-from>1050*MS||count<3)return null;
        long previous=-1;
        double a=0,velocity=0,distance=0,peak=0;
        for(int i=0;i<count;i++){
            int k=(index+CAPACITY-count+i)%CAPACITY;
            long time=times[k];double b=up[k]-gravity;
            if(previous>0&&time>from){
                if(time-previous>55*MS)return null;
                long left=Math.max(from,previous),right=Math.min(to,time);
                double l=a+(b-a)*((double)(left-previous)/(time-previous));
                double r=a+(b-a)*((double)(right-previous)/(time-previous));
                peak=Math.max(peak,Math.max(Math.abs(l),Math.abs(r)));
                if(peak>7)return null;
                double dt=(right-left)*1e-9;
                distance+=velocity*dt+(2*l+r)*dt*dt/6;
                velocity+=(l+r)*dt*.5;
                if(time>=to)return new Integral(velocity,distance,gravity,peak);
            }
            if(i==0&&time>from)return null;
            previous=time;a=b;
        }
        return null;
    }
    void commit(long t0,double h0,long t1,double h1){
        if(t1-t0<40*MS||t1-t0>360*MS){reset();return;}
        start=t0;end=t1;velocity=(h1-h0)*1e9/(t1-t0);
    }
    // Difference of mean speeds is the integral of acceleration with a
    // triangular weight peaking at the boundary between the two intervals.
    synchronized double change(long a,long b,long c){
        if(a<=0||b<=a||c<=b||count<5)return Double.NaN;
        long previous=a;
        double integral=0,area=0;
        int n=0;
        for(int i=0;i<count;i++){
            int k=(index+CAPACITY-count+i)%CAPACITY;
            long time=times[k];
            if(time<a)continue;
            if(time>c)break;
            if(time-previous>55*MS)return Double.NaN;
            long next=(i+1<count)?Math.min(c,times[(k+1)%CAPACITY]):c;
            double seconds=(next-previous)*.5e-9;
            double weight=time<=b?(time-a)/(double)(b-a):(c-time)/(double)(c-b);
            integral+=(up[k]-gravity)*seconds*weight;
            area+=seconds*weight;
            previous=time;n++;
        }
        if(n<5||c-previous>45*MS||area<(c-a)*.36e-9)return Double.NaN;
        return integral;
    }
    LocalGroundAnchor.Fit constrain(LocalGroundAnchor.Fit fit,GroundFlow.Frame old,GroundFlow.Frame next,
            double baseHeight,long previousTime,double previousHeight,MatchTrace trace){
        observed=expected=Double.NaN;correction=0;
        long span=next.time()-previousTime;
        if(fit==null||trace==null||start<0||previousTime!=end||span<40*MS||span>360*MS||
                Math.abs(velocity)>1.55||trace.frameTime()!=next.time()||trace.referenceTime()!=old.time())return fit;
        double impulse=change(start,end,next.time());
        if(!Double.isFinite(impulse)||Math.abs(impulse)>1.8)return fit;
        double dt=span*1e-9;
        observed=(baseHeight*fit.heightRatio()-previousHeight)/dt;
        expected=velocity+impulse;
        // Only damp excessive changes. IMU evidence can never move a still
        // image, amplify an optical change, or invert the observed direction.
        double allowed=Math.max(0,Math.copySign(1,observed)*expected)+.085;
        if(Math.abs(observed)<=allowed)return fit;
        double trust=Math.min(.85,.28+24*fit.residual()+(fit.inliers()<12?.12:0));
        if(old.time()!=previousTime)trust*=.45;
        double dh=-Math.copySign(Math.min(.06,(Math.abs(observed)-allowed)*dt*trust),observed);
        float[] p=trace.accepted();
        Vec2 mean=new Vec2(0,0);int n=0;
        for(int i=0;i<p.length;i+=4){
            Vec2 point=GroundFlow.ground(next,p[i+2],p[i+3]);
            if(point!=null){mean=mean.plus(point);n++;}
        }
        if(n<8)return fit;
        correction=dh;
        return RelativeScale.retarget(fit,old,next,trace,fit.heightRatio()+dh/baseHeight,mean.x()/n,mean.z()/n);
    }
}
