package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Map a point in the centred exposure to the ray sampled by the moving
 * sensor. This is a geometric readout correction for a real camera, shared
 * by the raw Y plane and preview. No translation or depth is inferred here. */
public final class ScanWarp {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private final double tx,ty,dtX,dtY;
    final double xy,xz,yz;
    final long spanNs;
    private ScanWarp(LiteGeometry.Crop crop,long rows,double xy,double xz,double yz){
        int rotation=Math.floorMod(crop.desiredRotation(),360);
        this.tx=crop.tanX();this.ty=crop.tanY();
        // Raw rows advance downwards. GLES coordinates advance upwards.
        dtX=rotation==90?-1:rotation==270?1:0;
        dtY=rotation==0?-1:rotation==180?1:0;
        spanNs=Math.round(rows*(dtX!=0?crop.x():crop.y()));
        this.xy=xy;this.xz=xz;this.yz=yz;
    }
    /** Camera2 skew covers the active array. The preview and screen have
     * independent centred crops, including for a 4:3 sensor feeding 16:9. */
    static long streamSpan(Long skew,int activeRows,int cropWidth,int cropHeight,
                           int streamWidth,int streamHeight){
        if(skew==null||skew<=0||skew>100*MS||activeRows<=0||cropWidth<=0||cropHeight<=0
                ||streamWidth<=0||streamHeight<=0)return 0;
        double used=Math.min(cropHeight,cropWidth*(double)streamHeight/streamWidth);
        if(used>activeRows)return 0;
        return Math.round(skew*used/activeRows);
    }
    record Estimate(ScanWarp warp,double smear){}
    static Estimate at(ExposureHistory.Sample metadata,long stamp,long now,LitePoseSource sensors,
                       int display,LiteGeometry.Crop crop){
        if(metadata==null||metadata.start()!=stamp||metadata.exposureNs()<MS||sensors==null||crop==null)return null;
        long centre=stamp+metadata.midpointOffset(),span=16*MS;
        if(centre+span>now||now-stamp>CaptureTiming.MAX_IMAGE_AGE)return null;
        var a=sensors.sampleAt(centre-span,now);
        var b=sensors.sampleAt(centre+span,now);
        if(a==null||b==null||a.timestampNanos()!=centre-span||b.timestampNanos()!=centre+span)return null;
        float[] start=new float[16],end=new float[16];
        LiteGeometry.view(a.deviceToEnu(),display,ZERO,1,start);
        LiteGeometry.view(b.deviceToEnu(),display,ZERO,1,end);
        // Rotation of the central ray during the exposure. The unit is a
        // display pixel at 2176 pixels high, even on a different viewport.
        // This is a risk estimate. Translation and object motion are unknown.
        double chord=Math.hypot(Math.hypot(end[2]-start[2],end[6]-start[6]),end[10]-start[10]);
        double smear=1088*chord*metadata.exposureNs()/(2*span*crop.tanY());
        return new Estimate(fit(crop,metadata.rowsNs(),start,end,span*2),smear);
    }
    private static double dot(float[] a,int i,float[] b,int j){
        return a[i]*b[j]+a[i+4]*b[j+4]+a[i+8]*b[j+8];
    }
    static ScanWarp fit(LiteGeometry.Crop crop,long rows,float[] a,float[] b,long period){
        if(rows<MS||rows>55*MS||period<10*MS||period>75*MS||crop==null)return null;
        // Skew-symmetric part of R_after * transpose(R_before).
        // Keep 80% of the estimate to allow for translation, sensor
        // averaging and changes in angular speed during the exposure.
        double visible=rows*(crop.desiredRotation()%180==0?crop.y():crop.x());
        double k=.8*.25*visible/period;
        double xy=(dot(b,0,a,1)-dot(b,1,a,0))*k;
        double xz=(dot(b,0,a,2)-dot(b,2,a,0))*k;
        double yz=(dot(b,1,a,2)-dot(b,2,a,1))*k;
        double n=Math.sqrt(xy*xy+xz*xz+yz*yz);
        if(!(n>.00048&&n<.034)||dot(b,0,a,0)+dot(b,1,a,1)+dot(b,2,a,2)<2.948)return null;
        double keep=Math.min(1,Math.min(.016/n,(n-.00048)/.00065));
        return new ScanWarp(crop,rows,xy*keep,xz*keep,yz*keep);
    }
    /** Centred normalised screen positions, with corners (-1,-1) and (1,1).
     * One extra evaluation gives the time of the source row even if it
     * differs from the requested row. Reuse caller storage in both paths. */
    public void map(double u,double v,float[] out,int index){
        double x=u*tx,y=v*ty;
        double dx=xy*y-xz,dy=-xy*x-yz,dz=xz*x+yz*y;
        double t=dtX*u+dtY*v;
        double s=1/(1+dz*t);
        t=(dtX*(x+dx*t)/tx+dtY*(y+dy*t)/ty)*s;
        s=1/(1+dz*t);
        out[index]=(float)((x+dx*t)*s/tx);
        out[index+1]=(float)((y+dy*t)*s/ty);
    }
}
