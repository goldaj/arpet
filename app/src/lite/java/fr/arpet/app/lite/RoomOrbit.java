package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;

/** Orthographic inspection camera, in pixels per metre. This is independent
 * of the actual camera, place coordinates and the companion's anchor. */
final class RoomOrbit {
    private double angle,tilt,zoom=1,panX,panY,radius=1,height=1;
    private double co=1,si,up=1,back,halfW,halfH,unit=1;
    private V centre=new V(0,0,0);
    void reset(RoomRelief.Model m,boolean above){
        centre=m.centre();radius=m.radius();height=m.height();
        panX=panY=0;zoom=1;angle=above?0:-.52;tilt=above?Math.PI/2:.61;
        update();
    }
    void size(int w,int h){
        halfW=w*.5;halfH=h*.5;update();
    }
    void turn(double dx,double dy){
        angle=Math.IEEEremainder(angle+dx,2*Math.PI);
        tilt=Math.max(.04,Math.min(Math.PI*.5,tilt+dy));update();
    }
    // Move the inspected world point with the pinch centroid, including
    // when the zoom limit has been reached. Avoid a jump on pointer lift.
    void move(double fromX,double fromY,double toX,double toY,double ratio){
        if(!Double.isFinite(ratio)||ratio<=0)return;
        double next=Math.max(.42,Math.min(18,zoom*ratio));ratio=next/zoom;
        panX=toX-halfW+(halfW+panX-fromX)*ratio;
        panY=toY-halfH+(halfH+panY-fromY)*ratio;zoom=next;
        update();
    }
    void focus(V p){
        double x=u(p),y=v(p);
        move(x,y,halfW,halfH,Math.max(1,Math.min(halfW,halfH)/(.94*unit)));
    }
    private void update(){
        co=Math.cos(angle);si=Math.sin(angle);up=Math.cos(tilt);back=Math.sin(tilt);
        unit=Math.max(.01,.89*zoom*Math.min(halfW/radius,halfH/(radius*back+height*.5*up)));
        double x=halfW*.8+radius*unit,y=halfH*.8+(radius*back+height*.5*up)*unit;
        panX=Math.max(-x,Math.min(x,panX));panY=Math.max(-y,Math.min(y,panY));
    }
    float u(V p){return x(p.x(),p.z());}
    float v(V p){return y(p.x(),p.y(),p.z());}
    float x(double x,double z){return (float)(halfW+panX+unit*((x-centre.x())*co-(z-centre.z())*si));}
    float y(double x,double y,double z){
        return (float)(halfH+panY+unit*(((x-centre.x())*si+(z-centre.z())*co)*back-(y-centre.y())*up));
    }
    float depth(V p){return (float)(((p.x()-centre.x())*si+(p.z()-centre.z())*co)*up+(p.y()-centre.y())*back);}
    boolean top(){return tilt>=Math.PI*.5-.001;}
    double unit(){return unit;}
    double magnification(){return zoom;}
}
