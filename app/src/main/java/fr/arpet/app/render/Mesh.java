package fr.arpet.app.render;

import android.opengl.GLES20;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Original procedural geometry. Each vertex is position, normal, shade. No external assets. */
final class Mesh {
    private static final int STRIDE=7*4;
    private final FloatBuffer data;
    private final int count;
    private Mesh(List<Float> vertices){
        float[] a=new float[vertices.size()];for(int i=0;i<a.length;i++)a[i]=vertices.get(i);
        data=Gl.buffer(a);count=a.length/7;
    }
    private static void v(List<Float> a,float[] p,float[] n,float shade){
        for(float x:p)a.add(x);for(float x:n)a.add(x);a.add(shade);
    }
    private static float[] direction(double theta,double phi){
        return new float[]{(float)(Math.sin(theta)*Math.sin(phi)),(float)Math.cos(theta),
            (float)(Math.sin(theta)*Math.cos(phi))};
    }
    private static float[] scale(float[] a,float s){return new float[]{a[0]*s,a[1]*s,a[2]*s};}
    private static float[] add(float[] a,float[] b){return new float[]{a[0]+b[0],a[1]+b[1],a[2]+b[2]};}
    private static void triangle(List<Float> a,float[] n1,float[] n2,float[] n3,float radius,float shade){
        v(a,scale(n1,radius),n1,shade);v(a,scale(n2,radius),n2,shade);v(a,scale(n3,radius),n3,shade);
    }
    static Mesh sphere(int lat,int lon,boolean furry){
        List<Float> a=new ArrayList<>();Random random=new Random(412);
        float radius=furry?.91f:1f;
        for(int i=0;i<lat;i++)for(int j=0;j<lon;j++){
            float[] n1=direction(i*Math.PI/lat,j*2*Math.PI/lon),n2=direction((i+1)*Math.PI/lat,j*2*Math.PI/lon);
            float[] n3=direction(i*Math.PI/lat,(j+1)*2*Math.PI/lon),n4=direction((i+1)*Math.PI/lat,(j+1)*2*Math.PI/lon);
            float shade=furry?.79f+random.nextFloat()*.21f:1f;
            triangle(a,n1,n2,n3,radius,shade);triangle(a,n3,n2,n4,radius,shade);
        }
        if(furry){
            // Short tapered fur clumps on the whole sphere; capped at unit radius.
            int clumps=1050;
            for(int i=0;i<clumps;i++){
                double y=1-2*(i+.5)/clumps;
                double phi=i*Math.PI*(3-Math.sqrt(5));
                float[] n=direction(Math.acos(y),phi);
                // Leave the face unobstructed around both eyes.
                if(n[2]>.73f&&Math.abs(n[1]-.12)<.31&&Math.abs(n[0])<.68)continue;
                float[] tangent=direction(Math.PI/2,phi+Math.PI/2);
                float[] side={n[1]*tangent[2]-n[2]*tangent[1],n[2]*tangent[0]-n[0]*tangent[2],n[0]*tangent[1]-n[1]*tangent[0]};
                float width=.022f+random.nextFloat()*.025f;
                float[] root=scale(n,.895f),tip=add(scale(n,.96f+random.nextFloat()*.035f),scale(tangent,.023f));
                float shade=.68f+random.nextFloat()*.55f;
                v(a,add(root,scale(tangent,width)),n,shade);v(a,add(root,scale(tangent,-width)),n,shade);v(a,tip,n,shade*1.12f);
                v(a,add(root,scale(side,width)),n,shade);v(a,add(root,scale(side,-width)),n,shade);v(a,tip,n,shade*1.12f);
            }
        }
        return new Mesh(a);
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
