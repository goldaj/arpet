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
    private GroundFlow.Frame lastImage;
    private AnchoredPose.Pose lastPose;
    boolean relative,accepted;
    private void clearPair(){atCapture=null;capture=-1;lastImage=null;lastPose=null;relative=accepted=false;}
    long referenceId=-1;
    private String cause="initialisation";

    void reset(double height){
        worker.clear();references.reset();centre.reset();fusion.reset(height);
        referenceId=-1;restart("nouvelle session");
    }
    void restart(String reason){
        timing.reset();fusion.restartStream();worker.breakPair();obstacles.clear();
        clearPair();stats=new TrackingStats();cause=reason;
    }
    void interrupt(String reason){
        worker.breakPair();clearPair();
        fusion.loseVision();obstacles.clear();cause=reason;
    }
    void calibrate(double height){
        interrupt("hauteur modifiée");references.reset();worker.clear();referenceId=-1;
        fusion.calibrate(height);
    }
    void offer(GroundFlow.Frame frame, LivePoseFusion.Pose current){
        if(!worker.canCapture())return;
        atCapture=current;capture=frame.time();
        worker.offer(frame,lastImage);
    }
    VisualWorker.Measurement poll(long now){
        VisualWorker.Measurement m=worker.poll();
        if(m==null)return null;
        long time=m.next().time();
        if(atCapture==null||time!=capture)return null;
        accepted=false;
        if(time<=now&&now-time<=LivePoseFusion.MAX_LATENCY){
            boolean registered=worker.accept(m,references,atCapture.horizontal(),atCapture.height(),now,
                solved->fusion.observe(solved,m.next().steps(),time,now,m.anchor().fit().inliers(),
                    m.anchor().fit().residual()));
            AnchoredPose.Pose base=new AnchoredPose.Pose(atCapture.horizontal(),atCapture.height());
            if(registered){
                relative=false;
                base=references.observationPose();
                referenceId=m.anchor().referenceId();
                if(m.anchor().seed()){
                    cause="origine acquise";
                }else{
                    accepted=true;cause="visuel";
                    worker.observeObstacles(m,obstacles);
                }
            }else if(m.relative()!=null&&lastPose!=null){
                var fit=m.relative();
                double scale=lastPose.height()/m.next().heightMetres();
                Vec2 delta=fit.translation().times(scale);
                var local=new AnchoredPose.Pose(lastPose.horizontal().plus(delta),lastPose.height()*fit.heightRatio());
                double dt=(time-lastImage.time())*1e-9;
                // Even a well-correlated repeated pattern must not cause a jump.
                accepted=delta.length()<=.045+2.25*dt&&Math.abs(local.height()-lastPose.height())<=.035+1.15*dt
                    &&fusion.observe(local,m.next().steps(),time,now,fit.inliers(),fit.residual());
                if(accepted){
                    base=local;relative=true;cause="paire locale";
                }else cause="paire écartée";
            }else cause=m.anchor()!=null&&m.anchor().fit()!=null?"pose écartée":"repères faibles";
            // Keep at most one transient pair, based on the pose of that image,
            // never on the position of the companion or the next display time.
            lastImage=m.next();lastPose=base;
        }else{lastImage=null;lastPose=null;cause="analyse tardive";}
        if(m.anchor()==null||!m.anchor().seed())stats.observation(time,now,accepted);
        capture=-1;atCapture=null;
        return m;
    }
    String cause(){return cause;}
    Vec2 owner(LivePoseFusion.Pose camera,int steps,long now){
        return centre.update(camera.horizontal(),steps,now);
    }
}
