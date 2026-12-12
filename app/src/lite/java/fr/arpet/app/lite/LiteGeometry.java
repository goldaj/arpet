package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Pure projection math. World axes x=horizontal east, y=up, z=opposite north.
 *  Android's rotation matrix is row-major device-to-ENU; GLES view matrices are column-major.
 *  The ground is an assumed plane, not a sensor measurement.
 */
public final class LiteGeometry {
    private LiteGeometry(){}
    public record Optics(int width,int height,int sensorDegrees,double tanX,double tanY,boolean realtime,boolean calibrated){
        public Optics(int width,int height,int sensorDegrees,double tanX,double tanY){
            this(width,height,sensorDegrees,tanX,tanY,false,false);
        }
        public Optics {
            if(width<=0||height<=0||sensorDegrees%90!=0||
               !Double.isFinite(tanX)||!Double.isFinite(tanY)||tanX<=0||tanY<=0)
                throw new IllegalArgumentException("Invalid camera optics");
        }
    }
    /** Convert the active, centered sensor crop to an effective field of view.
     * The preview's additional aspect crop and the display crop are distinct. */
    static Optics cameraOptics(int width,int height,int degrees,boolean realtime,
            double sensorWidth,double sensorHeight,double focal,double cropX,double cropY,boolean measured){
        double aspect=width/(double)height;
        if(!(sensorWidth>0&&sensorHeight>0&&focal>0&&cropX>0&&cropY>0)||
            !Double.isFinite(sensorWidth+sensorHeight+focal+cropX+cropY))
            return new Optics(width,height,degrees,.70,.70/aspect,realtime,false);
        double tx=sensorWidth*Math.min(1,cropX)/(2*focal);
        double ty=sensorHeight*Math.min(1,cropY)/(2*focal);
        tx=Math.min(tx,ty*aspect);ty=tx/aspect;
        return new Optics(width,height,degrees,tx,ty,realtime,measured);
    }
    public record Crop(double x,double y,double tanX,double tanY,int desiredRotation){}
    public static Crop crop(Optics o,int screenWidth,int screenHeight,int displayDegrees){
        int rotation=Math.floorMod(o.sensorDegrees()+displayDegrees,360);
        boolean swap=rotation%180!=0;
        double sourceAspect=swap?(double)o.height()/o.width():(double)o.width()/o.height();
        double screenAspect=(double)screenWidth/screenHeight;
        double x=Math.min(1,screenAspect/sourceAspect),y=Math.min(1,sourceAspect/screenAspect);
        return new Crop(x,y,(swap?o.tanY():o.tanX())*x,(swap?o.tanX():o.tanY())*y,rotation);
    }
    /** The producer's transform contains GL's vertical flip and may already contain sensor rotation. */
    public static int producerRotation(float[] transform){
        double angle=Math.toDegrees(Math.atan2(-transform[1],transform[0]));
        return Math.floorMod((int)Math.round(angle/90)*90,360);
    }
    /** Input UVs of the producer transform, avoiding application of sensor rotation twice. */
    public static float[] textureCoordinates(Crop crop,int producerRotation){
        double a=Math.toRadians(crop.desiredRotation()-producerRotation),c=Math.cos(a),s=Math.sin(a);
        float[] out=new float[8];int index=0;
        for(int j=0;j<2;j++)for(int i=0;i<2;i++){
            double x=(i-.5)*crop.x(),y=(j-.5)*crop.y();
            out[index++]=(float)(.5+c*x-s*y);out[index++]=(float)(.5+s*x+c*y);
        }
        return out;
    }
    public static void projection(Crop c,float[] out,float near,float far){
        java.util.Arrays.fill(out,0);
        out[0]=(float)(1/c.tanX());out[5]=(float)(1/c.tanY());
        out[10]=-(far+near)/(far-near);out[11]=-1;out[14]=-2*far*near/(far-near);
    }
    private static double[] axis(float[] r,int deviceAxis){
        return new double[]{r[deviceAxis],r[6+deviceAxis],-r[3+deviceAxis]};
    }
    private static double[] scale(double[] v,double s){return new double[]{v[0]*s,v[1]*s,v[2]*s};}
    /** View basis uses display axes, not sensor-image axes. */
    public static void view(float[] r,int displayDegrees,Vec2 owner,double height,float[] out){
        double[] x=axis(r,0),y=axis(r,1),z=axis(r,2),right=x,up=y;
        switch(Math.floorMod(displayDegrees,360)){
            case 90: right=y;up=scale(x,-1);break;
            case 180: right=scale(x,-1);up=scale(y,-1);break;
            case 270: right=scale(y,-1);up=x;break;
            default: break;
        }
        java.util.Arrays.fill(out,0);
        for(int i=0;i<3;i++){out[i*4]=(float)right[i];out[i*4+1]=(float)up[i];out[i*4+2]=(float)z[i];}
        out[12]=(float)-(right[0]*owner.x()+right[1]*height+right[2]*owner.z());
        out[13]=(float)-(up[0]*owner.x()+up[1]*height+up[2]*owner.z());
        out[14]=(float)-(z[0]*owner.x()+z[1]*height+z[2]*owner.z());
        out[15]=1;
    }
    /** Reuse the orientation of a captured image with its solved world translation. */
    public static void viewFromBasis(float[] basis,Vec2 owner,double height,float[] out){
        System.arraycopy(basis,0,out,0,16);
        out[12]=(float)-(out[0]*owner.x()+out[4]*height+out[8]*owner.z());
        out[13]=(float)-(out[1]*owner.x()+out[5]*height+out[9]*owner.z());
        out[14]=(float)-(out[2]*owner.x()+out[6]*height+out[10]*owner.z());
        out[15]=1;
    }
    /** Centre ray intersection with y=0. Null when the phone points above/near the horizon. */
    public static Vec2 groundHit(float[] view,Vec2 owner,double height){
        double dx=-view[2],dy=-view[6],dz=-view[10];
        if(dy>=-.06||height<=0)return null;
        double t=-height/dy;
        return new Vec2(owner.x()+dx*t,owner.z()+dz*t);
    }
    /** Unproject normalized Android touch coordinates (top-left origin) onto y=0.
     * The crop is the very same one used for the camera image and 3D projection. */
    public static Vec2 groundHit(float[] view,Crop crop,Vec2 owner,double height,double x,double y){
        if(!Double.isFinite(x)||!Double.isFinite(y)||x<0||x>1||y<0||y>1||height<=0)return null;
        double nx=(2*x-1)*crop.tanX(),ny=(1-2*y)*crop.tanY();
        double dx=view[0]*nx+view[1]*ny-view[2];
        double dy=view[4]*nx+view[5]*ny-view[6];
        double dz=view[8]*nx+view[9]*ny-view[10];
        if(dy>=-.06)return null;
        double t=-height/dy;
        Vec2 result=owner.plus(new Vec2(dx*t,dz*t));
        return result.distance(owner)<=4.0?result:null;
    }
    static String outside(float[] view,Crop crop,Vec2 p,double y){
        double x=view[0]*p.x()+view[4]*y+view[8]*p.z()+view[12];
        double up=view[1]*p.x()+view[5]*y+view[9]*p.z()+view[13];
        double z=-(view[2]*p.x()+view[6]*y+view[10]*p.z()+view[14]);
        if(z<=.04)return "derrière toi";
        if(Math.abs(up)/crop.tanY()>Math.abs(x)/crop.tanX())return up>0?"plus haut":"plus bas";
        return x<0?"à gauche":"à droite";
    }
    public static boolean inView(float[] view,Crop crop,Vec2 p,double y){
        double x=view[0]*p.x()+view[4]*y+view[8]*p.z()+view[12];
        double up=view[1]*p.x()+view[5]*y+view[9]*p.z()+view[13];
        double depth=-(view[2]*p.x()+view[6]*y+view[10]*p.z()+view[14]);
        return depth>.04&&Math.abs(x)<=depth*crop.tanX()*1.08&&Math.abs(up)<=depth*crop.tanY()*1.08;
    }
}
