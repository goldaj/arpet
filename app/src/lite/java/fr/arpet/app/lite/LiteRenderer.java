package fr.arpet.app.lite;

import android.graphics.SurfaceTexture;
import fr.arpet.app.SessionLog;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import fr.arpet.app.render.FurQuality;
import fr.arpet.app.render.LiteCameraTexture;
import fr.arpet.app.render.PetRenderer;
import fr.arpet.app.render.VisualFrameReader;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Camera reception, rendering, optical registration and locomotion have
 * independent clocks. Only explicit placement can change a fixed anchor. */
final class LiteRenderer implements GLSurfaceView.Renderer {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private final LitePoseSource poseSource;
    private final ExposureHistory exposures;
    private final CameraLuma luma;
    private long lastLuma,lastDirectStamp;
    private record Waiting(LitePoseSource.Estimate pose,LiteGeometry.Crop crop,LivePoseFusion.Pose camera,
                           long capture,long stamp,int stream,double smear){}
    private Waiting latest,previous;
    private final SceneLighting lighting=new SceneLighting();
    final SpatialDisplay spatial;
    final LearningStore experience;
    private long learningReport;
    private boolean learningBegan;
    private final CoatBudget budget=new CoatBudget();
    void autoCoat(boolean value){budget.automatic(value);}
    private final Consumer<SurfaceTexture> surfaceReady;
    private final Consumer<String> message;
    private final LiteWorld world=new LiteWorld(new Random());
    final LiteInteraction interaction=new LiteInteraction(world,text->notifyUser(text,1900));
    private PetTouch nextSpot;
    private volatile PetTouch.Area playArea;
    void safeRegion(int width,int top,int bottom,int left,int upper,int right,int lower){
        // The text panels can request layout each tick even at the same size.
        // Publish an immutable snapshot to GL only when the bounds change.
        PetTouch.Area a=playArea;
        if(a!=null&&a.width()==width&&a.top()==top&&a.bottom()==bottom&&a.left()==left
                &&a.upper()==upper&&a.right()==right&&a.lower()==lower)return;
        playArea=new PetTouch.Area(width,top,bottom,left,upper,right,lower);
    }
    final LiveAssist assist=new LiveAssist();
    private final TrackingLoop tracking=new TrackingLoop();
    private final float[] view=new float[16],projection=new float[16],identity=new float[16],groundView=new float[16];
    private volatile LiteCameraTexture preview;
    private PetRenderer creature;
    private LiteGuides guides;
    volatile LiteMapView.State plan;
    volatile LiteDirectionView indicator;
    private LiteDirection.Bearing bearing, previousBearing;
    private boolean showGuides;
    private boolean supportedFrame,rapidFrame;
    private long lastRapid=-1;
    private int directSolved,directSkipped;
    private long guidesNs,lastRevisit=-1;
    private int revisits;
    private long lastLift=-1;
    private TraceMode guideMode=TraceMode.ALL;
    void guides(boolean value,TraceMode mode){
        guideMode=mode;showGuides=value;lastReport=0;plan=null;
        SessionLog.event("lite.guides","enabled",value,"mode",mode.code);
    }
    private VisualFrameReader reader;
    private volatile PlacementView displayed;
    private record FreeView(PlacementView image,Vec2 owner,int session){}
    private volatile FreeView lastFreeView;
    private int tiltHint;
    private volatile int modeChanges;
    private long nextHint;
    private String placementHint="";
    private volatile long lastCameraImage=-1,lastRender=-1;
    private long firstImage;
    private Vec2 lastOwner,lastLens=ZERO;
    private LitePoseSource.Estimate lastOrientation;
    private long lastOrientationTime=-1,lastCameraTimestamp,lastVisualTime;
    private boolean visualEnabled=true, details, needsCentre, suspended, rechecking;
    private int readFailures;
    private long nextReaderAttempt;
    private volatile LiteGeometry.Optics optics;
    private volatile boolean active;
    private volatile int displayDegrees;
    private volatile String cameraError;
    private int width,height,sessionNumber,stream;
    private long lastFrame,lastReport,noticeUntil;
    private String previousMessage="",notice="",event="ouverture";
    private double heightMetres=1.25, fixedHeading;
    private Vec2 fixedAnchor,fixedCamera,previousPet;
    private double maxPetStep;
    private long lastObservedStamp;
    private double fixedYaw=Double.NaN;
    private double yaw(){return Math.atan2(view[2],view[10]);}
    private double deltaYaw(){
        return Math.toDegrees(Math.atan2(Math.sin(yaw()-fixedYaw),Math.cos(yaw()-fixedYaw)));
    }

    LiteRenderer(android.content.Context context,LitePoseSource poseSource,ExposureHistory exposures,CameraLuma luma,Consumer<SurfaceTexture> surfaceReady,Consumer<String> message){
        experience=LearningStore.get(context);
        tracking.forecast.learning=experience.model;
        tracking.room.learning=experience.model;
        spatial=new SpatialDisplay(context,tracking);
        if(poseSource instanceof StepPoseSource steps)steps.motion(tracking.vertical,tracking.fusion.motion,tracking.rest);
        this.luma=luma;this.exposures=exposures;this.poseSource=poseSource;this.surfaceReady=surfaceReady;this.message=message;
    }
    void optics(LiteGeometry.Optics optics){
        this.optics=optics;
        if(optics!=null){
            cameraError=null;
            SessionLog.event("lite.optics","width",optics.width(),"height",optics.height(),
                "sensorDeg",optics.sensorDegrees(),"tanX",optics.tanX(),"tanY",optics.tanY(),
                "realtime",optics.realtime(),"calibrated",optics.calibrated());
        }
    }
    void cameraError(String error){cameraError=error;}
    void active(boolean value){
        active=value;
        assist.active(value);
        if(value&&!learningBegan){learningBegan=true;experience.startSession();}
        SessionLog.metrics(value?experience::mark:null);
        spatial.perception.active(value);
        if(!value){experience.log();experience.checkpoint(true);}
        if(!value)luma.disable();
        if(value){tracking.direct.start();tracking.worker.start();tracking.scene.start();}
        else{displayed=null;lastFreeView=null;tracking.direct.stop();tracking.worker.stop();tracking.scene.stop();}
    }
    void displayDegrees(int degrees){displayDegrees=degrees;}
    long lastCameraImage(){return lastCameraImage;}
    long lastDelivery(){
        LiteCameraTexture texture=preview;
        // A busy GL thread is not a camera fault. If GL is running, repeated
        // notifications carrying the same timestamp are not new frames.
        if(texture==null)return -1;
        return SystemClock.elapsedRealtimeNanos()-lastRender>700*MS?
            Math.max(lastCameraImage,texture.lastNotification()):lastCameraImage;
    }
    void diagnostics(boolean value){details=value;lastReport=0;}
    void cameraStreamRestarted(){
        SessionLog.event("lite.stream","next",stream+1,"worldPlaced",world.placed());
        latest=previous=null;lastRapid=-1;directSolved=directSkipped=0;
        lighting.reset();stream++;lastLuma=lastDirectStamp=0;firstImage=0;lastOwner=null;lastCameraImage=-1;lastCameraTimestamp=lastVisualTime=lastObservedStamp=0;
        lastOrientation=null;lastOrientationTime=-1;
        displayed=null;lastFrame=lastReport=0;readFailures=0;nextReaderAttempt=0;
        if(preview!=null)preview.resetFrames();
        assist.reset();interaction.clear();world.encounter.reset();
        tracking.restart("reprise du flux");
        event="flux repris";rechecking=world.placed();
        if(world.placed())notifyUser("Position conservée · vérifie le repère à la reprise",2300);
    }
    void resetSession(){
        stopPaper("session");
        SessionLog.event("lite.reset","next",sessionNumber+1);
        interaction.clear();world.reset();lastOwner=null;fixedAnchor=fixedCamera=previousPet=null;sessionNumber++;
        needsCentre=!world.movementEnabled();maxPetStep=0;
        lastRevisit=lastLift=-1;revisits=0;
        assist.reset();tracking.reset(heightMetres);displayed=null;latest=previous=null;
        if(guides!=null)guides.clear();
        previousMessage="";noticeUntil=0;lastFrame=lastReport=0;
        event="nouvelle session";rechecking=false;
        notifyUser("Nouvelle session · vise une zone texturée du sol",1800);
    }
    void command(LiteInteraction.Command command){
        interaction.command(command,lastOwner,displayed,stream,tracking.room);
        lastReport=0;
    }
    Runnable gesture(PetTouch pressed,float x,float y,float endX,float endY,int width,int height,int slop,int minimum){
        var touch=interaction.displayed();
        long released=SystemClock.elapsedRealtimeNanos();
        var image=displayed;
        return ()->{
            if(seekingPaper)return;
            if(interaction.touch(pressed,touch,released,stream,x,y,endX,endY,minimum))return;
            if(width>0&&height>0&&Math.hypot(endX-x,endY-y)<=slop&&!world.movementEnabled()
                    &&endX>=0&&endY>=0&&endX<=width&&endY<=height){
                place(image,new FixedPlacement.Target(endX/width,endY/height));
            }
        };
    }
    /** Capture the displayed pose at the tap, never an arbitrary later one.
     * A rejected request leaves movement, interaction and position intact. */
    Runnable recenterAction(){
        int mode=modeChanges;
        var image=displayed;
        var freeView=lastFreeView;
        return ()->{
            if(!active||mode!=modeChanges)return;
            if(!world.movementEnabled()){
                interaction.clear();place(image,FixedPlacement.CENTRE);
                return;
            }
            boolean live=freeView!=null&&freeView.session()==sessionNumber&&displayed!=null;
            var source=live?freeView.image():null;
            var owner=live?freeView.owner():null;
            var aim=frameFree(source,owner,SystemClock.elapsedRealtimeNanos());
            boolean existing=world.placed();
            boolean placed=aim.point()!=null&&world.placeFree(aim.point(),owner,tracking.room);
            logPlacement("lite.replace",source,owner,aim,placed,existing&&!placed);
            if(!placed){
                String hint=placementMessage(aim.point()==null?aim:FreeFraming.BLOCKED,source,owner,
                    SystemClock.elapsedRealtimeNanos(),true);
                notifyUser(existing?hint+" · puis Replacer\nPosition conservée":hint,3200);
                return;
            }
            interaction.clear();rechecking=false;previousPet=null;lastFrame=0;
            event="replacer";maxPetStep=0;
            notifyUser("Nouvel appui en Libre",1200);
        };
    }

    private FreeFraming.Aim frameFree(PlacementView image,Vec2 owner,long now){
        var aim=FreeFraming.choose(image,owner,now,stream,world.initialRange(),world.framedRange(),
            playArea,width,height);
        return FreeFraming.refine(aim,image,owner,world.framedRange(),playArea,width,height,tracking.room);
    }

    private String placementMessage(FreeFraming.Aim aim,PlacementView image,Vec2 owner,long now,boolean manual){
        if(!manual&&now<nextHint)return placementHint;
        double suggestion=aim.reason()==FreeFraming.Reason.DOWN?
            FreeFraming.suggest(image,owner,now,stream,world.radius(),playArea,width,height,tracking.room):0;
        String text=aim.message();
        if(suggestion>0)text+="\nou choisis "+fr.arpet.app.SceneSettings.metric(suggestion)+" dans Rayon";
        if(manual||!text.equals(placementHint))SessionLog.event("lite.aim","reason",aim.reason(),
            "tiltDeg",aim.arrow()*aim.degrees(),"suggestedRadiusM",suggestion>0?suggestion:null,
            "currentRadiusM",world.radius(),"manual",manual);
        nextHint=now+320*MS;
        placementHint=text;
        return text;
    }

    private void logPlacement(String name,PlacementView image,Vec2 owner,FreeFraming.Aim aim,
                              boolean placed,boolean preserved){
        var hit=image==null?null:LiteGeometry.groundHit(image.view(),image.camera(),image.height());
        var a=playArea;
        var point=aim.point();
        SessionLog.event(name,"centreHit",hit,"candidate",point,"adjusted",point!=null&&!point.equals(hit),
            "captureNs",image==null?null:image.time(),"placed",placed,"preserved",preserved,
            "reason",point!=null&&!placed?FreeFraming.Reason.BLOCKED:aim.reason(),
            "tiltDeg",aim.arrow()*aim.degrees(),"distanceM",point==null?null:point.distance(owner),
            "safeTopPx",a==null?null:a.top(),"safeBottomPx",a==null?null:a.bottom());
    }
    volatile boolean seekingPaper;
    Consumer<Boolean> paperAiming=value->{};
    private void aiming(boolean active){
        if(seekingPaper==active)return;
        seekingPaper=active;paperAiming.accept(active);
        var cue=indicator;
        if(cue!=null)cue.aim(active);
    }
    void cancelPaper(){
        if(!seekingPaper)return;
        stopPaper("cancelled");
        notifyUser("Placement annulé",1400);
    }
    private void stopPaper(String reason){
        if(!tracking.paper.enabled())return;
        aiming(false);tracking.paper.active(false);tracking.direct.paper(false);
        SessionLog.event("lite.paperMode","enabled",false,"reason",reason);
        paperChanged.accept(false);lastReport=0;
    }
    Consumer<Boolean> paperChanged=value->{};
    void paperMode(boolean value){
        if(!value){stopPaper("manual");notifyUser("Suivi habituel du sol",1350);return;}
        if(world.movementEnabled()||!visualEnabled){
            paperChanged.accept(false);
            notifyUser("Choisis Fixe et active le suivi visuel",2100);return;
        }
        if(tracking.paper.enabled())return;
        interaction.clear();tracking.paper.active(true);tracking.direct.paper(true);aiming(true);
        SessionLog.event("lite.paperMode","enabled",true,"reason","manual");
        notifyUser("Centre une seule feuille A4 blanche à plat sur le sol",2500);
    }
    private LivePoseFusion.Pose referenceCamera(LivePoseFusion.Pose source,long time,boolean aligned,boolean still,boolean natural){
        PaperAnchor paper=tracking.paper;
        if(!paper.enabled())return source;
        if(aligned){
            paper.remember(time,source,natural,still);
            for(PaperWorker.Result result;(result=tracking.direct.paper.poll(time))!=null;){
                boolean place=paper.observe(result,time,still);
                var d=result.found();
                SessionLog.event("lite.paper","captureNs",result.time(),"ageNs",time-result.time(),
                    "costNs",result.costNs(),"intervalNs",result.nextNs(),"failed",result.failed(),
                    "found",d!=null,"reason",paper.decision,"agreements",paper.agreements(),
                    "gapM",Double.isFinite(paper.gap)?paper.gap:null,
                    "centreX",d==null?null:d.x(),"centreY",d==null?null:d.y(),
                    "ray",d==null?null:d.ray(),"heightM",d==null?null:d.height(),
                    "angleRad",d==null?null:d.angle(),"aspectError",d==null?null:d.aspect(),
                    "edgeRms",d==null?null:d.error(),"contrast",d==null?null:d.contrast(),
                    "samples",d==null?0:d.samples());
                if(place){
                    if(!world.placeFixed(paper.target(),source.horizontal(),tracking.obstacles)){
                        stopPaper("blocked");notifyUser("Appui bloqué · choisis un sol dégagé",2200);
                        return source;
                    }
                    aiming(false);
                    captureAnchor(paper.display(source).horizontal(),"feuille A4");
                    notifyUser("Fixé sur la feuille A4 · laisse-la en place",1800);
                }
            }
        }
        if(aligned)paper.update();
        var shown=paper.display(source);
        SessionLog.event("lite.paperPose","captureNs",time,"locked",paper.locked(),
            "recent",paper.recent(time),"scale",paper.scale(),"target",paper.target(),
            "projected",aligned&&paper.projected(),"bridging",aligned&&paper.bridging(),
            "samples",paper.motionSamples(),"naturalWeight",paper.naturalWeight(),
            "velocityErrorMps",paper.velocityError(),"lastObservationNs",paper.latest(),
            "appliedM",shown.horizontal().minus(source.horizontal()),"appliedHeightM",shown.height()-source.height());
        return shown;
    }
    void enableVisual(boolean value){
        if(visualEnabled==value)return;
        SessionLog.event("lite.vision","enabled",value);
        if(guides!=null)guides.clear();
        visualEnabled=value;lighting.reset();assist.reset();latest=previous=null;
        if(!value){
            stopPaper("vision");luma.disable();tracking.contact.place(fixedAnchor);
            spatial.reset();spatial.perception.visionStopped();
            if(creature!=null)creature.clearDepth();
        }
        tracking.interrupt(value?"recherche":"désactivée");
        lastVisualTime=lastReport=0;nextReaderAttempt=0;readFailures=0;
    }
    void radius(double metres){
        nextHint=0;
        world.radius(metres);
        SessionLog.event("lite.range","metres",world.radius(),"free",world.movementEnabled());
    }
    void enableMovement(boolean value){
        if(value)stopPaper("free");
        SessionLog.event("lite.movement","enabled",value);
        if(value!=world.movementEnabled()){
            modeChanges++;lastFreeView=null;nextHint=0;
            tracking.room.flank.clear();
            tracking.room.seenFloor.clear();
        }
        interaction.clear();world.setMovementEnabled(value);
        fixedAnchor=value?null:world.snapshot().position();
        fixedYaw=fixedAnchor==null?Double.NaN:yaw();
        tracking.contact.place(fixedAnchor);
        fixedHeading=world.snapshot().heading();
        fixedCamera=fixedAnchor==null||displayed==null?null:displayed.camera();
        needsCentre=!value&&!world.placed();
        lastReport=0;previousMessage="";event=value?"reprise libre":"verrou";
    }
    void cameraHeight(double metres){
        if(Math.abs(heightMetres-metres)<.0001)return;
        recalibrate(metres);
    }
    void recalibrate(double metres){
        stopPaper("height");
        heightMetres=Math.max(.65,Math.min(1.85,metres));
        SessionLog.event("lite.height","metres",heightMetres);
        lastRevisit=lastLift=-1;revisits=0;
        assist.reset();tracking.calibrate(heightMetres);displayed=null;stream++;
        lastVisualTime=lastReport=0;
        notifyUser("Hauteur calibrée · position du compagnon conservée",1500);
    }
    private void notifyUser(String text,long durationMs){
        notice=text;noticeUntil=SystemClock.elapsedRealtimeNanos()+durationMs*MS;
        previousMessage="";lastReport=0;status(text);
    }
    /** Capture the displayed frame on the UI thread, before queueing work on GL. */
    Runnable placement(double x,double y){
        PlacementView image=displayed;
        return ()->{
            if(x<0||x>1||y<0||y>1)return;
            place(image,new FixedPlacement.Target(x,y));
        };
    }
    private void place(PlacementView image,FixedPlacement.Target target){
        if(world.movementEnabled())return;
        long now=SystemClock.elapsedRealtimeNanos();
        SessionLog.event("lite.target","u",target.x(),"v",target.y(),"captureNs",image==null?null:image.time(),
            "stream",stream,"camera",image==null?null:image.camera());
        if(image==null||displayed==null||image.stream()!=stream||now-image.time()>CaptureTiming.MAX_IMAGE_AGE){
            notifyUser("Image trop ancienne · attends le retour de la caméra",1800);
            return;
        }
        if(image.place(world,target,tracking.room,now,stream)){
            stopPaper("placement");
            captureAnchor(image.camera(),"placement volontaire");
            double support=tracking.room.landing(fixedAnchor);
            notifyUser(visualEnabled&&(tracking.fusion.fresh(now)||supportedFrame||rapidFrame)?
                support<.42?"Emplacement fixé · appui incertain":"Emplacement fixé":"Emplacement estimé · capteurs",1200);
        }else notifyUser("Point inaccessible · vise une zone dégagée du sol",2000);
    }
    private void captureAnchor(Vec2 camera,String reason){
        var s=world.snapshot();
        fixedYaw=yaw();
        SessionLog.event("lite.anchor","point",s.position(),"camera",camera,"headingRad",s.heading(),"reason",reason);
        fixedAnchor=s.position();fixedCamera=camera;fixedHeading=s.heading();
        tracking.contact.place(fixedAnchor);
        previousPet=s.position();maxPetStep=0;needsCentre=false;rechecking=false;event=reason;
    }
    private void status(String text){
        if(!text.equals(previousMessage)){
            previousMessage=text;SessionLog.event("lite.status","text",text);message.accept(text);
        }
    }
    private void suspendTracking(String text){
        if(guides!=null)guides.clear();
        latest=previous=null;
        if(!suspended){assist.reset();world.suspend();tracking.interrupt("interruption du flux");suspended=true;}
        displayed=null;lastFrame=0;status(text);
    }
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        GLES20.glClearColor(0,0,0,1);Matrix.setIdentityM(identity,0);
        try{
            budget.reset();guides=new LiteGuides();preview=new LiteCameraTexture();creature=new PetRenderer(FurQuality.LOW);
            reader=null;readFailures=0;nextReaderAttempt=0;lastCameraImage=-1;
            tracking.restart("surface recréée");displayed=null;
            lastFrame=lastCameraTimestamp=lastVisualTime=0;
            surfaceReady.accept(preview.surfaceTexture());
        }catch(RuntimeException e){
            creature=null;status("Rendu OpenGL indisponible · "+e.getClass().getSimpleName());
        }
    }
    @Override public void onSurfaceChanged(GL10 unused,int width,int height){
        assist.reset();
        if(this.width>0&&this.height>0)tracking.interrupt("surface redimensionnée");
        if(guides!=null)guides.clear();
        this.width=width;this.height=height;displayed=null;stream++;GLES20.glViewport(0,0,width,height);
    }
    private void logForegroundMotion(ForegroundMotion.Step step){
        var fit=step.scale();
        var motion=tracking.rapid.foreground;
        SessionLog.event("lite.foregroundMotion","captureNs",step.time(),"fromNs",step.from(),
            "source",step.source(),"ageNs",step.age(),"deltaPerHeight",step.motion(),"heightRatio",step.ratio(),
            "mismatchMps",Double.isFinite(step.mismatch())?step.mismatch():null,"thresholdMps",Double.isFinite(step.threshold())?step.threshold():null,
            "layerGain",motion.layerGain,"layerUsed",motion.layerGain>0,"layerRefined",motion.layerRefined,
            "layerMismatchMps",Double.isFinite(motion.layerMismatch)?motion.layerMismatch:null,
            "layerVotes",step.votes(),"clearanceM",Double.isFinite(step.clearance())?step.clearance():null,
            "gravityMps2",step.gravity(),"scaleUsed",step.usedScale(),"scaleM",fit==null?null:fit.depth(),
            "velocityMps",fit==null?null:fit.velocity(),"riseMps",fit==null?null:fit.rise(),
            "spanNs",fit==null?null:fit.span(),"correlation",fit==null?null:fit.correlation(),
            "residualMps",fit==null?null:fit.rms());
    }
    private void logDirection(DirectWorker.Result r,ForegroundMotion motion){
        var close=r.close();
        var axis=r.delta()==null?null:r.delta().bearing();
        if(close==null&&r.directionNs()==0)return;
        var turn=motion.turnFit;
        SessionLog.event("lite.direction","captureNs",r.time(),"costNs",r.directionNs(),
            "referenceNs",close==null?r.delta().from():close.from(),
            "closeAligned",motion.closeAligned,"closeMotion",close==null?null:close.motion(),
            "closeRise",close==null?null:close.rise(),"closeSamples",close==null?null:close.count(),
            "closeCorrelation",close==null?null:close.quality(),"closeSpread",close==null?null:close.spread(),
            "axis",axis==null?null:axis.axis(),"up",axis==null?null:axis.up(),
            "patches",axis==null?null:axis.count(),"spread",axis==null?null:axis.strength(),
            "residual",axis==null?null:axis.rms(),"supported",axis!=null&&axis.usable(),
            "directionGain",motion.directionGain,"turnGain",motion.turnGain,
            "turnVelocityMps",turn==null?null:turn.velocity(),"turnRiseMps",turn==null?null:turn.rise(),
            "turnResidualMps",turn==null?null:turn.error(),"turnRank",turn==null?null:turn.rank(),
            "turnSamples",turn==null?null:turn.count(),"turnSpanNs",turn==null?null:turn.span());
    }
    private void pollDirect(long now,long through){
        for(DirectWorker.Result r;(r=tracking.direct.poll(through))!=null;){
            var d=r.delta();
            var layer=d==null?null:d.layer();
            var adjustment=tracking.directResult(r.time(),d,r.close(),r.probe());
            var planes=tracking.rapid.planes;
            var estimate=planes.measured;
            var probe=r.probe();
            if(probe!=null||estimate!=null){
                SessionLog.event("lite.metricPlane","captureNs",r.time(),"shallow",probe!=null,
                    "slope",probe!=null&&Double.isFinite(probe.slope())?probe.slope():null,
                    "information",probe!=null&&Double.isFinite(probe.information())?probe.information():null,
                    "confirmed",probe!=null&&probe.confirmed(),
                    "probeFromNs",probe==null?null:probe.optical().from(),
                    "probeMotion",probe==null?null:probe.optical().motion(),
                    "probeRatio",probe==null?null:probe.optical().ratio(),
                    "depthM",estimate==null?null:estimate.depth(),"votes",estimate==null?null:estimate.votes(),
                    "dispersionM",estimate==null?null:estimate.deviation(),"ageNs",estimate==null?null:estimate.age(),
                    "correlation",estimate==null?null:estimate.score(),"supportAllowed",planes.available,
                    "decision",planes.decision,"applied",planes.applied&&tracking.rapid.heightCheck.result==RapidHeightCheck.Result.NONE,
                    "guard",tracking.rapid.heightCheck.result);
            }
            if(adjustment!=null)logForegroundMotion(adjustment);
            tracking.rest.optical(d);
            var nearby=tracking.rapid.foreground;
            var check=tracking.rapid.heightCheck;
            logDirection(r,nearby);
            if(d!=null)directSolved++;
            directSkipped+=r.skipped();
            SessionLog.event("lite.direct","captureNs",r.time(),"costNs",r.costNs(),
                "skipped",r.skipped(),"failed",r.failed(),"early",r.early(),"ageNs",now-r.time(),"usable",d!=null,
                "profileNs",r.profileNs(),"profileDeferred",r.deferred(),
                "mainSupport",layer==null?null:layer.main(),"layerSupport",layer==null?null:layer.support(),
                "layerFactor",layer==null||layer.support()<=0?null:layer.factor(),
                "layerCells",layer==null||layer.cells()==0?null:Long.toHexString(layer.cells()),
                "layerDelta",layer==null?null:layer.motion(),
                "layerRise",layer==null||layer.motion()==null?null:layer.rise(),
                "biasMps2",nearby.horizontalBias(),"quietSeconds",nearby.calibratedSeconds(),
                "blindNs",nearby.blindNs<0?null:nearby.blindNs,"driftLimited",nearby.driftLimited,"directionOnly",nearby.direction,
                "verticalGuard",check.result,"verticalRateMps",Double.isFinite(check.rate)?check.rate:null,
                "verticalInnovationMps",Double.isFinite(check.innovation)?check.innovation:null,
                "referenceNs",d==null?null:d.from(),"deltaPerHeight",d==null?null:d.motion(),
                "heightRatio",d==null?null:d.ratio(),"samples",d==null?0:d.samples(),
                "bins",d==null?0:d.bins(),"correlation",d==null?null:d.correlation(),
                "error",d==null?null:d.error(),"spread",d==null?null:d.spread());
        }
    }
    private void analyse(LitePoseSource.Estimate framePose,LiteGeometry.Crop crop,
                         LivePoseFusion.Pose camera,long capture,long now,long stamp,double smear){
        if(!visualEnabled)return;
        long displayedTime=capture;
        luma.prepare(stream,new EarlyFrame(tracking.direct,tracking.direct.generation(),poseSource,
            exposures,crop,displayDegrees,heightMetres,tracking.floor.yaw(),now,
            VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT));
        if(latest==null||latest.stamp()!=stamp){
            previous=latest;latest=new Waiting(framePose,crop,camera,capture,stamp,stream,smear);
        }
        var cpu=luma.exact(stamp);
        // Some Camera2 implementations deliver the Y plane just AFTER GL
        // sampled its matching preview. Pair it with its own cached IMU pose
        // on the next draw, never with the orientation of a newer exposure.
        if(cpu==null&&previous!=null&&previous.stream()==stream&&previous.crop().equals(crop)
                &&previous.stamp()>lastCameraTimestamp&&previous.capture()<capture
                &&capture-previous.capture()<=78*MS&&now-previous.capture()<=245*MS){
            cpu=luma.exact(previous.stamp());
            if(cpu!=null){
                stamp=previous.stamp();capture=previous.capture();
                framePose=previous.pose();camera=previous.camera();smear=previous.smear();
            }
        }
        GroundFlow.Frame snap=null;
        if(cpu!=null&&stamp>lastDirectStamp){
            lastDirectStamp=stamp;
            LiteGeometry.view(framePose.deviceToEnu(),displayDegrees,ZERO,heightMetres,groundView);
            lighting.observe(capture,cpu.mean(),cpu.illumination(),groundView);
            snap=cpu.frame(groundView,crop,heightMetres,capture,framePose.owner(),smear);
            tracking.direct.offer(snap,stamp);
            spatial.recent=snap;
        }
        if(!tracking.worker.canCapture()||stamp<=lastCameraTimestamp||
            cpu==null&&(now<nextReaderAttempt||readFailures>=3)||now-lastVisualTime<tracking.stats.interval())return;
        // The GL callback and the Y plane may be delivered in either order.
        // Allow one more draw, then use GLES if the two streams do not match.
        if(cpu==null&&luma.recent(now)){
            if(lastLuma==0)lastLuma=now;
            if(now-lastLuma<330*MS)return;
        }
        if(cpu!=null)lastLuma=now;
        lastCameraTimestamp=stamp;lastVisualTime=now;
        try{
            boolean secondRead=cpu!=null&&snap==null;
            if(snap==null)LiteGeometry.view(framePose.deviceToEnu(),displayDegrees,ZERO,heightMetres,groundView);
            if(cpu==null){
                if(reader==null)reader=new VisualFrameReader();
                byte[] grey=reader.capture(preview,crop);
                snap=new GroundFlow.Frame(VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT,grey,
                    groundView.clone(),crop,heightMetres,capture,framePose.owner(),smear,reader.chroma());
                int sum=0;
                for(int i=0;i<grey.length;i+=8)sum+=grey[i]&255;
                var illumination=SceneLighting.sample(grey,VisualFrameReader.WIDTH,null,0,0,null,0,0,0,0);
                lighting.observe(capture,8.*sum/grey.length,illumination,groundView);
            }else if(secondRead)snap=cpu.frame(groundView,crop,heightMetres,capture,framePose.owner(),smear);
            long duration=SystemClock.elapsedRealtimeNanos()-now;
            tracking.stats.read(duration);
            if(SessionLog.enabled()){
                byte[] grey=snap.grey();
                int n=grey.length,sum=0,square=0;
                for(byte value:grey){int x=value&255;sum+=x;square+=x*x;}
                double mean=sum/(double)n;
                SessionLog.event("lite.read","captureNs",capture,"pairDelayNs",displayedTime-capture,"durationNs",duration,
                    "secondRead",secondRead,"color",snap.chroma()!=null,
                    "path",cpu==null?"gl":"camera","sourceNs",cpu==null?duration:cpu.duration(),"mean",mean,"lumaStd",Math.sqrt(Math.max(0,square/(double)n-mean*mean)));
            }
            readFailures=0;
            if(cpu==null)tracking.direct.offer(snap,stamp);
            spatial.fallback(snap,camera);
            tracking.offer(snap,camera);
        }catch(RuntimeException e){
            if(reader!=null){reader.release();reader=null;}
            SessionLog.event("lite.readError","type",e.getClass().getSimpleName());
            readFailures++;nextReaderAttempt=now+readFailures*1500*MS;
            tracking.interrupt("lecture interrompue");
            android.util.Log.w("ArPetLite","Lecture visuelle interrompue",e);
        }
    }
    @Override public void onDrawFrame(GL10 unused){
        long start=SystemClock.elapsedRealtimeNanos();
        SessionLog.beginFrame("lite",start);
        bearing=null;nextSpot=null;supportedFrame=rapidFrame=false;tiltHint=0;
        guidesNs=0;
        try{draw();}
        finally{
            interaction.project(nextSpot);
            previousBearing=bearing;
            var cue=indicator;
            if(cue!=null)cue.update(bearing,tiltHint);
            long ns=SystemClock.elapsedRealtimeNanos()-start;
            tracking.stats.render(ns);
            var pet=world.snapshot();
            SessionLog.event("lite.frame","drawNs",ns,"active",active,"suspended",suspended,"stream",stream,
                "session",sessionNumber,"width",width,"height",height,"displayDeg",displayDegrees,
                "imageReceivedNs",lastCameraImage,"visual",visualEnabled,"fresh",tracking.fusion.fresh(start),
                "supported",supportedFrame,"rapid",rapidFrame,
                "paperEnabled",tracking.paper.enabled(),"paperRecent",tracking.paper.recent(start),
                "memorySize",tracking.memorySize,"revisits",revisits,
                "relative",tracking.relative,"cause",tracking.cause(),"reference",tracking.referenceId,
                "fixAgeMs",tracking.fusion.ageMillis(start),"inliers",tracking.fusion.inliers(),"readErrors",readFailures,
                "intervalNs",tracking.stats.interval(),"workerAvailable",tracking.worker.canCapture(),
                "guidesVisible",showGuides,"guidesNs",guidesNs,
                "details",details,"placementReady",displayed!=null&&!seekingPaper,"seekingPaper",seekingPaper,"event",event,"free",world.movementEnabled(),
                "state",pet.state(),"pet",pet.position(),"headingRad",pet.heading(),"moving",pet.moving(),
                "visible",!seekingPaper&&pet.visible(),"blocked",world.blocked(),"proximityHidden",pet.proximityHidden(),
                "offscreen",bearing!=null,"behind",bearing!=null&&bearing.behind(),
                "fixedAnchor",fixedAnchor,"fixedCamera",fixedCamera,"maxPetStepM",maxPetStep,
                "reaction",world.together.action(),"playing",world.together.playing(),"called",world.called(),
                "visiting",world.encounter.watching(),"mapActive",world.movementEnabled()&&visualEnabled,"mapPosts",tracking.room.confirmed(),
                "tripStarts",tracking.room.trips,"tripPending",tracking.room.waitingTrips(),
                "tripDelayed",tracking.room.delayed,"tripExpired",tracking.room.expiredTrips,
                "mapPending",tracking.room.pending(),"mapBlockedChecks",tracking.room.checks(),
                "mapExits",tracking.room.exits(),"mapExitSteps",tracking.room.exitSteps(),"mapExitWaits",tracking.room.exitWaits(),
                "flankStarts",tracking.room.flank.starts(),"flankProposals",tracking.room.flank.proposals(),
                "obstacles",tracking.obstacles.confirmed(),"pending",tracking.obstacles.pending());
            SessionLog.endFrame();
        }
    }

    private void draw(){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(!active||preview==null||creature==null||width==0||height==0)return;
        LiteGeometry.Optics current=optics;
        if(current==null){suspendTracking(cameraError==null?"Ouverture de la caméra…":cameraError);return;}
        long now=SystemClock.elapsedRealtimeNanos();lastRender=now;
        try{
            LiteGeometry.Crop crop=LiteGeometry.crop(current,width,height,displayDegrees);
            if(visualEnabled)luma.configure(current,crop,stream,exposures,poseSource,displayDegrees);
            boolean valid=preview.acquire();
            // updateTexImage may block. The acquisition clock must be read
            // after it, otherwise a perfectly valid frame can look future-dated.
            now=SystemClock.elapsedRealtimeNanos();
            long stamp=preview.timestamp();
            lastCameraImage=preview.lastImageNanos();
            var readout=valid&&current.realtime()&&visualEnabled?
                exposures.scan(stamp,now,poseSource,displayDegrees,crop):null;
            var warp=readout==null?null:readout.warp();
            preview.draw(crop,visualEnabled&&showGuides&&guideMode.edges,warp);
            if(!valid){suspendTracking("Caméra en attente · touche le statut pour relancer");return;}
            ExposureHistory.Sample exposure=current.realtime()?exposures.lookup(stamp):null;
            long time=tracking.timing.capture(stamp,lastCameraImage,current.realtime(),
                exposure==null?0:exposure.midpointOffset());
            boolean distinct=lastObservedStamp!=stamp;
            if(distinct){
                tracking.stats.image(lastCameraImage,time);
                lastObservedStamp=stamp;
            }
            boolean recent=time>0&&now>=time&&now-time<=CaptureTiming.MAX_IMAGE_AGE;
            SessionLog.event("lite.image","stampNs",stamp,"captureNs",time,"receiveNs",lastCameraImage,
                "exposureSourceNs",exposure==null?null:exposure.start(),
                "midpointShiftNs",current.realtime()&&time>0?Math.max(0,time-stamp):0,
                "edgePreview",preview.outlines(),"distinct",distinct,"recent",recent,"clamped",current.realtime()&&stamp>lastCameraImage&&time==lastCameraImage,"ageNs",time>0?now-time:null,
                "cropX",crop.x(),"cropY",crop.y(),"tanX",crop.tanX(),"tanY",crop.tanY(),
                "rotationDeg",crop.desiredRotation(),"scan",warp!=null,"scanPaused",readout!=null&&readout.paused(),
                "scanNs",warp==null?null:warp.spanNs,
                "smearPx2176",readout!=null&&Double.isFinite(readout.smear())?readout.smear():null,
                "scanXY",warp==null?null:warp.xy,"scanXZ",warp==null?null:warp.xz,"scanYZ",warp==null?null:warp.yz);
            if(!recent){
                // If the producer clock is invalid but the preview actually advances,
                // reproject orientation only. A repeated image keeps that same pose.
                if(distinct&&now-lastCameraImage<=CaptureTiming.MAX_IMAGE_AGE&&lastOwner!=null){
                    var rotation=poseSource.sampleAt(now,now);
                    if(rotation==null)rotation=poseSource.sample(now);
                    if(rotation!=null){
                        var heldCamera=tracking.paper.display(tracking.fusion.at(rotation.owner()));
                        LiteGeometry.view(FloorGuide.orient(rotation.deviceToEnu(),tracking.floor.yaw()),displayDegrees,heldCamera.horizontal(),heldCamera.height(),view);
                        LiteGeometry.projection(crop,projection,.04f,30f);
                        SessionLog.event("lite.rotationOnly","sensorNs",rotation.timestampNanos(),"view",view);
                    }
                }
                displayed=null;lastFrame=0;
                tracking.stats.tracking(now,visualEnabled,false);
                var held=world.snapshot();
                creature.clearDepth();
                if(!seekingPaper&&lastOwner!=null&&held.position()!=null&&held.visible())
                    drawCompanion(held,PetPose.from(held),lastOwner);
                if(lastOwner!=null)drawGuides(held,lastOwner,
                    null,now,false);
                status("Image en retard · placement en attente");return;
            }
            if(firstImage==0)firstImage=now;
            LitePoseSource.Estimate pose=poseSource.sampleAt(time,now);
            boolean aligned=pose!=null;
            if(pose==null)pose=poseSource.sample(now);
            if(pose!=null){lastOrientation=pose;lastOrientationTime=pose.timestampNanos();}
            else if(now-lastOrientationTime<300*MS)pose=lastOrientation;
            if(pose==null){
                suspendTracking("Orientation indisponible · aperçu caméra uniquement");return;
            }
            suspended=false;
            var scene=tracking.pollScene(now);
            spatial.scene(scene,now,visualEnabled);
            if(scene!=null&&guides!=null)guides.scene(scene,stream);
            var edges=tracking.scene.preview();
            if(edges!=null&&guides!=null)guides.preview(edges,stream);
            pollDirect(now,time);
            var motion=poseSource.motionStatus();
            boolean wasResting=tracking.rest.resting();
            boolean still=tracking.rest.update(time,pose.deviceToEnu(),motion.steps(),aligned&&visualEnabled);
            if(still!=wasResting){
                tracking.rapid.reset();lastRapid=-1;
                lastReport=0;
                SessionLog.event("lite.supported","captureNs",time,"held",still,"noiseMs2",tracking.rest.noise());
            }
            var measurement=tracking.poll(now);
            if(now-learningReport>5_000*MS){
                learningReport=now;experience.log();experience.checkpoint(false);
            }
            if(measurement!=null){
                if(tracking.contact.recovered||tracking.revisited||tracking.protectedReturn){lastRevisit=now;revisits++;lastReport=0;}
                if(tracking.bridging)lastLift=now;
                if(tracking.contact.recovered||tracking.revisited||tracking.protectedReturn||measurement.anchor()!=null&&measurement.anchor().seed())
                    assist.reset();
                if(tracking.sampledPose!=null){
                    double trust=tracking.accepted?Math.min(.98,.44+tracking.fusion.inliers()*.026):0;
                    assist.offer(measurement.next().time(),tracking.sampledPose,trust,tracking);
                }
                logMeasurement(measurement,now);
                if(guides!=null)guides.track(measurement,stream,tracking.accepted);
            }
            var rapid=visualEnabled&&aligned&&!still?tracking.rapid.display(time,tracking.fusion.motion,tracking.vertical):null;
            var gap=rapid==null?null:rapid.gap();
            rapidFrame=rapid!=null&&gap==null;supportedFrame=still;
            boolean available=tracking.fusion.fresh(now)||rapidFrame;
            tracking.stats.tracking(now,visualEnabled&&!still,available||tracking.paper.recent(now));
            if(available)rechecking=false;
            var localCamera=still?tracking.fusion.supported(pose.owner(),time,now):tracking.fusion.updateImage(pose.owner(),time,now,rapid);
            if(rapidFrame)lastRapid=now;
            if(distinct&&gap!=null)SessionLog.event("lite.rapidGap","captureNs",time,"endNs",rapid.end(),
                "ageNs",time-rapid.end(),"historyNs",gap.history(),"samples",gap.samples(),
                "advanceM",gap.displacement(),"riseM",gap.rise(),"quality",rapid.quality());
            if(distinct&&rapidFrame)SessionLog.event("lite.rapid","captureNs",time,"originNs",rapid.origin(),
                "parallaxExtension",rapid.extended(time),"endNs",rapid.end(),"ageNs",time-rapid.end(),"links",rapid.links(),"quality",rapid.quality(),"filtered",rapid.filtered(),
                "proposed",rapid.pose().horizontal(),"heightM",rapid.pose().height());
            var assisted=visualEnabled?assist.render(localCamera,time,now,still,tracking):localCamera;
            var rawBasis=pose.deviceToEnu();
            double floorYaw=tracking.floor.yaw();
            if(floorYaw!=0)pose=new LitePoseSource.Estimate(FloorGuide.orient(rawBasis,floorYaw),pose.owner(),pose.timestampNanos());
            boolean opticsReady=current.calibrated()||now-firstImage>=240*MS;
            if(aligned&&opticsReady)analyse(pose,crop,localCamera,time,SystemClock.elapsedRealtimeNanos(),stamp,
                readout==null?Double.NaN:readout.smear());
            tracking.obstacles.expire(now);
            var camera=referenceCamera(assisted,time,aligned&&opticsReady,still,available);
            Vec2 lens=camera.horizontal();
            lastLens=lens;
            LiteGeometry.view(pose.deviceToEnu(),displayDegrees,lens,camera.height(),view);
            LiteGeometry.projection(crop,projection,.04f,30f);
            // A tap on another point or Replacer leaves the sheet.
            // Project that touch into the unchanged natural coordinate system.
            if(aligned&&opticsReady){
                float[] placementView=view.clone();
                if(tracking.paper.locked())LiteGeometry.view(pose.deviceToEnu(),displayDegrees,assisted.horizontal(),assisted.height(),placementView);
                displayed=new PlacementView(placementView,crop,assisted.horizontal(),assisted.height(),time,stream);
            }else displayed=null;
            Vec2 hit=LiteGeometry.groundHit(view,lens,camera.height());
            var advance=tracking.fusion.projection;
            SessionLog.event("lite.pose","captureNs",time,"aligned",aligned,"sensorNs",pose.timestampNanos(),
                "deviceToEnu",rawBasis,"floorYawDeg",Math.toDegrees(floorYaw),"camera",lens,"heightM",camera.height(),"nominalM",heightMetres,
                "supported",still,"noiseMs2",tracking.rest.noise(),
                "localCamera",localCamera.horizontal(),"localHeightM",localCamera.height(),
                "remoteCompared",visualEnabled&&!still&&assist.compared(),"remoteRemaining",assist.remaining(),
                "remoteAppliedM",assisted.horizontal().minus(localCamera.horizontal()),"remoteAppliedHeightM",assisted.height()-localCamera.height(),
                "hit",hit,"yawDeg",Math.toDegrees(yaw()),"raw",pose.owner(),"steps",motion.steps(),
                "distanceM",motion.distanceMetres(),"ignored",motion.ignoredSteps(),"source",motion.source(),
                "fallbackTravelM",tracking.fusion.fallbackTravelM(),"fallbackLimited",tracking.fusion.fallbackLimited(),
                "target",tracking.fusion.target(),"targetHeightM",tracking.fusion.targetHeight(),
                "velocity",tracking.fusion.velocity(),"prediction",tracking.fusion.predictionWeight(),
                "horizontalLeadS",advance==null?null:advance.seconds(),
                "horizontalLeadM",advance==null?null:advance.displacement(),
                "imuAdjustmentM",advance==null?null:advance.correction(),
                "view",view,"projection",projection);
            if(!world.placed()&&displayed==null){
                status("En attente d’une image synchronisée avec le téléphone");return;
            }
            if(needsCentre&&seekingPaper){
                status("Centre la feuille A4 entière au sol");return;
            }
            if(needsCentre){
                if(displayed==null||!displayed.place(world,FixedPlacement.CENTRE,tracking.room,now,stream)){
                    drawGuides(world.snapshot(),lens,hit,now,visualEnabled);
                    status("Vise ou touche une zone dégagée du sol");return;
                }
                captureAnchor(lens,"centre initial");
            }
            double dt=lastFrame==0?0:Math.min(.1,(now-lastFrame)*1e-9);lastFrame=now;
            // A transient server correction can change the displayed view.
            // It must not move the inferred walker or trigger a new stride.
            Vec2 owner=tracking.centre.update(localCamera.horizontal(),motion.steps(),now,heightMetres-localCamera.height());
            lastOwner=owner;
            lastFreeView=world.movementEnabled()&&displayed!=null?new FreeView(displayed,owner,sessionNumber):null;
            boolean startingFree=!world.placed()&&world.movementEnabled();
            FreeFraming.Aim aim=null;
            if(startingFree){
                aim=frameFree(displayed,owner,now);
                boolean placed=aim.point()!=null&&world.placeFree(aim.point(),owner,tracking.room);
                logPlacement("lite.spawn",displayed,owner,aim,placed,false);
                if(!placed&&aim.point()!=null)aim=FreeFraming.BLOCKED;
            }
            tracking.room.flank.observe(owner,motion.steps(),now,world.movementEnabled()&&world.placed(),view);
            tracking.room.seenFloor.observe(view,crop,time,world.movementEnabled()&&world.placed());
            if(world.movementEnabled()){
                world.encounter.update(world.snapshot().position(),owner,localCamera.horizontal(),localCamera.height(),heightMetres,view,crop,time);
            }
            PetController.Snapshot s=world.step(dt,owner,null,true,world.movementEnabled()?tracking.room:tracking.obstacles);
            if(world.movementEnabled()&&visualEnabled)
                tracking.room.travel(time,s.position(),world.waypoint(),s.moving(),world.blocked());
            else tracking.room.cancelTravel();
            tracking.stats.proximity(s.proximityHidden(),dt);
            var point=s.position();
            lighting.focus(view,crop,point,0);
            double radius=PetTuning.DIAMETER*.5;
            double depth=point==null?Double.NaN:-(view[2]*point.x()+view[6]*radius+view[10]*point.z()+view[14]);
            // Compare the same 48 cm cross-section across frames regardless of fur or breathing.
            SessionLog.event("lite.world","dt",dt,"centre",owner,"distanceM",s.position()==null?null:s.position().distance(lens),
                "roamM",world.radius(),"focus",world.attention().focus(),"observer",world.attention().observer(),
                "encounterPause",world.encounter.pausing(),"speedMps",world.speed(),
                "walkerDistanceM",world.movementEnabled()&&point!=null?owner.distance(point):null,
                "walking",tracking.room.flank.walking(),"passing",tracking.room.flank.passing(),
                "landing",tracking.room.flank.landing(),"seenViews",world.movementEnabled()?tracking.room.seenFloor.samples():null,
                "seenScore",world.movementEnabled()&&point!=null?tracking.room.seenFloor.coverage(point):null,
                "discoveries",world.discoveries(),"diversions",world.diversions(),
                "refuge",world.refuge()==null?null:world.refuge().kind(),"refugeVisits",world.visits(),
                "nominalDepthM",depth,"nominalDiameterPx",depth>.04?width*projection[0]*radius/depth:null,
                "lensToCentreM",point==null?null:Math.hypot(point.distance(lens),camera.height()-radius),
                "anchorDeltaM",fixedAnchor==null||s.position()==null?null:fixedAnchor.distance(s.position()),
                "headingDeltaRad",fixedAnchor==null?null:s.heading()-fixedHeading,
                "cameraDeltaM",fixedAnchor==null||fixedCamera==null?null:fixedCamera.distance(lens),
                "yawDeltaDeg",fixedAnchor==null||fixedCamera==null?null:deltaYaw(),"hiddenS",tracking.stats.hiddenSeconds());
            if(s.position()==null){
                drawGuides(s,owner,hit,now,visualEnabled);
                tiltHint=aim==null?0:aim.arrow();
                status((aim==null?"Vise une zone dégagée du sol":
                    placementMessage(aim,displayed,owner,now,false))+guideReport());return;
            }
            if(!world.movementEnabled()&&fixedAnchor==null)captureAnchor(lens,"verrou");
            if(fixedCamera==null&&!world.movementEnabled())fixedCamera=lens;
            if(previousPet!=null)maxPetStep=Math.max(maxPetStep,previousPet.distance(s.position()));
            previousPet=s.position();
            var quality=budget.observe(now,s.visible()&&!seekingPaper&&aligned);
            if(quality!=creature.quality()){
                long cost=SystemClock.elapsedRealtimeNanos();
                var before=creature.quality();
                creature.prefer(quality);
                if(creature.quality()!=before)SessionLog.event("lite.coat","quality",creature.quality(),
                    "changeNs",SystemClock.elapsedRealtimeNanos()-cost);
            }
            PetPose body=world.together.react(PetPose.from(s));
            if(s.visible()&&!seekingPaper){
                spatial.occlusion(creature,time,camera,crop,view,width,height,aligned&&visualEnabled&&opticsReady);
                drawCompanion(s,body,lens);
                nextSpot=PetTouch.project(time,stream,width,height,view,projection,s.position(),
                    creature.lastCentreY(),body,world.together);
                if(nextSpot!=null)nextSpot=nextSpot.confine(playArea);
                if(nextSpot!=null&&nextSpot.playing())SessionLog.event("lite.game","target",nextSpot.target(),
                    "caught",nextSpot.caught(),"x",nextSpot.starX(),"y",nextSpot.starY(),
                    "radius",nextSpot.starRadius(),"ready",nextSpot.ready());
            }
            drawGuides(s,owner,hit,now,visualEnabled);
            if(lastReport==0||now-lastReport>=(details||showGuides||tracking.paper.enabled()?300:1450)*MS){
                lastReport=now;
                report(s,body,motion,pose.owner(),camera,owner,crop,current,aligned,now);
            }
        }catch(RuntimeException e){
            SessionLog.event("lite.drawError","type",e.getClass().getSimpleName());
            android.util.Log.w("ArPetLite","Erreur de rendu",e);
            suspendTracking("Aperçu interrompu · touche le statut pour relancer");
        }
    }
    private void drawCompanion(PetController.Snapshot pet,PetPose body,Vec2 owner){
        float look=world.together.playing()?switch(world.together.caught()){
            case 0 -> -.19f;case 1 -> .19f;default -> 0;
        }:0;
        var attention=world.attention();
        creature.observerWeight(world.together.playing()?0:attention.observer());
        creature.focus(world.together.playing()?look:attention.gazeX(),world.together.playing()?.24f:attention.gazeY());
        creature.illumination(lighting.red(),lighting.green(),lighting.blue(),lighting.keyX(),lighting.keyZ());
        creature.contactLight(lighting.ambient(),lighting.contrast());
        creature.draw(view,projection,identity,pet,body,owner,lighting.intensity());
        bearing=LiteDirection.bearing(view,projection,width,height,pet.position(),creature.lastCentreY(),previousBearing);
    }
    private void drawGuides(PetController.Snapshot pet,Vec2 owner,Vec2 hit,long now,boolean vision){
        if(guides==null)return;
        long start=SystemClock.elapsedRealtimeNanos();
        try{
            guides.draw(showGuides,guideMode,width,height,projection,view,pet,owner,hit,tracking,now,stream,vision,
                spatial,lastLens,world.movementEnabled()?world.radius():0);
            plan=guides.plan;
        }
        catch(RuntimeException failure){
            SessionLog.event("lite.guides.error","error",failure.getClass().getSimpleName());guides=null;
        }finally{guidesNs=SystemClock.elapsedRealtimeNanos()-start;}
    }
    private void logMeasurement(VisualWorker.Measurement m,long now){
        var a=m.anchor();
        var fit=m.relative()!=null?m.relative():a==null?null:a.fit();
        var flow=m.result();
        var key=m.proposal();
        var old=key.activeView();
        if(m.probe()!=null){
            var probe=m.probe();
            var trace=probe.trace();
            var result=probe.fit();
            SessionLog.event("lite.revisitProbe","stream",stream,"captureNs",m.next().time(),
                "referenceNs",probe.key().reference().frame().time(),"attempts",trace.attempts(),
                "searched",trace.searched(),"predictions",trace.predictions(),
                "accepted",trace.accepted(),"rejected",trace.rejected(),"residualM",trace.residual(),
                "qualified",result!=null,"confirmed",tracking.revisited,
                "delta",result==null?null:result.translation(),"scale",result==null?null:result.heightRatio());
        }
        var contact=tracking.contact;
        var sample=contact.observation;
        if(sample!=null){
            var fitPatch=sample.fit();
            SessionLog.event("lite.contact","captureNs",sample.time(),"referenceNs",contact.referenceTime(),
                "costNs",sample.blurred()?null:sample.costNs(),"decision",contact.decision,"pixels",sample.blurred()?null:sample.pixels(),
                "searched",sample.searched(),"broad",sample.broad(),"grain",sample.broad()?sample.grain():null,
                "agreements",contact.agreements,"recovered",contact.recovered,
                "keyOffsetM",contact.keyOffset,"keyRatio",contact.keyRatio,
                "contrast",sample.blurred()?null:sample.contrast(),"support",fitPatch==null?null:fitPatch.support(),
                "margin",fitPatch==null?null:fitPatch.margin(),"scale",fitPatch==null?null:fitPatch.scale(),
                "observedM",fitPatch==null?null:fitPatch.shift(),"gapM",contact.gap,
                "riseGapM",contact.gap==null?null:contact.rise,"appliedM",contact.applied,
                "appliedRiseM",contact.appliedRise);
        }
        var grid=tracking.spacing;
        var check=tracking.rapidCheck;
        var estimate=tracking.motionSurface;
        if(estimate!=null)SessionLog.event("lite.rangePlane","captureNs",m.next().time(),
            "referenceNs",m.local().key().reference().frame().time(),"heightM",estimate.height(),
            "factor",tracking.surfaceRatio,"difference",estimate.difference(),"votes",estimate.metric().votes(),
            "ageNs",estimate.metric().age(),"correlation",estimate.metric().score(),"accepted",tracking.accepted);
        var surface=tracking.surface;
        if(surface!=null)SessionLog.event("lite.supportPlane","captureNs",m.next().time(),
            "referenceNs",m.trace().referenceTime(),"heightM",surface.height(),"factor",tracking.surfaceRatio,
            "inside",surface.inside(),"verified",surface.verified(),"inliers",surface.count(),
            "points",surface.points(),"ageNs",surface.age(),"accepted",tracking.accepted,
            "protected",m.local()==null,"rapidConflict",tracking.raisedRejected);
        SessionLog.event("lite.analysis","captureNs",m.next().time(),"latencyNs",now-m.next().time(),
            "riskNext",tracking.forecast.risk(),"riskModel",tracking.forecast.raw(),
            "deferred",key.deferred(),"searchNs",m.searchNs(),"flowNs",m.flowNs(),"seed",a!=null&&a.seed(),"keyNs",key.activeTime(),
            "features",key.features(),"enhanced",key.enhanced(),"renewal",m.renewalId(),
            "bandCoarse",m.trace().coarse(),"bandSelected",m.trace().band(),
            "bandLimited",m.trace().bandLimited(),
            "bandFit",m.local()!=null&&m.local().key().reference().band(),
            "bandReturn",m.probe()!=null&&m.probe().key().reference().band(),
            "axisDot",old==null?null:GroundFlow.dotAxis(old,m.next().view(),2),
            "rightDot",old==null?null:GroundFlow.dotAxis(old,m.next().view(),0),
            "memorySize",tracking.memorySize,"revisited",tracking.revisited,"raisedRejected",tracking.raisedRejected,
            "smearPx2176",Double.isFinite(m.next().smear())?m.next().smear():null,
            "blurRisk",m.next().blurred(),"memoryCandidateNs",m.probe()==null?null:m.probe().key().reference().frame().time(),
            "correction",tracking.correction,"heightCorrectionM",tracking.heightCorrection,
            "mapCorrectionM",tracking.closure.applied==null?null:tracking.closure.applied.length(),
            "heightAgreementM",tracking.altitude.latest==null?null:tracking.altitude.latest.correction(),
            "heightInnovationMps",tracking.altitude.latest==null?null:tracking.altitude.latest.innovation(),
            "heightEvidence",tracking.altitude.latest==null?null:tracking.altitude.latest.evidence(),
            "observedVerticalMps",tracking.relativeFit==null?null:tracking.vertical.observed,
            "expectedVerticalMps",tracking.relativeFit==null?null:tracking.vertical.expected,
            "inertialCorrectionM",tracking.relativeFit==null?null:tracking.vertical.correction,
            "localKeyNs",tracking.localKeyTime,"localSaved",tracking.localSaved,"latePairNs",tracking.latePairNs,
            "inertialSupport",tracking.inertialSupport,"bridge",tracking.bridging,"lateRiseNs",tracking.lateRiseNs(),
            "bridgeOverlap",Double.isFinite(tracking.bridgeOverlap)?tracking.bridgeOverlap:null,
            "bridgeTurn",tracking.bridgeTurn,
            "bridgeSinceNs",tracking.heightPrediction==null?null:tracking.heightPrediction.since(),
            "bridgeHeightM",tracking.heightPrediction==null?null:tracking.heightPrediction.height(),
            "bridgeSpeedMps",tracking.heightPrediction==null?null:tracking.heightPrediction.speed(),
            "bridgeDisplacementM",tracking.heightPrediction==null?null:tracking.heightPrediction.displacement(),
            "gravityMs2",tracking.heightPrediction==null?null:tracking.heightPrediction.gravity(),
            "filteredRatio",tracking.relativeFit==null?null:tracking.relativeFit.heightRatio(),
            "filteredDelta",tracking.relativeFit==null?null:tracking.relativeFit.translation(),
            "filteredResidualM",tracking.relativeFit==null?null:tracking.relativeFit.residual(),
            "recoveredDelta",tracking.recoveredDelta,"protectedReturn",tracking.protectedReturn,
            "returnMatches",tracking.returns.count(),"continued",tracking.accepted&&tracking.fusion.continued,
            "floorUse",tracking.floorUse,"floorPitchM",tracking.floor.spacing(),"floorHeightM",grid==null?null:grid.height(),
            "floorDeltaM",grid==null?null:grid.delta(),"floorShiftM",grid==null?null:grid.shift(),
            "floorPhaseErrorM",grid==null?null:grid.phaseError(),"floorRun",grid==null?null:grid.streak(),
            "floorGain",grid==null?null:grid.gain(),"floorAngleDeg",grid==null?null:Math.toDegrees(grid.angle()),
            "rapidGapM",check==null?null:check.horizontal(),"rapidRiseGapM",check==null?null:check.vertical(),
            "rapidLimitM",check==null?null:check.tolerance(),"rapidConflict",check!=null&&check.conflict(),
            "rapidReference",check!=null&&check.reference(),
            "directBase",tracking.usedDirect,"horizontalConfidence",tracking.fusion.motion.confidence(),"sceneUsed",tracking.sceneUsed,"edgeConfirmed",tracking.edgeConfirmed,
            "oldAgreement",tracking.oldAgreement,"oldChecks",tracking.oldChecks,
            "oldAngleDeg",tracking.oldAngle,"oldGain",tracking.oldGain,
            "relative",m.relative()!=null,"accepted",tracking.accepted,"cause",tracking.cause(),
            "tentative",tracking.fusion.tentative(),"delta",fit==null?null:fit.translation(),
            "scale",fit==null?null:fit.heightRatio(),"matches",fit==null?null:fit.matches(),
            "inliers",fit==null?null:fit.inliers(),"residualM",fit==null?null:fit.residual(),
            "flowDelta",flow.delta(),"flowMatches",flow.matches(),"flowInliers",flow.inliers(),
            "flowResidualM",flow.residual(),"rays",flow.rays().size());
    }

    private String guideReport(){
        if(!showGuides||guides==null)return "";
        String text=guideMode.edges&&visualEnabled?"\n"+guides.report():"";
        if(guideMode.map)text+="\nCarte · "+tracking.room.confirmed()+" repères · "+
            (tracking.room.pending()+tracking.obstacles.pending())+" à vérifier"+
            "\nVolumes · "+tracking.room.terrain.model().layout().occupied().size()+" appuis bloqués · "+
            tracking.room.terrain.immediate().size()+" immédiats"+spatial.report();
        return text;
    }

    private void report(PetController.Snapshot s,PetPose body,LitePoseSource.MotionStatus motion,
                        Vec2 raw,LivePoseFusion.Pose camera,Vec2 owner,LiteGeometry.Crop crop,
                        LiteGeometry.Optics optics,boolean aligned,long now){
        var stats=tracking.stats;
        SessionLog.event("lite.timing","p50p95Ms",stats.percentilesMs(),"solved",stats.accepted(),
            "failed",stats.misses(),"maxGapNs",stats.maxGapNs(),"hiddenS",stats.hiddenSeconds());
        String state=switch(s.state()){
            case IDLE -> "Attente";case WANDER -> "Promenade";case REST -> "Repos";case CATCH_UP -> "Rattrapage";
        };
        if(world.together.playing())state="Étoiles · "+world.together.caught()+" sur 3";
        else if(world.together.action()==fr.arpet.core.Together.Action.NAP)state="Sieste";
        else if(world.called())state="En chemin";
        else if(!world.movementEnabled())state="Fixe · touche le sol";
        else if(world.attention().focus()==fr.arpet.core.Attention.Focus.USER&&!world.blocked())state="Attentif";
        else if(world.attention().focus()==fr.arpet.core.Attention.Focus.DISCOVERY&&!world.blocked())state="Curieux";
        else if(s.proximityHidden())state="Retrait · chevauchement";
        else if(world.blocked())state="Attend · passage incertain";
        if(bearing!=null)state+=" · "+LiteGeometry.outside(view,crop,s.position(),creature.lastCentreY());
        boolean quick=lastRapid>0&&now-lastRapid<180*MS&&visualEnabled;
        String vision=!visualEnabled?"capteurs seuls":readFailures>=3?"lecture GL · réactive Vision":
            !aligned?"pose estimée":tracking.paper.recent(now)?"repère A4":tracking.rest.resting()?"téléphone immobile":quick?"suivi rapide":tracking.fusion.fresh(now)?(tracking.relative?"suivi local ":"suivi ")+tracking.fusion.inliers()+" pts":
            "repères faibles · vise un sol détaillé";
        String banner=now<noticeUntil?notice+"\n":visualEnabled&&lastRevisit>=0&&now-lastRevisit<1600*MS?
            "Vue retrouvée · correction progressive\n":rechecking?"Reprise · vérifie la position\n":"";
        if(tracking.paper.enabled()){
            var paper=tracking.paper;
            String label=!paper.locked()?("pending".equals(paper.decision)?"Feuille A4 · ne bouge plus":"Centre la feuille A4 entière au sol"):
                paper.recent(now)?String.format(Locale.FRANCE,"A4 · hauteur %.2f m",camera.height()):"A4 hors de vue · suivi local";
            if(now>=noticeUntil)banner=label+"\n";
        }
        double planar=s.position().distance(camera.horizontal());
        if(!details&&!showGuides){
            if(!banner.isEmpty()){status(banner.trim());return;}
            if(bearing!=null||world.together.playing()||world.called()){
                status(state);return;
            }
            String shortVision=!visualEnabled?"Capteurs":!aligned?"Pose estimée":tracking.rest.resting()?"Téléphone immobile":
                tracking.contact.recent(now)?"Sol reconnu":quick?"Suivi rapide":
                tracking.fusion.fresh(now)?"Suivi actif":"Vise un sol détaillé";
            String range=String.format(Locale.FRANCE,"%.2f m",Math.hypot(planar,camera.height()-PetTuning.DIAMETER*.5));
            String network=visualEnabled?assist.status(now):"Local";
            status(tracking.rest.resting()?"Téléphone immobile · compagnon à "+range:
                shortVision+"   ·   à "+range+"   ·   "+network);
            return;
        }
        String line=String.format(Locale.FRANCE,"%s · à %.2f m de l’objectif\n%s · obstacles directs %d",state,
            Math.hypot(planar,camera.height()-PetTuning.DIAMETER*.5),vision,tracking.obstacles.confirmed());
        if(showGuides&&!details){
            String overlay=guideReport().trim();
            status(banner+(overlay.isEmpty()?vision:overlay));
            return;
        }
        line+=guideReport();
        if(details){
            String fixed=world.movementEnabled()?"":String.format(Locale.FRANCE,
                "\nAncre Δ %.1f cm · cap Δ %.1f° · vue Δ %.0f cm · %.0f°",
                fixedAnchor.distance(s.position())*100,Math.toDegrees(s.heading()-fixedHeading),
                fixedCamera.distance(camera.horizontal())*100,deltaYaw());
            line+=String.format(Locale.FRANCE,"\nSol %.2f m · mémoire %d · retours %d",planar,tracking.memorySize,revisits);
            if(lastLift>0&&now-lastLift<450*MS&&visualEnabled)line+=" · hauteur inertielle";
            long age=tracking.fusion.ageMillis(now);
            String ageText=age>=0?"pose "+age+" ms":supportedFrame?"position tenue":"pose en attente";
            line+=String.format(Locale.FRANCE,
                "\nSession %d · flux %d · réf. %d · %s\n%s · %d pas (%d ignorés)\nBrut %.2f · corrigé %.2f · marche %.2f · h %.2f m"+
                "\nCap %.0f° · bond %.1f cm · pas pet max %.1f cm%s"+
                "\n%s · %s · %s · %s\n%s",
                sessionNumber,stream,tracking.referenceId,event,motion.source(),motion.steps(),motion.ignoredSteps(),
                raw.length(),camera.horizontal().length(),owner.length(),camera.height(),Math.toDegrees(s.heading()),
                body.elevation()*100,maxPetStep*100,fixed,optics.calibrated()?"focale active":"champ estimé",
                optics.realtime()?"horloge commune":"horloge estimée",ageText,
                tracking.cause(),tracking.stats.report());
        }
        if(details&&visualEnabled){
            line+="\nSuivi rapide · "+directSolved+" paires · "+directSkipped+" ignorées";
            if(tracking.contact.target()!=null)
                line+=tracking.contact.recent(now)?" · sol reconnu":
                    tracking.contact.referenceTime()>0?" · sol mémorisé":" · sol à préciser";
            if(tracking.floor.spacing()>0)line+=String.format(Locale.FRANCE,
                "\nJoints · %.1f cm · cap %+.1f°",tracking.floor.spacing()*100,Math.toDegrees(tracking.floor.yaw()));
            if(!assist.report(now).isEmpty())line+="\n"+assist.report(now);
        }
        status(banner+line);
    }
}
