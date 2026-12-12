package fr.arpet.app.render;

import android.opengl.GLES20;
import android.opengl.Matrix;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.nio.FloatBuffer;
import java.util.EnumMap;

/** Procedural companion shared by Lite, ARCore and simulation. GL-thread only. */
public final class PetRenderer {
    private record Coat(Mesh mesh, PetArt.Body body) {}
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
            coat = new Coat(new Mesh(vertices), PetArt.body(vertices));
            coats.put(next, coat);
        }
    }

    public void draw(float[] view, float[] projection, float[] anchor, PetController.Snapshot s,
                     PetPose pose, Vec2 owner, float intensity) {
        Matrix.multiplyMM(vp,0,projection,0,view,0);
        float radius = (float)(PetTuning.DIAMETER / 2);
        float rx = radius * (float)pose.horizontalScale(), ry = radius * (float)pose.verticalScale();
        float elevation = (float)pose.elevation();
        PetArt.Body body = coat.body();
        System.arraycopy(anchor,0,base,0,16);
        Matrix.translateM(base,0,(float)s.position().x(),0,(float)s.position().z());
        shadow(rx, elevation);
        Matrix.translateM(base,0,0,body.centre(ry,elevation),0);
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
        float cameraY = -(view[4]*view[12]+view[5]*view[13]+view[6]*view[14]);
        GLES20.glUniform3f(camera,
                -(view[0]*view[12]+view[1]*view[13]+view[2]*view[14]),
                cameraY,
                -(view[8]*view[12]+view[9]*view[13]+view[10]*view[14]));
        GLES20.glUniform1f(sole,body.sole(elevation));
        GLES20.glUniform1f(side,0);
        System.arraycopy(base,0,model,0,16);
        drawPart(coat.mesh());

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
        for (int sign=-1; sign<=1; sign+=2) {
            GLES20.glUniform1f(side,sign);
            System.arraycopy(base,0,model,0,16);
            Matrix.translateM(model,0,sign*PetArt.EYE_X,PetArt.EYE_Y,PetArt.EYE_Z);
            Matrix.rotateM(model,0,sign*PetArt.EYE_YAW,0,1,0);
            Matrix.rotateM(model,0,PetArt.EYE_PITCH,1,0,0);
            Matrix.scaleM(model,0,PetArt.EYE_WIDTH,PetArt.EYE_HEIGHT,PetArt.EYE_DEPTH);
            drawPart(eye);
        }
    }

    private void drawPart(Mesh mesh) {
        Matrix.multiplyMM(mvp,0,vp,0,model,0);
        GLES20.glUniformMatrix4fv(matrix,1,false,mvp,0);
        GLES20.glUniformMatrix4fv(modelMatrix,1,false,model,0);
        if (!Matrix.invertM(scratch,0,model,0)) return;
        Matrix.transposeM(model,0,scratch,0);
        GLES20.glUniformMatrix4fv(normalMatrix,1,false,model,0);
        mesh.draw(position,normal,shade);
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
