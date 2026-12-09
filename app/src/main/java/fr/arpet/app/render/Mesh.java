package fr.arpet.app.render;

import android.opengl.GLES20;
import java.nio.FloatBuffer;

/** Immutable vertex buffer. Geometry is generated once per quality selection, never per frame. */
final class Mesh {
    private static final int STRIDE=7*4;
    private final FloatBuffer data;
    private final int count;
    private Mesh(float[] vertices){data=Gl.buffer(vertices);count=vertices.length/7;}
    static Mesh fur(FurQuality quality){return new Mesh(FurGeometry.generate(quality));}
    static Mesh sphere(int lat,int lon){
        float[] a=new float[lat*lon*6*7];int k=0;
        for(int i=0;i<lat;i++)for(int j=0;j<lon;j++){
            float[] n1=direction(i*Math.PI/lat,j*2*Math.PI/lon),n2=direction((i+1)*Math.PI/lat,j*2*Math.PI/lon);
            float[] n3=direction(i*Math.PI/lat,(j+1)*2*Math.PI/lon),n4=direction((i+1)*Math.PI/lat,(j+1)*2*Math.PI/lon);
            for(float[] n:new float[][]{n1,n2,n3,n3,n2,n4}){
                for(float x:n)a[k++]=x;for(float x:n)a[k++]=x;a[k++]=1;
            }
        }
        return new Mesh(a);
    }
    private static float[] direction(double theta,double phi){
        return new float[]{(float)(Math.sin(theta)*Math.sin(phi)),(float)Math.cos(theta),
            (float)(Math.sin(theta)*Math.cos(phi))};
    }
    void draw(int pos,int normal,int shade){
        data.position(0);GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,STRIDE,data);
        data.position(3);GLES20.glVertexAttribPointer(normal,3,GLES20.GL_FLOAT,false,STRIDE,data);
        data.position(6);GLES20.glVertexAttribPointer(shade,1,GLES20.GL_FLOAT,false,STRIDE,data);
        GLES20.glEnableVertexAttribArray(pos);GLES20.glEnableVertexAttribArray(normal);GLES20.glEnableVertexAttribArray(shade);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,count);
        GLES20.glDisableVertexAttribArray(pos);GLES20.glDisableVertexAttribArray(normal);GLES20.glDisableVertexAttribArray(shade);
    }
}
