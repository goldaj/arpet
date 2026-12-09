package fr.arpet.app.lite;

import android.graphics.SurfaceTexture;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import fr.arpet.app.render.FurQuality;
import fr.arpet.app.render.LiteCameraTexture;
import fr.arpet.app.render.PetRenderer;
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
    private volatile LiteGeometry.Optics optics;
    private volatile boolean active;
    private volatile int displayDegrees;
    private volatile String cameraError;
    private int width,height;
    private long lastFrame,lastReport;
    private String previousMessage="";
    private double heightMetres=1.25;
    LiteRenderer(LitePoseSource poseSource,Consumer<SurfaceTexture> surfaceReady,Consumer<String> message){
        this.poseSource=poseSource;this.surfaceReady=surfaceReady;this.message=message;
    }
    void optics(LiteGeometry.Optics optics){this.optics=optics;if(optics!=null)cameraError=null;}
    void cameraError(String error){cameraError=error;}
    void active(boolean value){active=value;}
    void displayDegrees(int degrees){displayDegrees=degrees;}
    void resetSession(){world.reset();lastFrame=0;lastReport=0;previousMessage="";if(preview!=null)preview.resetFrames();}
    void recenter(){world.reset();lastFrame=0;previousMessage="";}
    void cameraHeight(double metres){heightMetres=Math.max(.65,Math.min(1.85,metres));recenter();}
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
            resetSession();
            surfaceReady.accept(preview.surfaceTexture());
        }catch(RuntimeException e){status("Rendu OpenGL indisponible : "+e.getClass().getSimpleName());}
    }
    @Override public void onSurfaceChanged(GL10 unused,int width,int height){this.width=width;this.height=height;GLES20.glViewport(0,0,width,height);}
    @Override public void onDrawFrame(GL10 unused){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(!active||preview==null||creature==null||width==0||height==0)return;
        LiteGeometry.Optics current=optics;
        if(current==null){world.suspend();lastFrame=0;status(cameraError==null?"Ouverture de la caméra…":cameraError);return;}
        long now=SystemClock.elapsedRealtimeNanos();
        int rotation=displayDegrees;
        try{
            LiteGeometry.Crop crop=LiteGeometry.crop(current,width,height,rotation);
            if(!preview.draw(crop,now)){world.suspend();lastFrame=0;status("En attente d'une image caméra…");return;}
            LitePoseSource.Estimate estimate=poseSource.sample(now);
            if(estimate==null){world.suspend();lastFrame=0;status("Orientation indisponible : attends les capteurs.");return;}
            Vec2 owner=estimate.owner();
            LiteGeometry.view(estimate.deviceToEnu(),rotation,owner,heightMetres,view);
            LiteGeometry.projection(crop,projection,.04f,30f);
            Vec2 hit=LiteGeometry.groundHit(view,owner,heightMetres);
            double dt=lastFrame==0?0:Math.min(.1,(now-lastFrame)/1e9);lastFrame=now;
            PetController.Snapshot snapshot=world.step(dt,owner,hit,true);
            if(!snapshot.visible()){status("Vise le sol à environ 1 à 2 m devant toi.");return;}
            PetPose pose=PetPose.from(snapshot);
            creature.draw(view,projection,identity,snapshot,pose,owner,1.0f);
            if(lastReport==0||now-lastReport>=300_000_000L){
                lastReport=now;
                LitePoseSource.MotionStatus motion=poseSource.motionStatus();
                String state=switch(snapshot.state()){
                    case IDLE -> "Attente";case WANDER -> "Promenade";case REST -> "Repos";case CATCH_UP -> "Rattrapage";
                };
                boolean visible=LiteGeometry.inView(view,crop,snapshot.position(),PetTuning.DIAMETER/2*pose.verticalScale()+pose.elevation());
                String detail=visible?state:state+" · "+direction(snapshot.position());
                status(String.format(java.util.Locale.FRANCE,
                    "%s · compagnon à %.1f m (estimés)\n%s : %d pas · %.1f m parcourus (estimés)",
                    detail,snapshot.position().distance(owner),motion.source(),motion.steps(),motion.distanceMetres()));
            }
        }catch(RuntimeException e){
            world.suspend();lastFrame=0;
            status("Aperçu interrompu · touche Replacer");
        }
    }
}
