package fr.arpet.app.lite;

import java.nio.ByteBuffer;

/** Maps a sensor-oriented, top-down Y plane to the same bottom-up viewport
 * as the GLES preview. A 4:3 CPU stream can accompany a 16:9 preview. */
final class PlaneSampler {
    private final int width,height,stride,pixel,outputWidth,outputHeight;
    private final int[] offsets;
    private final byte[] scratch;
    private final float[] edge=new float[2];
    private final double xx,xy,yx,yy;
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
        xx=.5*(uv[2]-uv[0])*sx;xy=.5*(uv[4]-uv[0])*sx;
        yx=-.5*(uv[3]-uv[1])*sy;yy=-.5*(uv[5]-uv[1])*sy;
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
    // Interpolate sub-pixel sensor positions across short segments. Only
    // the endpoints require the perspective transform. The inner loop uses
    // 8 fractional bits for the filter and 12 for horizontal increments.
    private void corrected(byte[] grey,ScanWarp warp){
        int k=0;
        int maxX=((width-1)<<12)+2047,maxY=((height-1)<<12)+2047;
        for(int j=0;j<outputHeight;j++){
            double v=2.*(j+.5)/outputHeight-1;
            warp.map(1./outputWidth-1,v,edge,0);
            int x1=(int)((width*.5+xx*edge[0]+xy*edge[1])*4096+.5);
            int y1=(int)((height*.5+yx*edge[0]+yy*edge[1])*4096+.5);
            for(int i=0;i<outputWidth;i+=8){
                int n=Math.min(8,outputWidth-i);
                warp.map(2.*(i+n+.5)/outputWidth-1,v,edge,0);
                int x=x1,y=y1;
                x1=(int)((width*.5+xx*edge[0]+xy*edge[1])*4096+.5);
                y1=(int)((height*.5+yx*edge[0]+yy*edge[1])*4096+.5);
                int dx=(x1-x)/n,dy=(y1-y)/n;
                for(int l=0;l<n;l++,x+=dx,y+=dy){
                    int u=Math.min(maxX,Math.max(2048,x));
                    int w=Math.min(maxY,Math.max(2048,y));
                    u-=2048;w-=2048;
                    int p=(w>>12)*stride+(u>>12)*pixel;
                    int a=(u>>4)&255,b=(w>>4)&255;
                    int t=(256-a)*(scratch[p]&255)+a*(scratch[p+pixel]&255);
                    p+=stride;
                    int z=(256-a)*(scratch[p]&255)+a*(scratch[p+pixel]&255);
                    grey[k++]=(byte)(((256-b)*t+b*z+32768)>>16);
                }
            }
        }
    }
    byte[] read(ByteBuffer input){return read(input,null);}
    // Chroma only for semantic inference. Decimated 4:1 in both axes.
    // Use the very same crop and bottom-up orientation as the Y plane.
    byte[] chroma(ByteBuffer u,int ur,int up,ByteBuffer v,int vr,int vp,ScanWarp warp){
        if(outputWidth%4!=0||outputHeight%4!=0||ur<1||vr<1||up<1||vp<1)return null;
        int u0=u.position(),v0=v.position();
        byte[] out=new byte[outputWidth*outputHeight/8];
        int n=0;
        for(int j=2;j<outputHeight;j+=4)for(int i=2;i<outputWidth;i+=4){
            int x,y;
            if(warp==null){
                int p=offsets[j*outputWidth+i];
                x=(p%stride/pixel)>>1;y=(p/stride)>>1;
            }else{
                warp.map(2.*(i+.5)/outputWidth-1,2.*(j+.5)/outputHeight-1,edge,0);
                x=Math.max(0,Math.min(width/2-1,(int)((width*.5+xx*edge[0]+xy*edge[1])*.5)));
                y=Math.max(0,Math.min(height/2-1,(int)((height*.5+yx*edge[0]+yy*edge[1])*.5)));
            }
            int a=u0+y*ur+x*up,b=v0+y*vr+x*vp;
            if(a>=u.limit()||b>=v.limit())return null;
            out[n++]=u.get(a);out[n++]=v.get(b);
        }
        return out;
    }
    byte[] read(ByteBuffer input,ScanWarp warp){
        if(input.remaining()<scratch.length)throw new IllegalArgumentException("Short plane");
        input.get(scratch);
        byte[] grey=new byte[outputWidth*outputHeight];
        if(warp!=null&&width>=2&&height>=2){
            corrected(grey,warp);return grey;
        }
        for(int i=0;i<grey.length;i++){
            int p=offsets[i];
            int value=(scratch[p]&255)+(scratch[p+pixel]&255)+(scratch[p+stride]&255)+(scratch[p+stride+pixel]&255);
            grey[i]=(byte)((value+2)>>2);
        }
        return grey;
    }
}
