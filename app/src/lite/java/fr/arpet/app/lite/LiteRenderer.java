package fr.arpet.app.lite;

import android.graphics.SurfaceTexture;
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
import java.util.Random;
import java.util.function.Consumer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Combines the independent camera and orientation backends with the shared 3D renderer. */
final class LiteRenderer implements GLSurfaceView.Renderer {
    private final LitePoseSource poseSource;
    private final Consumer<SurfaceTexture> surfaceReady;
    private final Consumer<String> message;
    private final LiteWorld world=new LiteWorld(new Random());
    private final float[] view=new float[16],projection=new float[16],identity=new float[16];
    private LiteCameraTexture preview;
    private PetRenderer creature;
    private VisualFrameReader reader;
    private final VisualOdometry visual=new VisualOdometry();
    private final AnchoredPose anchored=new AnchoredPose();
    private final ObstacleMemory obstacles=new ObstacleMemory();
    private final VisualWorker visualWorker=new VisualWorker();
    private final float[] groundView=new float[16];
    private long lastCameraTimestamp,lastVisualTime,lastVisualResult;
    private boolean visualEnabled=true;
    private String visualUnavailable;
    private volatile LiteGeometry.Optics optics;
    private volatile boolean active;
    private volatile int displayDegrees;
    private volatile String cameraError;
    private int width,height;
    private long lastFrame,lastReport;
    private String previousMessage="";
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
    void resetSession(){anchored.reset();world.reset();fixedAnchor=fixedCamera=null;sessionNumber++;obstacles.clear();lastFrame=0;lastReport=0;previousMessage="";visual.reset();visualWorker.clear();lastCameraTimestamp=lastVisualTime=lastVisualResult=0;if(preview!=null)preview.resetFrames();}
    void recenter(){anchored.reset();world.reset();fixedAnchor=fixedCamera=null;obstacles.clear();lastFrame=0;previousMessage="";visual.lose();visualWorker.clear();lastCameraTimestamp=lastVisualTime=lastVisualResult=0;}
    void enableVisual(boolean value){if(!value)anchored.lose();visualEnabled=value;obstacles.clear();visual.lose();visualWorker.clear();lastCameraTimestamp=lastVisualTime=lastVisualResult=0;}
    void enableMovement(boolean value){world.setMovementEnabled(value);fixedAnchor=value?null:world.snapshot().position();fixedCamera=null;lastReport=0;previousMessage="";}
    void cameraHeight(double metres){
        heightMetres=Math.max(.65,Math.min(1.85,metres));
        // A calibration change must not reposition a locked companion.
        if(world.movementEnabled())recenter();
        else{anchored.recalibrate(heightMetres);obstacles.clear();visual.lose();visualWorker.clear();lastCameraTimestamp=lastVisualTime=lastVisualResult=0;}
    }
    private void status(String text){if(!text.equals(previousMessage)){previousMessage=text;message.accept(text);}}
    /** Direction hint for a pet outside the current camera field, not a relocation. */
    private String direction(Vec2 p){
        double x=view[0]*p.x()+view[8]*p.z()+view[12];
        double z=view[2]*p.x()+view[10]*p.z()+view[14];
        if(z>=0)return "derrière toi";
        return x<0?"hors champ à gauche":"hors champ à droite";
    }
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        GLES20.glClearColor(0,0,0,1);Matrix.setIdentityM(identity,0);
        try{
            preview=new LiteCameraTexture();
            creature=new PetRenderer(FurQuality.LOW);
            reader=null;visualUnavailable=null;
            try{reader=new VisualFrameReader();}catch(RuntimeException e){visualUnavailable="capture indisponible";}
            // A GL context recreation does not itself restart the sensor/world session.
            // onResume explicitly resets the session when the pose source restarts.
            preview.resetFrames();visual.lose();anchored.lose();visualWorker.clear();obstacles.clear();
            lastFrame=lastCameraTimestamp=lastVisualTime=lastVisualResult=0;
            surfaceReady.accept(preview.surfaceTexture());
        }catch(RuntimeException e){status("Rendu OpenGL indisponible : "+e.getClass().getSimpleName());}
    }
    @Override public void onSurfaceChanged(GL10 unused,int width,int height){this.width=width;this.height=height;GLES20.glViewport(0,0,width,height);}
    @Override public void onDrawFrame(GL10 unused){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(!active||preview==null||creature==null||width==0||height==0)return;
        LiteGeometry.Optics current=optics;
        if(current==null){world.suspend();visual.lose();anchored.lose();visualWorker.clear();lastFrame=0;status(cameraError==null?"Ouverture de la caméra…":cameraError);return;}
        long now=SystemClock.elapsedRealtimeNanos();
        int rotation=displayDegrees;
        try{
            LiteGeometry.Crop crop=LiteGeometry.crop(current,width,height,rotation);
            if(!preview.draw(crop,now)){world.suspend();visual.lose();anchored.lose();visualWorker.clear();lastFrame=0;status("En attente d'une image caméra…");return;}
            LitePoseSource.Estimate estimate=poseSource.sample(now);
            if(estimate==null){world.suspend();visual.lose();anchored.lose();visualWorker.clear();lastFrame=0;status("Orientation indisponible : attends les capteurs.");return;}
            // The camera-only texture is sampled before any virtual geometry is rendered.
            long frameStamp=preview.timestamp();
            long captureTime=frameStamp>0 && frameStamp<=now && now-frameStamp<350_000_000L?frameStamp:now;
            LitePoseSource.Estimate framePose=poseSource.sampleAt(captureTime,now);
            if(framePose==null)framePose=estimate;
            VisualWorker.Measurement measurement=visualWorker.poll();
            if(measurement!=null&&visualEnabled&&now-measurement.next().time()<650_000_000L){
                GroundFlow.Result result=measurement.result();
                if(measurement.old()!=null){
                    boolean unconfirmed=poseSource.motionUnconfirmedAt(measurement.old().time())&&
                        poseSource.motionUnconfirmedAt(measurement.next().time());
                    visual.accept(measurement.old(),measurement.next(),result,unconfirmed);lastVisualResult=now;
                }
                AnchorTrack.Observation anchor=measurement.anchor();
                boolean accepted=anchored.accept(anchor,measurement.next(),
                    visual.frameOwner(measurement.next().steps()),heightMetres,now);
                if(accepted&&anchor!=null&&anchor.renew())anchored.transferReference(visualWorker.renewAnchor(measurement.next()));
                if(result.reliable()&&!visual.stillGuard()){
                    Vec2 observed=anchored.locked(now)?anchored.observationWorld(visual.frameOwner(measurement.next().steps())):
                        visual.frameOwner(measurement.next().steps());
                    obstacles.observe(observed,result.obstacles(),measurement.next().time());
                }
            }
            if(lastVisualResult!=0&&now-lastVisualResult>750_000_000L)visual.lose();
            if(visualEnabled&&reader!=null&&visualWorker.canCapture()&&frameStamp!=lastCameraTimestamp&&
               (lastVisualTime==0||now-lastVisualTime>=100_000_000L)){
                try{
                    LiteGeometry.view(framePose.deviceToEnu(),rotation,new Vec2(0,0),heightMetres,groundView);
                    byte[] grey=reader.capture(preview,crop);
                    visualWorker.offer(new GroundFlow.Frame(VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT,grey,
                        groundView.clone(),crop,heightMetres,captureTime,framePose.owner()));
                    lastCameraTimestamp=frameStamp;lastVisualTime=now;
                }catch(RuntimeException e){
                    visual.lose();anchored.lose();visualWorker.clear();reader=null;visualUnavailable="capture indisponible";
                }
            }
            obstacles.expire(now);
            visual.owner(estimate.owner(),now);
            AnchoredPose.Pose corrected=anchored.pose(framePose.owner(),
                visual.frameOwner(framePose.owner()),heightMetres,now);
            Vec2 cameraOwner=corrected.horizontal();
            // Local registration tracks the camera, including hand motions without steps.
            // Use the same corrected world frame for the pet controller and rendering.
            Vec2 owner=cameraOwner;
            double cameraHeight=corrected.height();
            LiteGeometry.view(framePose.deviceToEnu(),rotation,cameraOwner,cameraHeight,view);
            LiteGeometry.projection(crop,projection,.04f,30f);
            Vec2 hit=LiteGeometry.groundHit(view,cameraOwner,cameraHeight);
            double dt=lastFrame==0?0:Math.min(.1,(now-lastFrame)/1e9);lastFrame=now;
            PetController.Snapshot snapshot=world.step(dt,owner,hit,true,obstacles);
            if(snapshot.position()==null){status("Vise une zone dégagée du sol à environ 1 à 1,6 m.");return;}
            if(!world.movementEnabled()){
                if(fixedAnchor==null)fixedAnchor=snapshot.position();
                if(fixedCamera==null)fixedCamera=cameraOwner;
            }
            PetPose pose=PetPose.from(snapshot);
            if(snapshot.visible())creature.draw(view,projection,identity,snapshot,pose,owner,1.0f);
            if(lastReport==0||now-lastReport>=300_000_000L){
                lastReport=now;
                LitePoseSource.MotionStatus motion=poseSource.motionStatus();
                String state=switch(snapshot.state()){
                    case IDLE -> "Attente";case WANDER -> "Promenade";case REST -> "Repos";case CATCH_UP -> "Rattrapage";
                };
                if(!world.movementEnabled())state="Fixe (test)";
                else if(world.blocked())state="Attend · passage incertain ou bloqué";
                boolean onScreen=LiteGeometry.inView(view,crop,snapshot.position(),PetTuning.DIAMETER/2*pose.verticalScale()+pose.elevation());
                double d=snapshot.position().distance(owner);
                String detail=!snapshot.visible()?state+" · retrait de ta zone personnelle":(onScreen?state:state+" · "+direction(snapshot.position()));
                if(d>PetTuning.RADIUS&&world.movementEnabled())detail+=" · retour vers 2 m";
                String vision=!visualEnabled?"désactivée":(visualUnavailable!=null?visualUnavailable:(anchored.locked(now)?"ancrage local "+anchored.inliers()+" repères":(visual.stillGuard()?"stabilisation au repos":(visual.reliable()?visual.inliers()+" repères":"repli capteurs (repères insuffisants)"))));
                String debug=world.movementEnabled()?"":String.format(java.util.Locale.FRANCE,
                    "\nAncre fixe : %.0f cm · téléphone : %.0f cm · h %.2f m · session %d",
                    fixedAnchor.distance(snapshot.position())*100,fixedCamera.distance(cameraOwner)*100,cameraHeight,sessionNumber);
                status(String.format(java.util.Locale.FRANCE,
                    "%s · %.1f m (estimés)\n%s : %d pas · %d ignorés · %.1f m\nVision : %s · obstacles probables : %d%s",
                    detail,d,motion.source(),motion.steps(),motion.ignoredSteps(),motion.distanceMetres(),vision,obstacles.confirmed(),debug));
            }
        }catch(RuntimeException e){
            world.suspend();visual.lose();anchored.lose();visualWorker.clear();lastFrame=0;
            status("Aperçu interrompu · touche Replacer");
        }
    }
}
