package fr.arpet.app.ar;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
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
import fr.arpet.core.Vec2;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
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
    private final float[] view=new float[16],projection=new float[16],anchorMatrix=new float[16];
    private Session session;
    private Anchor anchor;
    private CameraBackground background;
    private PetRenderer creature;
    private int width,height,textureBound=-1,previousRotation=-1,previousWidth=-1,previousHeight=-1;
    private long lastFrame;
    private long hiddenSinceMillis=-1, statsSinceMillis=-1, renderSamples;
    private double renderMillisSum;
    private volatile boolean active;
    private String lastMessage="";

    public ArRenderer(IntSupplier rotation,Supplier<GeoFix> geo,LongSupplier elapsedMillis,Consumer<String> message){
        this.rotation=rotation;this.geo=geo;this.elapsedMillis=elapsedMillis;this.message=message;
    }
    public void attach(Session session){this.session=session;pet.reset();textureBound=-1;previousRotation=-1;}
    public void begin(){active=true;lastFrame=0;textureBound=-1;lastMessage="";hiddenSinceMillis=-1;statsSinceMillis=-1;renderSamples=0;renderMillisSum=0;}
    public void end(){active=false;lastFrame=0;pet.suspend();}
    public void release(){active=false;if(anchor!=null){anchor.detach();anchor=null;}pet.reset();session=null;}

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
    private boolean recoverAfterHidden(Pose cameraPose){
        long now=elapsedMillis.getAsLong();
        if(hiddenSinceMillis<0){hiddenSinceMillis=now;return false;}
        if(now-hiddenSinceMillis<1500)return false; // provisional tuning, not acceptance threshold
        Anchor replacement=floor.initialAnchor(cameraPose);
        if(replacement==null)return false;
        if(anchor!=null)anchor.detach();
        anchor=replacement;pet.reset();lastFrame=0;hiddenSinceMillis=-1;
        return true;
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
            if(frame.getTimestamp()==0){pet.suspend();lastFrame=0;return;}
            Camera camera=frame.getCamera();
            if(camera.getTrackingState()!=TrackingState.TRACKING){
                pet.suspend();lastFrame=0;hiddenSinceMillis=-1;status("Recherche du suivi spatial…");return;
            }
            // GPS freshness is a diagnostic only, never a correction of the metre-scale pose.
            GeoFix fix=geo.get();
            boolean coarse=fix!=null && fix.usable(elapsedMillis.getAsLong(),15000,100);
            if(coarse!=hasCoarseContext){
                hasCoarseContext=coarse;
                android.util.Log.d("ARPet",coarse?"Geolocation context available":"Geolocation context unavailable");
            }
            floor.update(session);
            Pose cameraPose=camera.getPose();
            if(anchor!=null && anchor.getTrackingState()==TrackingState.STOPPED){
                anchor.detach();anchor=null;pet.reset();lastFrame=0;
            }
            if(anchor==null)anchor=floor.initialAnchor(cameraPose);
            if(anchor==null||anchor.getTrackingState()!=TrackingState.TRACKING){
                pet.suspend();lastFrame=0;
                if(anchor!=null)recoverAfterHidden(cameraPose);
                status("Cherchez un sol dégagé et déplacez doucement le téléphone.");return;
            }
            Pose origin=anchor.getPose();
            if(pet.hasPosition() && pet.position().length()>4.0){
                Anchor next=floor.nearbyAnchor(origin,pet.position());
                if(next!=null){
                    Pose old=origin, inv=next.getPose().inverse();
                    pet.rebase(p->FloorTracker.local(inv,FloorTracker.world(old,p)));
                    anchor.detach();anchor=next;origin=next.getPose();
                }
            }
            Vec2 owner=FloorTracker.local(origin.inverse(),cameraPose.getTranslation());
            long now=frame.getTimestamp();
            double dt=lastFrame==0||now<=lastFrame?0:(now-lastFrame)*1e-9;lastFrame=now;
            PetController.Snapshot s=pet.tick(dt,owner,floor.ground(origin));
            if(!s.visible()){
                // The old plane can disappear during a long walk. Reacquire only while hidden.
                if(pet.hasPosition() && !floor.ground(origin).supports(pet.position()))recoverAfterHidden(cameraPose);
                status("Sol ou suivi insuffisant. Cherchez une zone dégagée.");return;
            }
            hiddenSinceMillis=-1;
            status("");
            camera.getViewMatrix(view,0);camera.getProjectionMatrix(projection,0,.05f,50);
            origin.toMatrix(anchorMatrix,0);
            float light=1f;
            if(frame.getLightEstimate().getState()==com.google.ar.core.LightEstimate.State.VALID)
                light=Math.max(.65f,Math.min(1.45f,frame.getLightEstimate().getPixelIntensity()));
            creature.draw(view,projection,anchorMatrix,s,PetPose.from(s),owner,light);
        } catch(CameraNotAvailableException|RuntimeException e){
            lastFrame=0;pet.suspend();status("Suivi interrompu. Touchez pour réessayer.");
        } finally { recordFrame(drawStarted); }
    }
}
