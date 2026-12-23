package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.function.LongSupplier;

/** The GL thread owns this state. Measurements refer to a particular camera
 * image and a particular stream. Losing the camera never places the pet. */
final class TrackingLoop {
    final GroundContact contact=new GroundContact();
    final FloorGuide floor=new FloorGuide();
    FloorGuide.Reading spacing;
    String floorUse="none";
    final RestEvidence rest=new RestEvidence();
    final VisualForecast forecast=new VisualForecast();
    private boolean capturedAtRest;
    final DirectWorker direct=new DirectWorker();
    final RapidTrack rapid=new RapidTrack();
    boolean usedDirect,raisedRejected;
    SupportPlane.Evidence surface;
    MotionPlane.Evidence motionSurface;
    private double heightOfSurface(){return surface!=null?surface.height():motionSurface!=null?motionSurface.height():0;}
    private boolean elevated(){return surface!=null||motionSurface!=null;}
    double surfaceRatio=1;
    long layerFrom=-1,layerCells;
    boolean layerUsed;
    long motionAt=-1;
    float[] motionLines;
    RapidTrack.Comparison rapidCheck;
    private boolean protectedConflict;
    final SceneWorker scene;
    final OldViewCheck oldView=new OldViewCheck();
    boolean oldAgreement,sceneUsed,edgeConfirmed;
    double oldAngle,oldGain;
    int oldChecks;
    final ProtectedReturn returns=new ProtectedReturn();
    boolean protectedReturn;
    final LivePoseFusion fusion=new LivePoseFusion();
    final VerticalMotion vertical=new VerticalMotion();
    final LoopClosure closure=new LoopClosure();
    final HeightAgreement altitude=new HeightAgreement();
    private HeightAgreement.Estimate verticalCheck;
    final PaperAnchor paper=new PaperAnchor(fusion.motion,vertical);
    final HeightBridge bridge=new HeightBridge(vertical);
    private record InterruptedRise(long generation,long time,Vec2 steps){}
    private InterruptedRise rise;
    long lateRiseNs(){return rise==null?-1:rise.time();}
    HeightBridge.Estimate heightPrediction;
    boolean bridging,bridgeTurn;
    double bridgeOverlap;
    boolean inertialSupport;
    final ObstacleMemory obstacles=new ObstacleMemory();
    final RoomMap room=new RoomMap(obstacles);
    final VisualWorker worker;
    // Search budgets and contact throttling share one monotonic clock.
    TrackingLoop(){this(System::nanoTime);}
    TrackingLoop(LongSupplier clock){
        scene=new SceneWorker(clock);
        worker=new VisualWorker(clock);
    }
    final WalkingCentre centre=new WalkingCentre();
    final AnchoredPose references=new AnchoredPose();
    final CaptureTiming timing=new CaptureTiming();
    TrackingStats stats=new TrackingStats();
    private LivePoseFusion.Pose atCapture;
    LivePoseFusion.Pose sampledPose;
    private long capture=-1;
    private LocalWindow window;
    private long retryGeneration=-1;
    long latePairNs=-1;
    private final LocalMemory memory=new LocalMemory();
    int memorySize;
    boolean revisited;
    Vec2 correction;
    double heightCorrection;
    boolean relative,accepted,localSaved;
    Vec2 recoveredDelta;
    private LocalWindow measuredWindow;
    long localKeyTime=-1;
    LocalGroundAnchor.Fit relativeFit;
    private void clearResult(){
        contact.clear();closure.applied=null;verticalCheck=null;altitude.latest=null;
        surface=null;motionSurface=null;surfaceRatio=1;
        sampledPose=null;raisedRejected=usedDirect=false;rapidCheck=null;protectedConflict=false;spacing=null;floorUse="none";
        oldAgreement=sceneUsed=edgeConfirmed=false;oldAngle=oldGain=0;oldChecks=0;
        protectedReturn=false;recoveredDelta=null;accepted=localSaved=revisited=false;localKeyTime=-1;relativeFit=null;
        latePairNs=-1;correction=null;heightCorrection=0;heightPrediction=null;bridging=bridgeTurn=false;
        bridgeOverlap=Double.NaN;inertialSupport=false;
    }
    private void clearPair(){
        altitude.interrupt();closure.clear();
        motionAt=-1;motionLines=null;
        layerFrom=-1;layerCells=0;layerUsed=false;
        paper.interrupt();contact.interrupt();direct.clear();rapid.reset();rest.reset();floor.interrupt();capturedAtRest=false;
        atCapture=null;capture=retryGeneration=-1;window=measuredWindow=null;relative=false;clearResult();
        rise=null;
        scene.clear();room.clear();oldView.clear();returns.clear();memory.interrupt();memorySize=memory.size();vertical.reset();bridge.reset();
    }
    long referenceId=-1;
    private String cause="initialisation";

    void reset(double height){
        altitude.reset(height);
        forecast.reset();
        paper.active(false);direct.paper(false);contact.place(null);worker.clear();references.reset();centre.reset();fusion.reset(height);floor.reset();memory.clear();
        referenceId=-1;restart("nouvelle session");
    }
    void restart(String reason){
        forecast.reset();
        timing.reset();fusion.restartStream();worker.breakPair();obstacles.clear();
        clearPair();stats=new TrackingStats();cause=reason;
    }
    void interrupt(String reason){
        worker.breakPair();clearPair();
        fusion.loseVision();obstacles.clear();cause=reason;
    }
    void calibrate(double height){
        altitude.reset(height);
        interrupt("hauteur modifiée");references.reset();worker.clear();referenceId=-1;
        contact.place(contact.target());fusion.calibrate(height);floor.reset();memory.clear();memorySize=0;
    }
    ForegroundMotion.Step directResult(long time,DirectFloor.Delta delta){
        return directResult(time,delta,null);
    }
    ForegroundMotion.Step directResult(long time,DirectFloor.Delta delta,DirectFloor.Close close){
        return directResult(time,delta,close,null);
    }
    ForegroundMotion.Step directResult(long time,DirectFloor.Delta delta,DirectFloor.Close close,DirectFloor.Probe probe){
        boolean floorKnown=floor.spacing()>0||contact.recent(time);
        var metric=rapid.planes.measure(time,delta,probe,fusion.motion,vertical,floor.yaw(),fusion.height(),floorKnown);
        var step=rapid.foreground.filter(delta,time,fusion.motion,vertical,fusion.height(),floor.yaw(),close);
        if(metric!=null){
            step=metric;
            if(probe!=null)delta=probe.optical();
        }
        rapid.review(time,delta,step,vertical,fusion.height());
        var motion=rapid.foreground;
        if(delta!=null&&delta.time()==time&&delta.bearing()!=null&&(motion.directionGain>0||motion.turnGain>0)){
            motionLines=delta.bearing().segments();motionAt=time;
        }
        if(delta!=null&&delta.time()==time&&delta.layer()!=null&&delta.layer().cells()!=0){
            layerFrom=delta.from();layerCells=delta.layer().cells();
            layerUsed=rapid.foreground.layerGain>0;
        }
        return step;
    }
    void offer(GroundFlow.Frame frame, LivePoseFusion.Pose current){
        if(!worker.canCapture())return;
        if(retryGeneration>=0&&!continuous(frame,current)){window=null;retryGeneration=-1;}
        frame=frame.withSurfaces(SupportPlane.snapshot(room.terrain.model(),frame.time(),room.epoch));
        atCapture=current;capture=frame.time();capturedAtRest=rest.resting();
        scene.offer(frame,current,contact.request(frame.time(),capturedAtRest));
        var guide=rapid.estimate(frame.time(),true);
        worker.offer(frame,window,memory.suggest(frame,window),guide==null?null:guide.pose());
    }
    /** A timeout can leave the next exposure close enough for a single
     * relative observation. Never span a clock break, full stride or lift. */
    private boolean continuous(GroundFlow.Frame next,LivePoseFusion.Pose current){
        return current!=null&&current.horizontal()!=null&&next.steps()!=null
            &&window.canUseImage(next)&&next.time()-window.image().time()<=LivePoseFusion.MAX_LATENCY
            &&window.image().steps().distance(next.steps())<=.50
            &&window.pose().horizontal().distance(current.horizontal())<=.35
            &&Math.abs(window.pose().height()-current.height())<=.15;
    }
    SceneWorker.Result pollScene(long now){
        var result=scene.poll();
        if(result!=null){
            // A late image breaks the short triangulation sequence. Only a
            // change of world or a lasting outage invalidates retained posts.
            if(result.reset()&&result.measured())room.clear();
            else if(result.measured()&&now>=result.frame().time()&&now-result.frame().time()<=450_000_000L)
                room.measured(result.frame(),result.pose(),result.lines());
        }
        room.expire(now);
        return result;
    }
    VisualWorker.Measurement poll(long now){
        VisualWorker.Measurement m=worker.poll();
        if(m==null)return null;
        long time=m.next().time();
        if(atCapture==null||time!=capture)return null;
        clearResult();
        if((rest.resting()||capturedAtRest)&&(m.anchor()==null||!m.anchor().seed())){
            // The camera is supported. A person, television or moving
            // object can still generate excellent optical correspondences.
            // Retain a current pairing endpoint only, never learn that motion.
            retryGeneration=-1;rise=null;relative=false;
            bridge.reset();vertical.reset();oldView.clear();returns.clear();
            measuredWindow=null;
            window=LocalWindow.advance(m.next(),new AnchoredPose.Pose(atCapture.horizontal(),atCapture.height()),null,null);
            var edges=scene.peek(time);
            if(edges!=null&&floor.spacing()==0&&time<=now&&now-time<=LivePoseFusion.MAX_LATENCY)
                floor.observe(edges.pattern(),window.pose(),time,true,true,null);
            if(time<=now&&now-time<=LivePoseFusion.MAX_LATENCY)
                contact.observe(scene.contact(time),time,atCapture,window.pose(),true,true);
            scene.resolve(m.next(),null,false,false);
            altitude.reference(time,atCapture.height());
            cause="téléphone immobile";
            capture=-1;atCapture=null;
            forecast.observe(m,accepted,false);
            return m;
        }
        if(retryGeneration>=0){
            if(m.generation()!=retryGeneration)window=null;
            else if(m.anchor()!=null&&!m.anchor().seed()&&m.anchor().fit()==null)
                latePairNs=window.image().time(); // includes unsuccessful local attempts
            retryGeneration=-1;
        }
        VisualWorker.Measurement selected=m;
        if(time<=now&&now-time<=LivePoseFusion.MAX_LATENCY){
            heightPrediction=bridge.estimate(time);
            if(heightPrediction!=null){
                bridgeOverlap=bridge.overlap(m.next());
                if(bridgeOverlap<.25){
                    bridge.reset();heightPrediction=null;bridgeTurn=true;
                }
            }
            // A single short timeout may leave a measured rise in progress.
            // Never infer a new lift from walking, a reversal or another stream.
            if(rise!=null&&(rise.generation()!=m.generation()||time<=rise.time()
                    ||!rise.steps().equals(m.next().steps())||heightPrediction==null
                    ||heightPrediction.displacement()<=0||heightPrediction.speed()<0)){
                rise=null;bridge.reset();heightPrediction=null;
            }
            var incremental=rapid.estimate(time,false);
            var optical=rapid.opticalCheck(time,incremental);
            var source=m.local()!=null?m.local().key():worker.placed(m);
            if(source!=null&&!m.next().blurred()){
                surface=SupportPlane.select(source,m.local()!=null?m.relative():m.anchor().fit(),room.epoch);
                // The motion estimate is local to this exact interval. It
                // never changes the scale of a protected or revisited key.
                if(surface==null&&m.local()!=null&&floor.spacing()==0&&!contact.recent(time))
                    motionSurface=rapid.planes.select(source,m.local().fit(),time);
                if(elevated())surfaceRatio=1-heightOfSurface()/source.pose().height();
            }
            boolean registered=m.local()==null&&worker.accept(m,references,atCapture.horizontal(),atCapture.height(),now,
                heightOfSurface(),
                solved->observeProtected(m,source,solved,now,optical));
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
                    accepted=true;cause=protectedReturn?"retour confirmé":"visuel";
                    if(protectedReturn)obstacles.clear();
                    else worker.observeObstacles(m,obstacles);
                }
            }else if(m.local()!=null&&window!=null){
                // A carried prediction must never relax optical acceptance.
                var local=observeLocal(m,now,rise==null?heightPrediction:null,optical);
                accepted=local!=null;
                if(accepted){
                    base=local;relative=true;
                    if(revisited){selected=m.revisited();vertical.reset();}
                    else vertical.commit(window.image().time(),window.pose().height(),time,base.height());
                    cause=revisited?"vue retrouvée":m.local().fromSaved()?"référence locale":"paire locale";
                }else if(rapidCheck!=null&&rapidCheck.conflict())cause="désaccord de trajectoire";
                else if(raisedRejected)cause="surface proche probable";
                else cause=m.local().fromSaved()?"référence écartée":"paire écartée";
            }else if(raisedRejected)cause="surface proche probable";
            else if(protectedConflict)cause="retour à confirmer";
            else cause=m.anchor()!=null&&m.anchor().fit()!=null?"pose écartée":"repères faibles";
            if(rise!=null&&(accepted||registered)){rise=null;bridge.reset();}
            if(accepted){
                if(registered||revisited){returns.clear();oldView.clear();}
                if(revisited||protectedReturn){bridge.reset();room.clear();}
            }else if(registered)bridge.reset();
            boolean freshPairs=!accepted&&!registered&&incremental!=null&&incremental.links()>=2&&incremental.quality()>=.77;
            if(!accepted&&!registered&&!freshPairs&&heightPrediction!=null){
                bridging=true;
                fusion.bridgeHeight(heightPrediction.height());
                base=new AnchoredPose.Pose(base.horizontal(),heightPrediction.height());
            }
            if(freshPairs){
                // A missing full registration can still have contemporaneous,
                // independently aligned pairs. Never promote these as keys.
                var p=incremental.pose();
                verticalCheck=incremental.gap()==null?altitude.estimate(vertical,time,p.height()):null;
                double change=verticalCheck==null?0:verticalCheck.correction();
                var rescaled=rapid.rescale(time,incremental,change);
                base=new AnchoredPose.Pose(rescaled==null?p.horizontal():p.horizontal().plus(rescaled),p.height()+change);
                usedDirect=true;
            }else if(!accepted&&!registered){
                var estimate=fusion.estimatedBase(time,base.horizontal());
                // Only help a missing floor interval, never override an optical
                // fix or learn a reference from the proposed correction.
                var d=scene.peek(time);
                if(d!=null&&d.hint()!=null&&!bridging&&!fusion.tentative()&&window!=null
                        &&Math.abs(base.height()-window.pose().height())<.025
                        &&fusion.fresh(now)&&estimate.distance(d.hint().position())<.10){
                    estimate=estimate.times(.45).plus(d.hint().position().times(.55));
                    sceneUsed=true;
                }
                base=new AnchoredPose.Pose(estimate,base.height());
            }
            var edges=scene.peek(time);
            if(!elevated()&&edges!=null&&edges.pattern()!=null){
                // Even if the optical search missed, parallel joints can
                // still bound height. Never infer a stride or an obstacle.
                boolean absolute=registered||revisited||protectedReturn;
                var ray=accepted&&!absolute?FloorGuide.contact(m.next(),m.trace()):null;
                spacing=floor.observe(edges.pattern(),base,time,accepted||registered,absolute,ray);
                if(spacing!=null&&!revisited&&!protectedReturn){
                    // A grid alone never supplies travel. If a simultaneous
                    // measured trajectory has been retained, its scale may
                    // need to change in all three axes for this exposure.
                    var shift=freshPairs?rapid.rescale(time,incremental,spacing.delta()):null;
                    if(shift!=null)spacing=floor.translate(spacing,shift);
                    floorUse=accepted?"pose":shift==null?"height":"trajectory";
                    base=spacing.apply(base);
                    fusion.floor(base,time,accepted);
                }
            }
            var checked=contact.observe(scene.contact(time),time,atCapture,base,accepted||registered,
                protectedReturn||revisited||capturedAtRest||rest.resting());
            if(checked!=base){base=checked;fusion.floor(base,time,accepted);}
            var reconciled=closure.correct(base,time,accepted&&relative&&!elevated()&&!revisited&&
                !protectedReturn&&!contact.adjusted()&&!contact.recovered&&spacing==null&&!paper.recent(now)&&latePairNs<0);
            if(reconciled!=base){
                base=reconciled;fusion.floor(base,time,true);cause="boucle 3D confirmée";
            }
            if(contact.recovered){
                fusion.settle(now);
                // Old local pairs refer to the drifted pose. Keep protected
                // references and the original contact, discard that baseline.
                window=measuredWindow=null;
                oldView.clear();returns.clear();room.clear();obstacles.clear();
                bridge.reset();vertical.reset();rise=null;
                cause="appui retrouvé";
            }
            boolean adjusted=contact.recovered||contact.adjusted()||spacing!=null&&!revisited&&!protectedReturn&&Math.abs(spacing.delta())>.012;
            // A correction of the reference is not vertical momentum.
            if(adjusted){bridge.reset();vertical.reset();}
            if(registered||accepted||usedDirect){
                altitude.commit(registered||revisited||adjusted?null:verticalCheck,time,base.height());
            }
            if(accepted)bridge.observe(m.next(),base.height());
            // A recovery can move this camera pose, but its first endpoint
            // must never reach saved, previous or the session memory.
            var measured=accepted&&!elevated()&&!adjusted&&closure.applied==null&&latePairNs<0&&LocalWindow.strong(relativeFit)?selected.local():null;
            sampledPose=new LivePoseFusion.Pose(base.horizontal(),base.height());
            if(revisited||protectedReturn||contact.recovered||registered&&m.anchor().seed())
                rapid.foreground.reset();
            else if(accepted&&(!relative||contact.recent(time)))
                rapid.foreground.registered(time,sampledPose,fusion.motion,vertical,floor.yaw());
            if(accepted||registered||usedDirect&&(adjusted||altitude.latest!=null&&Math.abs(altitude.latest.correction())>.009))rapid.anchor(time,sampledPose);
            LocalWindow advanced=LocalWindow.advance(m.next(),base,window,measured);
            localSaved=!revisited&&advanced.saved()!=null&&(window==null||window.saved()!=advanced.saved());
            // A candidate return may reveal that the provisional local pose
            // has drifted. Do not store a conflicting copy during confirmation.
            if(measured!=null&&m.probe()==null)memory.remember(measured);
            // If one acquisition has no solution, try the last measured
            // image once more. Never replace a measured endpoint with a guess.
            if(accepted)measuredWindow=advanced;
            else if(!registered&&measuredWindow==window&&window!=null&&!fusion.tentative())
                advanced=advanced.withBackup(window);
            window=advanced;
            // Never feed an estimate conditioned on the reconstructed
            // plane back into the measurement of that plane.
            scene.resolve(m.next(),accepted&&!elevated()?base:null,contact.recovered||revisited||protectedReturn||registered&&m.anchor().seed(),sceneUsed);
        }else{
            scene.resolve(m.next(),null,true,false);
            oldView.clear();returns.clear();window=null;vertical.reset();cause="analyse tardive";
            rise=null;
            // Discard the solution, all correspondence history and the old
            // scene baseline. Keep only the pixels and the rendered pose at
            // exposure. This untrusted endpoint cannot become a saved key.
            if(time>0&&now>time&&now-time<=450_000_000L&&m.anchor()!=null&&!m.anchor().seed()
                    &&m.next().steps()!=null&&atCapture.horizontal()!=null&&atCapture.height()>=.40&&atCapture.height()<=2.40){
                // Retain only the prior optical velocity and its original
                // timestamp. The late frame contributes no height or motion.
                if(measuredWindow!=null&&time>measuredWindow.image().time()&&bridge.rising()
                        &&m.next().steps().equals(measuredWindow.image().steps()))
                    rise=new InterruptedRise(m.generation(),time,m.next().steps());
                retryGeneration=m.generation();
                window=LocalWindow.advance(m.next(),
                    new AnchoredPose.Pose(atCapture.horizontal(),atCapture.height()),null,null);
            }
            measuredWindow=null;
            if(rise==null)bridge.reset();
        }
        if(!accepted||m.probe()==null||m.probe().fit()==null||revisited)memory.update(null,null,time);
        memorySize=memory.size();
        if(m.anchor()==null||!m.anchor().seed())stats.observation(time,now,accepted);
        capture=-1;atCapture=null;
        forecast.observe(selected,accepted,selected.anchor()==null||!selected.anchor().seed());
        return selected;
    }

    private boolean observeProtected(VisualWorker.Measurement m,LocalWindow.Key source,
                                     AnchoredPose.Pose solved,long now,RapidTrack.Estimate incremental){
        long time=m.next().time();
        var fit=m.anchor().fit();
        Vec2 raw=m.next().steps();
        Vec2 shift=solved.horizontal().minus(atCapture.horizontal());
        double dy=solved.height()-atCapture.height();
        if(source!=null&&rapid.raisedFit(time,source,solved)){
            raisedRejected=true;
            return false;
        }
        if(elevated()){
            rapidCheck=RapidTrack.compare(incremental,solved,time,true);
            protectedConflict=rapidCheck!=null&&rapidCheck.conflict();
            return !protectedConflict&&fusion.observe(solved,raw,time,now,fit.inliers(),fit.residual());
        }
        boolean agreed=m.trace()!=null&&returns.agrees(m.trace().referenceTime(),time,shift,dy,fit);
        oldAgreement=m.trace()!=null&&oldView.confirm(m.trace().referenceTime(),time,fit,shift,dy);
        oldChecks=oldView.count();oldAngle=oldView.angleDeg();oldGain=oldView.gain();
        // A return is a correction to the local path. Never extrapolate it
        // as a physical velocity or turn the jump into an obstacle.
        rapidCheck=RapidTrack.compare(incremental,solved,time,true);
        protectedConflict=rapidCheck!=null&&rapidCheck.conflict()&&!agreed&&!oldAgreement;
        if(protectedConflict)return false;
        boolean strong=LocalWindow.strong(fit)&&shift.length()>.24&&relative
            &&m.trace()!=null&&time-m.trace().referenceTime()>800_000_000L;
        if((agreed||strong||oldAgreement)&&fusion.relocate(solved,raw,time,now,fit.inliers())){
            protectedReturn=true;correction=shift;heightCorrection=dy;
            return true;
        }
        return fusion.observe(solved,raw,time,now,fit.inliers(),fit.residual());
    }

    private static AnchoredPose.Pose fromKey(LocalWindow.Key key,LocalGroundAnchor.Fit fit){
        var origin=key.pose();
        Vec2 delta=fit.translation().times(origin.height()/key.reference().frame().heightMetres());
        return new AnchoredPose.Pose(origin.horizontal().plus(delta),origin.height()*fit.heightRatio());
    }

    private AnchoredPose.Pose observeLocal(VisualWorker.Measurement m,long now,HeightBridge.Estimate estimate,
                                            RapidTrack.Estimate incremental){
        long time=m.next().time();
        var key=m.local().key();
        var source=key.reference().frame();
        if(m.local().fromSaved())localKeyTime=source.time();
        double support=heightOfSurface();
        double clearance=key.pose().height()-support;
        var scaled=RelativeScale.mobileFit(m.relative(),source,m.next(),clearance,m.trace());
        var optical=vertical.constrain(scaled,source,m.next(),clearance,
            window.image().time(),window.pose().height()-support,m.trace());
        verticalCheck=altitude.estimate(vertical,time,support+clearance*optical.heightRatio());
        var fit=verticalCheck==null?optical:HeightAgreement.centre(optical,verticalCheck.correction(),clearance,source,m.next(),m.trace());
        relativeFit=fit;
        var local=!elevated()?fromKey(key,fit):new AnchoredPose.Pose(
            key.pose().horizontal().plus(fit.translation().times(clearance/source.heightMetres())),
            support+clearance*fit.heightRatio());
        if(latePairNs>=0&&(!LocalWindow.strong(m.relative())||!LocalWindow.strong(fit)
                ||local.horizontal().distance(atCapture.horizontal())>.20
                ||Math.abs(local.height()-atCapture.height())>.10))return null;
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
        if(!elevated()&&probe!=null&&probe.fit()!=null&&LocalWindow.strong(fit)
                &&SupportPlane.select(probe.key(),probe.fit(),room.epoch)==null){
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
        if(rapid.raisedFit(time,key,local)){raisedRejected=true;return null;}
        rapidCheck=RapidTrack.compare(incremental,local,time,false);
        if(rapidCheck!=null&&rapidCheck.conflict())return null;
        Vec2 confirmed=null;
        if(!elevated()&&!m.local().fromSaved()&&source.time()==window.image().time()&&fit.residual()<=.021){
            Vec2 second=local.horizontal().minus(window.pose().horizontal());
            confirmed=fusion.confirmedBase(source.time(),time,second);
            if(confirmed!=null)local=new AnchoredPose.Pose(confirmed.plus(second),local.height());
        }
        var detection=scene.peek(time);
        var hint=detection!=null&&fusion.fresh(now)&&!inertialSupport&&confirmed==null
            &&Math.abs(atCapture.height()-local.height())<.035?detection.hint():null;
        if(!worker.acceptLocal(m,local,!elevated()?fit:null,solved->fusion.observe(solved,m.next().steps(),
            time,now,fit.inliers(),fit.residual(),inertialSupport,hint),obstacles))return null;
        sceneUsed=edgeConfirmed=fusion.edgeConfirmed;
        if(confirmed!=null)recoveredDelta=confirmed.minus(window.pose().horizontal());
        return local;
    }
    String cause(){return cause;}
    Vec2 owner(LivePoseFusion.Pose camera,int steps,long now){
        return centre.update(camera.horizontal(),steps,now);
    }
}
