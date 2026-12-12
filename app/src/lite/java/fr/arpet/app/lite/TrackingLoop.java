package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** The GL thread owns this state. Measurements refer to a particular camera
 * image and a particular stream. Losing the camera never places the pet. */
final class TrackingLoop {
    final LivePoseFusion fusion=new LivePoseFusion();
    final VerticalMotion vertical=new VerticalMotion();
    final HeightBridge bridge=new HeightBridge(vertical);
    HeightBridge.Estimate heightPrediction;
    boolean bridging;
    boolean inertialSupport;
    final ObstacleMemory obstacles=new ObstacleMemory();
    final VisualWorker worker=new VisualWorker();
    final WalkingCentre centre=new WalkingCentre();
    final AnchoredPose references=new AnchoredPose();
    final CaptureTiming timing=new CaptureTiming();
    TrackingStats stats=new TrackingStats();
    private LivePoseFusion.Pose atCapture;
    private long capture=-1;
    private LocalWindow window;
    private final LocalMemory memory=new LocalMemory();
    int memorySize;
    boolean revisited;
    Vec2 correction;
    double heightCorrection;
    boolean relative,accepted,localSaved;
    long localKeyTime=-1;
    LocalGroundAnchor.Fit relativeFit;
    private void clearResult(){
        accepted=localSaved=revisited=false;localKeyTime=-1;relativeFit=null;
        correction=null;heightCorrection=0;heightPrediction=null;bridging=false;inertialSupport=false;
    }
    private void clearPair(){
        atCapture=null;capture=-1;window=null;relative=false;clearResult();
        memory.interrupt();memorySize=memory.size();vertical.reset();bridge.reset();
    }
    long referenceId=-1;
    private String cause="initialisation";

    void reset(double height){
        worker.clear();references.reset();centre.reset();fusion.reset(height);memory.clear();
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
        fusion.calibrate(height);memory.clear();memorySize=0;
    }
    void offer(GroundFlow.Frame frame, LivePoseFusion.Pose current){
        if(!worker.canCapture())return;
        atCapture=current;capture=frame.time();
        worker.offer(frame,window,memory.suggest(frame,window));
    }
    VisualWorker.Measurement poll(long now){
        VisualWorker.Measurement m=worker.poll();
        if(m==null)return null;
        long time=m.next().time();
        if(atCapture==null||time!=capture)return null;
        clearResult();
        VisualWorker.Measurement selected=m;
        if(time<=now&&now-time<=LivePoseFusion.MAX_LATENCY){
            heightPrediction=bridge.estimate(time);
            boolean registered=m.local()==null&&worker.accept(m,references,atCapture.horizontal(),atCapture.height(),now,
                solved->fusion.observe(solved,m.next().steps(),time,now,m.anchor().fit().inliers(),
                    m.anchor().fit().residual()));
            AnchoredPose.Pose base=new AnchoredPose.Pose(atCapture.horizontal(),atCapture.height());
            if(registered){
                relative=false;
                window=null;
                vertical.reset();
                base=references.observationPose();
                referenceId=m.anchor().referenceId();
                if(m.anchor().seed()){
                    cause="origine acquise";
                }else{
                    accepted=true;cause="visuel";
                    worker.observeObstacles(m,obstacles);
                }
            }else if(m.local()!=null&&window!=null){
                var local=observeLocal(m,now,heightPrediction);
                accepted=local!=null;
                if(accepted){
                    base=local;relative=true;
                    if(revisited){selected=m.revisited();vertical.reset();}
                    else vertical.commit(window.image().time(),window.pose().height(),time,base.height());
                    cause=revisited?"vue retrouvée":m.local().fromSaved()?"référence locale":"paire locale";
                }else cause=m.local().fromSaved()?"référence écartée":"paire écartée";
            }else cause=m.anchor()!=null&&m.anchor().fit()!=null?"pose écartée":"repères faibles";
            if(accepted){
                if(revisited)bridge.reset();
                bridge.observe(time,base.height());
            }else if(registered)bridge.reset();
            else if(heightPrediction!=null){
                bridging=true;
                fusion.bridgeHeight(heightPrediction.height());
                base=new AnchoredPose.Pose(base.horizontal(),heightPrediction.height());
            }
            var measured=accepted&&LocalWindow.strong(relativeFit)?selected.local():null;
            LocalWindow advanced=LocalWindow.advance(m.next(),base,window,measured);
            localSaved=!revisited&&advanced.saved()!=null&&(window==null||window.saved()!=advanced.saved());
            // A candidate return may reveal that the provisional local pose
            // has drifted. Do not store a conflicting copy during confirmation.
            if(measured!=null&&m.probe()==null)memory.remember(measured);
            window=advanced;
        }else{window=null;vertical.reset();bridge.reset();cause="analyse tardive";}
        if(!accepted||m.probe()==null||m.probe().fit()==null||revisited)memory.update(null,null,time);
        memorySize=memory.size();
        if(m.anchor()==null||!m.anchor().seed())stats.observation(time,now,accepted);
        capture=-1;atCapture=null;
        return selected;
    }

    private static AnchoredPose.Pose fromKey(LocalWindow.Key key,LocalGroundAnchor.Fit fit){
        var origin=key.pose();
        Vec2 delta=fit.translation().times(origin.height()/key.reference().frame().heightMetres());
        return new AnchoredPose.Pose(origin.horizontal().plus(delta),origin.height()*fit.heightRatio());
    }

    private AnchoredPose.Pose observeLocal(VisualWorker.Measurement m,long now,HeightBridge.Estimate estimate){
        long time=m.next().time();
        var key=m.local().key();
        var source=key.reference().frame();
        if(m.local().fromSaved())localKeyTime=source.time();
        var scaled=RelativeScale.mobileFit(m.relative(),source,m.next(),key.pose().height(),m.trace());
        var fit=vertical.constrain(scaled,source,m.next(),key.pose().height(),
            window.image().time(),window.pose().height(),m.trace());
        relativeFit=fit;
        var local=fromKey(key,fit);
        double dt=(time-window.image().time())*1e-9;
        // Fit relative to the measured key. Gate motion against the
        // immediately preceding image, not the age of that key.
        // A noisy or steep change should survive only when the independent
        // acceleration prediction agrees in sign and position. Never waive
        // the horizontal gate, or grant obstacle evidence to a weak fit.
        double dy=local.height()-window.pose().height();
        inertialSupport=estimate!=null&&fit.inliers()>=9&&fit.inliers()>=.78*fit.matches()
            &&fit.residual()<=.017&&estimate.speed()*dy>0&&Math.abs(dy)>.02
            &&Math.abs(local.height()-estimate.height())<.025+.20*dt
            &&local.horizontal().distance(window.pose().horizontal())<.025+.95*dt;
        if(local.horizontal().distance(window.pose().horizontal())>.045+2.25*dt
                ||Math.abs(dy)>.035+(inertialSupport?1.65:1.15)*dt)return null;
        var probe=m.probe();
        if(probe!=null&&probe.fit()!=null&&LocalWindow.strong(fit)){
            var original=probe.key().reference().frame();
            var restored=RelativeScale.mobileFit(probe.fit(),original,m.next(),probe.key().pose().height(),probe.trace());
            var target=fromKey(probe.key(),restored);
            if(LocalWindow.strong(restored)&&memory.confirms(probe,target,local,window,time)
                    &&worker.acceptRevisit(m,target,solved->fusion.observeRevisit(solved,m.next().steps(),
                        time,now,restored.inliers(),restored.residual()))){
                revisited=true;localKeyTime=original.time();relativeFit=restored;
                correction=target.horizontal().minus(local.horizontal());
                heightCorrection=target.height()-local.height();
                obstacles.clear();
                return target;
            }
            if(LocalWindow.strong(restored))memory.update(probe,target,time);
        }
        return worker.acceptLocal(m,local,fit,solved->fusion.observe(solved,m.next().steps(),
            time,now,fit.inliers(),fit.residual(),inertialSupport),obstacles)?local:null;
    }
    String cause(){return cause;}
    Vec2 owner(LivePoseFusion.Pose camera,int steps,long now){
        return centre.update(camera.horizontal(),steps,now);
    }
}
