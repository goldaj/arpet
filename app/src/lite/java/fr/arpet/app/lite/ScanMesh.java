package fr.arpet.app.lite;
import java.nio.FloatBuffer;

/** A single strip with degenerate joins. Only texture coordinates change.
 * The viewport, projection, recorded geometry and touch space stay still. */
public final class ScanMesh {
    private static final int COLS=12,ROWS=12;
    private static final float[] GRID=grid();
    private static float[] grid(){
        float[] data=new float[(ROWS*(COLS+1)+ROWS-1)*4];
        int i=0;
        for(int y=0;y<ROWS;y++){
            float a=2f*y/ROWS-1,b=2f*(y+1)/ROWS-1;
            if(y>0){
                // Repeat the previous bottom-right corner exactly, then
                // repeat the next top-left corner. Neither bridge is drawn.
                data[i]=data[i-2];data[i+1]=data[i-1];i+=2;
                data[i++]=-1;data[i++]=b;
            }
            for(int x=0;x<=COLS;x++){
                float s=2f*x/COLS-1;
                data[i++]=s;data[i++]=b;
                data[i++]=s;data[i++]=a;
            }
        }
        return data;
    }
    private final float[] tmp=new float[2];
    public static float[] positions(){return GRID.clone();}
    public static int size(){return GRID.length/2;}
    public void textureCoordinates(ScanWarp model,LiteGeometry.Crop crop,int producer,FloatBuffer buffer){
        var uv=LiteGeometry.textureCoordinates(crop,producer);
        buffer.clear();
        for(int i=0;i<GRID.length;i+=2){
            model.map(GRID[i],GRID[i+1],tmp,0);
            float x=.5f+.5f*tmp[0],y=.5f+.5f*tmp[1];
            buffer.put(uv[0]+x*(uv[2]-uv[0])+y*(uv[4]-uv[0]));
            buffer.put(uv[1]+x*(uv[3]-uv[1])+y*(uv[5]-uv[1]));
        }
        buffer.position(0);
    }
}
