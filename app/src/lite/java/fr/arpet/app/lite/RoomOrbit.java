package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;

/** Orthographic inspection camera, in pixels per metre. This is independent
 * of the actual camera, place coordinates and the companion's anchor. */
final class RoomOrbit {
    private double angle,tilt,zoom=1,panX,panY,radius=1,height=1;
    private double co=1,si,up=1,back,halfW,halfH,unit=1;
    private V centre=new V(0,0,0);
    private double spanX=1,spanY=1;
    private double left,right,bottom,top;
    private void include(V p){
        double x=p.x()-centre.x(),z=p.z()-centre.z();
        double u=x*co-z*si,v=(x*si+z*co)*back-(p.y()-centre.y())*up;
        left=Math.min(left,u);right=Math.max(right,u);
        bottom=Math.max(bottom,v);top=Math.min(top,v);
    }
    void reset(RoomRelief.Model m,boolean above){
        centre=m.centre();radius=m.radius();height=m.height();
        panX=panY=0;zoom=1;angle=above?0:-.52;tilt=above?Math.PI/2:.61;
        update();
        // Fit the projected measurements, not the diagonal of an empty
        // bounding box. Keep the same metre scale throughout a rotation.
        left=top=Double.POSITIVE_INFINITY;right=bottom=-left;
        for(var dot:m.points())include(dot.point());
        for(var line:m.edges()){include(line.a());include(line.b());}
        if(left<=right){
            double u=(right+left)*.5,v=(bottom+top)*.5;
            centre=centre.plus(new V(u*co+v*si*back,-v*up,-u*si+v*co*back));
            spanX=Math.max(.55,(right-left)*.5+.075);
            spanY=Math.max(.55,(bottom-top)*.5+.075);
        }else{spanX=radius;spanY=radius*back+height*.5*up;}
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
        unit=Math.max(.01,.89*zoom*Math.min(halfW/spanX,halfH/spanY));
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
