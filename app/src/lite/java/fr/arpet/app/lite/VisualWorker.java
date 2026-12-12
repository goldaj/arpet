package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Predicate;

/** One transient image pair in flight. A worker computes a proposal on a copy
 * of the accepted tracker. Only accept() may commit a reference and its pose. */
final class VisualWorker {
    record Measurement(GroundFlow.Frame old,GroundFlow.Frame next,GroundFlow.Result result,
                       AnchorTrack.Observation anchor,long generation,AnchorTrack proposal,
                       long renewalId,AnchoredPose.Pose oldPose,LocalGroundAnchor.Fit relative,
                       long searchNs,long flowNs,MatchTrace trace){}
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
    synchronized void offer(GroundFlow.Frame frame){offer(frame,null);}
    synchronized void offer(GroundFlow.Frame frame,GroundFlow.Frame recent){
        if(!canCapture())return;
        offered=committed=null;
        GroundFlow.Frame old=previous;
        AnchoredPose.Pose oldPose=previousPose;
        long token=generation;
        AnchorTrack proposal=anchor.copy();
        pending=executor.submit(()->{
            MatchTrace.start();
            try{
                long start=System.nanoTime();
                AnchorTrack.Observation observation=proposal.observe(frame);
                boolean valid=observation!=null&&observation.fit()!=null;
                long renewal=valid&&observation.renew()?proposal.renew(frame):-1;
                // The camera may have turned away from every protected reference.
                // A *separate* consecutive pair still measures relative translation.
                // It can never become an origin or contribute obstacle evidence.
                LocalGroundAnchor.Fit relative=null;
                if(!valid&&observation!=null&&!observation.seed()&&recent!=null&&
                        frame.time()-recent.time()>=40_000_000L&&frame.time()-recent.time()<=500_000_000L&&
                        GroundFlow.compatible(recent,frame)&&!Thread.currentThread().isInterrupted()){
                    relative=LocalGroundAnchor.estimate(LocalGroundAnchor.reference(recent),frame,new Vec2(0,0),1);
                }
                long searched=System.nanoTime();
                // Pose registration takes priority. Skip the second matching pass
                // when no corresponding pair can be used for obstacle estimation.
                GroundFlow.Result flow=old==null||!valid||searched-start>100_000_000L||Thread.currentThread().isInterrupted()
                    ?GroundFlow.Result.none(0):GroundFlow.estimate(old,frame,false);
                return new Measurement(old,frame,flow,observation,token,proposal,renewal,oldPose,relative,
                    searched-start,System.nanoTime()-searched,MatchTrace.finish());
            }finally{MatchTrace.clear();}
        });
    }
    synchronized List<Long> referenceIds(){return anchor.ids();}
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
        if(m==null||m!=offered||m.generation()!=generation)return false;
        offered=null;
        if(previous!=null&&m.next().time()<=previous.time())return false;
        if(!poses.accept(m.anchor(),m.next(),fallback,height,now,validate))return false;
        anchor=m.proposal();
        previous=m.next();
        previousPose=poses.observationPose();
        if(m.renewalId()>=0){
            poses.addReference(m.renewalId(),previousPose);
            poses.retainReferences(anchor.ids());
        }
        committed=m;
        return true;
    }

    /** Evidence must agree with the metric pose used for both endpoints.
     * Discard stale footprints on discontinuities, never move the companion. */
    synchronized void observeObstacles(Measurement m,ObstacleMemory memory){
        if(m==null||m!=committed||m.generation()!=generation)return;
        committed=null;
        if(m.oldPose()==null||m.old()==null){memory.clear();return;}
        long elapsed=m.next().time()-m.old().time();
        Vec2 baseline=previousPose.horizontal().minus(m.oldPose().horizontal());
        double h0=m.oldPose().height(),h1=previousPose.height();
        if(elapsed>550_000_000L||baseline.length()>.65||Math.abs(h1-h0)>.20){
            memory.clear();return;
        }
        GroundFlow.Result flow=m.result();
        if(!flow.reliable()||flow.inliers()<8||flow.residual()>.055)return;
        List<ObstacleInference.Observation> evidence=new ArrayList<>();
        int floor=0;
        for(GroundFlow.Candidate ray:flow.rays()){
            Vec2 a=ray.oldRay(m.old().heightMetres()),b=ray.newRay(m.next().heightMetres());
            if(a.times(h0).minus(b.times(h1)).distance(baseline)<.05)floor++;
            ObstacleInference.Observation point=ObstacleInference.calibrated(baseline,a,b,h0,h1,ray.cost());
            if(point!=null)evidence.add(point);
        }
        if(floor<8||floor<flow.matches()*.65){memory.clear();return;}
        memory.observe(previousPose.horizontal(),evidence,m.next().time());
    }
}
