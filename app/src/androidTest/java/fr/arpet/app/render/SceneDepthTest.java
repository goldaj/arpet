package fr.arpet.app.render;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.GLES20;
import android.opengl.Matrix;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import java.nio.ByteBuffer;
import org.junit.Test;
import static org.junit.Assert.*;

/** Real mobile shader, real mesh, offscreen OpenGL ES framebuffer, no camera. */
public class SceneDepthTest {
    private static final int N=256;
    private static final int[] END={EGL14.EGL_NONE};
    @Test public void inFrontBehindAndOff() {
        var display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        assertTrue(EGL14.eglInitialize(display,new int[2],0,new int[2],0));
        int[] attr={EGL14.EGL_SURFACE_TYPE,EGL14.EGL_PBUFFER_BIT,EGL14.EGL_RED_SIZE,8,
            EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_DEPTH_SIZE,16,
            EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,EGL14.EGL_NONE};
        EGLConfig[] configs=new EGLConfig[1];
        assertTrue(EGL14.eglChooseConfig(display,attr,0,configs,0,1,new int[1],0));
        var context=EGL14.eglCreateContext(display,configs[0],EGL14.EGL_NO_CONTEXT,
            new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE},0);
        var buffer=EGL14.eglCreatePbufferSurface(display,configs[0],
            new int[]{EGL14.EGL_WIDTH,N,EGL14.EGL_HEIGHT,N,EGL14.EGL_NONE},0);
        try{
            assertTrue(EGL14.eglMakeCurrent(display,buffer,buffer,context));
            GLES20.glViewport(0,0,N,N);
            var pet=new PetRenderer(FurQuality.LOW);
            int[] visible=draw(pet);
            assertTrue(visible[0]>500&&visible[1]>500);
            ByteBuffer mask=ByteBuffer.allocateDirect(32*32*2);
            for(int y=0;y<32;y++)for(int x=0;x<32;x++)mask.put((byte)(x<16?20:152)).put((byte)255);
            mask.flip();
            pet.depth(mask,32,32,N,N);
            int[] clipped=draw(pet);
            assertTrue("left occluded "+clipped[0],clipped[0]<visible[0]*.05);
            assertTrue("right unchanged "+clipped[1],clipped[1]>.95*visible[1]);
            mask.clear();
            for(int i=0;i<32*32;i++)mask.put((byte)20).put((byte)255);
            mask.flip();
            pet.depth(mask,32,32,N,N);
            assertArrayEquals("all fur, eyes and shadows",new int[]{0,0},draw(pet));
            pet.clearDepth();
            assertArrayEquals("no stale mask",visible,draw(pet));
        }finally{
            EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(display,buffer);
            EGL14.eglDestroyContext(display,context);
            EGL14.eglTerminate(display);
        }
    }

    private static int[] draw(PetRenderer pet){
        GLES20.glClearColor(1,1,1,1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        float[] view=new float[16],projection=new float[16],id=new float[16];
        Matrix.setLookAtM(view,0,0,1.22f,1.30f,0,.24f,0,0,1,0);
        Matrix.perspectiveM(projection,0,44,1,.04f,30);
        Matrix.setIdentityM(id,0);
        var s=new PetController.Snapshot(new Vec2(0,0),PetController.State.IDLE,0,1,0,false,false,true);
        pet.draw(view,projection,id,s,s.pose(),new Vec2(0,1.3),1f);
        ByteBuffer pixels=ByteBuffer.allocateDirect(N*N*4);
        GLES20.glReadPixels(0,0,N,N,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels);
        assertEquals(0,GLES20.glGetError());
        int[] count=new int[2];
        for(int i=0;i<N*N;i++)if((pixels.get(i*4)&255)<253)count[i%N<N/2?0:1]++;
        return count;
    }
}
