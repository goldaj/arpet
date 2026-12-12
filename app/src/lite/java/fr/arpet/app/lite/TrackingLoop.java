package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** The GL thread owns this state. Measurements refer to a particular camera
 * image and a particular stream. Losing the camera never places the pet. */
final class TrackingLoop {
    final LivePoseFusion fusion=new LivePoseFusion();
    final ObstacleMemory obstacles=new ObstacleMemory();
    final VisualWorker worker=new VisualWorker();
    final WalkingCentre centre=new WalkingCentre();
    final AnchoredPose references=new AnchoredPose();
    final CaptureTiming timing=new CaptureTiming();
    TrackingStats stats=new TrackingStats();
    private LivePoseFusion.Pose atCapture;
    private long capture=-1;
    long referenceId=-1;
    private String cause="initialisation";

    void reset(double height){
        worker.clear();references.reset();centre.reset();fusion.reset(height);
        referenceId=-1;restart("nouvelle session");
    }
    void restart(String reason){
        timing.reset();fusion.restartStream();worker.breakPair();obstacles.clear();
        atCapture=null;capture=-1;stats=new TrackingStats();cause=reason;
    }
    void interrupt(String reason){
        worker.breakPair();atCapture=null;capture=-1;
        fusion.loseVision();obstacles.clear();cause=reason;
    }
    void calibrate(double height){
        interrupt("hauteur modifiée");references.reset();worker.clear();referenceId=-1;
        fusion.calibrate(height);
    }
    void offer(GroundFlow.Frame frame, LivePoseFusion.Pose current){
        if(!worker.canCapture())return;
        atCapture=current;capture=frame.time();
        worker.offer(frame);
    }
    void poll(long now){
        VisualWorker.Measurement m=worker.poll();
        if(m==null)return;
        long time=m.next().time();
        if(atCapture==null||time!=capture)return;
        boolean accepted=false;
        if(time<=now&&now-time<=LivePoseFusion.MAX_LATENCY){
            boolean registered=worker.accept(m,references,atCapture.horizontal(),atCapture.height(),now,
                solved->fusion.observe(solved,m.next().steps(),time,now,m.anchor().fit().inliers(),
                    m.anchor().fit().residual()));
            if(registered){
                referenceId=m.anchor().referenceId();
                if(m.anchor().seed()){
                    cause="origine acquise";
                }else{
                    accepted=true;cause="visuel";
                    worker.observeObstacles(m,obstacles);
                }
            }else cause="repères faibles";
        }else cause="analyse tardive";
        if(m.anchor()==null||!m.anchor().seed())stats.observation(time,now,accepted);
        capture=-1;atCapture=null;
    }
    String cause(){return cause;}
    Vec2 owner(LivePoseFusion.Pose camera,int steps,long now){
        return centre.update(camera.horizontal(),steps,now);
    }
}
