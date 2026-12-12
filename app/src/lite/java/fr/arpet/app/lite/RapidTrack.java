package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Short chain of motion relative to a dated, independently registered view.
 * A delayed registration replaces its historical origin. Only the subsequent
 * displacements are replayed. A discontinuity must start a new chain. */
final class RapidTrack {
    private static final long MS=1_000_000L;
    private static final long LIMIT=1650*MS,EXTEND=3480*MS,LEAD=68*MS;
    private static final Vec2 ZERO=new Vec2(0,0);
    record Estimate(LivePoseFusion.Pose pose,long origin,long end,int links,double quality,Gap gap,int filtered){
        Estimate(LivePoseFusion.Pose pose,long origin,long end,int links,double quality){
            this(pose,origin,end,links,quality,null,0);
        }
    }
    /** A local comparison has no authority to close a loop. A repeated
     * motif can give a very consistent match one or more periods away.
     * Only a recent chain through the exact exposure can contradict it.
     * Independently confirmed returns have their own acceptance rules. */
    record Comparison(double horizontal,double vertical,double tolerance,boolean reference,boolean conflict){}
    static Comparison compare(Estimate chain,AnchoredPose.Pose candidate,long time,boolean reference){
        if(chain==null||chain.gap()!=null||chain.filtered()>0||candidate==null||chain.links()<2||chain.end()!=time||chain.origin()>=time||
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
    // Never report a motion constrained by inertia as a raw optical
    // pair. Specifically, it cannot veto an independently matched view
    // or serve as the velocity source for a second extrapolation.
    private record Link(long from,long time,Vec2 motion,double ratio,DirectFloor.Delta raw,boolean filtered){}
    final ForegroundMotion foreground=new ForegroundMotion();
    private final ArrayDeque<Link> recent=new ArrayDeque<>(64);
    private LivePoseFusion.Pose base;
    private long anchor=-1;
    private long observed=-1,raised=-1;
    void reset(){foreground.reset();base=null;raised=observed=anchor=-1;recent.clear();}
    void add(long time,DirectFloor.Delta d){add(time,d,null);}
    void add(long time,DirectFloor.Delta d,ForegroundMotion.Step step){
        if(time<=observed)return;
        observed=time;
        if(step==null&&(d==null||d.time()!=time||d.from()>=time||d.motion()==null||!(d.ratio()>0)))return;
        if(step!=null&&step.source().equals("plane"))raised=time;
        while(!recent.isEmpty()&&(recent.size()>=130||time-recent.peekFirst().time()>EXTEND+200*MS))
            recent.removeFirst();
        if(step!=null)recent.addLast(new Link(step.from(),time,step.motion(),step.ratio(),step.source().equals("blend")?d:null,true));
        else recent.addLast(new Link(d.from(),time,d.motion(),d.ratio(),d,false));
    }
    void anchor(long time,LivePoseFusion.Pose pose){
        if(time<=anchor||pose==null)return;
        anchor=time;base=pose;
    }
    Estimate estimate(long time,boolean forecast){
        if(base==null||anchor>=time||recent.isEmpty())return null;
        // Extend only while a nearer layer was independently supported
        // after the anchor. Missing images alone never raise this limit.
        if(time-anchor>LIMIT&&(time-raised>1890*MS||raised<=anchor||time-anchor>EXTEND))return null;
        return estimate(anchor,base,time,forecast,false);
    }
    // When the two sensors already agree, a light blend improves display
    // but should not erase a separate optical check against jumps across
    // repeated patterns. Rebuild that check from the original pairs only.
    Estimate opticalCheck(long time,Estimate chain){
        if(chain==null||chain.filtered()==0)return chain;
        if(base==null||anchor>=time||time-anchor>1050*MS)return null;
        return estimate(anchor,base,time,false,true);
    }
    record Gap(Vec2 displacement,double rise,long history,int samples){}
    // Only the display can ask for this bridge. It cannot provide an
    // optical observation, veto a registration, refresh a key or move an
    // anchor. The last successful pair is the same origin at each call.
    Estimate display(long time,HorizontalMotion horizontal,VerticalMotion vertical){
        var optical=estimate(time,true);
        if(optical!=null||base==null||time<=anchor||time-anchor>LIMIT||recent.isEmpty())return optical;
        var last=recent.peekLast();
        long at=last.time(),missing=time-at;
        if(at<anchor||missing<35*MS||missing>170*MS)return null;
        var endpoint=at==anchor?new Estimate(base,anchor,at,0,1):estimate(at,false);
        if(endpoint==null||endpoint.quality()<.78||endpoint.filtered()>0)return null;
        // Reconstruct metric displacements backwards from the last known
        // height. The last interval can start before a delayed rebase.
        double height=endpoint.pose().height(),older=height;
        int n=0;
        long from=at;
        Vec2 delta=ZERO;
        Vec2 lastVelocity=null;
        double lastRise=0;
        var it=recent.descendingIterator();
        while(it.hasNext()&&at-from<98*MS){
            var d=it.next().raw();
            if(d==null)return null;
            if(d.time()!=from||at-d.from()>184*MS||d.time()-d.from()>91*MS||
                    d.time()-d.from()<8*MS||d.bins()<8||d.samples()<156||
                    d.correlation()<.84||d.error()>.94||d.ratio()<.83||d.ratio()>1.20)return null;
            older/=d.ratio();
            var move=d.motion().times(older);
            if(n==0){
                double dt=(at-d.from())*1e-9;
                lastVelocity=move.times(1/dt);lastRise=(height-older)/dt;
            }
            delta=delta.plus(move);from=d.from();n++;
        }
        if(n<2||at-from<65*MS)return null;
        var prev=horizontal.integrate(from,at);
        var up=vertical.integral(from,at);
        var next=horizontal.integrate(at,time);
        var lift=vertical.integral(at,time);
        if(prev==null||up==null||next==null||lift==null)return null;
        // An optical interval gives a mean velocity. Move it to the last
        // endpoint using the measured acceleration and its first moment.
        double span=(at-from)*1e-9,dt=missing*1e-9;
        var v=delta.minus(prev.distance()).times(1/span).plus(prev.dv());
        double vy=(height-older-up.distance())/span+up.dv();
        double speed=Math.hypot(v.length(),vy);
        if(!(speed>=.11&&speed<2.25)||Math.abs(vy)>1.65||
                Math.hypot(v.distance(lastVelocity),vy-lastRise)>.16+.29*speed||
                Math.hypot(next.dv().length(),lift.dv())>.94)return null;
        var advance=v.times(dt).plus(next.distance());
        double rise=vy*dt+lift.distance();
        double length=Math.hypot(advance.length(),rise);
        // Keep the budget finite through blur or an occlusion. Reject an
        // unexplained reversal or a large shock. Do not extrapolate again.
        if(!Double.isFinite(length)||length>.30||height+rise<.40||height+rise>2.40||
                v.x()*advance.x()+v.z()*advance.z()+vy*rise<0)return null;
        if(length>.18){advance=advance.times(.18/length);rise*=.18/length;}
        var p=new LivePoseFusion.Pose(endpoint.pose().horizontal().plus(advance),height+rise);
        return new Estimate(p,anchor,at,endpoint.links(),endpoint.quality(),new Gap(advance,rise,at-from,n),0);
    }
    private Estimate estimate(long start,LivePoseFusion.Pose pose,long time,boolean forecast,boolean rawOnly){
        long at=start;
        double score=0,vy=0;
        int n=0,filtered=0;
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
            var raw=d.raw();
            if(rawOnly&&(raw==null||raw.from()!=d.from()||raw.time()!=d.time()))return null;
            double growth=(rawOnly?raw.ratio():d.ratio())-1;
            double h=pose.height()/(1+growth*from);
            double dh=growth*h;
            Vec2 delta=(rawOnly?raw.motion():d.motion()).times(h);
            if(Math.abs(dh)>.007+1.68*dt||delta.length()>.010+2.55*dt)return null;
            var p=pose.horizontal().plus(delta.times(part));
            pose=new LivePoseFusion.Pose(p,pose.height()+dh*part);
            if(!(pose.height()>=.40&&pose.height()<=2.40))return null;
            double quality;
            if(d.filtered()&&!rawOnly){filtered++;quality=.80;}
            else{
                quality=raw.correlation()*Math.min(1,raw.bins()*.11)*Math.min(1,raw.samples()/180.);
                if(quality<.44||raw.error()>1.03)return null;
            }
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
        return new Estimate(pose,start,at,n,quality,null,filtered);
    }
}
