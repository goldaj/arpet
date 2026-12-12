package fr.arpet.app.simulation;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import fr.arpet.app.render.PetRenderer;
import fr.arpet.app.render.FurQuality;
import fr.arpet.app.render.Guides;
import fr.arpet.app.render.SimulationStage;
import fr.arpet.core.PetController;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Locale;
import java.util.function.Consumer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** GL-thread-only renderer. Never constructs or references an ARCore session. */
final class SimulationRenderer implements GLSurfaceView.Renderer {
    private final Consumer<String> report;
    private final SimulationWorld world=new SimulationWorld();
    private final float[] view=new float[16],projection=new float[16],identity=new float[16];
    private PetRenderer pet;
    private FurQuality quality=FurQuality.DEFAULT;
    private SimulationStage stage;
    private Guides guides;
    private final float[] vp=new float[16];
    private boolean showGuides;
    private long lastFrame,lastReport,frames;
    private boolean overview;
    private double yaw,zoom=1,initialAngle=Double.NaN;
    private int width,height;
    SimulationRenderer(Consumer<String> report){this.report=report;}
    private void control(String action,Object value){
        SessionLog.event("simulation.control","action",action,"value",value);
    }
    void reset(){world.reset();overview=false;yaw=0;zoom=1;initialAngle=Double.NaN;resumeClock();control("reset",null);}
    void quality(FurQuality next){quality=next;if(pet!=null)pet.setQuality(next);resumeClock();control("quality",next);}
    void walking(boolean value){world.setWalking(value);control("walking",value);}
    void floor(boolean value){world.setFloor(value);control("floor",value);}
    void advance(){world.advanceOwner();control("advance",world.owner());}
    void preview(SimulationWorld.Preview value){world.setPreview(value);control("preview",value);}
    void overview(boolean value){overview=value;control("overview",value);}
    void guides(boolean visible){showGuides=visible;control("guides",visible);}
    void orbit(float delta){yaw+=delta*.012;control("yawRad",yaw);}
    void zoom(double value){zoom=Math.max(.65,Math.min(2.5,value));control("zoom",zoom);}
    void resumeClock(){lastFrame=0;lastReport=0;frames=0;}
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        GLES20.glClearColor(.79f,.81f,.82f,1);
        try{
            stage=new SimulationStage();pet=new PetRenderer(quality);
            SessionLog.event("simulation.surface","ready",true,"quality",quality);
        }catch(RuntimeException e){
            pet=null;stage=null;
            SessionLog.event("simulation.surface","ready",false,"error",e.getClass().getSimpleName());
            report.accept("Erreur de rendu GL : "+e.getClass().getSimpleName());
        }
        try{guides=new Guides();}
        catch(RuntimeException error){disableGuides(error);}
        Matrix.setIdentityM(identity,0);resumeClock();
    }
    @Override public void onSurfaceChanged(GL10 unused,int w,int h){
        width=w;height=h;GLES20.glViewport(0,0,w,h);
    }
    private static final class FrameStats {
        String stage="clear",error;
        long worldNs,stageNs,petNs,guidesNs;
        double dt,angle,distance;
        Vec2 focus;
        PetController.Snapshot snapshot;
        boolean matricesReady,drawn;
    }
    @Override public void onDrawFrame(GL10 unused){
        long start=SystemClock.elapsedRealtimeNanos();
        SessionLog.beginFrame("simulation",start);
        FrameStats f=new FrameStats();
        String outcome="error";
        try{
            outcome=draw(f);
            if(f.matricesReady&&guides!=null)drawGuides(f);
        }catch(RuntimeException e){
            f.error=e.getClass().getSimpleName();
            throw e;
        }finally{
            try{
                if(SessionLog.enabled())logFrame(f,outcome,SystemClock.elapsedRealtimeNanos()-start);
            }finally{SessionLog.endFrame();}
        }
    }
    private void logFrame(FrameStats f,String outcome,long elapsed){
        PetController.Snapshot s=f.snapshot;
        Vec2 point=s==null?null:s.position();
        boolean auto=world.preview()==SimulationWorld.Preview.AUTO;
        SessionLog.event("simulation.frame","outcome",outcome,"stage",f.stage,"error",f.error,
            "widthPx",width,"heightPx",height,"preview",world.preview(),"quality",quality,
            "walking",auto&&world.walking(),"floor",world.floor(),"overview",overview&&auto,
            "yawRad",yaw,"zoom",zoom,"focusM",f.focus,"angleRad",f.matricesReady?f.angle:null,
            "orbitRadiusM",f.matricesReady?f.distance:null,"ownerM",world.owner(),"positionM",point,
            "distanceM",point==null?null:point.distance(world.owner()),"state",s==null?null:s.state(),
            "headingRad",s==null?null:s.heading(),"ageS",s==null?null:s.age(),"phase",s==null?null:s.phase(),
            "moving",s!=null&&s.moving(),"blocked",auto&&world.pet.blocked(),"visible",s!=null&&s.visible(),
            "proximityHidden",s!=null&&s.proximityHidden(),"drawn",f.drawn,
            "dtS",f.dt,"tickDtS",Math.min(PetTuning.MAX_STEP_SECONDS,Math.max(0,f.dt)),
            "worldNs",f.worldNs,"stageNs",f.stageNs,"petNs",f.petNs,"totalNs",elapsed,
            "guidesVisible",showGuides&&guides!=null&&f.matricesReady,"guidesNs",f.guidesNs,
            // Successful draws already report their matrices in pet.draw.
            "view",f.matricesReady&&!f.drawn?view:null,"projection",f.matricesReady&&!f.drawn?projection:null);
    }
    private void disableGuides(RuntimeException error){
        guides=null;
        SessionLog.event("simulation.guides.error","error",error.getClass().getSimpleName());
    }
    private void drawGuides(FrameStats f){
        long start=SystemClock.elapsedRealtimeNanos();
        try{
            Matrix.multiplyMM(vp,0,projection,0,view,0);
            guides.begin(showGuides,width,height);
            Vec2 owner=world.owner();
            if(f.snapshot.position()!=null)guides.pet(vp,f.snapshot,owner);
            if(world.floor()){
                ruler(f.focus,f.angle);
                if(world.preview()==SimulationWorld.Preview.AUTO&&world.walking()){
                    // Project one second of the same walk used by SimulationWorld.
                    float x=(float)owner.x(),z=(float)owner.z(),end=z+(float)SimulationWorld.WALK_SPEED;
                    guides.world("sim.walk",0xFF2643C4,vp,x,0,z,x,0,end);
                    guides.world("sim.walk",0xFF2643C4,vp,x-.12f,0,end-.18f,x,0,end);
                    guides.world("sim.walk",0xFF2643C4,vp,x+.12f,0,end-.18f,x,0,end);
                }
            }
            guides.end();
        }catch(RuntimeException error){disableGuides(error);}
        finally{f.guidesNs=SystemClock.elapsedRealtimeNanos()-start;}
    }
    /** A 50 cm ruler with 10 cm divisions on the floor, facing the inspection camera. */
    private void ruler(Vec2 focus,double angle){
        float s=(float)Math.sin(angle),c=(float)Math.cos(angle);
        float offset=(float)Math.min(.32,.8*(zoom-.5));
        float x=(float)focus.x()+offset*s,z=(float)focus.z()+offset*c;
        int color=0xFF173850;
        guides.world("sim.ruler",color,vp,x-.25f*c,0,z+.25f*s,x+.25f*c,0,z-.25f*s);
        for(int tick=0;tick<=5;tick++){
            float d=.1f*tick-.25f;
            float tx=x+d*c,tz=z-d*s,length=tick==0||tick==5?.05f:.03f;
            guides.world("sim.ruler",color,vp,tx,0,tz,tx+s*length,0,tz+c*length);
        }
    }
    private String draw(FrameStats f){
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        if(pet==null||stage==null)return "render_unavailable";
        if(width==0||height==0)return "empty_surface";
        long now=System.nanoTime();double dt=lastFrame==0?0:(now-lastFrame)*1e-9;lastFrame=now;
        f.stage="world";f.dt=dt;
        long t=SystemClock.elapsedRealtimeNanos();
        PetController.Snapshot s=f.snapshot=world.tick(dt);
        f.worldNs=SystemClock.elapsedRealtimeNanos()-t;
        f.stage="camera";
        Vec2 owner=world.owner(),position=s.position()==null?owner:s.position();
        boolean preview=world.preview()!=SimulationWorld.Preview.AUTO;
        boolean close=!overview||preview;
        Vec2 focus=close?position:owner;
        double distance=(close?2.7*PetTuning.DIAMETER:5.5)*zoom;
        // Face the first pose once. Turning the body must not turn the inspection camera.
        if(!preview&&s.position()!=null&&Double.isNaN(initialAngle))initialAngle=s.heading();
        double angle=yaw+(close&&!preview&&Double.isFinite(initialAngle)?initialAngle:0);
        float fx=(float)focus.x(),fz=(float)focus.z(),h=close?(float)(1.5*PetTuning.DIAMETER):5.7f;
        Matrix.setLookAtM(view,0,fx+(float)(distance*Math.sin(angle)),h*(float)zoom,
            fz+(float)(distance*Math.cos(angle)),fx,close?(float)(PetTuning.DIAMETER/2):0,fz,0,1,0);
        Matrix.perspectiveM(projection,0,43f,(float)width/height,.035f,100f);
        f.focus=focus;f.distance=distance;f.angle=angle;f.matricesReady=true;
        f.stage="stage";t=SystemClock.elapsedRealtimeNanos();
        stage.draw(view,projection,owner,!close,world.floor());
        f.stageNs=SystemClock.elapsedRealtimeNanos()-t;
        if(s.visible()){
            f.stage="pet";t=SystemClock.elapsedRealtimeNanos();
            pet.draw(view,projection,identity,s,world.pose(s),owner,1.10f);
            f.petNs=SystemClock.elapsedRealtimeNanos()-t;
            f.drawn=true;
        }
        f.stage="report";
        frames++;
        if(lastReport==0){lastReport=now;frames=0;}
        // Use a full second of rendering for a steadier, readable cadence.
        else if(now-lastReport>=1_250_000_000L){
            String state=switch(s.state()){
                case IDLE -> "Attente";case WANDER -> "Promenade";case CATCH_UP -> "Rattrapage";case REST -> "Repos";
            };
            String mode=world.preview()==SimulationWorld.Preview.AUTO?state:"Aperçu animation";
            double d=s.position()==null?0:s.position().distance(owner);
            report.accept(String.format(Locale.FRANCE,"%s · %.2f m · %.0f rendus/s%s",mode,d,frames*1e9/(now-lastReport),
                s.visible()?"":s.proximityHidden()?" · proximité":" · sol perdu"));
            frames=0;lastReport=now;
        }
        return f.drawn?"drawn":s.proximityHidden()?"proximity":"floor_lost";
    }
}
