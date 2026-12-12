package fr.arpet.app.render;

import android.opengl.GLES20;
import android.opengl.Matrix;
import java.nio.FloatBuffer;
import fr.arpet.core.Vec2;
import fr.arpet.core.PetTuning;

/** Lightweight flat stage with scale cues; used by simulation only. */
public final class SimulationStage {
    private final int program,position,matrix,color;
    private final FloatBuffer plane=Gl.buffer(new float[]{-30,0,-30,30,0,-30,-30,0,30,30,0,30});
    private final FloatBuffer lines;
    private final FloatBuffer ring=Gl.buffer(circle(72));
    private final float[] vp=new float[16],model=new float[16],mvp=new float[16];
    public SimulationStage(){
        program=Gl.program("attribute vec3 aPos;uniform mat4 uMvp;void main(){gl_Position=uMvp*vec4(aPos,1.);}",
            "precision mediump float;uniform vec4 uColor;void main(){gl_FragColor=uColor;}");
        position=GLES20.glGetAttribLocation(program,"aPos");matrix=GLES20.glGetUniformLocation(program,"uMvp");
        color=GLES20.glGetUniformLocation(program,"uColor");
        float[] grid=new float[41*12];int n=0;
        for(int i=-20;i<=20;i++){
            grid[n++]=i;grid[n++]=.001f;grid[n++]=-20;grid[n++]=i;grid[n++]=.001f;grid[n++]=20;
            grid[n++]=-20;grid[n++]=.001f;grid[n++]=i;grid[n++]=20;grid[n++]=.001f;grid[n++]=i;
        }
        lines=Gl.buffer(grid);
    }
    private static float[] circle(int n){
        float[] a=new float[n*3];for(int i=0;i<n;i++){double t=2*Math.PI*i/n;a[i*3]=(float)Math.cos(t);a[i*3+1]=.004f;a[i*3+2]=(float)Math.sin(t);}return a;
    }
    public void draw(float[] view,float[] projection,Vec2 owner,boolean overview,boolean floor){
        Matrix.multiplyMM(vp,0,projection,0,view,0);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glUseProgram(program);
        Matrix.setIdentityM(model,0);
        Matrix.translateM(model,0,(float)Math.floor(owner.x()),0,(float)Math.floor(owner.z()));
        if(floor)drawBuffer(plane,GLES20.GL_TRIANGLE_STRIP,4,.65f,.67f,.67f,1);
        // Draw coplanar scale cues on top of the floor. A 16-bit depth
        // buffer cannot separate them in the distance. Keep close-ups clean.
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glDepthMask(false);
        if(overview||!floor)drawBuffer(lines,GLES20.GL_LINES,lines.capacity()/3,.50f,.53f,.54f,1);
        if(overview){
            for(double radius:new double[]{PetTuning.PREFERRED_MIN,PetTuning.RELEASE_AT,PetTuning.PREFERRED_MAX,PetTuning.CATCH_AT,PetTuning.RADIUS}){
                Matrix.setIdentityM(model,0);Matrix.translateM(model,0,(float)owner.x(),0,(float)owner.z());
                Matrix.scaleM(model,0,(float)radius,1,(float)radius);
                float r=radius>=PetTuning.CATCH_AT?.83f:.20f;
                float g=radius>=PetTuning.CATCH_AT?.32f:.58f;
                drawBuffer(ring,GLES20.GL_LINE_LOOP,72,r,g,.24f,1);
            }
            Matrix.setIdentityM(model,0);Matrix.translateM(model,0,(float)owner.x(),0,(float)owner.z());
            Matrix.scaleM(model,0,.12f,1,.12f);
            drawBuffer(ring,GLES20.GL_LINE_LOOP,72,.12f,.25f,.76f,1);
        }
        GLES20.glDepthMask(true);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }
    private void drawBuffer(FloatBuffer buffer,int mode,int count,float r,float g,float b,float a){
        Matrix.multiplyMM(mvp,0,vp,0,model,0);
        GLES20.glUniformMatrix4fv(matrix,1,false,mvp,0);GLES20.glUniform4f(color,r,g,b,a);
        buffer.position(0);GLES20.glVertexAttribPointer(position,3,GLES20.GL_FLOAT,false,0,buffer);
        GLES20.glEnableVertexAttribArray(position);GLES20.glDrawArrays(mode,0,count);GLES20.glDisableVertexAttribArray(position);
    }
}
