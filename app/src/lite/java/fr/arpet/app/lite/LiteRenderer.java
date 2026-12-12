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
    private final Consumer<SurfaceTexture> surfaceReady;
    private final Consumer<String> message;
    private final LiteWorld world=new LiteWorld(new Random());
    private final TrackingLoop tracking=new TrackingLoop();
    private final float[] view=new float[16],projection=new float[16],identity=new float[16],groundView=new float[16];
    private volatile LiteCameraTexture preview;
    private PetRenderer creature;
    private VisualFrameReader reader;
    private volatile PlacementView displayed;
    private volatile long lastCameraImage=-1,lastRender=-1;
    private long firstImage;
    private Vec2 lastOwner;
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

    LiteRenderer(LitePoseSource poseSource,Consumer<SurfaceTexture> surfaceReady,Consumer<String> message){
        this.poseSource=poseSource;this.surfaceReady=surfaceReady;this.message=message;
    }
    void optics(LiteGeometry.Optics optics){this.optics=optics;if(optics!=null)cameraError=null;}
    void cameraError(String error){cameraError=error;}
    void active(boolean value){
        active=value;
        if(value)tracking.worker.start();else{displayed=null;tracking.worker.stop();}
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
        stream++;firstImage=0;lastOwner=null;lastCameraImage=-1;lastCameraTimestamp=lastVisualTime=lastObservedStamp=0;
        lastOrientation=null;lastOrientationTime=-1;
        displayed=null;lastFrame=lastReport=0;readFailures=0;nextReaderAttempt=0;
        if(preview!=null)preview.resetFrames();
        tracking.restart("reprise du flux");
        event="flux repris";rechecking=world.placed();
        if(world.placed())notifyUser("Position conservée · vérifie le repère à la reprise",2300);
    }
    void resetSession(){
        world.reset();lastOwner=null;fixedAnchor=fixedCamera=previousPet=null;sessionNumber++;
        needsCentre=!world.movementEnabled();maxPetStep=0;
        tracking.reset(heightMetres);displayed=null;
        previousMessage="";noticeUntil=0;lastFrame=lastReport=0;
        event="nouvelle session";rechecking=false;
        notifyUser("Nouvelle session · vise une zone texturée du sol",1800);
    }
    void recenter(){
        if(!world.movementEnabled())place(displayed,FixedPlacement.CENTRE);
        else{world.reset();lastOwner=null;rechecking=false;previousPet=null;lastFrame=0;event="replacer";maxPetStep=0;}
    }
    void enableVisual(boolean value){
        if(visualEnabled==value)return;
        visualEnabled=value;
        tracking.interrupt(value?"recherche":"désactivée");
        lastVisualTime=lastReport=0;nextReaderAttempt=0;readFailures=0;
    }
    void enableMovement(boolean value){
        world.setMovementEnabled(value);
        fixedAnchor=value?null:world.snapshot().position();
        fixedHeading=world.snapshot().heading();
        fixedCamera=displayed==null?null:displayed.camera();
        needsCentre=!value&&!world.placed();
        lastReport=0;previousMessage="";event=value?"reprise libre":"verrou";
    }
    void cameraHeight(double metres){
        if(Math.abs(heightMetres-metres)<.0001)return;
        heightMetres=Math.max(.65,Math.min(1.85,metres));
        tracking.calibrate(heightMetres);displayed=null;stream++;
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
        if(image==null||displayed==null||image.stream()!=stream||now-image.time()>CaptureTiming.MAX_IMAGE_AGE){
            notifyUser("Image trop ancienne · attends le retour de la caméra",1800);
            return;
        }
        if(image.place(world,target,tracking.obstacles,now,stream)){
            captureAnchor(image.camera(),"placement volontaire");
            notifyUser(visualEnabled&&tracking.fusion.fresh(now)?"Emplacement fixé":"Emplacement estimé · capteurs",1200);
        }else notifyUser("Point inaccessible · vise une zone dégagée du sol",2000);
    }
    private void captureAnchor(Vec2 camera,String reason){
        var s=world.snapshot();
        fixedAnchor=s.position();fixedCamera=camera;fixedHeading=s.heading();
        previousPet=s.position();maxPetStep=0;needsCentre=false;rechecking=false;event=reason;
    }
    private void status(String text){if(!text.equals(previousMessage)){previousMessage=text;message.accept(text);}}
    private void suspendTracking(String text){
        if(!suspended){world.suspend();tracking.interrupt("interruption du flux");suspended=true;}
        displayed=null;lastFrame=0;status(text);
    }
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        GLES20.glClearColor(0,0,0,1);Matrix.setIdentityM(identity,0);
        try{
            preview=new LiteCameraTexture();creature=new PetRenderer(FurQuality.LOW);
            reader=null;readFailures=0;nextReaderAttempt=0;lastCameraImage=-1;
            tracking.restart("surface recréée");displayed=null;
            lastFrame=lastCameraTimestamp=lastVisualTime=0;
            surfaceReady.accept(preview.surfaceTexture());
        }catch(RuntimeException e){
            creature=null;status("Rendu OpenGL indisponible · "+e.getClass().getSimpleName());
        }
    }
    @Override public void onSurfaceChanged(GL10 unused,int width,int height){
        this.width=width;this.height=height;displayed=null;stream++;GLES20.glViewport(0,0,width,height);
    }
    private void analyse(LitePoseSource.Estimate framePose,LiteGeometry.Crop crop,
                         LivePoseFusion.Pose camera,long capture,long now,long stamp){
        if(!visualEnabled||!tracking.worker.canCapture()||stamp==lastCameraTimestamp||
            now<nextReaderAttempt||readFailures>=3||now-lastVisualTime<tracking.stats.interval())return;
        lastCameraTimestamp=stamp;lastVisualTime=now;
        try{
            if(reader==null)reader=new VisualFrameReader();
            LiteGeometry.view(framePose.deviceToEnu(),displayDegrees,ZERO,heightMetres,groundView);
            byte[] grey=reader.capture(preview,crop);
            tracking.stats.read(SystemClock.elapsedRealtimeNanos()-now);
            readFailures=0;
            tracking.offer(new GroundFlow.Frame(VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT,grey,
                groundView.clone(),crop,heightMetres,capture,framePose.owner()),camera);
        }catch(RuntimeException e){
            if(reader!=null){reader.release();reader=null;}
            readFailures++;nextReaderAttempt=now+readFailures*1500*MS;
            tracking.interrupt("lecture interrompue");
            android.util.Log.w("ArPetLite","Lecture GL interrompue",e);
        }
    }
    @Override public void onDrawFrame(GL10 unused){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(!active||preview==null||creature==null||width==0||height==0)return;
        LiteGeometry.Optics current=optics;
        if(current==null){suspendTracking(cameraError==null?"Ouverture de la caméra…":cameraError);return;}
        long now=SystemClock.elapsedRealtimeNanos();lastRender=now;
        try{
            LiteGeometry.Crop crop=LiteGeometry.crop(current,width,height,displayDegrees);
            boolean valid=preview.draw(crop,now);
            long stamp=preview.timestamp();
            lastCameraImage=preview.lastImageNanos();
            if(!valid){suspendTracking("Caméra en attente · touche le statut pour relancer");return;}
            long time=tracking.timing.capture(stamp,lastCameraImage,current.realtime());
            if(lastObservedStamp!=stamp){
                tracking.stats.image(lastCameraImage,time);
                lastObservedStamp=stamp;
            }
            boolean recent=time>0&&now>=time&&now-time<=CaptureTiming.MAX_IMAGE_AGE;
            if(!recent){
                // Do not move against a frozen background, even if the IMU is live.
                displayed=null;lastFrame=0;
                tracking.stats.tracking(now,visualEnabled,false);
                var held=world.snapshot();
                if(lastOwner!=null&&held.position()!=null&&held.visible())
                    creature.draw(view,projection,identity,held,PetPose.from(held),lastOwner,1.0f);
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
            tracking.poll(now);
            tracking.stats.tracking(now,visualEnabled,tracking.fusion.fresh(now));
            if(tracking.fusion.fresh(now))rechecking=false;
            var camera=tracking.fusion.update(pose.owner(),aligned?time:now,now);
            boolean opticsReady=current.calibrated()||now-firstImage>=240*MS;
            if(aligned&&opticsReady)analyse(pose,crop,camera,time,SystemClock.elapsedRealtimeNanos(),stamp);
            tracking.obstacles.expire(now);
            Vec2 lens=camera.horizontal();
            LiteGeometry.view(pose.deviceToEnu(),displayDegrees,lens,camera.height(),view);
            LiteGeometry.projection(crop,projection,.04f,30f);
            displayed=aligned&&opticsReady?new PlacementView(view.clone(),crop,lens,camera.height(),time,stream):null;
            Vec2 hit=LiteGeometry.groundHit(view,lens,camera.height());
            if(!world.placed()&&displayed==null){
                status("En attente d’une image synchronisée avec le téléphone");return;
            }
            if(needsCentre){
                if(displayed==null||!displayed.place(world,FixedPlacement.CENTRE,tracking.obstacles,now,stream)){
                    status("Vise ou touche une zone dégagée du sol");return;
                }
                captureAnchor(lens,"centre initial");
            }
            double dt=lastFrame==0?0:Math.min(.1,(now-lastFrame)*1e-9);lastFrame=now;
            var motion=poseSource.motionStatus();
            Vec2 owner=tracking.owner(camera,motion.steps(),now);
            lastOwner=owner;
            PetController.Snapshot s=world.step(dt,owner,hit,true,tracking.obstacles);
            tracking.stats.proximity(s.proximityHidden(),dt);
            if(s.position()==null){status("Vise le sol à environ 1 à 1,6 m");return;}
            if(!world.movementEnabled()&&fixedAnchor==null)captureAnchor(lens,"verrou");
            if(fixedCamera==null&&!world.movementEnabled())fixedCamera=lens;
            if(previousPet!=null)maxPetStep=Math.max(maxPetStep,previousPet.distance(s.position()));
            previousPet=s.position();
            PetPose body=PetPose.from(s);
            if(s.visible())creature.draw(view,projection,identity,s,body,owner,1.0f);
            if(lastReport==0||now-lastReport>=300*MS){
                lastReport=now;
                report(s,body,motion,pose.owner(),camera,owner,crop,current,aligned,now);
            }
        }catch(RuntimeException e){
            android.util.Log.w("ArPetLite","Erreur de rendu",e);
            suspendTracking("Aperçu interrompu · touche le statut pour relancer");
        }finally{tracking.stats.render(SystemClock.elapsedRealtimeNanos()-now);}
    }

    private void report(PetController.Snapshot s,PetPose body,LitePoseSource.MotionStatus motion,
                        Vec2 raw,LivePoseFusion.Pose camera,Vec2 owner,LiteGeometry.Crop crop,
                        LiteGeometry.Optics optics,boolean aligned,long now){
        String state=switch(s.state()){
            case IDLE -> "Attente";case WANDER -> "Promenade";case REST -> "Repos";case CATCH_UP -> "Rattrapage";
        };
        if(!world.movementEnabled())state="Fixe · touche le sol";
        else if(s.proximityHidden())state="Retrait · chevauchement";
        else if(world.blocked())state="Attend · passage incertain";
        double y=PetTuning.DIAMETER/2*body.verticalScale()+body.elevation();
        if(s.visible()&&!LiteGeometry.inView(view,crop,s.position(),y))
            state+=" · "+LiteGeometry.outside(view,crop,s.position(),y);
        String vision=!visualEnabled?"capteurs seuls":readFailures>=3?"lecture GL · réactive Vision":
            !aligned?"pose estimée":tracking.fusion.fresh(now)?"suivi "+tracking.fusion.inliers()+" pts":
            "repères faibles · capteurs";
        String banner=now<noticeUntil?notice+"\n":rechecking?"Reprise · vérifie la position\n":"";
        String line=String.format(Locale.FRANCE,"%s · %.1f m\n%s · %d obstacle%s",state,
            s.position().distance(camera.horizontal()),vision,tracking.obstacles.confirmed(),tracking.obstacles.confirmed()>1?"s":"");
        if(details){
            String fixed=world.movementEnabled()?"":String.format(Locale.FRANCE,
                "\nAncre Δ %.1f cm · cap Δ %.1f° · vue Δ %.0f cm",
                fixedAnchor.distance(s.position())*100,Math.toDegrees(s.heading()-fixedHeading),
                fixedCamera.distance(camera.horizontal())*100);
            line+=String.format(Locale.FRANCE,
                "\nSession %d · flux %d · réf. %d · %s\n%s · %d pas (%d ignorés)\nBrut %.2f · corrigé %.2f · centre %.2f · h %.2f m"+
                "\nCap %.0f° · bond %.1f cm · pas pet max %.1f cm%s"+
                "\n%s · %s · âge %d ms · %s\n%s",
                sessionNumber,stream,tracking.referenceId,event,motion.source(),motion.steps(),motion.ignoredSteps(),
                raw.length(),camera.horizontal().length(),owner.length(),camera.height(),Math.toDegrees(s.heading()),
                body.elevation()*100,maxPetStep*100,fixed,optics.calibrated()?"focale active":"champ estimé",
                optics.realtime()?"horloge commune":"horloge estimée",tracking.fusion.ageMillis(now),
                tracking.cause(),tracking.stats.report());
        }
        status(banner+line);
    }
}
