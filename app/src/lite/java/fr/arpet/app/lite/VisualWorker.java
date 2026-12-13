package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Predicate;
import java.util.function.LongSupplier;

/** One transient image pair in flight. A worker computes a proposal on a copy
 * of the accepted tracker. Only accept() may commit a reference and its pose. */
final class VisualWorker {
    private final LongSupplier clock;
    VisualWorker(){this(System::nanoTime);}
    VisualWorker(LongSupplier clock){this.clock=clock;}
    record Measurement(GroundFlow.Frame old,GroundFlow.Frame next,GroundFlow.Result result,
                       AnchorTrack.Observation anchor,long generation,AnchorTrack proposal,
                       long renewalId,AnchoredPose.Pose oldPose,LocalWindow.Match local,
                       long searchNs,long flowNs,MatchTrace trace,LocalMemory.Probe probe){
        LocalGroundAnchor.Fit relative(){return local==null?null:local.fit();}
        Measurement revisited(){
            // A confirmed correction is not a physical obstacle baseline.
            return new Measurement(old,next,GroundFlow.Result.none(0),anchor,generation,proposal,renewalId,
                oldPose,new LocalWindow.Match(probe.key(),probe.fit(),true),searchNs,flowNs,probe.trace(),probe);
        }
    }
    private ExecutorService executor;
    private Future<Measurement> pending;
    private Measurement offered,committed;
    private GroundFlow.Frame previous;
    private AnchoredPose.Pose previousPose;
    private AnchorTrack anchor=new AnchorTrack();
    private long generation;
    private boolean running;
    synchronized void start(){
        if(running)return;
        running=true;
        executor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"ARPet-visual");t.setDaemon(true);return t;});
    }
    synchronized void breakPair(){
        generation++;
        if(pending!=null)pending.cancel(true);
        pending=null;previous=null;previousPose=null;offered=committed=null;
    }
    synchronized void clear(){
        breakPair();
        anchor=new AnchorTrack();
    }
    synchronized void stop(){
        running=false;
        breakPair();
        if(executor!=null){executor.shutdownNow();executor=null;}
    }
    synchronized boolean canCapture(){return running&&pending==null;}
    synchronized void offer(GroundFlow.Frame frame){offer(frame,null,null);}
    synchronized void offer(GroundFlow.Frame frame,LocalWindow window,LocalWindow.Key candidate){
        offer(frame,window,candidate,null);
    }
    synchronized void offer(GroundFlow.Frame frame,LocalWindow window,LocalWindow.Key candidate,LivePoseFusion.Pose guide){
        if(!canCapture())return;
        offered=committed=null;
        GroundFlow.Frame old=previous;
        AnchoredPose.Pose oldPose=previousPose;
        long token=generation;
        AnchorTrack proposal=anchor.copy();
        pending=executor.submit(()->{
            MatchTrace.start();
            try{
                long start=clock.getAsLong();
                AnchorTrack.Observation observation=proposal.observe(frame,window,()->clock.getAsLong()-start,guide);
                boolean valid=observation!=null&&observation.fit()!=null;
                long renewal=valid&&observation.renew()?proposal.renew(frame):-1;
                // Root and active references always precede the local window.
                // Before the first protected origin, only a strictly
                // verified, transient floor strip may supply a relative pair.
                LocalWindow.Match local=!valid&&(observation==null||!observation.seed())&&window!=null
                    ?window.search(frame,guide,observation!=null,()->clock.getAsLong()-start<55_000_000L):null;
                MatchTrace trace=MatchTrace.finish();
                LocalMemory.Probe probe=null;
                if(candidate!=null&&local!=null&&LocalWindow.strong(local.fit())
                        &&clock.getAsLong()-start<80_000_000L&&!Thread.currentThread().isInterrupted()){
                    MatchTrace.start();
                    var fit=LocalGroundAnchor.revisit(candidate.reference(),frame);
                    var extra=MatchTrace.finish();
                    probe=new LocalMemory.Probe(candidate,fit,extra);
                }
                long searched=clock.getAsLong();
                // Relative observations reuse existing rays and never launch a
                // second image search. Preserve the actual ray endpoints in logs.
                GroundFlow.Result flow=GroundFlow.Result.none(0);
                boolean fromKey=local!=null&&window.useKeyRays(local,frame.time());
                if(searched-start<=100_000_000L&&!Thread.currentThread().isInterrupted()){
                    if(local!=null)flow=window.flow(local,fromKey);
                    else if(old!=null&&valid)flow=GroundFlow.estimate(old,frame,false);
                }
                var previousImage=local==null?old:fromKey?local.key().reference().frame():window.image();
                var initial=local==null?oldPose:fromKey?local.key().pose():window.pose();
                return new Measurement(previousImage,frame,flow,observation,token,proposal,
                    renewal,initial,local,
                    searched-start,clock.getAsLong()-searched,trace,probe);
            }finally{MatchTrace.clear();}
        });
    }
    synchronized List<Long> referenceIds(){return anchor.ids();}
    synchronized LocalWindow.Key placed(Measurement m){
        return m==null||m!=offered||m.generation()!=generation||m.anchor()==null?null:
            anchor.placed(m.anchor().referenceId());
    }
    synchronized Measurement poll(){
        if(pending==null||!pending.isDone())return null;
        Future<Measurement> finished=pending;pending=null;
        try{
            Measurement m=finished.get();
            if(m.generation()!=generation)return null;
            anchor.adoptSearchProgress(m.proposal());
            offered=m;
            return m;
        }catch(InterruptedException e){Thread.currentThread().interrupt();return null;}
        catch(java.util.concurrent.ExecutionException|CancellationException e){return null;}
    }
    synchronized boolean accept(Measurement m,AnchoredPose poses,Vec2 fallback,double height,long now){
        return accept(m,poses,fallback,height,now,pose->true);
    }
    synchronized boolean accept(Measurement m,AnchoredPose poses,Vec2 fallback,double height,long now,
                                Predicate<AnchoredPose.Pose> validate){
        return accept(m,poses,fallback,height,now,0,validate);
    }
    synchronized boolean accept(Measurement m,AnchoredPose poses,Vec2 fallback,double height,long now,
                                double surface,Predicate<AnchoredPose.Pose> validate){
        if(m==null||m!=offered||m.generation()!=generation)return false;
        offered=null;
        if(previous!=null&&m.next().time()<=previous.time())return false;
        if(!poses.accept(m.anchor(),m.next(),fallback,height,now,surface,validate))return false;
        // A fit on furniture may measure motion, never establish a new
        // protected floor key or seed triangulation of that same surface.
        if(surface==0||m.renewalId()<0)anchor=m.proposal();
        previous=m.next();
        previousPose=poses.observationPose();
        if(m.anchor().seed())anchor.place(m.anchor().referenceId(),previousPose);
        if(m.renewalId()>=0&&surface==0){
            anchor.place(m.renewalId(),previousPose);
            poses.addReference(m.renewalId(),previousPose);
            poses.retainReferences(anchor.ids());
        }
        committed=surface>0?null:m;
        return true;
    }

    /** Evidence must agree with the metric pose used for both endpoints.
     * Discard stale footprints on discontinuities, never move the companion. */
    synchronized void observeObstacles(Measurement m,ObstacleMemory memory){
        if(m==null||m!=committed||m.generation()!=generation)return;
        committed=null;
        evidence(m,previousPose,memory);
    }

    /** A local solution is consumed once, just like a protected one. Never
     * mutate the protected images, pose table or obstacle pair history here. */
    synchronized boolean acceptLocal(Measurement m,AnchoredPose.Pose pose,LocalGroundAnchor.Fit corrected,
                                     Predicate<AnchoredPose.Pose> validate,ObstacleMemory memory){
        if(m==null||m!=offered||m.generation()!=generation||m.local()==null)return false;
        offered=null;
        if(!validate.test(pose))return false;
        if(LocalWindow.strong(m.relative())&&LocalWindow.strong(corrected))evidence(m,pose,memory);
        return true;
    }

    synchronized boolean acceptRevisit(Measurement m,AnchoredPose.Pose pose,Predicate<AnchoredPose.Pose> validate){
        if(m==null||m!=offered||m.generation()!=generation||m.probe()==null||!validate.test(pose))return false;
        offered=null;
        return true;
    }

    private static void evidence(Measurement m,AnchoredPose.Pose current,ObstacleMemory memory){
        if(m.oldPose()==null||m.old()==null){memory.clear();return;}
        long elapsed=m.next().time()-m.old().time();
        Vec2 baseline=current.horizontal().minus(m.oldPose().horizontal());
        double h0=m.oldPose().height(),h1=current.height();
        if(elapsed>550_000_000L||baseline.length()>.65||Math.abs(h1-h0)>.20){
            memory.clear();return;
        }
        GroundFlow.Result flow=m.result();
        if(!flow.reliable()||flow.inliers()<8||flow.residual()>.055)return;
        boolean local=m.local()!=null;
        if(local&&(elapsed<40_000_000L||baseline.length()<.075||
                baseline.length()>.45||Math.abs(h1-h0)>.12||flow.residual()>.022))return;
        List<ObstacleInference.Observation> evidence=new ArrayList<>();
        int floor=0;
        for(GroundFlow.Candidate ray:flow.rays()){
            Vec2 a=ray.oldRay(m.old().heightMetres()),b=ray.newRay(m.next().heightMetres());
            double error=a.times(h0).minus(b.times(h1)).distance(baseline);
            if(error<.05)floor++;
            if(local&&error<=.043)continue;
            ObstacleInference.Observation point=ObstacleInference.calibrated(baseline,a,b,h0,h1,ray.cost());
            if(point!=null)evidence.add(point);
        }
        if(floor<8||floor<flow.matches()*.65){memory.clear();return;}
        memory.observe(current.horizontal(),evidence,m.next().time());
    }
}
