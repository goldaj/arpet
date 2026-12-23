package fr.arpet.app.ar;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import com.google.ar.core.Anchor;
import com.google.ar.core.Camera;
import com.google.ar.core.Frame;
import com.google.ar.core.LightEstimate;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingFailureReason;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import fr.arpet.app.SessionLog;
import fr.arpet.app.render.CameraBackground;
import fr.arpet.app.render.Guides;
import fr.arpet.app.render.PetRenderer;
import fr.arpet.core.GeoFix;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** GL-thread owned scene state. Lifecycle stops the GL thread before mutating the session. */
public final class ArRenderer implements GLSurfaceView.Renderer {
    private final IntSupplier rotation;
    private final Consumer<String> message;
    private final Supplier<GeoFix> geo;
    private final LongSupplier elapsedMillis;
    private boolean hasCoarseContext;
    private final PetController pet=new PetController(new Random());
    private final FloorTracker floor=new FloorTracker();
    private final ArContinuity continuity=new ArContinuity();
    private final float[] view=new float[16],projection=new float[16],anchorMatrix=new float[16],vp=new float[16];
    private Session session;
    private Anchor anchor;
    private CameraBackground background;
    private PetRenderer creature;
    private final float[] anchorVP=new float[16];
    private Guides guides;
    private boolean showGuides;
    private int width,height,textureBound=-1,previousRotation=-1,previousWidth=-1,previousHeight=-1;
    private long statsSinceMillis=-1, renderSamples;
    private long seenStamp=-1, lastCameraMillis;
    private double renderMillisSum;
    private volatile boolean active;
    private String lastMessage="";

    public ArRenderer(IntSupplier rotation,Supplier<GeoFix> geo,LongSupplier elapsedMillis,Consumer<String> message){
        this.rotation=rotation;this.geo=geo;this.elapsedMillis=elapsedMillis;this.message=message;
    }
    public void guides(boolean visible){
        showGuides=visible;
        SessionLog.event("ar.control","action","guides","value",visible);
    }
    public void attach(Session session){
        this.session=session;pet.reset();continuity.reset();textureBound=-1;previousRotation=-1;
    }
    public void begin(){
        textureBound=-1;lastMessage=null;statsSinceMillis=-1;renderSamples=0;renderMillisSum=0;
        lastCameraMillis=elapsedMillis.getAsLong();seenStamp=-1;active=true;
    }
    public void end(){active=false;continuity.pause();pet.suspend();floor.clear();}
    public void release(){
        active=false;if(anchor!=null){anchor.detach();anchor=null;}
        floor.clear();pet.reset();continuity.reset();session=null;
    }

    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        GLES20.glClearColor(0,0,0,1);
        try {
            background=new CameraBackground();creature=new PetRenderer();
            textureBound=-1;previousRotation=-1;
            SessionLog.event("ar.surface","ready",true);
        } catch(RuntimeException e) {
            SessionLog.event("ar.surface","ready",false,"error",e.getClass().getSimpleName());
            background=null;creature=null;status("Suivi interrompu : rendu indisponible.");
        }
        try{guides=new Guides();}
        catch(RuntimeException error){disableGuides(error);}
    }
    @Override public void onSurfaceChanged(GL10 unused,int width,int height){
        this.width=width;this.height=height;GLES20.glViewport(0,0,width,height);
    }
    private void recordFrame(long started){
        long now=elapsedMillis.getAsLong();
        if(statsSinceMillis<0)statsSinceMillis=now;
        renderSamples++;renderMillisSum+=Math.max(0,now-started);
        if(now-statsSinceMillis>=5000){
            // Approximate draw-call cadence and CPU wall time, not measured GPU FPS.
            android.util.Log.d("ARPet",String.format(java.util.Locale.ROOT,"AR draw cadence %.1f/s, mean callback %.1f ms",renderSamples*1000.0/(now-statsSinceMillis),renderMillisSum/renderSamples));
            statsSinceMillis=now;renderSamples=0;renderMillisSum=0;
        }
    }
    private void interrupt(String reason, boolean terminal){
        pet.suspend();
        if(continuity.interrupt(elapsedMillis.getAsLong(),terminal))
            status("Suivi interrompu. "+reason+" Touchez pour relancer la session.");
        else status(reason);
    }
    private Pose transferIfNeeded(Pose origin,FrameStats f) {
        if(pet.position().length()<=4.0)return origin;
        f.anchorAction="transfer_unavailable";
        Anchor next=floor.nearbyAnchor(origin,pet.position());
        if(next==null)return origin;
        Pose candidate=next.getPose(), inverse=candidate.inverse();
        UnaryOperator<Vec2> transfer=p->FloorTracker.local(inverse,FloorTracker.world(origin,p));
        Vec2 localPoint=transfer.apply(pet.position());
        if(!floor.ground(candidate).supports(localPoint)){
            f.anchorAction="transfer_rejected";
            next.detach();
            return origin;
        }
        pet.rebase(transfer);
        continuity.rebase(transfer);
        anchor.detach();anchor=next;
        f.anchorAction="transferred";
        return candidate;
    }
    private void status(String text){if(!text.equals(lastMessage)){lastMessage=text;message.accept(text);}}

    // Keep only values acquired for this callback. A frame lost before update()
    // must not inherit the previous camera timestamp, pose or tracking state.
    private static final class FrameStats {
        String stage="clear",error,anchorAction="none";
        long startMs=-1,stamp=-1,imageStallMs=-1;
        long updateNs,backgroundNs,floorNs,tickNs,petNs,guidesNs;
        boolean newImage,matricesReady,ticked,drawn;
        Boolean repeated,supported;
        TrackingState cameraTracking,anchorTracking;
        TrackingFailureReason failure;
        Pose cameraPose,origin;
        Vec2 optical,owner;
        PetController.Snapshot snapshot;
        double dt;
        LightEstimate.State lightState;
        Float light;
    }

    @Override public void onDrawFrame(GL10 unused){
        long start=SystemClock.elapsedRealtimeNanos();
        SessionLog.beginFrame("ar",start);
        FrameStats f=new FrameStats();
        String outcome="error";
        try {
            outcome=draw(f);
            if(f.matricesReady&&guides!=null)drawGuides(f);
        } catch(CameraNotAvailableException|RuntimeException e){
            f.error=e.getClass().getSimpleName();
            f.snapshot=null;
            continuity.pause();pet.suspend();status("Suivi interrompu. Touchez pour réessayer.");
        } finally {
            try{
                if(SessionLog.enabled())logFrame(f,outcome,SystemClock.elapsedRealtimeNanos()-start);
                if(f.startMs>=0)recordFrame(f.startMs);
            }finally{SessionLog.endFrame();}
        }
    }

    private void logFrame(FrameStats f,String outcome,long elapsed){
        PetController.Snapshot s=f.snapshot;
        if(s==null&&f.startMs>=0)s=pet.snapshot();
        Vec2 point=s==null?null:s.position();
        SessionLog.event("ar.frame","outcome",outcome,"stage",f.stage,"error",f.error,
            "widthPx",width,"heightPx",height,"displayRotation",previousRotation,
            "stampNs",f.stamp,"newImage",f.newImage,"imageStallMs",f.imageStallMs,"repeated",f.repeated,
            "tracking",f.cameraTracking,"trackingFailure",f.failure,"continuityBroken",continuity.broken(),
            "cameraWorldM",f.cameraPose==null?null:f.cameraPose.getTranslation(),
            "cameraQuat",f.cameraPose==null?null:f.cameraPose.getRotationQuaternion(),
            "anchorTracking",f.anchorTracking,"anchorAction",f.anchorAction,
            "anchorWorldM",f.origin==null?null:f.origin.getTranslation(),
            "anchorQuat",f.origin==null?null:f.origin.getRotationQuaternion(),"supported",f.supported,
            "opticalM",f.optical,"ownerM",f.owner,"positionM",point,
            "opticalDistanceM",point==null||f.optical==null?null:point.distance(f.optical),
            "ownerDistanceM",point==null||f.owner==null?null:point.distance(f.owner),
            "state",s==null?null:s.state(),"headingRad",s==null?null:s.heading(),
            "ageS",s==null?null:s.age(),"phase",s==null?null:s.phase(),"moving",s!=null&&s.moving(),
            "blocked",s!=null&&pet.blocked(),"visible",s!=null&&s.visible(),
            "proximityHidden",s!=null&&s.proximityHidden(),"drawn",f.drawn,
            "status",lastMessage,"lightState",f.lightState,"lightRaw",f.light,
            "ticked",f.ticked,"dtS",f.dt,"tickDtS",Math.min(PetTuning.MAX_STEP_SECONDS,f.dt),
            "updateNs",f.updateNs,"backgroundNs",f.backgroundNs,"floorNs",f.floorNs,
            "guidesVisible",showGuides&&guides!=null&&f.matricesReady,"guidesNs",f.guidesNs,
            "tickNs",f.tickNs,"petNs",f.petNs,"totalNs",elapsed,
            "view",f.matricesReady&&!f.drawn?view:null,"projection",f.matricesReady&&!f.drawn?projection:null);
    }

    private void disableGuides(RuntimeException error){
        guides=null;
        SessionLog.event("ar.guides.error","error",error.getClass().getSimpleName());
    }
    private void drawGuides(FrameStats f){
        long start=SystemClock.elapsedRealtimeNanos();
        try{
            guides.begin(showGuides,width,height);
            if(f.origin!=null){
                // The pet belongs to the current anchor. Planes are already
                // expressed in ARCore world coordinates, even on a transfer.
                if(!f.drawn)f.origin.toMatrix(anchorMatrix,0);
                Matrix.multiplyMM(anchorVP,0,vp,0,anchorMatrix,0);
                guides.world("ar.anchor.x",0xFFFF6262,anchorVP,0,0,0,.18f,0,0);
                guides.world("ar.anchor.y",0xFF72FC94,anchorVP,0,0,0,0,.18f,0);
                guides.world("ar.anchor.z",0xFF4CB8FF,anchorVP,0,0,0,0,0,.18f);
                if(f.snapshot!=null&&f.snapshot.position()!=null&&f.owner!=null)
                    guides.pet(anchorVP,f.snapshot,f.owner);
            }
            floor.outline(guides,vp);
            guides.end();
        }catch(RuntimeException error){disableGuides(error);}
        finally{f.guidesNs=SystemClock.elapsedRealtimeNanos()-start;}
    }

    private String draw(FrameStats f) throws CameraNotAvailableException {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(!active)return "inactive";
        if(session==null)return "no_session";
        if(width==0||height==0)return "empty_surface";
        if(background==null||creature==null){status("Suivi interrompu : rendu indisponible.");return "render_unavailable";}
        long drawStarted=f.startMs=elapsedMillis.getAsLong();
        f.stage="display";
        if(textureBound!=background.texture()){
            session.setCameraTextureName(background.texture());textureBound=background.texture();
        }
        int r=rotation.getAsInt();
        if(r!=previousRotation||width!=previousWidth||height!=previousHeight){
            session.setDisplayGeometry(r,width,height);previousRotation=r;previousWidth=width;previousHeight=height;
        }
        f.stage="update";long t=SystemClock.elapsedRealtimeNanos();
        Frame frame;
        try{frame=session.update();}
        finally{f.updateNs=SystemClock.elapsedRealtimeNanos()-t;}
        long stamp=f.stamp=frame.getTimestamp();
        f.stage="background";t=SystemClock.elapsedRealtimeNanos();
        background.draw(frame);
        f.backgroundNs=SystemClock.elapsedRealtimeNanos()-t;
        f.newImage=stamp>0 && stamp!=seenStamp;
        if(f.newImage){lastCameraMillis=drawStarted;seenStamp=stamp;}
        f.imageStallMs=drawStarted-lastCameraMillis;
        if(stamp==0 || f.imageStallMs>1500){
            interrupt("En attente d'une image caméra.",false);return "stale_camera";
        }
        f.stage="tracking";
        Camera camera=frame.getCamera();
        f.cameraTracking=camera.getTrackingState();
        if(f.cameraTracking!=TrackingState.TRACKING){
            if(SessionLog.enabled())f.failure=camera.getTrackingFailureReason();
            floor.clear();interrupt("Recherche du suivi spatial…",false);return "tracking_lost";
        }
        // GPS freshness is a diagnostic only, never a correction of the metre-scale pose.
        GeoFix fix=geo.get();
        boolean coarse=fix!=null && fix.usable(elapsedMillis.getAsLong(),15000,100);
        if(coarse!=hasCoarseContext){
            hasCoarseContext=coarse;
            android.util.Log.d("ARPet",coarse?"Geolocation context available":"Geolocation context unavailable");
        }
        if(anchor!=null&&!continuity.broken())f.anchorTracking=anchor.getTrackingState();
        if(continuity.broken() || f.anchorTracking==TrackingState.STOPPED){
            interrupt("Ancre perdue.",true);return "anchor_lost";
        }
        if(anchor!=null && f.anchorTracking!=TrackingState.TRACKING){
            interrupt("Retrouvez la zone du compagnon.",false);return "anchor_paused";
        }
        camera.getViewMatrix(view,0);camera.getProjectionMatrix(projection,0,.05f,50);
        Matrix.multiplyMM(vp,0,projection,0,view,0);
        f.matricesReady=true;
        Pose cameraPose=f.cameraPose=camera.getPose();
        f.repeated=continuity.repeated(stamp);
        f.stage="floor";t=SystemClock.elapsedRealtimeNanos();
        if(!f.repeated){
            floor.update(session,stamp);
            f.floorNs=SystemClock.elapsedRealtimeNanos()-t;
        }
        f.stage="anchor";
        if(anchor==null){
            Anchor first=floor.initialAnchor(cameraPose,vp);
            if(first==null){
                status("Visez un sol dégagé et balayez lentement la zone.");return "no_floor";
            }
            Pose start=first.getPose();
            Vec2 raw=f.optical=FloorTracker.local(start.inverse(),cameraPose.getTranslation());
            if(!pet.spawnAt(raw,new Vec2(0,0),floor.ground(start))){
                f.anchorAction="rejected";
                first.detach();status("Visez un sol stable à environ un mètre.");return "spawn_rejected";
            }
            anchor=first;
            f.anchorAction="created";f.anchorTracking=TrackingState.TRACKING;
        }
        Pose origin=f.origin=anchor.getPose();
        f.supported=floor.ground(origin).supports(pet.position());
        if(!f.supported){
            interrupt("Retrouvez le sol sous le compagnon.",false);return "unsupported";
        }
        if(!f.repeated)origin=f.origin=transferIfNeeded(origin,f);
        f.optical=FloorTracker.local(origin.inverse(),cameraPose.getTranslation());
        if(!f.repeated){
            f.stage="tick";t=SystemClock.elapsedRealtimeNanos();
            f.owner=continuity.owner(f.optical);
            f.dt=continuity.advance(stamp);
            f.snapshot=pet.tick(f.dt,f.owner,floor.ground(origin));
            f.tickNs=SystemClock.elapsedRealtimeNanos()-t;f.ticked=true;
        }else{
            f.owner=continuity.lastOwner();
            f.snapshot=pet.snapshot();
        }
        PetController.Snapshot s=f.snapshot;
        if(!s.visible()){
            status(s.proximityHidden()?"Compagnon trop proche. Écartez-vous doucement.":"Sol temporairement perdu.");
            return s.proximityHidden()?"proximity":"floor_lost";
        }
        f.stage="framing";
        PetPose pose=PetPose.from(s);
        float centre=(float)(PetTuning.DIAMETER*.5*pose.verticalScale()+pose.elevation());
        float[] worldCentre=origin.transformPoint(new float[]{(float)s.position().x(),centre,(float)s.position().z()});
        status(ArContinuity.framing(vp,worldCentre));
        origin.toMatrix(anchorMatrix,0);
        float light=1f;
        LightEstimate estimate=frame.getLightEstimate();
        f.lightState=estimate.getState();
        if(f.lightState==LightEstimate.State.VALID){
            f.light=estimate.getPixelIntensity();
            light=Math.max(.65f,Math.min(1.45f,f.light));
        }
        f.stage="pet";t=SystemClock.elapsedRealtimeNanos();
        creature.draw(view,projection,anchorMatrix,s,pose,f.optical,light);
        f.petNs=SystemClock.elapsedRealtimeNanos()-t;f.drawn=true;
        return "drawn";
    }
}
