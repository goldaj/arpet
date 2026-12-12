package fr.arpet.app.lite;

import java.nio.ByteBuffer;

/** Maps a sensor-oriented, top-down Y plane to the same bottom-up viewport
 * as the GLES preview. A 4:3 CPU stream can accompany a 16:9 preview. */
final class PlaneSampler {
    private final int width,height,stride,pixel,outputWidth,outputHeight;
    private final int[] offsets;
    private final byte[] scratch;
    PlaneSampler(int w,int h,int rowStride,int pixelStride,LiteGeometry.Optics preview,LiteGeometry.Crop crop,
                 int outputWidth,int outputHeight){
        if(w<2||h<2||pixelStride<1||rowStride<(w-1)*pixelStride+1||outputWidth<1||outputHeight<1)
            throw new IllegalArgumentException("Invalid plane");
        width=w;height=h;stride=rowStride;pixel=pixelStride;
        this.outputWidth=outputWidth;this.outputHeight=outputHeight;
        scratch=new byte[(h-1)*stride+(w-1)*pixel+1];
        offsets=new int[outputWidth*outputHeight];
        double aspect=preview.width()/(double)preview.height();
        double source=w/(double)h;
        double sx=Math.min(1,aspect/source)*w,sy=Math.min(1,source/aspect)*h;
        // At 90°, screen right is the top of the raw sensor image.
        var uv=LiteGeometry.textureCoordinates(crop,0);
        int i=0;
        for(int y=0;y<outputHeight;y++)for(int x=0;x<outputWidth;x++){
            double u=(x+.5)/outputWidth,v=(y+.5)/outputHeight;
            double a=uv[0]+u*(uv[2]-uv[0])+v*(uv[4]-uv[0]);
            double b=uv[1]+u*(uv[3]-uv[1])+v*(uv[5]-uv[1]);
            int col=Math.max(0,Math.min(w-2,(int)Math.round(w*.5+(a-.5)*sx)-1));
            int row=Math.max(0,Math.min(h-2,(int)Math.round(h*.5+(.5-b)*sy)-1));
            offsets[i++]=row*stride+col*pixel;
        }
    }
    boolean matches(int w,int h,int row,int step){
        return w==width&&h==height&&row==stride&&step==pixel;
    }
    byte[] read(ByteBuffer input){
        if(input.remaining()<scratch.length)throw new IllegalArgumentException("Short plane");
        input.get(scratch);
        byte[] grey=new byte[outputWidth*outputHeight];
        for(int i=0;i<grey.length;i++){
            int p=offsets[i];
            int value=(scratch[p]&255)+(scratch[p+pixel]&255)+(scratch[p+stride]&255)+(scratch[p+stride+pixel]&255);
            grey[i]=(byte)((value+2)>>2);
        }
        return grey;
    }
}
