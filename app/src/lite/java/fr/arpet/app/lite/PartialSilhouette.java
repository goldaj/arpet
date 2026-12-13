package fr.arpet.app.lite;

import java.util.Arrays;

/** Recover only small, colour-consistent parts of a moving person when
 * a single translation cannot explain the entire outline. No part feeds
 * camera tracking or persists after this projection. */
final class PartialSilhouette {
    private final int w,h,columns;
    private final int[] allowed;
    private int candidates,blocks,pixels;
    PartialSilhouette(int w,int h){
        this.w=w;this.h=h;columns=(w+7)/8;
        allowed=new int[columns*((h+7)/8)];
    }
    void begin(){candidates=blocks=pixels=0;}
    int candidates(){return candidates;}
    int blocks(){return blocks;}
    int pixels(){return pixels;}

    private static int difference(GroundFlow.Frame source,int x,int y,GroundFlow.Frame target,int u,int v){
        int w=source.width()/4;
        int a=2*((y>>2)*w+(x>>2)),b=2*((v>>2)*w+(u>>2));
        byte[] left=source.chroma(),right=target.chroma();
        return Math.abs(source.at(x,y)-target.at(u,v))
            +(Math.abs((left[a]&255)-(right[b]&255))+Math.abs((left[a+1]&255)-(right[b+1]&255)))/2;
    }

    // Only called after SilhouetteMotion checked the colour plane of both
    // captures. Keep a bit for each accepted shape, including adjacent people.
    boolean verify(DepthMatte.Layer layer,SceneObjects.Shape shape,RayTransfer map,
                   GroundFlow.Frame recent,int dx,int dy){
        if(candidates++==0)Arrays.fill(allowed,0);
        int start=blocks,id=shape.id();
        var old=layer.view().image();
        for(int by=shape.bottom()>>3;by<=shape.top()>>3;by++)for(int bx=shape.left()>>3;bx<=shape.right()>>3;bx++){
            int tested=0,hits=0,gain=0;
            int y1=Math.min(shape.top(),by*8+7),x1=Math.min(shape.right(),bx*8+7);
            for(int y=Math.max(shape.bottom(),by*8)|1;y<=y1;y+=2)
                for(int x=Math.max(shape.left(),bx*8)|1;x<=x1;x+=2){
                    int i=y*w+x,n=layer.distances()[i]&255;
                    if(n==0||layer.moving()[i]!=id)continue;
                    double range=DepthMatte.STEP*n,z=map.depth(x,y,range);
                    if(z<.13||z>255*DepthMatte.STEP)continue;
                    int a=(int)Math.floor(map.x(x,y,range,z)+.5);
                    int b=(int)Math.floor(map.y(x,y,range,z)+.5);
                    int u=a+dx,v=b+dy;
                    if(u<0||v<0||u>=w||v>=h)continue;
                    int error=difference(old,x,y,recent,u,v);
                    tested++;
                    if(error<=20)hits++;
                    // Require evidence beyond what camera motion alone explains.
                    if(a>=0&&a<w&&b>=0&&b<h)
                        gain+=Math.min(50,difference(old,x,y,recent,a,b))-Math.min(50,error);
                }
            if(hits>=7&&100*hits>=68*tested&&gain>=2*tested){
                allowed[by*columns+bx]|=1<<id;blocks++;
            }
        }
        return blocks>start;
    }

    boolean matches(int id,GroundFlow.Frame source,int x,int y,GroundFlow.Frame target,int u,int v){
        if((allowed[(y>>3)*columns+(x>>3)]&(1<<id))==0||difference(source,x,y,target,u,v)>20)return false;
        pixels++;
        return true;
    }
}
