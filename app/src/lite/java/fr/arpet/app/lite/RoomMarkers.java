package fr.arpet.app.lite;

import java.util.List;

/** Lay out numbered callouts independently of the measured positions.
 * A floor and a shelf can project to the same pixel in plan view. */
final class RoomMarkers {
    private final float[] u,v,x,y;
    private static float square(float x){return x*x;}
    RoomMarkers(int count){
        u=new float[count];v=new float[count];x=new float[count];y=new float[count];
        java.util.Arrays.fill(x,Float.NaN);
    }
    void place(List<RoomRelief.Tile> targets,RoomOrbit orbit,int w,int h,float d){
        for(int i=0;i<x.length;i++){
            var p=targets.get(i).point();
            u[i]=orbit.u(p);v[i]=orbit.v(p);x[i]=Float.NaN;
        }
        for(int i=0;i<x.length;i++){
            if(u[i]<0||u[i]>w||v[i]<0||v[i]>h)continue;
            float best=Float.POSITIVE_INFINITY;
            // Search in screen space, reserving room for scale, zoom and view label.
            for(int dy=-4;dy<=4;dy++)for(int dx=-4;dx<=4;dx++){
                if(dx==0&&dy==0)continue;
                float a=u[i]+dx*26*d,b=v[i]+dy*26*d;
                if(a<15*d||b<15*d||a>w-15*d||b>h-15*d)continue;
                if(a>w-66*d&&b>h-115*d||a>w-114*d&&b<40*d||a<120*d&&b>h-50*d)continue;
                float cost=dx*dx+dy*dy+(dy<0?0:.1f);
                if(cost>=best)continue;
                for(int j=0;j<x.length;j++){
                    if(j<i&&square(x[j]-a)+square(y[j]-b)<square(25*d)){cost=Float.POSITIVE_INFINITY;break;}
                    if(square(u[j]-a)+square(v[j]-b)<square(15*d))cost+=6;
                }
                if(cost<best){best=cost;x[i]=a;y[i]=b;}
            }
        }
    }
    float x(int i){return x[i];}
    float y(int i){return y[i];}
    int pick(float px,float py,float d){
        float best=square(17*d);int index=-1;
        for(int i=0;i<x.length;i++){
            float r=square(px-x[i])+square(py-y[i]);
            if(r<best){best=r;index=i;}
        }
        return index;
    }
}
