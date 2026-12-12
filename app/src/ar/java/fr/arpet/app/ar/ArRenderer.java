package fr.arpet.app.ar;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import com.google.ar.core.Anchor;
import com.google.ar.core.Camera;
import com.google.ar.core.Frame;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import fr.arpet.app.render.CameraBackground;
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
    private int width,height,textureBound=-1,previousRotation=-1,previousWidth=-1,previousHeight=-1;
    private long statsSinceMillis=-1, renderSamples;
    private long seenStamp=-1, lastCameraMillis;
    private double renderMillisSum;
    private volatile boolean active;
    private String lastMessage="";

    public ArRenderer(IntSupplier rotation,Supplier<GeoFix> geo,LongSupplier elapsedMillis,Consumer<String> message){
        this.rotation=rotation;this.geo=geo;this.elapsedMillis=elapsedMillis;this.message=message;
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
        } catch(RuntimeException e) {
            background=null;creature=null;status("Suivi interrompu : rendu indisponible.");
        }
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
    private Pose transferIfNeeded(Pose origin) {
        if(pet.position().length()<=4.0)return origin;
        Anchor next=floor.nearbyAnchor(origin,pet.position());
        if(next==null)return origin;
        Pose candidate=next.getPose(), inverse=candidate.inverse();
        UnaryOperator<Vec2> transfer=p->FloorTracker.local(inverse,FloorTracker.world(origin,p));
        Vec2 localPoint=transfer.apply(pet.position());
        if(!floor.ground(candidate).supports(localPoint)){
            next.detach();
            return origin;
        }
        pet.rebase(transfer);
        continuity.rebase(transfer);
        anchor.detach();anchor=next;
        return candidate;
    }
    private void status(String text){if(!text.equals(lastMessage)){lastMessage=text;message.accept(text);}}
    @Override public void onDrawFrame(GL10 unused){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(!active||session==null||width==0||height==0)return;
        if(background==null||creature==null){status("Suivi interrompu : rendu indisponible.");return;}
        long drawStarted=elapsedMillis.getAsLong();
        try {
            if(textureBound!=background.texture()){
                session.setCameraTextureName(background.texture());textureBound=background.texture();
            }
            int r=rotation.getAsInt();
            if(r!=previousRotation||width!=previousWidth||height!=previousHeight){
                session.setDisplayGeometry(r,width,height);previousRotation=r;previousWidth=width;previousHeight=height;
            }
            Frame frame=session.update();
            background.draw(frame);
            long stamp=frame.getTimestamp();
            if(stamp>0 && stamp!=seenStamp){lastCameraMillis=drawStarted;seenStamp=stamp;}
            if(stamp==0 || drawStarted-lastCameraMillis>1500){
                interrupt("En attente d'une image caméra.",false);return;
            }
            Camera camera=frame.getCamera();
            if(camera.getTrackingState()!=TrackingState.TRACKING){
                floor.clear();interrupt("Recherche du suivi spatial…",false);return;
            }
            // GPS freshness is a diagnostic only, never a correction of the metre-scale pose.
            GeoFix fix=geo.get();
            boolean coarse=fix!=null && fix.usable(elapsedMillis.getAsLong(),15000,100);
            if(coarse!=hasCoarseContext){
                hasCoarseContext=coarse;
                android.util.Log.d("ARPet",coarse?"Geolocation context available":"Geolocation context unavailable");
            }
            if(continuity.broken() || (anchor!=null && anchor.getTrackingState()==TrackingState.STOPPED)){
                interrupt("Ancre perdue.",true);return;
            }
            if(anchor!=null && anchor.getTrackingState()!=TrackingState.TRACKING){
                interrupt("Retrouvez la zone du compagnon.",false);return;
            }
            camera.getViewMatrix(view,0);camera.getProjectionMatrix(projection,0,.05f,50);
            Matrix.multiplyMM(vp,0,projection,0,view,0);
            Pose cameraPose=camera.getPose();
            if(!continuity.repeated(stamp))floor.update(session,stamp);
            if(anchor==null){
                Anchor first=floor.initialAnchor(cameraPose,vp);
                if(first==null){
                    status("Visez un sol dégagé et balayez lentement la zone.");return;
                }
                Pose start=first.getPose();
                Vec2 raw=FloorTracker.local(start.inverse(),cameraPose.getTranslation());
                if(!pet.spawnAt(raw,new Vec2(0,0),floor.ground(start))){
                    first.detach();status("Visez un sol stable à environ un mètre.");return;
                }
                anchor=first;
            }
            Pose origin=anchor.getPose();
            if(!floor.ground(origin).supports(pet.position())){
                interrupt("Retrouvez le sol sous le compagnon.",false);return;
            }
            if(!continuity.repeated(stamp)){
                origin=transferIfNeeded(origin);
                Vec2 body=continuity.owner(FloorTracker.local(origin.inverse(),cameraPose.getTranslation()));
                pet.tick(continuity.advance(stamp),body,floor.ground(origin));
            }
            PetController.Snapshot s=pet.snapshot();
            if(!s.visible()){
                status(s.proximityHidden()?"Compagnon trop proche. Écartez-vous doucement.":"Sol temporairement perdu.");
                return;
            }
            PetPose pose=PetPose.from(s);
            float centre=(float)(PetTuning.DIAMETER*.5*pose.verticalScale()+pose.elevation());
            float[] worldCentre=origin.transformPoint(new float[]{(float)s.position().x(),centre,(float)s.position().z()});
            status(ArContinuity.framing(vp,worldCentre));
            origin.toMatrix(anchorMatrix,0);
            float light=1f;
            if(frame.getLightEstimate().getState()==com.google.ar.core.LightEstimate.State.VALID)
                light=Math.max(.65f,Math.min(1.45f,frame.getLightEstimate().getPixelIntensity()));
            Vec2 optical=FloorTracker.local(origin.inverse(),cameraPose.getTranslation());
            creature.draw(view,projection,anchorMatrix,s,pose,optical,light);
        } catch(CameraNotAvailableException|RuntimeException e){
            continuity.pause();pet.suspend();status("Suivi interrompu. Touchez pour réessayer.");
        } finally { recordFrame(drawStarted); }
    }
}
