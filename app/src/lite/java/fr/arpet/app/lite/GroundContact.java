package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.function.LongSupplier;

/** GL owns the reference and the two-observation check. A worker only
 * receives an immutable request and its own scratch space. A placement
 * never resets the scene pose, network, or local camera history. */
final class GroundContact {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    record Request(long generation,Vec2 target,ContactPatch reference){
        Observation measure(GroundFlow.Frame frame,LivePoseFusion.Pose pose,ContactPatch.Scratch scratch){
            return measure(frame,pose,scratch,System::nanoTime);
        }
        Observation measure(GroundFlow.Frame frame,LivePoseFusion.Pose pose,ContactPatch.Scratch scratch,
                            LongSupplier clock){
            if(reference==null&&frame.blurred())
                return new Observation(generation,frame.time(),0,0,0,null,null,true);
            long start=clock.getAsLong();
            // The one retained grid owns its pixels. The transient grid
            // may use scratch because only its scalar results leave here.
            float[] storage=reference==null?new float[ContactPatch.N*ContactPatch.N]:scratch.current;
            var grid=new ContactPatch(target,frame,pose,storage);
            var fit=reference==null?null:reference.fit(grid,scratch);
            return new Observation(generation,frame.time(),clock.getAsLong()-start,grid.valid,grid.contrast,
                reference==null&&grid.usable?grid:null,fit,false);
        }
    }
    record Observation(long generation,long time,long costNs,int pixels,double contrast,
                       ContactPatch candidate,ContactPatch.Fit fit,boolean blurred){}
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
        previous=null;checked=ready=confirmedAt=-1;lastRise=0;
        clear();
    }
    void clear(){
        observation=null;decision="none";
        gap=null;applied=ZERO;rise=appliedRise=0;
    }
    Request request(long time,boolean resting){
        if(target==null||time<ready||resting&&reference!=null)return null;
        return new Request(generation,target,reference);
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
        if(fit==null||fit.key()!=reference.time||fit.support()<.76||fit.margin()<.08){
            decision=fit==null?"absent":"ambiguous";
            previous=null;
            return base;
        }
        // The fit was measured before the full registration arrived.
        // Transfer its observed ray to the *new* height, so that a newer
        // optical or inertial solution cannot pay the same motion twice.
        var shift=fit.shift().plus(keyOffset.times(fit.scale()));
        var ray=target.minus(prior.horizontal()).plus(shift).times(1/prior.height());
        gap=target.minus(base.horizontal()).minus(ray.times(base.height()));
        rise=prior.height()/(fit.scale()*keyRatio)-base.height();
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
}
