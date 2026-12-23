package fr.arpet.app.render;

import android.opengl.GLES20;
import fr.arpet.app.lite.LiteGeometry;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Small, local camera-only readback for feature tracking; never saves or transmits an image. */
public final class VisualFrameReader {
    public static final int WIDTH=128,HEIGHT=192;
    private final int framebuffer,texture;
    private final ByteBuffer pixels=ByteBuffer.allocateDirect(WIDTH*HEIGHT*4).order(ByteOrder.LITTLE_ENDIAN);
    private final int[] oldFramebuffer=new int[1],oldViewport=new int[4];
    public VisualFrameReader(){
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,oldFramebuffer,0);
        int[] id=new int[1];GLES20.glGenTextures(1,id,0);texture=id[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,WIDTH,HEIGHT,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null);
        GLES20.glGenFramebuffers(1,id,0);framebuffer=id[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,framebuffer);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,texture,0);
        int status=GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,oldFramebuffer[0]);
        if(status!=GLES20.GL_FRAMEBUFFER_COMPLETE){
            GLES20.glDeleteFramebuffers(1,new int[]{framebuffer},0);GLES20.glDeleteTextures(1,new int[]{texture},0);
            throw new IllegalStateException("Visual framebuffer unavailable");
        }
    }
    public void release(){
        GLES20.glDeleteFramebuffers(1,new int[]{framebuffer},0);
        GLES20.glDeleteTextures(1,new int[]{texture},0);
    }
    /** Decimated, interleaved CbCr of the very last readback for LiteRT. */
    public byte[] chroma(){
        byte[] out=new byte[WIDTH*HEIGHT/8];int i=0;
        for(int y=2;y<HEIGHT;y+=4)for(int x=2;x<WIDTH;x+=4){
            int rgba=pixels.getInt(4*(y*WIDTH+x));
            int r=rgba&255,g=(rgba>>>8)&255,b=(rgba>>>16)&255;
            out[i++]=(byte)(128+((-43*r-85*g+128*b)>>8));
            out[i++]=(byte)(128+((128*r-107*g-21*b)>>8));
        }
        return out;
    }
    public byte[] capture(LiteCameraTexture camera,LiteGeometry.Crop crop){
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING,oldFramebuffer,0);
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT,oldViewport,0);
        try{
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,framebuffer);
            GLES20.glViewport(0,0,WIDTH,HEIGHT);
            camera.drawCurrent(crop);
            pixels.clear();
            GLES20.glReadPixels(0,0,WIDTH,HEIGHT,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels);
            if(GLES20.glGetError()!=GLES20.GL_NO_ERROR)throw new IllegalStateException("Camera readback failed");
            byte[] out=new byte[WIDTH*HEIGHT];
            for(int i=0;i<out.length;i++){
                int rgba=pixels.getInt(i*4);
                int r=rgba&255,g=(rgba>>>8)&255,b=(rgba>>>16)&255;
                out[i]=(byte)((77*r+150*g+29*b)>>8);
            }
            return out; // bottom-up, same coordinate system as the OpenGL projection
        }finally{
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,oldFramebuffer[0]);
            GLES20.glViewport(oldViewport[0],oldViewport[1],oldViewport[2],oldViewport[3]);
            GLES20.glDepthMask(true);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        }
    }
}
