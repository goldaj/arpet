package fr.arpet.app.lite;

import android.os.Process;
import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Recheck existing depths at most 2.5 times per second while the camera
 * is supported. A blocked interpreter must not stall this cheap comparison.
 * No pending images, no access to the detector, atlas or mutable stereo. */
final class HeldSurface implements AutoCloseable {
    private static final long MS=1_000_000L;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
        var thread=new Thread(()->{
            Process.setThreadPriority(6);r.run();
        },"ARPet-recheck");
        thread.setDaemon(true);return thread;
    });
    private ReliefHistory source;
    private long measured,accepted;
    private volatile DepthMatte.Layer layer;
    private boolean busy;

    DepthMatte.Layer current(){return layer;}
    synchronized void clear(){source=null;layer=null;accepted=measured=0;}
    synchronized void remember(long stamp,ReliefHistory history){
        clear();source=history;measured=stamp;
    }
    synchronized void correct(ReliefHistory amended){
        // A recheck already in progress may not restore a moving person.
        // No new observation, no change to the continuity clock.
        if(source!=null){source=amended;layer=null;}
    }
    synchronized void interrupt(long time){
        if(time>accepted&&(accepted>0||time-measured>1600*MS))clear();
    }
    synchronized void offer(GroundFlow.Frame image,AnchoredPose.Pose pose){
        if(source==null||busy||image.time()-Math.max(measured,accepted)<410*MS)return;
        var camera=SceneTriangulation.Camera.from(image,pose);
        if(camera==null)return;
        var view=new DepthSweep.View(image,camera,null);
        var original=source;
        busy=true;accepted=image.time();
        worker.execute(()->review(view,original));
    }
    private void review(DepthSweep.View view,ReliefHistory history){
        long start=SystemClock.elapsedRealtimeNanos(),t=view.camera().time();
        long cpu=android.os.Debug.threadCpuTimeNanos();
        DepthMatte.Layer result=null;
        try{
            byte[] field=history.held(view);
            if(field!=null){
                var stereo=new DepthSweep.Result(Collections.emptyList(),0,0,0,-1,field);
                result=DepthMatte.build(view,stereo,Collections.emptyList());
            }
        }catch(RuntimeException failure){
            SessionLog.event("lite.spatialError","error",failure.getClass().getSimpleName());
        }finally{
            synchronized(this){
                busy=false;
                if(source==history){
                    layer=result;
                    if(layer==null)source=null;
                    if(SessionLog.enabled()){
                        long end=SystemClock.elapsedRealtimeNanos();
                        SessionLog.event("lite.recheck","captureNs",t,"elapsedNs",end-start,
                            "cpuNs",android.os.Debug.threadCpuTimeNanos()-cpu,"latencyNs",end-t,
                            "mesh",layer==null?0:layer.geometry(),"revalidated",history.restored(),
                            "sourceAgeNs",history.sourceAge());
                    }
                }
            }
        }
    }
    @Override public synchronized void close(){clear();worker.shutdown();}
}
