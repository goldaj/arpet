package fr.arpet.app.lite;

/** Change of speed and first moment on a single world axis. Call with
 * the ring buffer locked. No extrapolation across missing samples. */
record AxisIntegral(double dv,double distance,double gravity,double peak){
    private static final long MS=1_000_000L;
    static AxisIntegral between(long[] times,double[] values,int index,int count,double gravity,long from,long to){
        if(to-from<35*MS)return null;
        return interval(times,values,index,count,gravity,from,to);
    }
    // Camera-to-camera intervals at 30 or 60 Hz can be shorter than
    // the minimum baseline for trajectory estimates. They too require
    // bracketing real samples and the same gap and shock checks.
    static AxisIntegral interval(long[] times,double[] values,int index,int count,double gravity,long from,long to){
        if(from<=0||to-from<8*MS||to-from>1050*MS||count<3)return null;
        long previous=-1;
        double a=0,velocity=0,distance=0,peak=0;
        for(int i=0;i<count;i++){
            int k=(index+times.length-count+i)%times.length;
            long time=times[k];double b=values[k]-gravity;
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
                if(time>=to)return new AxisIntegral(velocity,distance,gravity,peak);
            }
            if(i==0&&time>from)return null;
            previous=time;a=b;
        }
        return null;
    }
}
