package fr.arpet.app.lite;

/** Detect a supported phone from a short window of raw acceleration and
 * orientation. Unknown, hand-held or stale data always allow translation.
 * A coherent, broad optical pan can also override a quiet accelerometer. */
final class RestEvidence {
    private static final long MS=1_000_000L;
    private static final int CAP=128;
    private final long[] times=new long[CAP];
    private final double[] ax=new double[CAP],ay=new double[CAP],az=new double[CAP];
    private int index,count;
    private long anchor=-1,last=-1,coherent=-1,freeUntil=-1;
    private int steps,links;
    private float[] reference;
    private double ux,uy,uz;
    private boolean resting;
    private double sigma=Double.NaN;
    boolean resting(){return resting;}
    double noise(){return sigma;}

    synchronized void sample(long time,double x,double y,double z){
        if(time<=0||!Double.isFinite(x+y+z)||count>0&&time<=times[(index+CAP-1)%CAP])return;
        times[index]=time;ax[index]=x;ay[index]=y;az[index]=z;
        index=(index+1)%CAP;
        if(count<CAP)count++;
    }
    void reset(){
        synchronized(this){index=count=0;}
        last=anchor=coherent=freeUntil=-1;resting=false;links=0;
        reference=null;sigma=Double.NaN;
    }
    private synchronized double deviation(long time,long window){
        int n=0;
        double x=0,y=0,z=0,s=0;
        long newer=time;
        for(int i=1;i<=count;i++){
            int k=(index+CAP-i)%CAP;
            if(times[k]>time)continue;
            if(newer-times[k]>72*MS)return Double.NaN;
            newer=times[k];
            double a=ax[k],b=ay[k],c=az[k];
            n++;x+=a;y+=b;z+=c;s+=a*a+b*b+c*c;
            if(time-newer>=window){
                double norm2=(x*x+y*y+z*z)/(n*(double)n);
                if(n<12||norm2<86||norm2>107)return Double.NaN;
                return Math.sqrt(Math.max(0,s/n-norm2));
            }
        }
        return Double.NaN;
    }
    void optical(DirectFloor.Delta d){
        if(d==null||d.motion()==null||d.correlation()<.92||d.bins()<10||d.error()>.74
                ||d.time()<=d.from()||d.time()-d.from()>150*MS){
            links=0;return;
        }
        double x=d.motion().x(),y=d.ratio()-1,z=d.motion().z();
        double len=Math.sqrt(x*x+y*y+z*z);
        if(len<(d.time()-d.from())*1.1e-11){links=0;return;}
        x/=len;y/=len;z/=len;
        if(coherent!=d.from()||ux*x+uy*y+uz*z<.76)links=0;
        ux=x;uy=y;uz=z;coherent=d.time();
        if(++links>=3)freeUntil=coherent+530*MS;
    }
    boolean update(long time,float[] orientation,int stepCount,boolean aligned){
        if(time<=0||!aligned||orientation==null||orientation.length<9){
            anchor=last=-1;reference=null;sigma=Double.NaN;
            return resting=false;
        }
        if(time==last&&steps==stepCount)return resting;
        double turn=0;
        if(reference!=null)for(int i=0;i<9;i++){
            double d=orientation[i]-reference[i];
            turn+=d*d;
        }
        // ||R - R0||_F² = 8 sin²(angle/2). Refresh the baseline
        // periodically to allow tiny long-period heading drift on a stand.
        // A dropped camera frame is harmless if the IMU covered the
        // entire hole. Do not lose support just because GL was busy.
        long gap=time-last;
        boolean changed=reference==null||stepCount!=steps||last>time||gap>(resting?850:215)*MS
            ||!(turn<=.000024);
        if(changed){
            reference=orientation.clone();anchor=time;
        }else if(time-anchor>850*MS){
            reference=orientation.clone();
            if(resting)anchor=time-500*MS;
            else anchor=time;
        }
        last=time;steps=stepCount;
        sigma=deviation(time,resting?Math.max(475*MS,gap):475*MS);
        boolean still=time-anchor>=475*MS&&time>freeUntil&&sigma<=(resting?.074:.052);
        if(!still&&resting)anchor=time;
        return resting=still;
    }
}
