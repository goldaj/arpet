package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.Arrays;

/** Soft distance limit for a large person whose supporting foot may be below
 * the image. Horizontal spans are measured on the vertical plane facing the
 * camera, not on the raw screen. These broad size priors are hypotheses for
 * occlusion only. Never triangulate, steer or store a position from them. */
final class SilhouetteLimit {
    private SilhouetteLimit(){}
    static double estimate(Camera c,SceneObjects.Shape shape,SceneObjects.Mask mask,V foot){
        if(shape.label()!=SceneObjects.PERSON||shape.bottom()>mask.h()/20||
                shape.confidence()<.82||shape.pixels()<.08*mask.w()*mask.h()||
                shape.height()<.44*mask.h()||shape.width()<.14*mask.w()||
                c.up().y()<.58||Math.abs(c.right().y())>.31)return 0;
        double norm=Math.hypot(foot.x(),foot.z());
        if(norm<.48)return 0;
        double nx=foot.x()/norm,nz=foot.z()/norm;
        double[] spans=new double[shape.height()];
        int rows=0,split=0;
        double headSlope=0;
        int head=0;
        for(int y=shape.bottom();y<=shape.top();y++){
            double best=0,second=0;
            int x=shape.left();
            while(x<=shape.right()){
                if(mask.groups()[y*mask.w()+x]!=shape.id()){x++;continue;}
                int first=x++;
                while(x<=shape.right()&&mask.groups()[y*mask.w()+x]==shape.id())x++;
                if(x-first<3&&y<shape.top()-4)continue;
                V a=c.ray(first-.5,y),b=c.ray(x-.5,y);
                double za=a.x()*nx+a.z()*nz,zb=b.x()*nx+b.z()*nz;
                if(Math.min(za,zb)<.44)return 0;
                double span=Math.abs((nx*a.z()-nz*a.x())/za-(nx*b.z()-nz*b.x())/zb);
                if(span>best){second=best;best=span;}else second=Math.max(second,span);
                if(y>=shape.top()-4){
                    headSlope+=(a.y()/za+b.y()/zb)*.5;
                    head++;
                }
            }
            if(best<=0)continue;
            if(second>best*.35&&y>shape.bottom()+.28*shape.height())split++;
            spans[rows++]=best;
        }
        // Reject multiple silhouettes joined by a few rows. A single arm
        // stretched sideways cannot set the sustained breadth on its own.
        if(rows<shape.height()*.74||split>.10*rows)return 0;
        Arrays.sort(spans,0,rows);
        double wide=spans[(4*rows)/5];
        double limit=wide>.10?.56/wide:Double.POSITIVE_INFINITY;
        // A visible high contour suggests a closer object, even if the body
        // is cropped laterally. Avoid the ill-conditioned horizon and a
        // high camera. This is not a measurement of a person's height.
        double eye=c.centre().y();
        if(head>=3&&headSlope/head>.11&&eye>.45&&eye<1.6){
            limit=Math.min(limit,(1.90-eye)*head/headSlope);
        }
        if(!(limit>.34&&limit<4.2))return 0;
        return Math.max(.62,limit)/norm;
    }

    /** At a matte boundary the network is less reliable. Add depth slack
     * only there. Running out of image is not a visible silhouette edge. */
    static double edge(SceneObjects.Mask mask,int id,int x,int y){
        int w=mask.w(),i=y*w+x;
        byte[] group=mask.groups();
        for(int j=1;j<=4;j++){
            if(x>=j&&group[i-j]!=id||x+j<w&&group[i+j]!=id||
                    y>=j&&group[i-j*w]!=id||y+j<mask.h()&&group[i+j*w]!=id){
                double confidence=(mask.weights()[i]&255)/255.;
                return (5-j)*.16*(.35+1.1*(1-confidence));
            }
        }
        return 0;
    }
}
