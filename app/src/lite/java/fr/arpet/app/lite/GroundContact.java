package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.function.LongSupplier;

/** GL owns the reference and confirmation across exposures. A worker only
 * receives an immutable request and its own scratch space. A placement
 * never resets the scene pose, network, or local camera history. */
final class GroundContact {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    record Request(long generation,Vec2 target,ContactPatch reference,boolean search){
        Observation measure(GroundFlow.Frame frame,LivePoseFusion.Pose pose,ContactPatch.Scratch scratch){
            return measure(frame,pose,scratch,System::nanoTime);
        }
        Observation measure(GroundFlow.Frame frame,LivePoseFusion.Pose pose,ContactPatch.Scratch scratch,
                            LongSupplier clock){
            if(reference==null&&frame.blurred())
                return new Observation(generation,frame.time(),0,0,0,null,null,true,false,Double.NaN);
            long start=clock.getAsLong();
            // The one retained grid owns its pixels. The transient grid
            // may use scratch because only its scalar results leave here.
            float[] storage=reference==null?new float[ContactPatch.N*ContactPatch.N]:scratch.current;
            var grid=new ContactPatch(target,frame,pose,storage);
            var fit=reference==null?null:reference.fit(grid,scratch);
            // The strongest peak can be truncated at the limit of the
            // fine search, even with high correlation. A larger area can
            // then qualify a return with independent texture checks.
            boolean wider=search&&reference!=null&&!frame.blurred()&&
                (fit==null||fit.support()<.76||fit.margin()<.08||
                    Math.max(Math.abs(fit.shift().x()),Math.abs(fit.shift().z()))>5.1*ContactPatch.STEP||
                    Math.abs(fit.scale()-1)>.105);
            double grain=Double.NaN;
            if(wider){
                if(scratch.wide==null)scratch.wide=new ContactSearch();
                var result=scratch.wide.find(reference,frame,pose);
                if(result!=null){fit=result.fit();grain=result.texture();}
            }
            return new Observation(generation,frame.time(),clock.getAsLong()-start,grid.valid,grid.contrast,
                reference==null&&grid.usable?grid:null,fit,false,wider,grain);
        }
    }
    record Observation(long generation,long time,long costNs,int pixels,double contrast,
                       ContactPatch candidate,ContactPatch.Fit fit,boolean blurred,boolean searched,double grain){
        boolean broad(){return Double.isFinite(grain);}
    }
    private long searchAt=-1;
    int agreements;
    boolean recovered;
    private long generation,checked=-1,last=-1,ready=-1,confirmedAt=-1;
    private ContactPatch reference;
    private Vec2 target,previous;
    // Location of the solved contact in the initially sampled grid. Both
    // values belong to the immutable reference, including over a resume.
    Vec2 keyOffset=ZERO;
    double keyRatio=1;
    private double lastRise;
    Observation observation;
    String decision="none";
    Vec2 gap,applied;
    double rise,appliedRise;
    long referenceTime(){return reference==null?-1:reference.time;}
    Vec2 target(){return target;}
    boolean recent(long now){return confirmedAt>0&&now>=confirmedAt&&now-confirmedAt<=590*MS;}
    void place(Vec2 point){
        target=point;reference=null;generation++;last=ready=-1;keyOffset=ZERO;keyRatio=1;
        interrupt();
    }
    void interrupt(){
        previous=null;checked=ready=confirmedAt=searchAt=-1;lastRise=0;agreements=0;
        clear();
    }
    void clear(){
        observation=null;decision="none";recovered=false;
        gap=null;applied=ZERO;rise=appliedRise=0;
    }
    Request request(long time,boolean resting){
        if(target==null||time<ready||resting&&reference!=null)return null;
        boolean search=reference!=null&&time>=searchAt&&time-reference.time>350*MS&&time-confirmedAt>400*MS;
        // Reserve the attempt now. A missing or late worker result
        // cannot otherwise enforce a cooldown on a slow device.
        if(search)searchAt=time+365*MS;
        return new Request(generation,target,reference,search);
    }
    boolean adjusted(){
        return Math.abs(appliedRise)>.012||applied.length()>.020;
    }
    AnchoredPose.Pose observe(Observation sample,long time,LivePoseFusion.Pose prior,
                               AnchoredPose.Pose base,boolean measured,boolean hold){
        clear();
        if(sample==null||target==null||sample.generation()!=generation||sample.time()!=time||
                time<=last||prior==null||base==null)return base;
        observation=sample;last=time;
        // A slow device gets more time between attempts. No waiting on GL.
        ready=time+Math.min(320*MS,Math.max(0,sample.costNs()-8*MS)*12);
        if(sample.searched())searchAt=time+(sample.broad()?150:365)*MS;
        if(reference==null){
            if(sample.blurred()){decision="blur";return base;}
            if(measured&&sample.candidate()!=null&&sample.candidate().target.equals(target)){
                // The worker projected this grid using the last available
                // pose. The optical solve for the SAME exposure can now be
                // different. Express its true centre and scale in the grid.
                double ratio=prior.height()/base.height();
                var offset=prior.horizontal().minus(target).plus(target.minus(base.horizontal()).times(ratio));
                if(!Double.isFinite(ratio+offset.length())||Math.abs(ratio-1)>.075||offset.length()>.080){
                    decision="unstable";return base;
                }
                keyRatio=ratio;keyOffset=offset;
                reference=sample.candidate();decision="learned";
            }else decision="waiting";
            return base;
        }
        var fit=sample.fit();
        if(fit==null||fit.key()!=reference.time||!sample.broad()&&(fit.support()<.76||fit.margin()<.08)){
            decision=fit==null?"absent":"ambiguous";
            if(agreements==0||sample.searched()||time-checked>530*MS){
                previous=null;agreements=0;
            }
            return base;
        }
        // The fit was measured before the full registration arrived.
        // Transfer its observed ray to the *new* height, so that a newer
        // optical or inertial solution cannot pay the same motion twice.
        var shift=fit.shift().plus(keyOffset.times(fit.scale()));
        var ray=target.minus(prior.horizontal()).plus(shift).times(1/prior.height());
        gap=target.minus(base.horizontal()).minus(ray.times(base.height()));
        rise=prior.height()/(fit.scale()*keyRatio)-base.height();
        if(sample.broad())return distant(time,base,ray,measured,hold);
        if(agreements>0)previous=null;
        agreements=0;
        if(!Double.isFinite(rise+gap.length())||Math.abs(rise)>.16||gap.length()>.13){
            decision="conflict";previous=null;
            return base;
        }
        if(!measured||hold){
            decision="hold";previous=null;
            return base;
        }
        boolean confirmed=previous!=null&&time-checked<445*MS&&time-checked>=35*MS&&
            previous.distance(gap)<.042&&Math.abs(rise-lastRise)<.06;
        previous=gap;lastRise=rise;checked=time;
        if(!confirmed){decision="pending";return base;}
        confirmedAt=time;
        double change=Math.copySign(Math.min(.035,.56*Math.max(0,Math.abs(rise)-.008)),rise);
        double h=Math.max(.4,Math.min(2.4,base.height()+change));
        appliedRise=h-base.height();
        double n=gap.length();
        double gain=n<=.004?0:Math.min(.038/n,.74*(1-.004/n));
        applied=gap.times(gain).minus(ray.times(appliedRise));
        if(applied.length()>.066)applied=applied.unit().times(.066);
        if(applied.length()<.0001&&Math.abs(appliedRise)<.0001){
            applied=ZERO;appliedRise=0;decision="aligned";return base;
        }
        decision="corrected";
        return new AnchoredPose.Pose(base.horizontal().plus(applied),h);
    }
    /** Demand several independent exposures before moving the camera
     * reference. The scene and the virtual point stay in the same world.
     * A successful pose will be approached gradually by the display. */
    private AnchoredPose.Pose distant(long time,AnchoredPose.Pose base,Vec2 ray,boolean measured,boolean hold){
        double height=base.height()+rise;
        var offset=gap.minus(ray.times(rise));
        double length=offset.length();
        if(!(height>=.40&&height<=2.40&&Math.abs(rise)<=.40&&length<=1.90)){
            decision="conflict";previous=null;agreements=0;return base;
        }
        if(!measured||hold){
            decision="hold";previous=null;agreements=0;return base;
        }
        boolean agree=agreements>0&&previous!=null&&time-checked>=75*MS&&time-checked<=530*MS
            &&previous.distance(offset)<.079&&Math.abs(rise-lastRise)<.064;
        agreements=agree?agreements+1:1;
        previous=offset;lastRise=rise;checked=time;
        int required=length>.68||Math.abs(rise)>.26?4:length>.16||Math.abs(rise)>.12?3:2;
        if(agreements<required){decision="searching";return base;}
        confirmedAt=time;
        previous=null;
        // A wide search trades precision for coverage. A tiny match
        // does not warrant re-learning all local pairs or touching the
        // inertial calibration. Let the fine contact solver finish.
        if(length<.070&&Math.abs(rise)<.055){decision="aligned";return base;}
        applied=offset;appliedRise=rise;recovered=true;decision="recovered";
        return new AnchoredPose.Pose(base.horizontal().plus(offset),height);
    }
}
