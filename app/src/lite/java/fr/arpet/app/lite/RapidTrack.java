package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Short chain of motion relative to a dated, independently registered view.
 * A delayed registration replaces its historical origin. Only the subsequent
 * displacements are replayed. A discontinuity must start a new chain. */
final class RapidTrack {
    private static final long MS=1_000_000L;
    private static final long LIMIT=1650*MS,LEAD=68*MS;
    record Estimate(LivePoseFusion.Pose pose,long origin,long end,int links,double quality){}
    /** A local comparison has no authority to close a loop. A repeated
     * motif can give a very consistent match one or more periods away.
     * Only a recent chain through the exact exposure can contradict it.
     * Independently confirmed returns have their own acceptance rules. */
    record Comparison(double horizontal,double vertical,double tolerance,boolean reference,boolean conflict){}
    static Comparison compare(Estimate chain,AnchoredPose.Pose candidate,long time,boolean reference){
        if(chain==null||candidate==null||chain.links()<2||chain.end()!=time||chain.origin()>=time||
                time-chain.origin()>(reference?1050:465)*MS||chain.quality()<.88)return null;
        double horizontal=candidate.horizontal().distance(chain.pose().horizontal());
        double vertical=Math.abs(candidate.height()-chain.pose().height());
        double tolerance=.086+.070*(time-chain.origin())*1e-9;
        // A protected view can legitimately see drift accumulated over
        // a long path. Only large horizontal jumps need corroboration.
        if(reference)tolerance*=1.55;
        boolean conflict=horizontal>tolerance||(!reference&&vertical>tolerance);
        return new Comparison(horizontal,vertical,tolerance,reference,conflict);
    }
    private final ArrayDeque<DirectFloor.Delta> recent=new ArrayDeque<>(64);
    private LivePoseFusion.Pose base;
    private long anchor=-1;
    private long observed=-1;
    void reset(){base=null;observed=anchor=-1;recent.clear();}
    void add(long time,DirectFloor.Delta d){
        if(time<=observed)return;
        observed=time;
        if(d==null||d.time()!=time||d.from()>=time||d.motion()==null||!(d.ratio()>0))return;
        while(!recent.isEmpty()&&(recent.size()>=64||time-recent.peekFirst().time()>LIMIT+200*MS))
            recent.removeFirst();
        recent.addLast(d);
    }
    void anchor(long time,LivePoseFusion.Pose pose){
        if(time<=anchor||pose==null)return;
        anchor=time;base=pose;
    }
    Estimate estimate(long time,boolean forecast){
        if(base==null||anchor>=time||time-anchor>LIMIT||recent.isEmpty())return null;
        return estimate(anchor,base,time,forecast);
    }
    private Estimate estimate(long start,LivePoseFusion.Pose pose,long time,boolean forecast){
        long at=start;
        double score=0,vy=0;
        int n=0;
        Vec2 velocity=null;
        for(var d:recent){
            if(d.time()<=at)continue;
            if(d.from()>at)return null;
            long end=Math.min(time,d.time());
            double dt=(d.time()-d.from())*1e-9;
            double part=(end-at)*1e-9/dt;
            // An intermediate endpoint may lie inside a sample skipped by the
            // worker. Interpolate translation, accounting for the new height.
            double from=(at-d.from())*1e-9/dt;
            double h=pose.height()/(1+(d.ratio()-1)*from);
            double dh=(d.ratio()-1)*h;
            Vec2 delta=d.motion().times(h);
            if(Math.abs(dh)>.007+1.68*dt||delta.length()>.010+2.55*dt)return null;
            var p=pose.horizontal().plus(delta.times(part));
            pose=new LivePoseFusion.Pose(p,pose.height()+dh*part);
            if(!(pose.height()>=.40&&pose.height()<=2.40))return null;
            double quality=d.correlation()*Math.min(1,d.bins()*.11)*Math.min(1,d.samples()/180.);
            if(quality<.44||d.error()>1.03)return null;
            double rate=n==0?1:.73;
            velocity=velocity==null?delta.times(1/dt):velocity.times(1-rate).plus(delta.times(rate/dt));
            vy=vy*(1-rate)+rate*dh/dt;
            score+=quality;n++;
            at=end;
            if(at>=time)break;
        }
        if(n==0||at<time&&(!forecast||time-at>LEAD||observed>at))return null;
        double quality=score/n;
        if(quality<(time-start>430*MS?.76:.64))return null;
        if(at<time){
            double lead=(time-at)*1e-9;
            // Do not continue a velocity indefinitely through stationary frames.
            lead*=n==1?.76:.98;
            pose=new LivePoseFusion.Pose(pose.horizontal().plus(velocity.times(lead)),pose.height()+vy*lead);
        }
        if(!(pose.height()>=.40&&pose.height()<=2.40))return null;
        return new Estimate(pose,start,at,n,quality);
    }
}
