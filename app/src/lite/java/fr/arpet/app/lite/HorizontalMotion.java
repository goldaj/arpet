package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Short optical prediction in the two floor axes. Integrate acceleration
 * only between the preceding two visual positions and the displayed image.
 * No accelerometer-only position, no notion of a forward step or a pivot. */
final class HorizontalMotion {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    // Same horizon as VerticalMotion on devices sampling at up to 200 Hz.
    private static final int CAPACITY=160;
    private final long[] times=new long[CAPACITY];
    private final double[] east=new double[CAPACITY],south=new double[CAPACITY];
    private int count,index;
    private long anchor=-1;
    private Vec2 mean=ZERO,speed=ZERO;
    private boolean inertial;
    private double confidence;
    record Prediction(Vec2 displacement,Vec2 correction,double seconds){}
    record Impulse(Vec2 dv,Vec2 distance){}

    synchronized void sample(long time,double x,double z){
        if(!Double.isFinite(x)||!Double.isFinite(z)||time<=0||Math.hypot(x,z)>25)return;
        if(count>0&&time<=times[(index+times.length-1)%times.length])return;
        times[index]=time;east[index]=x;south[index]=z;
        index=(index+1)%times.length;count=Math.min(count+1,times.length);
    }
    synchronized void clearSamples(){count=index=0;}
    synchronized Impulse integrate(long a,long b){
        return b-a<35*MS?null:shortMotion(a,b);
    }
    synchronized Impulse shortMotion(long a,long b){
        var x=AxisIntegral.interval(times,east,index,count,0,a,b);
        if(x==null)return null;
        var z=AxisIntegral.interval(times,south,index,count,0,a,b);
        return z==null?null:new Impulse(new Vec2(x.dv(),z.dv()),new Vec2(x.distance(),z.distance()));
    }
    void reset(){anchor=-1;mean=speed=ZERO;confidence=0;inertial=false;}
    private static Vec2 limited(Vec2 v,double n){return v.length()>n?v.unit().times(n):v;}
    double confidence(){return confidence;}

    /** Use the acceleration moment to transport an optical interval average
     * to its endpoint. A corrected reference jump cannot supply a speed. */
    void observe(long a,long b,Vec2 delta,boolean weak){
        if(b-a<45*MS||b-a>360*MS||delta.length()<.006){reset();return;}
        double dt=(b-a)*1e-9;
        var average=delta.times(1/dt);
        if(average.length()>1.9){reset();return;}
        var m=integrate(a,b);
        var end=m==null?average:average.plus(m.dv()).minus(m.distance().times(1/dt));
        boolean covered=m!=null&&end.distance(average)<.52&&end.length()<2.1;
        if(!covered)end=average;
        var prior=covered&&inertial?speed.plus(m.dv()):mean;
        boolean aligned=anchor==a&&prior.distance(end)<.15+.45*end.length();
        // Two agreeing intervals can authorize prediction from sparse points.
        // On a change of direction, first let the measured position catch up.
        confidence=aligned?1:weak?0:anchor==a?.76:.58;
        speed=covered&&aligned&&inertial?end.times(.67).plus(prior.times(.33)):end;
        mean=average;anchor=b;inertial=covered;
    }
    Prediction project(long time){
        if(confidence==0||time<=anchor||anchor<0||time-anchor>470*MS)return null;
        // Once the usual inter-analysis interval has elapsed, coast only
        // partway across a lost image if no acceleration is available.
        long horizon=inertial?225*MS:149*MS+Math.min(76*MS,Math.max(0,time-anchor-149*MS)/2);
        long to=Math.min(time,anchor+horizon);
        double dt=(to-anchor)*1e-9;
        var displacement=mean.times(dt);
        var m=inertial?integrate(anchor,to):null;
        Vec2 correction=ZERO;
        if(m!=null){
            Vec2 corrected=speed.times(dt).plus(m.distance());
            // A wrist impulse must not manufacture a stride. Reject impulses
            // outside the measured walking regime instead of integrating on.
            if(speed.plus(m.dv()).length()<2.2&&corrected.distance(displacement)<.135)
                correction=limited(corrected.minus(displacement),.02+.30*dt).times(.85);
        }
        var projected=limited(displacement.plus(correction).times(confidence),.25);
        return new Prediction(projected,correction.times(confidence),dt);
    }
}
