package fr.arpet.app.render;

import android.opengl.GLES20;
import android.opengl.Matrix;
import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.nio.FloatBuffer;
import java.nio.ByteBuffer;
import java.util.EnumMap;

/** Procedural companion shared by Lite, ARCore and simulation. GL-thread only. */
public final class PetRenderer {
    private record Coat(Mesh mesh, PetArt.Body body, FurQuality quality) {}
    private final EnumMap<FurQuality, Coat> coats = new EnumMap<>(FurQuality.class);
    private final Mesh eye = new Mesh(PetArt.globe());
    private Coat coat;
    private record Prepared(float[] vertices,PetArt.Body body,FurQuality quality){}
    private java.util.concurrent.FutureTask<Prepared> waiting;
    private boolean conservative;
    private float focusX,focusY,observerWeight=1;
    public void observerWeight(float weight){observerWeight=Math.max(0,Math.min(1,weight));}
    public void focus(float x,float y){focusX=x;focusY=y;}
    public FurQuality quality(){return coat.quality();}
    /** Build the optional detailed coat at low priority. The GL thread uploads
     * only a completed buffer and never waits on CPU mesh generation. */
    public void prefer(FurQuality quality){
        if(conservative||coat.quality()==quality)return;
        Coat existing=coats.get(quality);
        if(existing!=null){coat=existing;return;}
        if(waiting==null){
            waiting=new java.util.concurrent.FutureTask<>(()->{
                float[] data=FurGeometry.generate(quality);
                return new Prepared(data,PetArt.body(data),quality);
            });
            Thread prep=new Thread(waiting,"ARPet-coat");
            prep.setPriority(Thread.MIN_PRIORITY);prep.setDaemon(true);prep.start();
            return;
        }
        if(!waiting.isDone())return;
        try{
            Prepared p=waiting.get();
            if(p.quality()!=quality)return;
            Coat ready=new Coat(new Mesh(p.vertices()),p.body(),quality);
            coats.put(quality,ready);coat=ready;
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(java.util.concurrent.ExecutionException|RuntimeException failure){
            conservative=true;
            SessionLog.event("pet.coatFallback","reason",failure.getClass().getSimpleName());
        }finally{waiting=null;}
    }
    private final float[] vp=new float[16], base=new float[16], model=new float[16], mvp=new float[16], scratch=new float[16];
    private final int program, position, normal, shade, matrix, normalMatrix, modelMatrix, light, side, open, gaze, camera, sole;
    private final int shadowProgram, shadowPosition, shadowMatrix, shadowHeight,shadowDirection,shadowContact;
    private final int scene,scenePixel,shadowScene,shadowPixel;
    private final int[] depthTexture=new int[1];
    private int mapW,mapH;
    private float pixelX,pixelY;
    private float ambient=.56f,contrast=.4f;
    public void contactLight(float brightness,float spread){
        ambient=brightness;contrast=spread;
    }
    private final int tint,key,sway;
    private float r=1,g=1,b=1,kx=-.48f,kz=.62f;
    private double lastHeading;
    private float swayX,swayZ;
    public void illumination(float red,float green,float blue,float x,float z){
        r=red;g=green;b=blue;kx=x;kz=z;
    }
    private final FloatBuffer shadowQuad = Gl.buffer(new float[]{-1,0,-1,1,0,-1,-1,0,1,1,0,1});
    private double lastAge=-1;
    private float exposure=1;

    public PetRenderer() { this(FurQuality.DEFAULT); }

    public PetRenderer(FurQuality initial) {
        setQuality(initial);
        program = Gl.program(PetArt.VERTEX, PetArt.FRAGMENT);
        position = GLES20.glGetAttribLocation(program,"aPos");
        normal = GLES20.glGetAttribLocation(program,"aNormal");
        shade = GLES20.glGetAttribLocation(program,"aShade");
        matrix = uniform("uMvp");
        normalMatrix = uniform("uNormal");
        modelMatrix = uniform("uModel");
        light = uniform("uLight");
        tint=uniform("uTint");key=uniform("uKey");sway=uniform("uSway");
        side = uniform("uSide");
        open = uniform("uOpen");
        gaze = uniform("uGaze");
        camera = uniform("uCamera");
        sole = uniform("uSole");
        shadowProgram = Gl.program(PetArt.SHADOW_VERTEX, PetArt.SHADOW_FRAGMENT);
        shadowPosition = GLES20.glGetAttribLocation(shadowProgram,"aPos");
        shadowMatrix = GLES20.glGetUniformLocation(shadowProgram,"uMvp");
        shadowHeight = GLES20.glGetUniformLocation(shadowProgram,"uHeight");
        shadowDirection= GLES20.glGetUniformLocation(shadowProgram,"uDirection");
        shadowContact=GLES20.glGetUniformLocation(shadowProgram,"uContact");
        scene=uniform("uScene");scenePixel=uniform("uPixel");
        shadowScene=GLES20.glGetUniformLocation(shadowProgram,"uScene");
        shadowPixel=GLES20.glGetUniformLocation(shadowProgram,"uPixel");
        GLES20.glGenTextures(1,depthTexture,0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,depthTexture[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_LUMINANCE_ALPHA,1,1,0,
            GLES20.GL_LUMINANCE_ALPHA,GLES20.GL_UNSIGNED_BYTE,ByteBuffer.allocateDirect(4));
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    }

    private ByteBuffer activeMask;
    private int probes,comparable,hidden;
    private String coverState;
    public void clearDepth(){pixelX=pixelY=0;activeMask=null;}
    public void depth(ByteBuffer data,int w,int h,int width,int height){
        if(data==null||width<1||height<1||w<2||h<2||data.remaining()!=w*h*2){clearDepth();return;}
        pixelX=1f/width;pixelY=1f/height;activeMask=data;
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,depthTexture[0]);
        if(mapW!=w||mapH!=h){
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_LUMINANCE_ALPHA,w,h,0,
                GLES20.GL_LUMINANCE_ALPHA,GLES20.GL_UNSIGNED_BYTE,data);
            mapW=w;mapH=h;
        }else GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D,0,0,0,w,h,
                GLES20.GL_LUMINANCE_ALPHA,GLES20.GL_UNSIGNED_BYTE,data);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    }
    private void depthUniforms(int source,int pixel){
        GLES20.glUniform1i(source,1);GLES20.glUniform2f(pixel,pixelX,pixelY);
    }

    private int uniform(String name) { return GLES20.glGetUniformLocation(program, name); }

    public void setQuality(FurQuality next) {
        coat = coats.get(next);
        if (coat == null) {
            float[] vertices = FurGeometry.generate(next);
            coat = new Coat(new Mesh(vertices), PetArt.body(vertices), next);
            coats.put(next, coat);
        }
    }

    /** World Y of the last rendered body centre, including rest, compression and hops. */
    public float lastCentreY() { return base[13]; }

    public void draw(float[] view, float[] projection, float[] anchor, PetController.Snapshot s,
                     PetPose pose, Vec2 owner, float intensity) {
        boolean log = SessionLog.enabled();
        long start = log ? SystemClock.elapsedRealtimeNanos() : 0;
        Matrix.multiplyMM(vp,0,projection,0,view,0);
        float radius = (float)(PetTuning.DIAMETER / 2);
        float rx = radius * (float)pose.horizontalScale(), ry = radius * (float)pose.verticalScale();
        float elevation = (float)pose.elevation();
        PetArt.Body body = coat.body();
        System.arraycopy(anchor,0,base,0,16);
        Matrix.translateM(base,0,(float)s.position().x(),0,(float)s.position().z());
        float gx=base[12], gy=base[13], gz=base[14];
        shadow(rx, elevation);
        long afterShadow = log ? SystemClock.elapsedRealtimeNanos() : 0;
        float centre = body.centre(ry,elevation);
        Matrix.translateM(base,0,0,centre,0);
        Matrix.rotateM(base,0,(float)Math.toDegrees(s.heading()),0,1,0);
        Matrix.scaleM(base,0,rx*body.sx(),ry*body.sy(),rx*body.sz());

        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glUseProgram(program);
        depthUniforms(scene,scenePixel);
        // A preview can loop or change pose without changing the illumination.
        // Keep the filtered value across a clock reset, including the blink preview.
        double dt = Math.min(.10, Math.max(0, s.age() - lastAge));
        if(lastAge>=0&&s.age()>lastAge&&dt>0){
            double turn=s.heading()-lastHeading;
            double target=Math.max(-.021,Math.min(.021,-.004*Math.atan2(Math.sin(turn),Math.cos(turn))/dt));
            double decay=1-Math.exp(-dt/.12);
            swayX+=decay*(target+.004*Math.sin(2.16*s.age())-swayX);
            swayZ+=decay*(.026*Math.max(0,pose.elevation()/.16)-swayZ);
        }else if(lastAge<0||s.age()<lastAge)swayX=swayZ=0;
        lastHeading=s.heading();
        GLES20.glUniform2f(sway,swayX,swayZ);
        GLES20.glUniform3f(tint,r,g,b);
        GLES20.glUniform3f(key,kx,.76f,kz);
        exposure = PetArt.exposure(exposure, intensity, dt);
        lastAge = s.age();
        GLES20.glUniform1f(light,exposure);
        // Inverse translation of the rigid view transform. Keeps highlights tied to the eye.
        float cameraX = -(view[0]*view[12]+view[1]*view[13]+view[2]*view[14]);
        float cameraY = -(view[4]*view[12]+view[5]*view[13]+view[6]*view[14]);
        float cameraZ = -(view[8]*view[12]+view[9]*view[13]+view[10]*view[14]);
        GLES20.glUniform3f(camera,cameraX,cameraY,cameraZ);
        GLES20.glUniform1f(sole,body.sole(elevation));
        GLES20.glUniform1f(side,0);
        System.arraycopy(base,0,model,0,16);
        boolean coatDrawn = drawPart(coat.mesh());
        long afterCoat = log ? SystemClock.elapsedRealtimeNanos() : 0;

        // Only the pupils look towards the observer. The world heading comes from core.
        Vec2 target = owner.minus(s.position());
        double angle = Math.atan2(target.x(),target.z()) - s.heading();
        double attention = observerWeight * Math.max(0, Math.cos(angle)) * Math.min(1,target.length()/.25);
        float look = (float)(Math.sin(angle) * attention * .24);
        // Angle above the eye line. A higher camera lifts the gaze only within
        // the forward field of attention. The heading and the globes stay put.
        double dy = cameraY - (base[13] + base[5] * PetArt.EYE_Y);
        float rise = (float)(attention * dy / Math.max(.25, Math.hypot(dy, target.length())));
        // The game can catch the companion's attention without steering its
        // heading. Keep the integrated iris inside the visible corneal disc.
        look=Math.max(-.255f,Math.min(.255f,look+focusX));
        rise=Math.max(-.18f,Math.min(.90f,rise+focusY));
        GLES20.glUniform1f(sole,-1);
        GLES20.glUniform2f(gaze,look,rise);
        int eyesDrawn=0;
        for (int sign=-1; sign<=1; sign+=2) {
            GLES20.glUniform1f(side,sign);
            GLES20.glUniform1f(open,(float)pose.eyelid(s.age(),sign));
            System.arraycopy(base,0,model,0,16);
            Matrix.translateM(model,0,sign*PetArt.EYE_X,PetArt.EYE_Y,PetArt.EYE_Z);
            Matrix.rotateM(model,0,sign*PetArt.EYE_YAW,0,1,0);
            Matrix.rotateM(model,0,PetArt.EYE_PITCH,1,0,0);
            Matrix.scaleM(model,0,PetArt.EYE_WIDTH,PetArt.EYE_HEIGHT,PetArt.EYE_DEPTH);
            if (drawPart(eye)) eyesDrawn++;
        }
        if (log) {
            long end = SystemClock.elapsedRealtimeNanos();
            // All three modes use this path. These wall times cover submission,
            // with no readback or GPU fence that would change the measured scene.
            float[] screen=project(base[12],base[13],base[14]);
            SessionLog.event("pet.draw",
                "coverEstimate",cover(screen,rx,ry,projection),"maskActive",activeMask!=null,
                "coverState",coverState,"probes",probes,"withDepth",comparable,"hidden",hidden,
                "startNs",start,"drawNs",end-start,"shadowNs",afterShadow-start,
                "coatNs",afterCoat-afterShadow,"eyesNs",end-afterCoat,
                "quality",coat.quality(),"coatDrawn",coatDrawn,"eyesDrawn",eyesDrawn,
                "positionM",s.position(),"headingRad",s.heading(),"state",s.state(),"ageS",s.age(),
                "phase",s.phase(),"moving",s.moving(),"deepRest",s.deepRest(),
                "elevationM",elevation,"centreHeightM",centre,"radiusXM",rx,"radiusYM",ry,
                "scaleXZ",pose.horizontalScale(),"scaleY",pose.verticalScale(),"soleLocal",body.sole(elevation),
                "gazeTargetM",owner,"observerWeight",observerWeight,"gazeX",look,"gazeY",rise,"eyeOpen",pose.eyeOpen(),
                "lidLeft",pose.eyelid(s.age(),-1),"lidRight",pose.eyelid(s.age(),1),
                "light",intensity,"exposure",exposure,"exposureDtS",dt,
                "floorAmbient",ambient,"roomContrast",contrast,
                "tint",new float[]{r,g,b},"key",new float[]{kx,.76f,kz},"sway",new float[]{swayX,swayZ},
                "cameraWorldM",new float[]{cameraX,cameraY,cameraZ},"groundWorldM",new float[]{gx,gy,gz},
                "centreWorldM",new float[]{base[12],base[13],base[14]},
                "groundUvDepthM",project(gx,gy,gz),
                "soleUvDepthM",project(gx+elevation*anchor[4],gy+elevation*anchor[5],gz+elevation*anchor[6]),
                "centreUvDepthM",screen,
                "view",view,"projection",projection,"anchor",anchor,"model",base);
        }
    }

    // [u, v, camera depth in metres]. Unclipped, origin at the top left of
    // the GL surface. Negative depth means behind the camera. No image data.
    private float[] project(float x,float y,float z) {
        float w=vp[3]*x+vp[7]*y+vp[11]*z+vp[15];
        if (Math.abs(w)<1e-6f) return null;
        float u=.5f+.5f*(vp[0]*x+vp[4]*y+vp[8]*z+vp[12])/w;
        float v=.5f-.5f*(vp[1]*x+vp[5]*y+vp[9]*z+vp[13])/w;
        return new float[]{u,v,w};
    }

    // Approximate overlap on the visible front of Moka. No GPU readback,
    // captured image or claim that this is a count of discarded fragments.
    private Float cover(float[] p,float rx,float ry,float[] projection){
        probes=comparable=hidden=0;
        coverState="outside";
        if(p==null||p[2]<=rx)return null;
        for(int j=-4;j<=4;j++)for(int i=-4;i<=4;i++){
            int r=i*i+j*j;if(r>16)continue;
            double z=p[2]-rx*Math.sqrt(1-r/16.);
            double u=p[0]+projection[0]*i*rx/(8*z),v=1-p[1]+projection[5]*j*ry/(8*z);
            if(!(u>=0&&u<1&&v>=0&&v<1))continue;
            probes++;
            if(activeMask==null)continue;
            int k=2*((int)(v*mapH)*mapW+(int)(u*mapW));
            int d=activeMask.get(k)&255;
            if(d>0){comparable++;if(d*.025<.995*z)hidden++;}
        }
        if(probes==0)return null;
        coverState=activeMask==null?"absent":comparable==0?"noDepth":hidden==0?"behind":"inFront";
        return (float)hidden/probes;
    }

    private boolean drawPart(Mesh mesh) {
        Matrix.multiplyMM(mvp,0,vp,0,model,0);
        GLES20.glUniformMatrix4fv(matrix,1,false,mvp,0);
        GLES20.glUniformMatrix4fv(modelMatrix,1,false,model,0);
        if (!Matrix.invertM(scratch,0,model,0)) return false;
        Matrix.transposeM(model,0,scratch,0);
        GLES20.glUniformMatrix4fv(normalMatrix,1,false,model,0);
        mesh.draw(position,normal,shade);
        return true;
    }

    private void shadow(float radius, float height) {
        System.arraycopy(base,0,model,0,16);
        Matrix.translateM(model,0,0,.001f,0);
        Matrix.scaleM(model,0,radius*1.6f,1,radius*1.6f);
        Matrix.multiplyMM(mvp,0,vp,0,model,0);
        GLES20.glUseProgram(shadowProgram);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,depthTexture[0]);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        depthUniforms(shadowScene,shadowPixel);
        // The only preceding layer is the background or simulation floor.
        // Avoid competing with the floor's depth at long viewing distances.
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUniformMatrix4fv(shadowMatrix,1,false,mvp,0);
        GLES20.glUniform1f(shadowHeight,height);
        GLES20.glUniform2f(shadowContact,ambient,contrast);
        // Keep the cast lobe in the same world direction as the key light.
        GLES20.glUniform2f(shadowDirection,base[0]*kx+base[2]*kz,base[8]*kx+base[10]*kz);
        shadowQuad.position(0);
        GLES20.glVertexAttribPointer(shadowPosition,3,GLES20.GL_FLOAT,false,0,shadowQuad);
        GLES20.glEnableVertexAttribArray(shadowPosition);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
        GLES20.glDisableVertexAttribArray(shadowPosition);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }
}
