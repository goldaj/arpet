package fr.arpet.app.lite;

import android.os.Debug;
import android.os.Process;
import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs behind the primary stereo pass. Scheduling and persistence are
 * owned by the serial place writer, patch comparison by its own worker.
 * There is at most one job, never a backlog of camera images. */
final class RoomDensity {
    private static final long MS=1_000_000L;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
        var thread=new Thread(()->{
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);r.run();
        },"ARPet-relief");
        thread.setDaemon(true);return thread;
    });
    private final RoomBurst<RoomArchive.Receipt> burst=new RoomBurst<>();
    private final DepthSweep solver=new DepthSweep();
    private final PlaceShelf owner;
    private long revision,available;
    private boolean running,closed;
    private int stride=2,notReady,limited;
    RoomDensity(PlaceShelf owner){this.owner=owner;}
    void clear(){
        revision++;burst.clear();owner.rate.clear();available=0;notReady=limited=0;stride=2;
    }
    void close(){closed=true;clear();worker.shutdownNow();}
    void add(RoomArchive archive,RoomArchive.Receipt target,long epoch,DepthSweep.View view,int points,boolean allowed){
        if(closed)return;
        long now=SystemClock.elapsedRealtimeNanos();
        boolean free=!running&&allowed&&now>=available&&now-view.camera().time()<925*MS;
        var job=burst.add(epoch,target,view,points,free);
        if(!free)limited++;
        else if(job==null)notReady++;
        if(job==null)return;
        running=true;
        long request=revision;
        int skip=limited,wait=notReady,step=stride;
        limited=notReady=0;
        worker.execute(()->{
            long begin=SystemClock.elapsedRealtimeNanos(),cpu=Debug.threadCpuTimeNanos();
            DepthSweep.Result result=null;
            byte[] data=null;
            try{
                result=job.measure(solver,step);
                data=RoomBurst.encode(job,result);
            }catch(RuntimeException failure){
                SessionLog.event("lite.detailError","stage","measure","error",failure.getClass().getSimpleName());
            }finally{
                // No camera buffer may survive in the worker's descriptor cache.
                solver.alignment.clear();
                int trials=result==null?0:result.tested();
                long cost=Debug.threadCpuTimeNanos()-cpu,end=SystemClock.elapsedRealtimeNanos();
                var stored=data;
                owner.schedule(()->{
                    running=false;
                    if(closed||request!=revision)return;
                    // Yield under contention. Even on a fast phone cap
                    // average extra CPU work to a fraction of one core.
                    long elapsed=end-begin;
                    stride=elapsed>85*MS||cost>31*MS?Math.min(8,step*2):
                        elapsed<41*MS&&cost<15*MS?Math.max(1,step/2):step;
                    long delay=Math.max(112*MS,Math.max(cost*11,elapsed*2));
                    available=begin+delay;
                    boolean kept=false;
                    if(stored!=null){
                        try{kept=archive.detail(job.id(),stored);}
                        catch(RuntimeException failure){
                            available=end+5000*MS;
                            SessionLog.event("lite.detailError","stage","store","error",failure.getClass().getSimpleName());
                        }
                    }
                    if(kept&&job.id().assigned())owner.rate.add(SystemClock.elapsedRealtimeNanos(),stored.length/6);
                    if(SessionLog.enabled())SessionLog.event("lite.roomLater",
                        "captureNs",job.target().camera().time(),"otherNs",job.key().camera().time(),
                        "laterNs",job.later().camera().time(),"independent",job.fourth()!=null,
                        "tested",trials,"points",stored==null?0:stored.length/6,"stored",kept,
                        "cpuNs",cost,"durationNs",elapsed,"stride",step,"budgetSkips",skip,"waiting",wait,
                        "ageNs",SystemClock.elapsedRealtimeNanos()-job.target().camera().time());
                });
            }
        });
    }
}
