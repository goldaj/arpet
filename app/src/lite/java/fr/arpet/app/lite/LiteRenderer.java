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

/** One local world for both modes. Live camera plus optional visual corrections. */
final class LiteRenderer implements GLSurfaceView.Renderer {
    private final LitePoseSource poseSource;
    private final Consumer<SurfaceTexture> surfaceReady;
    private final Consumer<String> message;
    private final LiteWorld world=new LiteWorld(new Random());
    private final float[] view=new float[16],projection=new float[16],identity=new float[16],groundView=new float[16];
    private final LivePoseFusion fusion=new LivePoseFusion();
    private final AnchoredPose anchored=new AnchoredPose();
    private final ObstacleMemory obstacles=new ObstacleMemory();
    private final VisualWorker visualWorker=new VisualWorker();
    private LiteCameraTexture preview;
    private PetRenderer creature;
    private VisualFrameReader reader;
    private record Displayed(float[] view,LiteGeometry.Crop crop,Vec2 owner,double height){}
    private LivePoseFusion.Pose capturePose;
    private long capturedAt=-1;
    private boolean requestLocalReference;
    private volatile long lastCameraImage=-1;
    private LitePoseSource.Estimate lastOrientation;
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
    long lastCameraImage(){return lastCameraImage;}
    /** Only an actual camera restart resets the camera clock. World and pet stay intact. */
    void cameraStreamRestarted(){
        lastCameraImage=-1;lastCameraTimestamp=0;lastVisualTime=0;capturePose=null;capturedAt=-1;
        if(preview!=null)preview.resetFrames();
        visualWorker.breakPair();fusion.loseVision();
    }
    private void resetTracking(){
        anchored.reset();fusion.reset(heightMetres);visualWorker.clear();obstacles.clear();displayed=null;
        capturePose=null;capturedAt=-1;requestLocalReference=false;lastOrientation=null;
        lastFrame=lastCameraTimestamp=lastVisualTime=lastReport=0;
    }
    void resetSession(){
        world.reset();fixedAnchor=fixedCamera=null;sessionNumber++;
        pendingPlacement=world.movementEnabled()?null:FixedPlacement.CENTRE;
        resetTracking();previousMessage="";noticeUntil=0;
        // Never clear pending camera frames in response to a placement.
    }
    void recenter(){
        if(!world.movementEnabled()){
            touch(.5,.5);
        }else{
            world.reset();fixedAnchor=fixedCamera=null;lastFrame=0;
        }
    }
    void enableVisual(boolean value){
        if(visualEnabled==value)return;
        visualEnabled=value;
        fusion.loseVision();visualWorker.breakPair();lastVisualTime=0;capturePose=null;capturedAt=-1;
        if(value){requestLocalReference=!anchored.seeded();}
        else{obstacles.clear();requestLocalReference=false;}
        lastReport=0;
    }
    void enableMovement(boolean value){
        world.setMovementEnabled(value);
        fixedAnchor=value?null:world.snapshot().position();fixedCamera=null;
        pendingPlacement=!value&&!world.placed()?FixedPlacement.CENTRE:null;
        lastReport=0;previousMessage="";
    }
    void cameraHeight(double metres){
        heightMetres=Math.max(.65,Math.min(1.85,metres));
        fusion.calibrate(heightMetres);
        anchored.reset();visualWorker.clear();obstacles.clear();capturePose=null;capturedAt=-1;
        lastVisualTime=0;requestLocalReference=false;lastReport=0;
        notifyUser("Hauteur calibrée · position du compagnon conservée",1500);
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
        if(d==null){
            pendingPlacement=target;
            notifyUser("Placement demandé · attends l'image caméra",1200);
            return;
        }
        if(FixedPlacement.place(world,target,d.view(),d.crop(),d.owner(),d.height(),obstacles)){
            fixedAnchor=world.snapshot().position();fixedCamera=d.owner();pendingPlacement=null;
            if(visualEnabled&&!fusion.fresh(now))requestLocalReference=true;
            notifyUser(visualEnabled&&fusion.fresh(now)?"Emplacement fixé":"Emplacement estimé · capteurs",1200);
        }else notifyUser("Point non accessible · touche une zone dégagée du sol",2000);
    }
    private void status(String text){if(!text.equals(previousMessage)){previousMessage=text;message.accept(text);}}
    private void suspendTracking(String text){
        world.suspend();displayed=null;lastFrame=0;
        fusion.loseVision();visualWorker.breakPair();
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
            reader=null;visualUnavailable=null;
            try{reader=new VisualFrameReader();}
            catch(RuntimeException e){visualUnavailable="capture indisponible";}
            lastCameraImage=-1;fusion.loseVision();visualWorker.breakPair();displayed=null;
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
            boolean freshCamera=preview.draw(crop,now);
            long frameStamp=preview.timestamp();
            lastCameraImage=preview.lastImageNanos();
            if(!freshCamera){suspendTracking("Caméra en attente · relance automatique si nécessaire");return;}
            LitePoseSource.Estimate estimate=poseSource.sample(now);
            if(estimate!=null)lastOrientation=estimate;
            else estimate=lastOrientation;
            if(estimate==null){status("Orientation indisponible · caméra active");return;}
            long captureTime=frameStamp>0&&frameStamp<=now&&now-frameStamp<350_000_000L?frameStamp:now;
            LitePoseSource.Estimate framePose=poseSource.sampleAt(captureTime,now);
            if(framePose==null)framePose=estimate;
            // Direct live camera is always drawn above, independently of vision.
            VisualWorker.Measurement measurement=visualWorker.poll();
            if(measurement!=null&&visualEnabled&&capturePose!=null&&capturedAt==measurement.next().time()){
                var result=measurement.result();var anchor=measurement.anchor();
                long sampleTime=measurement.next().time();
                var raw=measurement.next().steps();
                boolean timely=now>=sampleTime&&now-sampleTime<=1_500_000_000L;
                boolean accepted=false;
                if(anchor!=null&&(anchor.seed()||timely)){
                    accepted=anchored.accept(anchor,measurement.next(),capturePose.horizontal(),capturePose.height(),now);
                    if(accepted&&!anchor.seed()){
                        var solved=anchored.observationPose();
                        fusion.observe(solved,raw,sampleTime,now,anchor.fit().inliers());
                        if(anchor.renew()){
                            long id=visualWorker.renewAnchor(measurement.next());
                            anchored.addReference(id,solved);anchored.retainReferences(visualWorker.referenceIds());
                        }
                        if(result.reliable()&&Math.abs(anchor.fit().heightRatio()-1)<.045)
                            obstacles.observe(solved.horizontal(),result.obstacles(),sampleTime);
                    }
                }
                // A manual placement can request a new local reference in the current
                // estimated world, even if the previous texture cannot be recognized.
                // This never resets the companion or moves the world origin.
                if(requestLocalReference&&timely){
                    long id=visualWorker.renewAnchor(measurement.next());
                    if(id>=0){
                        var seed=accepted?anchored.observationPose():
                            new AnchoredPose.Pose(capturePose.horizontal(),capturePose.height());
                        anchored.addReference(id,seed);anchored.retainReferences(visualWorker.referenceIds());
                        requestLocalReference=false;
                    }
                }
            }
            LivePoseFusion.Pose corrected=fusion.update(framePose.owner(),now);
            if(visualEnabled&&reader!=null&&visualWorker.canCapture()&&frameStamp!=lastCameraTimestamp&&
               (lastVisualTime==0||now-lastVisualTime>=140_000_000L)){
                try{
                    LiteGeometry.view(framePose.deviceToEnu(),displayDegrees,new Vec2(0,0),heightMetres,groundView);
                    byte[] grey=reader.capture(preview,crop);
                    capturePose=corrected;capturedAt=captureTime;
                    visualWorker.offer(new GroundFlow.Frame(VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT,grey,
                        groundView.clone(),crop,heightMetres,captureTime,framePose.owner()));
                    lastCameraTimestamp=frameStamp;lastVisualTime=now;
                }catch(RuntimeException e){
                    visualUnavailable="analyse indisponible";reader=null;fusion.loseVision();
                    android.util.Log.w("ArPetLite","Visual analysis disabled",e);
                }
            }
            obstacles.expire(now);
            Vec2 owner=corrected.horizontal();double cameraHeight=corrected.height();
            LiteGeometry.Crop renderCrop=crop;
            LiteGeometry.view(framePose.deviceToEnu(),displayDegrees,owner,cameraHeight,view);
            LiteGeometry.projection(renderCrop,projection,.04f,30f);
            displayed=new Displayed(view.clone(),renderCrop,owner,cameraHeight);
            Vec2 hit=LiteGeometry.groundHit(view,owner,cameraHeight);
            if(!world.movementEnabled()&&pendingPlacement!=null){
                if(FixedPlacement.place(world,pendingPlacement,view,renderCrop,owner,cameraHeight,obstacles)){
                    fixedAnchor=world.snapshot().position();fixedCamera=owner;pendingPlacement=null;
                    if(visualEnabled&&!fusion.fresh(now))requestLocalReference=true;
                }else if(!world.placed()){status("Vise ou touche une zone dégagée du sol");return;}
                else{pendingPlacement=null;notifyUser("Point non accessible · position conservée",1500);}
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
                String vision=!visualEnabled?"désactivée · capteurs":(fusion.fresh(now)?"correction "+fusion.inliers()+" points":(visualUnavailable!=null?visualUnavailable+" · capteurs":"repères faibles · capteurs"));
                String debug=world.movementEnabled()?"":String.format(java.util.Locale.FRANCE,
                    "\nAncre : %.0f cm · téléphone : %.0f cm · h %.2f m",
                    fixedAnchor.distance(snapshot.position())*100,fixedCamera.distance(owner)*100,cameraHeight);
                String banner=now<noticeUntil?notice+"\n":"";
                status(banner+String.format(java.util.Locale.FRANCE,
                    "%s · %.1f m\n%s : %d pas · %d ignorés\nVision : %s · obstacles : %d%s",
                    detail,d,motion.source(),motion.steps(),motion.ignoredSteps(),vision,obstacles.confirmed(),debug));
            }
        }catch(RuntimeException e){android.util.Log.w("ArPetLite","Render frame failed",e);suspendTracking("Aperçu interrompu · touche le statut pour relancer");}
    }
}
