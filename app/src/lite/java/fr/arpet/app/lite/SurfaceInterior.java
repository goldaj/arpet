package fr.arpet.app.lite;

/** Fill holes inside a measured surface, never across an edge. Buffer the
 * writes: a new pixel cannot become its own supporting depth or seed another
 * pass. Inputs are conservative far bounds in bottom-up camera coordinates. */
final class SurfaceInterior {
    private static final ThreadLocal<SurfaceInterior> WORK=ThreadLocal.withInitial(SurfaceInterior::new);
    private static final int[] DX={1,1,0,-1,-1,-1,0,1},DY={0,1,1,1,0,-1,-1,-1};
    private byte[] added=new byte[0];
    static int join(DepthSweep.View view,byte[] field){
        return WORK.get().fill(view,field);
    }
    private int fill(DepthSweep.View view,byte[] field){
        var frame=view.image();var f=frame.grey();var c=view.camera();var mask=view.mask();
        int w=frame.width(),h=frame.height();
        if(added.length!=field.length)added=new byte[field.length];else java.util.Arrays.fill(added,(byte)0);
        int pixels=0;
        for(int y=2;y<h-2;y+=3)for(int x=2;x<w-2;x+=3){
            int k=y*w+x;
            if(field[k]!=0)continue;
            int label=mask==null?0:mask.label(x,y);
            if(SceneObjects.moving(label))continue;
            int lo=256,hi=0,sides=0,n=0,at=0;
            int center=f[k]&255;
            for(int d=0;d<8;d++){
                int dx=DX[d],dy=DY[d],step=dx+dy*w;
                int limit=(d&1)==0?16:12;
                if(dx!=0)limit=Math.min(limit,dx>0?w-x-1:x);
                if(dy!=0)limit=Math.min(limit,dy>0?h-y-1:y);
                int tone=center;
                for(int r=1;r<=limit;r++){
                    int i=k+step*r,g=f[i]&255;
                    if(Math.abs(g-tone)>24||Math.abs(g-center)>34)break;
                    tone=g;
                    if(mask!=null&&mask.label(x+r*dx,y+r*dy)!=label)break;
                    int level=field[i]&255;
                    if(level==0)continue;
                    hi=Math.max(hi,level);lo=Math.min(lo,level);
                    n++;sides|=1<<d;at+=r;
                    break;
                }
            }
            if(n<3||hi>158||hi-lo>6+lo/10||at>11*n)continue;
            // Accept supports around the point, never a row of depths
            // lying to one side of it. Opposed samples may straddle a gap.
            boolean inside=true;
            for(int i=0;i<8;i++)if((((sides<<8)|sides)&(15<<i))==0){inside=false;break;}
            if(!inside)continue;
            int far=hi+2+hi/24;
            double up=c.forward().y()+(x-c.cx())*c.right().y()/c.fx()+(y-c.cy())*c.up().y()/c.fy();
            if(c.centre().y()+far*DepthMatte.STEP*up<.15)continue;
            for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){
                int q=k+i+j*w;
                if(field[q]!=0||Math.abs((f[q]&255)-center)>20||
                    mask!=null&&mask.label(x+i,y+j)!=label)continue;
                added[q]=(byte)far;pixels++;
            }
        }
        if(pixels>0)for(int i=0;i<field.length;i++)if(added[i]!=0)field[i]=added[i];
        return pixels;
    }
}
