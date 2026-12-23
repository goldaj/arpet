package fr.arpet.app.lite;

import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** Runs alongside the floor solver. One capture and at most one previous
 * completion in flight. No waiting on a worker from the GL thread. */
final class SceneWorker {
    private final LongSupplier clock;
    SceneWorker(){this(System::nanoTime);}
    SceneWorker(LongSupplier clock){this.clock=clock;}
    record Detection(long time,List<SceneEdges.Segment> segments,List<SceneJunctions.Corner> corners,
                     SceneSupport.Estimate hint,long costNs,int alternatives,int promoted,
                     FloorSpacing.Pattern pattern,long patternNs){
        Detection(long time,List<SceneEdges.Segment> segments,List<SceneJunctions.Corner> corners,
                  SceneSupport.Estimate hint,long costNs,int alternatives,int promoted){
            this(time,segments,corners,hint,costNs,alternatives,promoted,null,0);
        }
    }
    record Preview(GroundFlow.Frame frame,Detection detection){}
    record Result(GroundFlow.Frame frame,Detection detection,List<SceneTracks.Line> lines,
                  long solveNs,boolean measured,boolean used,boolean reset,int skipped,AnchoredPose.Pose pose){}
    private static final class State {
        ContactPatch.Scratch scratch;
        final AtomicReference<GroundContact.Observation> contact=new AtomicReference<>();
        final FloorSpacing spacing=new FloorSpacing();
        final SceneTracks tracks=new SceneTracks();
        final AtomicReference<Preview> preview=new AtomicReference<>();
        final AtomicReference<Result> ready=new AtomicReference<>();
        List<SceneTracks.Line> landmarks=Collections.emptyList();
        long last=-1;
    }
    private State state=new State();
    private Future<Detection> pending;
    private Future<?> finishing;
    private ExecutorService executor;
    private int skipped;
    private long captured=-1;
    synchronized void start(){
        if(executor!=null)return;
        executor=Executors.newSingleThreadExecutor(r->{
            Thread t=new Thread(r,"ARPet-edges");t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY-1);return t;
        });
    }
    synchronized void clear(){
        if(pending!=null)pending.cancel(true);
        if(finishing!=null)finishing.cancel(true);
        pending=null;finishing=null;captured=-1;skipped=0;state=new State();
    }
    synchronized void stop(){
        clear();
        if(executor!=null)executor.shutdownNow();
        executor=null;
    }
    synchronized void offer(GroundFlow.Frame frame,LivePoseFusion.Pose prior){
        offer(frame,prior,null);
    }
    synchronized void offer(GroundFlow.Frame frame,LivePoseFusion.Pose prior,GroundContact.Request request){
        if(executor==null)return;
        if(pending!=null){
            // A cancelled or failed floor search may have no matching result.
            pending.cancel(true);pending=null;skipped++;
        }
        State s=state;
        captured=frame.time();s.contact.set(null);
        pending=executor.submit(()->{
            if(request!=null&&prior!=null){
                if(s.scratch==null)s.scratch=new ContactPatch.Scratch();
                var result=request.measure(frame,prior,s.scratch,clock);
                if(!Thread.currentThread().isInterrupted())s.contact.set(result);
            }
            long start=System.nanoTime();
            var found=SceneEdges.detectDetailed(frame);
            var segments=found.segments();
            var corners=SceneJunctions.find(segments);
            long gap=frame.time()-s.last;
            var hint=gap>0&&gap<=310_000_000L?
                SceneSupport.solve(frame,prior,segments,s.landmarks):null;
            long gridStart=System.nanoTime();
            var grid=s.spacing.solve(frame,segments);
            long done=System.nanoTime();
            var detection=new Detection(frame.time(),segments,corners,hint,done-start,found.alternatives(),found.promoted(),
                grid,done-gridStart);
            if(!Thread.currentThread().isInterrupted())s.preview.set(new Preview(frame,detection));
            return detection;
        });
    }
    synchronized GroundContact.Observation contact(long time){
        var sample=state.contact.get();
        return sample!=null&&sample.time()==time?sample:null;
    }
    /** Only available before committing a pose. The current view has not
     * contributed to any landmark used for this estimate. */
    synchronized Detection peek(long time){
        if(captured!=time||pending==null||!pending.isDone())return null;
        try{return pending.get();}
        catch(InterruptedException ex){Thread.currentThread().interrupt();return null;}
        catch(ExecutionException|CancellationException ex){return null;}
    }
    synchronized void resolve(GroundFlow.Frame frame,AnchoredPose.Pose pose,boolean reset,boolean used){
        if(executor==null||pending==null||captured!=frame.time())return;
        var job=pending;pending=null;
        if(finishing!=null&&!finishing.isDone()){
            job.cancel(true);skipped++;return;
        }
        State s=state;
        int lost=skipped;skipped=0;
        // The detector precedes this task on the same single-thread executor.
        finishing=executor.submit(()->{
            try{
                var d=job.get();
                long start=System.nanoTime();
                if(reset){s.tracks.clear();s.last=-1;s.landmarks=Collections.emptyList();}
                List<SceneTracks.Line> lines=Collections.emptyList();
                if(pose!=null){
                    lines=s.tracks.update(frame,pose,d.segments());
                    s.landmarks=lines;s.last=frame.time();
                }
                s.ready.set(new Result(frame,d,lines,System.nanoTime()-start,pose!=null,used,reset,lost,pose));
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}
            catch(ExecutionException|RuntimeException ex){
                s.tracks.clear();s.last=-1;s.landmarks=Collections.emptyList();
                s.ready.set(new Result(frame,null,Collections.emptyList(),0,false,false,true,lost,null));
            }
        });
    }
    synchronized Preview preview(){return state.preview.getAndSet(null);}
    synchronized Result poll(){return state.ready.getAndSet(null);}
}
