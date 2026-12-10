package fr.arpet.app.render;

import android.opengl.GLES20;
import fr.arpet.app.lite.LiteGeometry;
import java.nio.FloatBuffer;

/** Two transient GPU buffers: one verified image on screen, one being analysed.
 * The verified image is drawn only with the pose solved from that exact image.
 * No recording, persistence or network. */
public final class MatchedPreview {
    private static final int WIDTH=480,HEIGHT=800;
    private final int[] textures=new int[2],fbos=new int[2];
    private final long[] times={-1,-1};
    private final int[] oldFbo=new int[1],viewport=new int[4];
    private final FloatBuffer quad=Gl.buffer(new float[]{-1,-1,1,-1,-1,1,1,1});
    private final FloatBuffer uv=Gl.buffer(new float[]{0,0,1,0,0,1,1,1});
    private final int program,pos,tex,sampler;
    private int shown=-1;
    public MatchedPreview(){
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,oldFbo,0);
        GLES20.glGenTextures(2,textures,0);GLES20.glGenFramebuffers(2,fbos,0);
        boolean valid=true;
        try{
            for(int i=0;i<2;i++){
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,textures[i]);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,WIDTH,HEIGHT,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,fbos[i]);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,textures[i],0);
                if(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)!=GLES20.GL_FRAMEBUFFER_COMPLETE)valid=false;
            }
        }finally{GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,oldFbo[0]);}
        if(!valid){GLES20.glDeleteTextures(2,textures,0);GLES20.glDeleteFramebuffers(2,fbos,0);throw new IllegalStateException("Matched preview unavailable");}
        program=Gl.program("attribute vec2 aPos;attribute vec2 aUv;varying vec2 vUv;void main(){vUv=aUv;gl_Position=vec4(aPos,0.,1.);}",
            "precision mediump float;varying vec2 vUv;uniform sampler2D uImage;void main(){gl_FragColor=texture2D(uImage,vUv);}");
        pos=GLES20.glGetAttribLocation(program,"aPos");tex=GLES20.glGetAttribLocation(program,"aUv");
        sampler=GLES20.glGetUniformLocation(program,"uImage");
    }
    public void clear(){shown=-1;times[0]=times[1]=-1;}
    public void capture(LiteCameraTexture camera,LiteGeometry.Crop crop,long stamp){
        int slot=shown==0?1:0;
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,oldFbo,0);
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT,viewport,0);
        try{
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,fbos[slot]);
            GLES20.glViewport(0,0,WIDTH,HEIGHT);
            camera.drawCurrent(crop);
            if(GLES20.glGetError()!=GLES20.GL_NO_ERROR)throw new IllegalStateException("Matched capture failed");
            times[slot]=stamp;
        }finally{
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,oldFbo[0]);
            GLES20.glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            GLES20.glDepthMask(true);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        }
    }
    public boolean accept(long stamp){
        for(int i=0;i<2;i++)if(times[i]==stamp){shown=i;return true;}
        return false;
    }
    public boolean draw(long stamp){
        if(shown<0||times[shown]!=stamp)return false;
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glDepthMask(false);
        GLES20.glUseProgram(program);GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,textures[shown]);GLES20.glUniform1i(sampler,0);
        quad.position(0);uv.position(0);
        GLES20.glVertexAttribPointer(pos,2,GLES20.GL_FLOAT,false,0,quad);
        GLES20.glVertexAttribPointer(tex,2,GLES20.GL_FLOAT,false,0,uv);
        GLES20.glEnableVertexAttribArray(pos);GLES20.glEnableVertexAttribArray(tex);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
        GLES20.glDisableVertexAttribArray(pos);GLES20.glDisableVertexAttribArray(tex);
        GLES20.glDepthMask(true);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        return true;
    }
}
