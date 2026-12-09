package fr.arpet.app.render;

import android.opengl.GLES20;
import android.opengl.Matrix;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.nio.FloatBuffer;

/** A lightweight procedural test companion, not the approved final art asset. */
public final class PetRenderer {
    private Mesh fur;
    private FurQuality quality;
    private final Mesh eye=Mesh.sphere(12,18);
    private final java.util.EnumMap<FurQuality,Mesh> coats=new java.util.EnumMap<>(FurQuality.class);
    private final float[] vp=new float[16],base=new float[16],model=new float[16],mvp=new float[16],scratch=new float[16];
    private final int program,position,normal,shade,matrix,normalMatrix,color,light,gloss,coat;
    private final int shadowProgram,shadowPosition,shadowMatrix,shadowAlpha;
    private final FloatBuffer shadowQuad=Gl.buffer(new float[]{-1,0,-1,1,0,-1,-1,0,1,1,0,1});
    public PetRenderer(){this(FurQuality.DEFAULT);}
    public PetRenderer(FurQuality initial){
        setQuality(initial);
        program=Gl.program(
            "attribute vec3 aPos;attribute vec3 aNormal;attribute float aShade;uniform mat4 uMvp;uniform mat4 uModel;varying vec3 vNormal;varying float vShade;void main(){vNormal=normalize(mat3(uModel)*aNormal);vShade=aShade;gl_Position=uMvp*vec4(aPos,1.);}",
            "precision mediump float;varying vec3 vNormal;varying float vShade;uniform vec3 uColor;uniform float uLight;uniform float uGloss;uniform float uCoat;void main(){vec3 n=normalize(vNormal);vec3 key=normalize(vec3(-.45,.85,.5));float diffuse=max(dot(n,key),0.);float soft=.5+.5*dot(n,key);float rim=pow(max(dot(n,normalize(vec3(.6,.55,-.7))),0.),3.);float highlight=pow(max(dot(n,normalize(vec3(-.3,.7,.6))),0.),14.)*uGloss;vec3 standard=uColor*(.5+.65*diffuse)*vShade*uLight+vec3(highlight);vec3 fiber=uColor*(.40+.74*soft)*vShade*uLight+vec3(.025,.027,.030)*rim*vShade+vec3(highlight)*vShade;gl_FragColor=vec4(mix(standard,fiber,uCoat),1.);}");
        position=GLES20.glGetAttribLocation(program,"aPos");normal=GLES20.glGetAttribLocation(program,"aNormal");shade=GLES20.glGetAttribLocation(program,"aShade");
        matrix=GLES20.glGetUniformLocation(program,"uMvp");normalMatrix=GLES20.glGetUniformLocation(program,"uModel");
        color=GLES20.glGetUniformLocation(program,"uColor");light=GLES20.glGetUniformLocation(program,"uLight");gloss=GLES20.glGetUniformLocation(program,"uGloss");coat=GLES20.glGetUniformLocation(program,"uCoat");
        shadowProgram=Gl.program("attribute vec3 aPos;uniform mat4 uMvp;varying vec2 v;void main(){v=aPos.xz;gl_Position=uMvp*vec4(aPos,1.);}",
            "precision mediump float;varying vec2 v;uniform float uAlpha;void main(){float a=1.-smoothstep(.15,1.,length(v));gl_FragColor=vec4(0.,0.,0.,a*uAlpha);}");
        shadowPosition=GLES20.glGetAttribLocation(shadowProgram,"aPos");shadowMatrix=GLES20.glGetUniformLocation(shadowProgram,"uMvp");shadowAlpha=GLES20.glGetUniformLocation(shadowProgram,"uAlpha");
    }
    /** Called only on the GL thread; each tier is cached once until renderer destruction. */
    public void setQuality(FurQuality next){
        if(next==quality)return;
        fur=coats.get(next);
        if(fur==null){fur=Mesh.fur(next);coats.put(next,fur);}
        quality=next;
    }
    public void draw(float[] view,float[] projection,float[] anchor,PetController.Snapshot s,PetPose pose,Vec2 owner,float intensity){
        Matrix.multiplyMM(vp,0,projection,0,view,0);
        float r=(float)(PetTuning.DIAMETER/2),sx=(float)pose.horizontalScale(),sy=(float)pose.verticalScale();
        // Keep the bottom of the nominal sphere at the detected floor, including squash.
        System.arraycopy(anchor,0,base,0,16);
        Matrix.translateM(base,0,(float)s.position().x(),.003f,(float)s.position().z());
        shadow(base,r*sx,(float)pose.elevation());
        Matrix.translateM(base,0,0,r*sy+(float)pose.elevation(),0);
        double heading=s.heading();
        if(!s.moving()){Vec2 d=owner.minus(s.position());if(d.length()>.05)heading=Math.atan2(d.x(),d.z());}
        Matrix.rotateM(base,0,(float)Math.toDegrees(heading),0,1,0);
        Matrix.scaleM(base,0,r*sx,r*sy,r*sx);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glUseProgram(program);GLES20.glUniform1f(light,intensity);
        GLES20.glUniform1f(coat,1);
        drawPart(fur,0,0,0,1,1,1,.087f,.083f,.085f,.021f);
        GLES20.glUniform1f(coat,0);
        float open=(float)pose.eyeOpen();
        for(float x:new float[]{-.34f,.34f}){
            drawPart(eye,x,.14f,.83f,.265f,.30f*open,.225f,.94f,.87f,.73f,.13f);
            drawPart(eye,x,.14f,1.023f,.137f,.169f*open,.065f,.18f,.095f,.052f,.10f);
            drawPart(eye,x,.14f,1.081f,.082f,.107f*open,.035f,.023f,.021f,.020f,.22f);
            if(open>.4f)drawPart(eye,x-.03f,.20f,1.109f,.029f,.029f,.012f,1,1,1,0);
        }
    }
    private void drawPart(Mesh mesh,float x,float y,float z,float sx,float sy,float sz,float r,float g,float b,float shine){
        System.arraycopy(base,0,model,0,16);Matrix.translateM(model,0,x,y,z);Matrix.scaleM(model,0,sx,sy,sz);
        Matrix.multiplyMM(mvp,0,vp,0,model,0);
        GLES20.glUniformMatrix4fv(matrix,1,false,mvp,0);
        // Normals need inverse-transpose for non-uniform squash.
        if(Matrix.invertM(scratch,0,model,0))Matrix.transposeM(model,0,scratch,0);
        GLES20.glUniformMatrix4fv(normalMatrix,1,false,model,0);
        GLES20.glUniform3f(color,r,g,b);GLES20.glUniform1f(gloss,shine);
        mesh.draw(position,normal,shade);
    }
    private void shadow(float[] base,float radius,float height){
        System.arraycopy(base,0,model,0,16);Matrix.scaleM(model,0,radius*1.5f,1,radius*1.5f);
        Matrix.multiplyMM(mvp,0,vp,0,model,0);GLES20.glUseProgram(shadowProgram);
        GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);GLES20.glUniformMatrix4fv(shadowMatrix,1,false,mvp,0);
        GLES20.glUniform1f(shadowAlpha,.37f/(1+height*4));
        shadowQuad.position(0);GLES20.glVertexAttribPointer(shadowPosition,3,GLES20.GL_FLOAT,false,0,shadowQuad);
        GLES20.glEnableVertexAttribArray(shadowPosition);GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
        GLES20.glDisableVertexAttribArray(shadowPosition);GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_BLEND);
    }
}
