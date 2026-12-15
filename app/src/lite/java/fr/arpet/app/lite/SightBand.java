package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.Point;
import fr.arpet.app.lite.DepthSweep.View;
import java.util.List;

/** A local far bound for rendering, including pairs awaiting a third
 * viewpoint. A compact, non-collinear cluster must agree in range. Give
 * the floor a chance to explain each small patch; never cross an edge.
 * Output is separate from fresh stereo, held layers and room samples. */
final class SightBand {
    private final SurfaceWitness.Eye reference;
    private final double span;
    int pixels;
    SightBand(View now,View other){
        reference=new SurfaceWitness.Eye(now,other);
        span=now.camera().centre().minus(other.camera().centre()).norm();
    }
    private static double support(Point p,List<Point> points){
        int n=0,checked=0;double xx=0,xy=0,yy=0,far=p.depth();
        for(var q:points){
            if(q==p||q.world().y()<.16||q.score()<.88||SceneObjects.moving(q.label())||
                p.label()!=0&&q.label()!=0&&p.label()!=q.label())continue;
            double x=q.x()-p.x(),y=q.y()-p.y();
            if(x*x+y*y>25*25||Math.abs(q.depth()-p.depth())>.05+.068*p.depth())continue;
            n++;if(q.checked())checked++;
            xx+=x*x;xy+=x*y;yy+=y*y;
            far=Math.max(far,q.depth());
        }
        if(n<(p.checked()||checked>0?2:3)||xx*yy-xy*xy<18*(xx+yy))return 0;
        return far;
    }
    int add(View view,List<Point> points,byte[] field){
        pixels=0;
        if(points.size()<3||span<.10)return 0;
        var f=view.image();var c=view.camera();var m=view.mask();
        int w=f.width(),h=f.height(),budget=2600;
        for(var p:points){
            if(p.score()<.895||p.world().y()<.20||p.depth()>2.9||SceneObjects.moving(p.label()))continue;
            double far=support(p,points);if(far<=0)continue;
            // Keep a disparity allowance as well as range variation.
            far+=.11+.065*far+1.5*far*far/(span*c.fx());
            int n=(int)Math.ceil(far/DepthMatte.STEP);if(n>124)continue;
            int tone=f.at(p.x(),p.y()),root=m==null?0:m.label(p.x(),p.y());
            if(SceneObjects.moving(root))continue;
            for(int y=Math.max(2,p.y()-12);y<=Math.min(h-3,p.y()+12);y+=2){
                for(int x=Math.max(2,p.x()-12);x<=Math.min(w-3,p.x()+12);x+=2){
                    int k=y*w+x;
                    if(field[k]!=0||Math.abs(tone-f.at(x,y))>31||
                        (y-p.y())*(y-p.y())+(x-p.x())*(x-p.x())>144||m!=null&&m.label(x,y)!=root)continue;
                    double slope=c.forward().y()+(x-c.cx())*c.right().y()/c.fx()+(y-c.cy())*c.up().y()/c.fy();
                    if(c.centre().y()+far*slope<.105)continue;
                    if(--budget<0)return pixels;
                    double q=reference.difference(x,y,p.depth(),f);
                    if(q>18)continue;
                    double back=reference.difference(x,y,far+.11,f);
                    if(back<=q+4||back>=180)continue;
                    if(slope<-.15){
                        double floor=reference.difference(x,y,-c.centre().y()/slope,f);
                        if(floor<=q+11||floor>=180&&root==0)continue;
                    }
                    for(int i=0;i<4;i++){
                        int u=x+(i&1),v=y+(i>>1),at=v*w+u;
                        if(field[at]!=0||m!=null&&m.label(u,v)!=root||Math.abs(f.at(x,y)-f.at(u,v))>27)continue;
                        field[at]=(byte)n;pixels++;
                    }
                }
            }
        }
        return pixels;
    }
}
