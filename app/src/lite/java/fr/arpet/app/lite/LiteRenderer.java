package fr.arpet.app.lite;

import android.graphics.SurfaceTexture;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import fr.arpet.app.render.FurQuality;
import fr.arpet.app.render.LiteCameraTexture;
import fr.arpet.app.render.MatchedPreview;
import fr.arpet.app.render.PetRenderer;
import fr.arpet.app.render.VisualFrameReader;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Random;
import java.util.function.Consumer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** One session world for fixed and free mode; a displayed visual frame and its
 * camera pose are inseparable. Invalid tracking suspends the world. */
final class LiteRenderer implements GLSurfaceView.Renderer {
    private final LitePoseSource poseSource;
    private final Consumer<SurfaceTexture> surfaceReady;
    private final Consumer<String> message;
    private final LiteWorld world=new LiteWorld(new Random());
    private final float[] view=new float[16],projection=new float[16],identity=new float[16],groundView=new float[16];
    private final VisualOdometry visual=new VisualOdometry();
    private final AnchoredPose anchored=new AnchoredPose();
    private final ObstacleMemory obstacles=new ObstacleMemory();
    private final VisualWorker visualWorker=new VisualWorker();
    private LiteCameraTexture preview;
    private MatchedPreview matchedPreview;
    private PetRenderer creature;
    private VisualFrameReader reader;
    private GroundFlow.Frame registeredFrame,pinFrame;
    private AnchoredPose.Pose registeredPose,pinPose;
    private record Displayed(float[] view,LiteGeometry.Crop crop,Vec2 owner,double height,GroundFlow.Frame frame,AnchoredPose.Pose pose){}
    private Displayed displayed;
    private FixedPlacement.Target pendingPlacement;
    private long lastCameraTimestamp,lastVisualTime;
    private boolean visualEnabled=true;
    private String visualUnavailable;
    private volatile LiteGeometry.Optics optics;
    private volatile boolean active;
    private volatile int displayDegrees;
    private volatile String cameraError;
    private int width,height;
    private long lastFrame,lastReport,noticeUntil;
    private String previousMessage="",notice="";
    private double heightMetres=1.25;
    private Vec2 fixedAnchor,fixedCamera;
    private int sessionNumber;
    LiteRenderer(LitePoseSource poseSource,Consumer<SurfaceTexture> surfaceReady,Consumer<String> message){
        this.poseSource=poseSource;this.surfaceReady=surfaceReady;this.message=message;
    }
    void optics(LiteGeometry.Optics optics){this.optics=optics;if(optics!=null)cameraError=null;}
    void cameraError(String error){cameraError=error;}
    void active(boolean value){active=value;if(value)visualWorker.start();else visualWorker.stop();}
    void displayDegrees(int degrees){displayDegrees=degrees;}
    private void clearDisplayed(){
        displayed=null;registeredFrame=pinFrame=null;registeredPose=pinPose=null;
        if(matchedPreview!=null)matchedPreview.clear();
    }
    private void resetTracking(){
        anchored.reset();visual.reset();visualWorker.clear();obstacles.clear();clearDisplayed();
        lastFrame=lastCameraTimestamp=lastVisualTime=lastReport=0;
    }
    void resetSession(){
        world.reset();fixedAnchor=fixedCamera=null;sessionNumber++;
        pendingPlacement=world.movementEnabled()?null:FixedPlacement.CENTRE;
        resetTracking();previousMessage="";noticeUntil=0;
        if(preview!=null)preview.resetFrames();
    }
    void recenter(){resetSession();}
    void enableVisual(boolean value){
        if(visualEnabled==value)return;
        visualEnabled=value;
        // An explicit switch of tracking backend is a new estimated world.
        // Do not silently transplant an old anchor into an unrelated pose frame.
        resetSession();
    }
    void enableMovement(boolean value){
        world.setMovementEnabled(value);
        fixedAnchor=value?null:world.snapshot().position();fixedCamera=null;
        pendingPlacement=!value&&!world.placed()?FixedPlacement.CENTRE:null;
        lastReport=0;previousMessage="";
    }
    void cameraHeight(double metres){
        heightMetres=Math.max(.65,Math.min(1.85,metres));
        // Explicit scale calibration changes the metric world. Reacquire by user action.
        resetSession();
        notifyUser("Hauteur calibrée · vise le sol",1500);
    }
    private void notifyUser(String text,long durationMs){
        notice=text;noticeUntil=SystemClock.elapsedRealtimeNanos()+durationMs*1_000_000L;
        previousMessage="";lastReport=0;status(text);
    }
    void touch(double x,double y){
        if(world.movementEnabled())return;
        FixedPlacement.Target target;
        try{target=new FixedPlacement.Target(x,y);}catch(IllegalArgumentException e){return;}
        long now=SystemClock.elapsedRealtimeNanos();
        Displayed d=displayed;
        if(d==null||(visualEnabled&&!anchored.locked(now))){
            // An intentional tap while lost may establish a new world reference.
            // Unlike auto tracking loss, this is a user-authorized replacement.
            resetSession();pendingPlacement=target;
            notifyUser("Nouvel ancrage demandé · garde le téléphone stable",1800);
            return;
        }
        if(FixedPlacement.place(world,target,d.view(),d.crop(),d.owner(),d.height(),obstacles)){
            fixedAnchor=world.snapshot().position();fixedCamera=d.owner();pendingPlacement=null;
            if(visualEnabled&&d.frame()!=null){pinFrame=d.frame();pinPose=d.pose();}
            notifyUser(visualEnabled?"Emplacement fixé":"Emplacement estimé (Vision désactivée)",1400);
        }else notifyUser("Point non accessible · touche une zone dégagée du sol",2000);
    }
    private void status(String text){if(!text.equals(previousMessage)){previousMessage=text;message.accept(text);}}
    private void suspendTracking(String text){
        world.suspend();displayed=null;lastFrame=0;
        anchored.invalidate();visual.lose();visualWorker.breakPair();
        status(text);
    }
    private String direction(Vec2 p){
        double x=view[0]*p.x()+view[8]*p.z()+view[12];
        double z=view[2]*p.x()+view[10]*p.z()+view[14];
        if(z>=0)return "derrière toi";
        return x<0?"hors champ à gauche":"hors champ à droite";
    }
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        GLES20.glClearColor(0,0,0,1);Matrix.setIdentityM(identity,0);
        try{
            preview=new LiteCameraTexture();creature=new PetRenderer(FurQuality.LOW);
            reader=null;matchedPreview=null;visualUnavailable=null;
            try{reader=new VisualFrameReader();matchedPreview=new MatchedPreview();}
            catch(RuntimeException e){visualUnavailable="capture indisponible";}
            preview.resetFrames();anchored.invalidate();visualWorker.breakPair();clearDisplayed();
            lastFrame=lastCameraTimestamp=lastVisualTime=0;
            surfaceReady.accept(preview.surfaceTexture());
        }catch(RuntimeException e){status("Rendu OpenGL indisponible : "+e.getClass().getSimpleName());}
    }
    @Override public void onSurfaceChanged(GL10 unused,int width,int height){
        this.width=width;this.height=height;GLES20.glViewport(0,0,width,height);
    }
    @Override public void onDrawFrame(GL10 unused){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(!active||preview==null||creature==null||width==0||height==0)return;
        LiteGeometry.Optics current=optics;
        if(current==null){suspendTracking(cameraError==null?"Ouverture de la caméra…":cameraError);return;}
        long now=SystemClock.elapsedRealtimeNanos();
        try{
            LiteGeometry.Crop crop=LiteGeometry.crop(current,width,height,displayDegrees);
            if(!preview.draw(crop,now)){suspendTracking("En attente d'une image caméra…");return;}
            LitePoseSource.Estimate estimate=poseSource.sample(now);
            if(estimate==null){suspendTracking("Orientation indisponible");return;}
            long frameStamp=preview.timestamp();
            long captureTime=frameStamp>0&&frameStamp<=now&&now-frameStamp<350_000_000L?frameStamp:now;
            LitePoseSource.Estimate framePose=poseSource.sampleAt(captureTime,now);
            if(framePose==null)framePose=estimate;
            VisualWorker.Measurement measurement=visualWorker.poll();
            if(measurement!=null&&visualEnabled&&matchedPreview!=null&&now-measurement.next().time()<650_000_000L){
                GroundFlow.Result result=measurement.result();
                // Only the registered frame supplies the authoritative visual-world pose.
                // The old visual correction remains a fallback before the initial reference.
                if(measurement.old()!=null&&!anchored.seeded()){
                    boolean quiet=poseSource.motionUnconfirmedAt(measurement.old().time())&&poseSource.motionUnconfirmedAt(measurement.next().time());
                    visual.accept(measurement.old(),measurement.next(),result,quiet);
                }
                AnchorTrack.Observation anchor=measurement.anchor();
                boolean accepted=anchored.accept(anchor,measurement.next(),
                    visual.frameOwner(measurement.next().steps()),heightMetres,now);
                if(accepted&&matchedPreview.accept(measurement.next().time())){
                    registeredFrame=measurement.next();registeredPose=anchored.observationPose();
                    // A fixed/manual reference is retained; new references are linked
                    // only from a successfully solved pose, not from a guessed fallback.
                    if(anchor!=null&&anchor.renew()&&pinFrame==null){
                        long id=visualWorker.renewAnchor(registeredFrame);
                        anchored.addReference(id,registeredPose);
                        anchored.retainReferences(visualWorker.referenceIds());
                    }
                    // Old planar flow is unreliable when the phone changes height.
                    // Avoid inventing raised obstacles from vertical parallax.
                    if(result.reliable()&&measurement.old()!=null&&anchor!=null&&anchor.fit()!=null
                        &&Math.abs(anchor.fit().heightRatio()-1)<.045)
                        obstacles.observe(registeredPose.horizontal(),result.obstacles(),registeredFrame.time());
                }
            }
            if(pinFrame!=null&&visualWorker.canCapture()){
                long id=visualWorker.pinAnchor(pinFrame);
                if(id>=0){anchored.addReference(id,pinPose);anchored.retainReferences(visualWorker.referenceIds());}
                pinFrame=null;pinPose=null;
            }
            if(visualEnabled&&reader!=null&&matchedPreview!=null&&visualWorker.canCapture()&&frameStamp!=lastCameraTimestamp&&
               (lastVisualTime==0||now-lastVisualTime>=100_000_000L)){
                try{
                    LiteGeometry.view(framePose.deviceToEnu(),displayDegrees,new Vec2(0,0),heightMetres,groundView);
                    byte[] grey=reader.capture(preview,crop);
                    matchedPreview.capture(preview,crop,captureTime);
                    visualWorker.offer(new GroundFlow.Frame(VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT,grey,
                        groundView.clone(),crop,heightMetres,captureTime,framePose.owner()));
                    lastCameraTimestamp=frameStamp;lastVisualTime=now;
                }catch(RuntimeException e){
                    visualUnavailable="capture indisponible";reader=null;anchored.invalidate();
                }
            }
            obstacles.expire(now);
            Vec2 owner;double cameraHeight;LiteGeometry.Crop renderCrop;
            GroundFlow.Frame renderFrame=null;AnchoredPose.Pose renderPose=null;
            if(visualEnabled){
                if(registeredFrame==null||registeredPose==null||!anchored.locked(now)||
                    matchedPreview==null||!matchedPreview.draw(registeredFrame.time())){
                    // Live preview stays available. No fake motion/teleport while unregistered.
                    world.suspend();displayed=null;lastFrame=0;
                    String hint=visualUnavailable!=null?"Vision : "+visualUnavailable+" · désactive Vision pour le mode estimé":
                        (anchored.seeded()?"Repère perdu · retrouve le décor ou touche Replacer":"Vise un sol texturé · acquisition du repère");
                    status(hint);return;
                }
                renderFrame=registeredFrame;renderPose=registeredPose;
                owner=renderPose.horizontal();cameraHeight=renderPose.height();renderCrop=renderFrame.crop();
                LiteGeometry.viewFromBasis(renderFrame.view(),owner,cameraHeight,view);
            }else{
                owner=framePose.owner();cameraHeight=heightMetres;renderCrop=crop;
                LiteGeometry.view(framePose.deviceToEnu(),displayDegrees,owner,cameraHeight,view);
            }
            LiteGeometry.projection(renderCrop,projection,.04f,30f);
            displayed=new Displayed(view.clone(),renderCrop,owner,cameraHeight,renderFrame,renderPose);
            Vec2 hit=LiteGeometry.groundHit(view,owner,cameraHeight);
            if(!world.movementEnabled()&&pendingPlacement!=null){
                if(FixedPlacement.place(world,pendingPlacement,view,renderCrop,owner,cameraHeight,obstacles)){
                    fixedAnchor=world.snapshot().position();fixedCamera=owner;pendingPlacement=null;
                    if(renderFrame!=null){pinFrame=renderFrame;pinPose=renderPose;}
                }else{status("Vise ou touche une zone dégagée du sol");return;}
            }
            double dt=lastFrame==0?0:Math.min(.1,(now-lastFrame)/1e9);lastFrame=now;
            PetController.Snapshot snapshot=world.step(dt,owner,hit,true,obstacles);
            if(snapshot.position()==null){status("Vise le sol à environ 1 à 1,6 m");return;}
            if(!world.movementEnabled()){
                if(fixedAnchor==null)fixedAnchor=snapshot.position();
                if(fixedCamera==null)fixedCamera=owner;
            }
            PetPose pose=PetPose.from(snapshot);
            if(snapshot.visible())creature.draw(view,projection,identity,snapshot,pose,owner,1.0f);
            if(lastReport==0||now-lastReport>=300_000_000L){
                lastReport=now;
                LitePoseSource.MotionStatus motion=poseSource.motionStatus();
                String state=switch(snapshot.state()){
                    case IDLE -> "Attente";case WANDER -> "Promenade";case REST -> "Repos";case CATCH_UP -> "Rattrapage";
                };
                if(!world.movementEnabled())state="Fixe · touche pour placer";
                else if(world.blocked())state="Attend · passage incertain";
                boolean onScreen=LiteGeometry.inView(view,renderCrop,snapshot.position(),PetTuning.DIAMETER/2*pose.verticalScale()+pose.elevation());
                double d=snapshot.position().distance(owner);
                String detail=onScreen?state:state+" · "+direction(snapshot.position());
                if(d>PetTuning.RADIUS&&world.movementEnabled())detail+=" · retour vers 2 m";
                String vision=visualEnabled?"repère monde "+anchored.inliers()+" points":"désactivée (position estimée)";
                String debug=world.movementEnabled()?"":String.format(java.util.Locale.FRANCE,
                    "\nAncre : %.0f cm · téléphone : %.0f cm · h %.2f m",
                    fixedAnchor.distance(snapshot.position())*100,fixedCamera.distance(owner)*100,cameraHeight);
                String banner=now<noticeUntil?notice+"\n":"";
                status(banner+String.format(java.util.Locale.FRANCE,
                    "%s · %.1f m\n%s : %d pas · %d ignorés\nVision : %s · obstacles : %d%s",
                    detail,d,motion.source(),motion.steps(),motion.ignoredSteps(),vision,obstacles.confirmed(),debug));
            }
        }catch(RuntimeException e){suspendTracking("Aperçu interrompu · touche Replacer");}
    }
}
