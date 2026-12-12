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
import java.util.EnumMap;

/** Procedural companion shared by Lite, ARCore and simulation. GL-thread only. */
public final class PetRenderer {
    private record Coat(Mesh mesh, PetArt.Body body, FurQuality quality) {}
    private final EnumMap<FurQuality, Coat> coats = new EnumMap<>(FurQuality.class);
    private final Mesh eye = new Mesh(PetArt.globe());
    private Coat coat;
    private final float[] vp=new float[16], base=new float[16], model=new float[16], mvp=new float[16], scratch=new float[16];
    private final int program, position, normal, shade, matrix, normalMatrix, modelMatrix, light, side, open, gaze, camera, sole;
    private final int shadowProgram, shadowPosition, shadowMatrix, shadowHeight;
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
        side = uniform("uSide");
        open = uniform("uOpen");
        gaze = uniform("uGaze");
        camera = uniform("uCamera");
        sole = uniform("uSole");
        shadowProgram = Gl.program(PetArt.SHADOW_VERTEX, PetArt.SHADOW_FRAGMENT);
        shadowPosition = GLES20.glGetAttribLocation(shadowProgram,"aPos");
        shadowMatrix = GLES20.glGetUniformLocation(shadowProgram,"uMvp");
        shadowHeight = GLES20.glGetUniformLocation(shadowProgram,"uHeight");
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
        // A preview can loop or change pose without changing the illumination.
        // Keep the filtered value across a clock reset, including the blink preview.
        double dt = Math.min(.10, Math.max(0, s.age() - lastAge));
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
        double attention = Math.max(0, Math.cos(angle)) * Math.min(1,target.length()/.25);
        float look = (float)(Math.sin(angle) * attention * .24);
        // Angle above the eye line. A higher camera lifts the gaze only within
        // the forward field of attention. The heading and the globes stay put.
        double dy = cameraY - (base[13] + base[5] * PetArt.EYE_Y);
        float rise = (float)(attention * dy / Math.max(.25, Math.hypot(dy, target.length())));
        GLES20.glUniform1f(sole,-1);
        GLES20.glUniform1f(open,(float)pose.eyeOpen());
        GLES20.glUniform2f(gaze,look,rise);
        int eyesDrawn=0;
        for (int sign=-1; sign<=1; sign+=2) {
            GLES20.glUniform1f(side,sign);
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
            SessionLog.event("pet.draw",
                "startNs",start,"drawNs",end-start,"shadowNs",afterShadow-start,
                "coatNs",afterCoat-afterShadow,"eyesNs",end-afterCoat,
                "quality",coat.quality(),"coatDrawn",coatDrawn,"eyesDrawn",eyesDrawn,
                "positionM",s.position(),"headingRad",s.heading(),"state",s.state(),"ageS",s.age(),
                "phase",s.phase(),"moving",s.moving(),"deepRest",s.deepRest(),
                "elevationM",elevation,"centreHeightM",centre,"radiusXM",rx,"radiusYM",ry,
                "scaleXZ",pose.horizontalScale(),"scaleY",pose.verticalScale(),"soleLocal",body.sole(elevation),
                "gazeTargetM",owner,"gazeX",look,"gazeY",rise,"eyeOpen",pose.eyeOpen(),
                "light",intensity,"exposure",exposure,"exposureDtS",dt,
                "cameraWorldM",new float[]{cameraX,cameraY,cameraZ},"groundWorldM",new float[]{gx,gy,gz},
                "centreWorldM",new float[]{base[12],base[13],base[14]},
                "groundUvDepthM",project(gx,gy,gz),
                "soleUvDepthM",project(gx+elevation*anchor[4],gy+elevation*anchor[5],gz+elevation*anchor[6]),
                "centreUvDepthM",project(base[12],base[13],base[14]),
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
        // The only preceding layer is the background or simulation floor.
        // Avoid competing with the floor's depth at long viewing distances.
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUniformMatrix4fv(shadowMatrix,1,false,mvp,0);
        GLES20.glUniform1f(shadowHeight,height);
        shadowQuad.position(0);
        GLES20.glVertexAttribPointer(shadowPosition,3,GLES20.GL_FLOAT,false,0,shadowQuad);
        GLES20.glEnableVertexAttribArray(shadowPosition);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
        GLES20.glDisableVertexAttribArray(shadowPosition);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }
}
