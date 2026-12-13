package fr.arpet.app.lite;

import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;

/** A weak preference among already walkable destinations. A recently framed
 * patch is neither a measured support nor an order to walk or face the lens.
 * Keeps a short history of planes, never camera pixels. */
final class SeenFloor {
    private static final long MS=1_000_000L;
    private static final int CAPACITY=12;
    private static final double R=PetTuning.DIAMETER*.5;
    private final float[][] views=new float[CAPACITY][16];
    private final double[] tx=new double[CAPACITY],ty=new double[CAPACITY];
    private int next,count;
    private long last=-1;

    void clear(){count=next=0;last=-1;}
    void observe(float[] view,LiteGeometry.Crop crop,long at,boolean enabled){
        if(!enabled||at<=0){clear();return;}
        if(at<last||at-last>425*MS)clear();
        if(last>=0&&at-last<115*MS)return;
        System.arraycopy(view,0,views[next],0,16);
        tx[next]=crop.tanX();
        ty[next]=crop.tanY();
        next=(next+1)%CAPACITY;
        count=Math.min(count+1,CAPACITY);
        last=at;
    }
    int samples(){return count;}

    double coverage(Vec2 point){
        if(count<3)return 0;
        double total=0;
        double x=point.x(),z=point.z();
        for(int i=0;i<count;i++){
            float[] v=views[i];
            double d=-(v[2]*x+v[6]*R+v[10]*z+v[14]);
            if(d<=R)continue;
            double dx=d*tx[i]-Math.abs(v[0]*x+v[4]*R+v[8]*z+v[12]);
            double dy=d*ty[i]-Math.abs(v[1]*x+v[5]*R+v[9]*z+v[13]);
            double margin=Math.min(dx,dy);
            total+=Math.max(0,Math.min(1,(margin+.12)/.47));
        }
        return total/count;
    }
}
