package fr.arpet.app.render;

import android.opengl.GLES20;
import fr.arpet.app.SessionLog;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;

/** Draw on the same GL surface as the model. Upper-left UV, including off-screen
 * projections. The switch changes only visibility, never the recorded geometry. */
public final class Guides {
    private static final class Layer {
        String name;
        int color,count;
        boolean points,hidden;
        float[] xy=new float[64];
        void add(float u,float v){
            if(count+2>xy.length)xy=Arrays.copyOf(xy,xy.length*2);
            xy[count++]=u;xy[count++]=v;
        }
    }
    private final ArrayList<Layer> layers=new ArrayList<>();
    private boolean visible,recordOnly;
    private int used,width,height;
    private int program,vertex,color,size;
    private FloatBuffer vertices;
    private void init(){
        program=Gl.program("attribute vec2 aUv;uniform float uSize;void main(){gl_Position=vec4(2.*aUv.x-1.,1.-2.*aUv.y,0.,1.);gl_PointSize=uSize;}",
            "precision mediump float;uniform vec4 uColor;void main(){gl_FragColor=uColor;}");
        vertex=GLES20.glGetAttribLocation(program,"aUv");
        color=GLES20.glGetUniformLocation(program,"uColor");
        size=GLES20.glGetUniformLocation(program,"uSize");
    }
    public void begin(boolean visible,int width,int height){
        recordOnly=false;this.visible=visible;this.width=width;this.height=height;used=0;
    }
    /** Filter a diagnostic pass on screen without dropping its vertices from the log. */
    public void recordOnly(boolean hide){recordOnly=hide;}
    private Layer group(String name,int argb,boolean points){
        for(int i=0;i<used;i++){
            Layer l=layers.get(i);
            if(l.color==argb&&l.points==points&&l.name.equals(name))return l;
        }
        if(layers.size()==used)layers.add(new Layer());
        Layer l=layers.get(used++);
        l.name=name;l.color=argb;l.points=points;l.count=0;l.hidden=recordOnly;
        return l;
    }
    public void line(String layer,int argb,float u,float v,float u1,float v1){
        if(!Float.isFinite(u+v+u1+v1))return;
        Layer l=group(layer,argb,false);
        l.add(u,v);l.add(u1,v1);
    }
    public void point(String layer,int argb,float u,float v){
        if(Float.isFinite(u+v))group(layer,argb,true).add(u,v);
    }
    public void world(String layer,int argb,float[] vp,float x,float y,float z,float a,float b,float c){
        float w=vp[3]*x+vp[7]*y+vp[11]*z+vp[15],q=vp[3]*a+vp[7]*b+vp[11]*c+vp[15];
        if(w<=.04f&&q<=.04f)return;
        if(w<.04f){
            float f=(.04f-w)/(q-w);x+=(a-x)*f;y+=(b-y)*f;z+=(c-z)*f;w=.04f;
        }
        if(q<.04f){
            float f=(.04f-q)/(w-q);a+=(x-a)*f;b+=(y-b)*f;c+=(z-c)*f;q=.04f;
        }
        line(layer,argb,
            .5f+.5f*(vp[0]*x+vp[4]*y+vp[8]*z+vp[12])/w,.5f-.5f*(vp[1]*x+vp[5]*y+vp[9]*z+vp[13])/w,
            .5f+.5f*(vp[0]*a+vp[4]*b+vp[8]*c+vp[12])/q,.5f-.5f*(vp[1]*a+vp[5]*b+vp[9]*c+vp[13])/q);
    }
    public void ring(String layer,int argb,float[] vp,float x,float y,float z,float radius){
        float lastX=x+radius,lastZ=z;
        for(int i=1;i<=24;i++){
            double angle=i*Math.PI/12;
            float nextX=x+radius*(float)Math.cos(angle),nextZ=z+radius*(float)Math.sin(angle);
            world(layer,argb,vp,lastX,y,lastZ,nextX,y,nextZ);lastX=nextX;lastZ=nextZ;
        }
    }
    /** Coordinates in the local floor frame, after applying any AR anchor to vp. */
    public void pet(float[] vp,PetController.Snapshot snapshot,Vec2 owner){
        if(snapshot==null||snapshot.position()==null)return;
        float x=(float)snapshot.position().x(),z=(float)snapshot.position().z();
        PetPose pose=PetPose.from(snapshot);
        float r=(float)(PetTuning.DIAMETER*.5*pose.horizontalScale());
        float top=(float)(pose.elevation()+PetTuning.DIAMETER*pose.verticalScale());
        int gold=0xFFFFCD4B;
        ring("pet.footprint",gold,vp,x,0,z,r);
        world("pet.contact",gold,vp,x-.08f,0,z,x+.08f,0,z);
        world("pet.contact",gold,vp,x,0,z-.08f,x,0,z+.08f);
        world("pet.vertical",0xEDFFFFFF,vp,x,0,z,x,top,z);
        world("pet.heading",gold,vp,x,0,z,x+.38f*(float)Math.sin(snapshot.heading()),0,z+.38f*(float)Math.cos(snapshot.heading()));
        if(owner!=null)world("pet.owner",0xBCFFE99C,vp,x,0,z,(float)owner.x(),0,(float)owner.z());
    }
    // Some mobile drivers clamp GL_LINES to one pixel. A short set of
    // triangles makes scene contours legible against light and dark surfaces.
    private void edgeStroke(Layer layer,float halfWidth,int argb,float dash){
        // On Lite, keep the 2D observation visible in the gaps of the 3D
        // reconstruction, even when both coincide. Same two GL submissions
        // per layer, bounded scratch space and full endpoints in the log.
        int limit=dash>0?16:1;
        int count=layer.count*3*limit;
        if(vertices==null||vertices.capacity()<count)
            vertices=ByteBuffer.allocateDirect(layer.xy.length*12*limit).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vertices.clear();
        for(int j=0;j<layer.count;j+=4){
            float u=layer.xy[j],v=layer.xy[j+1],x=layer.xy[j+2],y=layer.xy[j+3];
            float dx=(x-u)*width,dy=(y-v)*height;
            float len=(float)Math.sqrt(dx*dx+dy*dy);
            if(!(len>.01f))continue;
            float a=-halfWidth*dy/(width*len),b=halfWidth*dx/(height*len);
            int n=dash>0&&len<=2*(width+height)?Math.min(limit,1+(int)(len/dash)):1;
            float step=1f/(n-.28f);
            for(int i=0;i<n;i++){
                float start=i*step,end=(i+.72f)*step;
                float u0=u+(x-u)*start,v0=v+(y-v)*start;
                float u1=i==n-1?x:u+(x-u)*end,v1=i==n-1?y:v+(y-v)*end;
                vertices.put(u0-a).put(v0-b).put(u0+a).put(v0+b).put(u1+a).put(v1+b);
                vertices.put(u0-a).put(v0-b).put(u1+a).put(v1+b).put(u1-a).put(v1-b);
            }
        }
        vertices.flip();
        GLES20.glUniform4f(color,((argb>>16)&255)/255f,((argb>>8)&255)/255f,(argb&255)/255f,(argb>>>24)/255f);
        GLES20.glVertexAttribPointer(vertex,2,GLES20.GL_FLOAT,false,0,vertices);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,vertices.remaining()/2);
    }
    public void end(){
        if(SessionLog.enabled()){
            // Packed top-left UV with subpixel precision, unsigned color bits kept as ARGB.
            // Each descriptor gives the group name, primitive, color, then vertex count.
            int n=0;
            StringBuilder description=new StringBuilder(),hidden=new StringBuilder();
            for(int i=0;i<used;i++){
                Layer l=layers.get(i);n+=l.count;
                if(l.hidden){if(hidden.length()>0)hidden.append(' ');hidden.append(l.name);}
                if(i!=0)description.append(' ');
                description.append(l.name).append('/').append(l.points?'P':'L').append('/')
                    .append(Integer.toHexString(l.color)).append('/').append(l.count/2);
            }
            int[] xy=new int[n];int k=0;
            for(int i=0;i<used;i++){
                Layer l=layers.get(i);
                for(int j=0;j<l.count;j++)xy[k++]=Math.round(l.xy[j]*10000);
            }
            SessionLog.event("geometry","visible",visible,"width",width,"height",height,
                "hidden",hidden.toString(),"layers",description.toString(),"uv1e4",xy);
        }
        if(visible&&used>0&&width>0&&height>0&&program>=0){
            if(program==0)try{init();}catch(RuntimeException error){
                program=-1;SessionLog.event("geometry.error","stage","shader");return;
            }
            GLES20.glUseProgram(program);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0);
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glDepthMask(false);
            GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glEnableVertexAttribArray(vertex);
            float scale=Math.max(1,Math.min(width,height)/540f);
            GLES20.glUniform1f(size,5.5f*scale);GLES20.glLineWidth(1.6f*scale);
            for(int i=0;i<used;i++){
                Layer l=layers.get(i);
                if(l.hidden)continue;
                if(!l.points&&l.name.startsWith("edge.")){
                    boolean image=l.name.equals("edge.image");
                    float radius=(image?.85f:1.35f)*scale,dash=image?0:14*scale;
                    edgeStroke(l,radius+.8f*scale,0x990A2332,dash);
                    edgeStroke(l,radius,l.color,dash);
                    continue;
                }
                if(vertices==null||vertices.capacity()<l.count)
                    vertices=ByteBuffer.allocateDirect(l.xy.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
                vertices.clear();vertices.put(l.xy,0,l.count);vertices.flip();
                int a=l.color;
                GLES20.glUniform4f(color,((a>>16)&255)/255f,((a>>8)&255)/255f,(a&255)/255f,(a>>>24)/255f);
                GLES20.glVertexAttribPointer(vertex,2,GLES20.GL_FLOAT,false,0,vertices);
                GLES20.glDrawArrays(l.points?GLES20.GL_POINTS:GLES20.GL_LINES,0,l.count/2);
            }
            GLES20.glDisableVertexAttribArray(vertex);GLES20.glLineWidth(1);
            GLES20.glDisable(GLES20.GL_BLEND);GLES20.glDepthMask(true);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        }
        used=0;
    }
}
