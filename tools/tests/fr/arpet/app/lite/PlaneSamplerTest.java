package fr.arpet.app.lite;
import java.nio.ByteBuffer;

/** Affine grey ramp with sentinel padding, 16:9 preview on a 4:3 image. */
public final class PlaneSamplerTest {
    private static void run(int rotation,int step){
        int w=160,h=120,stride=w*step+7;
        var plane=ByteBuffer.allocate(stride*h+8);
        plane.position(8);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)plane.put(8+y*stride+x*step,(byte)(x+y/2));
        var optics=new LiteGeometry.Optics(1280,720,rotation,.72,.405,true,true);
        var crop=LiteGeometry.crop(optics,540,1200,0);
        var sampler=new PlaneSampler(w,h,stride,step,optics,crop,16,24);
        byte[] grey=sampler.read(plane);
        for(int i=0;i<grey.length;i++){
            double x=((i%16+.5)/16-.5)*crop.x(),y=((i/16+.5)/24-.5)*crop.y();
            double a=rotation*Math.PI/180;
            double u=80+160*(Math.cos(a)*x-Math.sin(a)*y);
            double v=60-90*(Math.sin(a)*x+Math.cos(a)*y);
            if(Math.abs((grey[i]&255)-(u+v/2-1))>1.8)throw new AssertionError("crop "+rotation);
        }
        var warp=ScanWarp.fit(crop,22_000_000L,MotionFixture.orientation(-.03,.82,.08),
            MotionFixture.orientation(.03,.81,.07),32_000_000L);
        if(warp==null)throw new AssertionError("Mouvement attendu");
        // Partial last segment, odd dimensions, padded input and non-zero offset.
        var corrected=new PlaneSampler(w,h,stride,step,optics,crop,71,103);
        plane.position(8);var pixels=corrected.read(plane,warp);
        var coords=new float[2];
        for(int i=0;i<pixels.length;i++){
            warp.map((i%71+.5)/71*2-1,(i/71+.5)/103*2-1,coords,0);
            double x=coords[0]*crop.x()*.5,y=coords[1]*crop.y()*.5,a=Math.toRadians(rotation);
            double u=Math.max(.5,Math.min(w-.5,80+160*(Math.cos(a)*x-Math.sin(a)*y)));
            double v=60-90*(Math.sin(a)*x+Math.cos(a)*y);
            if(Math.abs((pixels[i]&255)-(u+v/2-1))>1.0)throw new AssertionError("scan "+rotation+" "+i);
        }
        try{sampler.read(ByteBuffer.allocate(4));throw new AssertionError("short plane");}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        for(int r=0;r<360;r+=90)for(int s=1;s<=2;s++)run(r,s);
        System.out.println("PASS YUV luma rotation, padding, stride and viewport");
    }
}
