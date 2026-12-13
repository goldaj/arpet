package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Short chain of motion relative to a dated, independently registered view.
 * A delayed registration replaces its historical origin. Only the subsequent
 * displacements are replayed. A discontinuity must start a new chain. */
final class RapidTrack {
    private static final long MS=1_000_000L;
    private static final long LIMIT=1650*MS,EXTEND=3480*MS,PARALLAX=5240*MS,LEAD=68*MS;
    private static final Vec2 ZERO=new Vec2(0,0);
    record Estimate(LivePoseFusion.Pose pose,long origin,long end,int links,double quality,Gap gap,int filtered){
        boolean extended(long capture){return capture-origin>EXTEND;}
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
    private record Link(long from,long time,Vec2 motion,double ratio,DirectFloor.Delta raw,boolean filtered,double plane,double clearance,boolean measured){}
    final MotionPlane planes=new MotionPlane();
    final ForegroundMotion foreground=new ForegroundMotion();
    final RapidHeightCheck heightCheck=new RapidHeightCheck();
    private final ArrayDeque<Link> recent=new ArrayDeque<>(64);
    private LivePoseFusion.Pose base;
    private long anchor=-1;
    private long observed=-1;
    void reset(){planes.clear();foreground.reset();heightCheck.clear();base=null;observed=anchor=-1;recent.clear();}
    void review(long time,DirectFloor.Delta d,ForegroundMotion.Step step,VerticalMotion vertical,double height){
        if(time<=observed)return;
        if(heightCheck.accept(vertical,height,time,d,step))add(time,d,step);
        else add(time,null,null);
    }
    void add(long time,DirectFloor.Delta d){add(time,d,null);}
    void add(long time,DirectFloor.Delta d,ForegroundMotion.Step step){
        if(time<=observed)return;
        observed=time;
        if(step!=null&&(step.time()!=time||step.from()>=time||step.motion()==null||!(step.ratio()>0)))return;
        if(step==null&&(d==null||d.time()!=time||d.from()>=time||d.motion()==null||!(d.ratio()>0)))return;
        while(!recent.isEmpty()&&(recent.size()>=260||time-recent.peekFirst().time()>PARALLAX+200*MS))
            recent.removeFirst();
        if(step==null){
            recent.addLast(new Link(d.from(),time,d.motion(),d.ratio(),d,false,0,0,false));
            return;
        }
        // Never attach an old exposure (including a re-match over a gap)
        // to an inertial interval with unrelated endpoints.
        boolean paired=d!=null&&d.time()==time&&d.from()==step.from();
        var layer=paired?d.layer():null;
        double factor=layer!=null&&layer.support()>0?layer.factor():0;
        var raw=paired&&step.source().equals("blend")?d:null;
        recent.addLast(new Link(step.from(),time,step.motion(),step.ratio(),raw,true,factor,
                                paired&&step.source().equals("plane")?step.clearance():0,
                                paired&&foreground.layerAt==time));
    }
    // A local alignment may agree with the texture of a table, yet
    // imply that the camera was much faster than the simultaneous motion.
    // Inspect only the time interval of that alignment. An isolated
    // inertial bridge or direction-only evidence cannot certify a layer.
    boolean raisedFit(long time,LocalWindow.Key key,AnchoredPose.Pose candidate){
        var parent=key.reference().frame();
        long from=parent.time();
        if(time<=from||time-from>680*MS)return false;
        long at=from;
        var origin=key.pose();
        double h=origin.height(),mean=0;
        var position=origin.horizontal();
        int measured=0,n=0,high=0,verified=0;double estimated=0;
        for(var link:recent){
            if(link.time()<=from)continue;
            if(link.from()!=at||link.time()>time)return false;
            if(link.clearance()>0&&link.clearance()<h*.88){high++;estimated+=h/link.clearance();}
            if(link.plane()>0&&link.plane()<.86){
                measured++;mean+=1/link.plane();
                if(link.measured())verified++;
            }
            position=position.plus(link.motion().times(h));
            h*=link.ratio();at=link.time();n++;
            if(at==time)break;
        }
        if(at!=time||n<3||high==0&&(verified<3||verified<n*.40))return false;
        var p=position.minus(origin.horizontal());
        var q=candidate.horizontal().minus(origin.horizontal());
        double y=h-origin.height(),z=candidate.height()-origin.height();
        double length=Math.hypot(p.length(),y);
        if(length<=.046)return false;
        double ratio=(p.x()*q.x()+p.z()*q.z()+y*z)/(length*length);
        double extra=(ratio-1)*length;
        double scatter=Math.hypot(q.distance(p.times(ratio)),z-y*ratio);
        // If only the foreground fills the view for these few frames,
        // require a large magnification and sustained agreement with the
        // motion predicted by the IMU. The visual peak can be much weaker.
        if(verified>=3&&verified>=n*.40&&ratio>1.35&&extra>.042&&
                Math.abs(ratio-mean/measured)<.21+.45*(ratio-1)&&scatter<.019+.30*extra)return true;
        if(high==0)return false;
        if(ratio>1.36&&extra>.046&&high>=.72*n&&high>=3&&
                Math.abs(ratio-estimated/high)<.21+.18*(ratio-1)&&scatter<.020+.36*extra)return true;
        if(measured<2||measured<.21*n)return false;
        double layer=mean/measured;
        return ratio>1.13&&extra>.021&&
                Math.abs(ratio-layer)<.18+.32*(layer-1)&&scatter<.023+.35*extra;
    }
    // A height correction from a regular floor grid during a fast
    // diagonal move should correct the scale of that move in 3D. A
    // vertical step alone changes the bearing of every point. Only use
    // simultaneous, confirmed motion on a nearer plane. A gap, a purely
    // inertial bridge or a pose already extrapolated is insufficient.
    Vec2 rescale(long time,Estimate chain,double correction){
        if(chain==null||base==null||chain.origin()!=anchor||chain.end()!=time||chain.gap()!=null||
                chain.links()<3||chain.filtered()<2||time-anchor>450*MS||chain.quality()<.78||
                !(Math.abs(correction)>.012&&Math.abs(correction)<.11))return null;
        int supported=0;
        var it=recent.descendingIterator();
        while(it.hasNext()){
            var pair=it.next();
            if(pair.time()>time)continue;
            if(pair.from()<anchor)break;
            if(pair.clearance()>0&&++supported==2)break;
        }
        if(supported<2)return null;
        var p=chain.pose();
        double change=p.height()-base.height();
        // Correct scale only. Never reverse the path, infer a stride, or
        // turn a nearly horizontal displacement into a long lever arm.
        // A near surface can magnify a movement. This evidence can
        // shorten the inferred path, never amplify it further.
        if(change*correction>=0||Math.abs(change)<.06||Math.abs(correction)>.68*Math.abs(change))return null;
        var travel=p.horizontal().minus(base.horizontal());
        var shift=travel.times(correction/change);
        return travel.length()<1.6*Math.abs(change)&&shift.length()<=.075?shift:null;
    }
    void anchor(long time,LivePoseFusion.Pose pose){
        if(time<=anchor||pose==null)return;
        anchor=time;base=pose;
    }
    // Do not discard a live trajectory solely because a table dominated
    // the full registration for several seconds. Continuing past EXTEND
    // requires actual slower cells, consistent with inertia, across the
    // recent part of the chain. No future samples or stale matches.
    private boolean recentLayers(long time){
        boolean observedPlane=false;
        int n=0,confirmed=0;
        var iterator=recent.descendingIterator();
        while(iterator.hasNext()){
            var d=iterator.next();
            if(d.time()>time)continue;
            if(d.time()<=anchor||time-d.time()>1890*MS)break;
            if(d.clearance()>0)observedPlane=true;
            if(time-d.time()>1150*MS)continue;
            if(d.measured())confirmed++;
            n++;
        }
        return observedPlane&&(time-anchor<=EXTEND||confirmed>=4&&confirmed>=.26*n);
    }
    Estimate estimate(long time,boolean forecast){
        if(base==null||anchor>=time||recent.isEmpty())return null;
        // Extend only while a nearer layer was independently supported
        // after the anchor. Missing images alone never raise this limit.
        if(time-anchor>LIMIT&&(time-anchor>PARALLAX||!recentLayers(time)))return null;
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
