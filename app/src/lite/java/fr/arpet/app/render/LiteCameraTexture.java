package fr.arpet.app.render;

import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import fr.arpet.app.lite.LiteGeometry;
import fr.arpet.app.lite.ScanMesh;
import fr.arpet.app.lite.ScanWarp;
import java.nio.FloatBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

/** Direct camera-to-GPU preview. No bitmap conversion, recording, or network. */
public final class LiteCameraTexture {
    private static final float[] QUAD={-1,-1,1,-1,-1,1,1,1};
    private final FloatBuffer vertices=Gl.buffer(QUAD),uv=Gl.buffer(new float[8]);
    private final ScanMesh mesh=new ScanMesh();
    private final FloatBuffer grid=Gl.buffer(ScanMesh.positions()),gridUv=Gl.buffer(new float[ScanMesh.size()*2]);
    private boolean corrected;
    private ScanWarp cached;
    private int cachedProducer;
    private final float[] transform=new float[16];
    private final AtomicBoolean pending=new AtomicBoolean();
    private final SurfaceTexture surfaceTexture;
    private final int texture,program,position,texCoord,sampler,transformUniform;
    private static final String VERTEX=
        "attribute vec2 aPos;attribute vec2 aUv;uniform mat4 uTex;varying vec2 vUv;void main(){vUv=(uTex*vec4(aUv,0.,1.)).xy;gl_Position=vec4(aPos,0.,1.);}";
    private static final String CAMERA="#extension GL_OES_EGL_image_external : require\n"+
        "precision mediump float;varying vec2 vUv;uniform samplerExternalOES uCamera;";
    // Luma and colour changes on the current preview only. Derivatives use
    // adjacent fragments, with no new camera fetch, CPU readback or buffer.
    private static final String EDGES=
        "#extension GL_OES_standard_derivatives : require\n"+CAMERA+
        "void main(){vec3 c=texture2D(uCamera,vUv).rgb;"+
        "vec3 e=abs(dFdx(c))+abs(dFdy(c));"+
        "float k=smoothstep(.047,.14,max(max(e.r,e.g),e.b));"+
        "vec3 tint=mix(vec3(.20,1.,.94),vec3(.01,.27,.39),smoothstep(.48,.83,dot(c,vec3(.30,.59,.11))));"+
        "gl_FragColor=vec4(mix(c,tint,k*.87),1.);}";
    private int edgeProgram,edgePosition,edgeUv,edgeSampler,edgeTransform;
    private boolean outlines;
    private long lastFrameNanos;
    private volatile long lastNotification=-1;
    private long timestamp;
    public LiteCameraTexture(){
        int[] ids=new int[1];GLES20.glGenTextures(1,ids,0);texture=ids[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
        program=Gl.program(VERTEX,CAMERA+"void main(){gl_FragColor=texture2D(uCamera,vUv);}");
        position=GLES20.glGetAttribLocation(program,"aPos");texCoord=GLES20.glGetAttribLocation(program,"aUv");
        sampler=GLES20.glGetUniformLocation(program,"uCamera");transformUniform=GLES20.glGetUniformLocation(program,"uTex");
        surfaceTexture=new SurfaceTexture(texture);
        surfaceTexture.setOnFrameAvailableListener(t->{lastNotification=SystemClock.elapsedRealtimeNanos();pending.set(true); },new Handler(Looper.getMainLooper()));
    }
    public SurfaceTexture surfaceTexture(){return surfaceTexture;}
    public void resetFrames(){timestamp=0;lastFrameNanos=0; /* keep pending producer notification */}
    public long lastNotification(){return lastNotification;}
    public long lastImageNanos(){return lastFrameNanos==0?-1:lastFrameNanos;}
    public long timestamp(){return timestamp;}
    public boolean fresh(long now){return timestamp!=0&&now>=lastFrameNanos&&now-lastFrameNanos<1_000_000_000L;}
    private boolean enableEdges(){
        if(edgeProgram==0){
            String ext=GLES20.glGetString(GLES20.GL_EXTENSIONS);
            if(ext==null||!ext.contains("GL_OES_standard_derivatives"))edgeProgram=-1;
            else try{
                edgeProgram=Gl.program(VERTEX,EDGES);
                edgePosition=GLES20.glGetAttribLocation(edgeProgram,"aPos");
                edgeUv=GLES20.glGetAttribLocation(edgeProgram,"aUv");
                edgeSampler=GLES20.glGetUniformLocation(edgeProgram,"uCamera");
                edgeTransform=GLES20.glGetUniformLocation(edgeProgram,"uTex");
            }catch(RuntimeException failure){edgeProgram=-1;}
        }
        return edgeProgram>0;
    }
    public boolean outlines(){return outlines;}
    public boolean acquire(){
        if(pending.getAndSet(false)){
            surfaceTexture.updateTexImage();
            long next=surfaceTexture.getTimestamp();
            if(next!=0&&next!=timestamp){timestamp=next;surfaceTexture.getTransformMatrix(transform);lastFrameNanos=SystemClock.elapsedRealtimeNanos();}
        }
        return fresh(SystemClock.elapsedRealtimeNanos());
    }
    public void draw(LiteGeometry.Crop crop,boolean contours,ScanWarp warp){
        if(timestamp==0)return;
        corrected=warp!=null;
        if(corrected){
            int producer=LiteGeometry.producerRotation(transform);
            if(cached!=warp||producer!=cachedProducer){
                mesh.textureCoordinates(warp,crop,producer,gridUv);
                cached=warp;cachedProducer=producer;
            }
        }
        outlines=contours&&enableEdges();
        if(outlines)render(crop,edgeProgram,edgePosition,edgeUv,edgeSampler,edgeTransform);
        else drawCurrent(crop);
    }
    /** Draw the same real camera image, with no companion, into the current framebuffer. */
    public void drawCurrent(LiteGeometry.Crop crop){
        render(crop,program,position,texCoord,sampler,transformUniform);
    }
    private void render(LiteGeometry.Crop crop,int program,int position,int texCoord,int sampler,int transformUniform){
        if(timestamp==0)return;
        var points=corrected?grid:vertices;
        var coords=corrected?gridUv:uv;
        if(!corrected){
            int producer=LiteGeometry.producerRotation(transform);
            uv.clear();uv.put(LiteGeometry.textureCoordinates(crop,producer)).position(0);
        }
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glDepthMask(false);
        GLES20.glUseProgram(program);GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture);
        GLES20.glUniform1i(sampler,0);GLES20.glUniformMatrix4fv(transformUniform,1,false,transform,0);
        points.position(0);coords.position(0);
        GLES20.glVertexAttribPointer(position,2,GLES20.GL_FLOAT,false,0,points);
        GLES20.glVertexAttribPointer(texCoord,2,GLES20.GL_FLOAT,false,0,coords);
        GLES20.glEnableVertexAttribArray(position);GLES20.glEnableVertexAttribArray(texCoord);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,corrected?ScanMesh.size():4);
        GLES20.glDisableVertexAttribArray(position);GLES20.glDisableVertexAttribArray(texCoord);
        GLES20.glDepthMask(true);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }
}
