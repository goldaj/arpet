package fr.arpet.app.render;

import java.util.Arrays;
import java.util.Random;

/** Deterministic, two-layer groom. Unit-radius coat envelope, no simulation or external assets.
 *  Vertices: position xyz, unit normal xyz, tone. Pure Java so geometry is testable on the JVM.
 */
final class FurGeometry {
    static final int FLOATS_PER_VERTEX=7;
    private static final double GOLDEN_ANGLE=Math.PI*(3-Math.sqrt(5));
    private FurGeometry(){}

    static float[] generate(FurQuality quality){
        int maxTriangles=2*quality.latitudes*quality.longitudes+6*(quality.undercoat+quality.guardHairs);
        Builder b=new Builder(maxTriangles*3*FLOATS_PER_VERTEX);
        for(int i=0;i<quality.latitudes;i++)for(int j=0;j<quality.longitudes;j++){
            V a=direction(i*Math.PI/quality.latitudes,j*2*Math.PI/quality.longitudes);
            V c=direction((i+1)*Math.PI/quality.latitudes,j*2*Math.PI/quality.longitudes);
            V d=direction(i*Math.PI/quality.latitudes,(j+1)*2*Math.PI/quality.longitudes);
            V e=direction((i+1)*Math.PI/quality.latitudes,(j+1)*2*Math.PI/quality.longitudes);
            skin(b,a,c,d);skin(b,d,c,e);
        }
        coat(b,quality.undercoat,false,quality);
        coat(b,quality.guardHairs,true,quality);
        return b.finish();
    }

    private static void skin(Builder b,V a,V c,V d){
        for(V n:new V[]{a,c,d}){
            // Fine, low-contrast variation instead of random flat-shaded facets.
            double shade=.84+.055*Math.sin(19*n.x+11*n.y)*Math.cos(23*n.z-9*n.x);
            b.vertex(n.times(radius(n)),n,shade);
        }
    }

    private static double radius(V n){
        // Smooth variation keeps the character recognisably spherical.
        return .865+.011*Math.sin(9*n.x+5*n.y)*Math.cos(8*n.z-4*n.y)
            +.009*Math.sin(13*n.y+7*n.z)*Math.cos(6*n.x);
    }

    private static void coat(Builder b,int count,boolean guard,FurQuality quality){
        Random random=new Random(guard?1837:412);
        for(int i=0;i<count;i++){
            // Stratified sphere coverage with jitter avoids obvious rows and evenly-spaced spikes.
            double y=1-2*(i+.5)/count;
            double phi=i*GOLDEN_ANGLE+(guard?.63:0)+(random.nextDouble()-.5)*.11;
            V n=direction(Math.acos(Math.max(-1,Math.min(1,y))),phi);
            double jitter=(random.nextDouble()-.5)*.038;
            V tangent=n.cross(Math.abs(n.y)>.94?new V(1,0,0):new V(0,1,0)).unit();
            V bitangent=n.cross(tangent).unit();
            n=n.plus(tangent.times(jitter)).plus(bitangent.times((random.nextDouble()-.5)*.038)).unit();
            tangent=n.cross(Math.abs(n.y)>.94?new V(1,0,0):new V(0,1,0)).unit();
            bitangent=n.cross(tangent).unit();

            // Keep the eye area clear; shorten the surrounding fringe rather than cut a bald hole.
            double eyeDistance=Math.hypot((Math.abs(n.x)-.34)/.30,(n.y-.14)/.32);
            double face= n.z>.52 ? smooth(.63,1.30,eyeDistance) : 1;
            double base=radius(n);
            double patch=.5+.5*Math.sin(12*n.x+8*n.z)*Math.cos(10*n.y-5*n.x);
            double length=(guard?.065:.026)+(guard?.050:.046)*random.nextDouble();
            length*=.48+.52*face;
            length*=.86+.25*patch;
            // Keep the underside short for believable contact, especially when resting.
            if(n.y<-.78)length*=.48+.52*smooth(-1,-.78,n.y);
            double width=(guard?.0024:.0045)*( .78+.70*random.nextDouble());
            // Coarser levels retain more coverage instead of leaving sparse spikes.
            if(quality==FurQuality.LOW)width*=1.6;
            else if(quality==FurQuality.MEDIUM)width*=1.2;
            V down=new V(0,-1,0).minus(n.times(-n.y));
            V flow=down.plus(tangent.times(.28*Math.sin(n.y*13+n.z*7)));
            double angle=random.nextDouble()*2*Math.PI;
            V variation=tangent.times(Math.cos(angle)).plus(bitangent.times(Math.sin(angle)));
            V bend=flow.times(.30).plus(variation.times(guard?.52:.32)).times(length);
            double tone=(guard?.92:.78)+random.nextDouble()*(guard?.30:.23)+.09*patch;
            double rootRadius=base-.004;
            double tipRadius=Math.min(.991,base+length);
            V root=n.times(rootRadius);
            V middle=n.times(rootRadius+(tipRadius-rootRadius)*.58).plus(bend.times(.30));
            V tip=within(n.times(tipRadius).plus(bend),.998);
            middle=within(middle,.99);
            V axis=tip.minus(root).unit();
            V right=axis.cross(tangent).unit();
            V front=axis.cross(right).unit();
            // Two crossed, tapered, curved ribbons give coverage from any view.
            ribbon(b,n,axis,root,middle,tip,right,width,tone);
            ribbon(b,n,axis,root,middle,tip,front,width*.76,tone*.94);
        }
    }
    private static void ribbon(Builder b,V normal,V axis,V root,V middle,V tip,V side,double width,double tone){
        V r1=within(root.plus(side.times(width)),1),r2=within(root.minus(side.times(width)),1);
        V m1=within(middle.plus(side.times(width*.48)),1),m2=within(middle.minus(side.times(width*.48)),1);
        // Keep normals radial with slight strand-direction variation for soft volume lighting.
        V midNormal=normal.plus(axis.times(.13)).unit(),tipNormal=normal.plus(axis.times(.27)).unit();
        b.vertex(r1,normal,tone*.55);b.vertex(r2,normal,tone*.55);b.vertex(m1,midNormal,tone);
        b.vertex(m1,midNormal,tone);b.vertex(r2,normal,tone*.55);b.vertex(m2,midNormal,tone);
        b.vertex(m1,midNormal,tone);b.vertex(m2,midNormal,tone);b.vertex(tip,tipNormal,tone*1.14);
    }
    private static double smooth(double a,double b,double x){double t=Math.max(0,Math.min(1,(x-a)/(b-a)));return t*t*(3-2*t);}
    private static V within(V v,double limit){double n=v.length();return n>limit?v.times(limit/n):v;}
    private static V direction(double t,double p){return new V(Math.sin(t)*Math.sin(p),Math.cos(t),Math.sin(t)*Math.cos(p));}
    private record V(double x,double y,double z){
        V plus(V v){return new V(x+v.x,y+v.y,z+v.z);}
        V minus(V v){return new V(x-v.x,y-v.y,z-v.z);}
        V times(double s){return new V(x*s,y*s,z*s);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        double length(){return Math.sqrt(x*x+y*y+z*z);}
        V unit(){double n=length();return n>1e-10?times(1/n):new V(0,1,0);}
    }
    private static final class Builder{
        private final float[] data;private int cursor;
        Builder(int size){data=new float[size];}
        void vertex(V p,V n,double tone){
            data[cursor++]=(float)p.x;data[cursor++]=(float)p.y;data[cursor++]=(float)p.z;
            data[cursor++]=(float)n.x;data[cursor++]=(float)n.y;data[cursor++]=(float)n.z;data[cursor++]=(float)tone;
        }
        float[] finish(){return cursor==data.length?data:Arrays.copyOf(data,cursor);}
    }
}
