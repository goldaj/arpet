package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.Arrays;

/** Search the visible floor for an old footprint when it has left the
 * small predicted grid. All working data belongs to one scene worker.
 * A match here is a hypothesis, never an update to the camera. */
final class ContactSearch {
    record Result(ContactPatch.Fit fit,double texture){}
    // At most 36 coarse cells either way, another 2.8 cells for
    // sub-pixel refinement and 22 * 1.30 for the patch and its taps.
    // 72 cells in each direction keeps the bilinear footprint inside.
    private static final int N=ContactPatch.N, W=144, R=36, SIDE=R+1, BATCH=9;
    private static final double STEP=ContactPatch.STEP, MID=(N-1)*.5, CENTER=(W-1)*.5;
    private final float[] plane=new float[W*W],scores=new float[SIDE*SIDE],scales=new float[SIDE*SIDE];
    private final int[] index=new int[256];
    private final float[] refs=new float[256];
    private int count;
    private float[] key;
    private void samples(double scale,int stride,int edge){
        count=0;
        for(int j=edge;j<N-edge;j+=stride){
            int z=(int)Math.round(CENTER+(j-MID)*scale);
            for(int i=edge;i<N-edge;i+=stride){
                float p=key[j*N+i];
                if(p<0)continue;
                int x=(int)Math.round(CENTER+(i-MID)*scale);
                refs[count]=p;index[count++]=z*W+x;
            }
        }
    }
    private double gather(int shift){
        int n=0;
        double a=0,aa=0,b=0,bb=0,c=0;
        for(int i=0;i<count;i++){
            double y=plane[index[i]+shift];
            if(y<0)continue;
            double x=refs[i];
            a+=x;b+=y;aa+=x*x;bb+=y*y;c+=x*y;n++;
        }
        if(n<count*.69||n<28)return -1;
        double vx=aa*n-a*a,vy=bb*n-b*b;
        if(vx<7*n*n||vy<7*n*n)return -1;
        return (n*c-a*b)/Math.sqrt(vx*vy);
    }
    private double test(double sx,double sy,double scale,int step,int edge){
        int n=0;double a=0,aa=0,b=0,bb=0,c=0;
        for(int j=edge;j<N-edge;j+=step){
            double v=CENTER+sy+scale*(j-MID);
            int k=(int)v*W;v-=(int)v;
            for(int i=edge;i<N-edge;i+=step){
                double x=key[j*N+i];
                if(x<0)continue;
                double u=CENTER+sx+scale*(i-MID);
                int ix=k+(int)u;u-=(int)u;
                double p=plane[ix],q=plane[ix+1],r=plane[ix+W],s=plane[ix+W+1];
                if(p<0||q<0||r<0||s<0)continue;
                double y=(1-v)*(p+u*(q-p))+v*(r+u*(s-r));
                a+=x;b+=y;aa+=x*x;bb+=y*y;c+=x*y;n++;
            }
        }
        if(n*step*step<.65*(N-edge*2)*(N-edge*2))return -1;
        double vx=aa*n-a*a,vy=bb*n-b*b;
        if(vx<7*n*n||vy<7*n*n)return -1;
        return (n*c-a*b)/Math.sqrt(vx*vy);
    }

    private static double read(float[] m,int side,double u,double v){
        int x=(int)u,y=(int)v,k=y*side+x;u-=x;v-=y;
        double a=m[k],b=m[k+1],c=m[k+side],d=m[k+side+1];
        if(a<0||b<0||c<0||d<0)return Double.NaN;
        return (a+u*(b-a))*(1-v)+v*(c+u*(d-c));
    }
    // The strongest gradients on parquet tend to be perpendicular
    // to the seams. Look ALONG the seams for the less repetitive grain.
    private double angleX,angleY;
    private void direction(){
        double a=0,b=0,c=0;
        for(int j=2;j<N-2;j++)for(int i=2;i<N-2;i++){
            int k=j*N+i;
            if(key[k+1]<0||key[k-1]<0||key[k+N]<0||key[k-N]<0)continue;
            double x=key[k+1]-key[k-1],z=key[k+N]-key[k-N];
            a+=x*x;b+=x*z;c+=z*z;
        }
        double t=.5*Math.atan2(2*b,a-c);
        angleX=-Math.sin(t)*3.65;angleY=Math.cos(t)*3.65;
    }
    private double details(double dx,double dy,double s){
        double ab=0,aa=0,bb=0;
        int n=0;
        for(int y=5;y<N-5;y+=2)for(int x=5;x<N-5;x+=2){
            double u=CENTER+dx+s*(x-MID),v=CENTER+dy+s*(y-MID);
            double a=read(key,N,x-angleX,y-angleY)-read(key,N,x+angleX,y+angleY);
            double b=read(plane,W,u-s*angleX,v-s*angleY)-read(plane,W,u+s*angleX,v+s*angleY);
            if(!Double.isFinite(a+b))continue;
            a=Math.min(6,Math.max(-6,a));b=Math.min(6,Math.max(-6,b));
            ab+=a*b;aa+=a*a;bb+=b*b;n++;
        }
        return n>148&&aa>3*n&&bb>3*n?ab/Math.sqrt(aa*bb):0;
    }

    // Independent second difference on a denser grid. A strong match
    // to board edges or to a slow illumination gradient is insufficient.
    private double grain(double dx,double dy,double s){
        double ab=0,aa=0,bb=0;
        int n=0;
        for(int y=5;y<N-5;y++)for(int x=5;x<N-5;x++){
            double u=CENTER+dx+s*(x-MID),v=CENTER+dy+s*(y-MID);
            double c=key[y*N+x];
            if(c<0)continue;
            double a=2*c-read(key,N,x-angleX,y-angleY)-read(key,N,x+angleX,y+angleY);
            double b=2*read(plane,W,u,v)-read(plane,W,u-s*angleX,v-s*angleY)-read(plane,W,u+s*angleX,v+s*angleY);
            if(!Double.isFinite(a+b))continue;
            a=Math.min(5,Math.max(-5,a));b=Math.min(5,Math.max(-5,b));
            ab+=a*b;aa+=a*a;bb+=b*b;n++;
        }
        return n>510&&aa>2*n&&bb>2*n?ab/Math.sqrt(aa*bb):0;
    }
    Result find(ContactPatch ref,GroundFlow.Frame frame,LivePoseFusion.Pose p){
        if(!ref.usable||frame.time()<=ref.time||frame.blurred())return null;
        key=ref.pixels;
        try{return search(ref,frame,p);}
        finally{key=null;}
    }
    private Result search(ContactPatch ref,GroundFlow.Frame frame,LivePoseFusion.Pose p){
        direction();
        Vec2 predicted=ref.target.minus(p.horizontal());
        Vec2 local=predicted;
        var basis=frame.view();
        // Centre the search on a visible area if the predicted point
        // is far away. Only measured pixels may select the winning ray.
        if(basis[6]>.4){
            Vec2 centre=new Vec2(-basis[2],-basis[10]).times(p.height()/basis[6]);
            Vec2 diff=predicted.minus(centre);
            if(diff.length()>.36)local=centre.plus(diff.unit().times(.21));
        }
        for(int j=0;j<W;j++){
            double z=local.z()+(j-CENTER)*STEP;
            for(int i=0;i<W;i++){
                double x=local.x()+(i-CENTER)*STEP;
                plane[j*W+i]=(float)ContactPatch.sample(frame,x,z,p.height());
            }
        }
        // Screen the five scales on a sparse grid. Refine only a few
        // separate maxima. Keep the runner-up to reject periodic floors.
        Arrays.fill(scores,-1);
        for(int s=-2;s<=2;s++){
            if(Thread.currentThread().isInterrupted())return null;
            double scale=1+s*.088;
            samples(scale,5,4);
            for(int z=-R,k=0;z<=R;z+=2)for(int x=-R;x<=R;x+=2,k++){
                double v=gather(z*W+x);
                if(v>scores[k]){scores[k]=(float)v;scales[k]=(float)scale;}
            }
        }
        double best=-1,second=-1,dx=0,dz=0,scale=0;
        for(int i=0;i<BATCH;i++){
            if(Thread.currentThread().isInterrupted())return null;
            int top=-1;
            double peak=.38;
            for(int k=0;k<scores.length;k++){
                if(scores[k]>peak){top=k;peak=scores[k];}
            }
            if(top<0)break;
            int x=top%SIDE*2-R,z=top/SIDE*2-R;
            for(int j=0;j<scores.length;j++){
                int a=j%SIDE*2-R-x,b=j/SIDE*2-R-z;
                if(a*a+b*b<=16)scores[j]=-1;
            }
            double ratio=scales[top];
            samples(ratio,3,3);
            int ax=x,az=z;
            double high=-1;
            for(int j=z-1;j<=z+1;j++)for(int k=x-1;k<=x+1;k++){
                double v=gather(j*W+k);
                if(v>high){high=v;ax=k;az=j;}
            }
            if(high<.35)continue;
            double u=ax,v=az,s=ratio;
            high=test(u,v,s,3,3);
            for(double rate=.5;rate>.11;rate*=.5){
                for(int axis=0;axis<3;axis++){
                    double a=axis==0?rate:0,b=axis==1?rate:0,m=axis==2?.077*rate:0;
                    double left=test(u-a,v-b,s-m,3,3),right=test(u+a,v+b,s+m,3,3);
                    if(high>=left&&high>=right)continue;
                    double sign=left>right?-1:1;
                    high=Math.max(left,right);u+=sign*a;v+=sign*b;s+=sign*m;
                }
            }
            high=test(u,v,s,2,3);
            if(high>.43)high=high*.58+details(u,v,s)*.42;
            if(high>best){second=best;best=high;dx=u;dz=v;scale=s;}
            else if(Math.hypot(u-dx,v-dz)>3)second=Math.max(second,high);
        }
        if(best>.54){
            if(Thread.currentThread().isInterrupted())return null;
            for(double rate=.45;rate>.050;rate*=.5){
                for(int axis=0;axis<3;axis++){
                    double a=axis==0?rate:0,b=axis==1?rate:0,m=axis==2?.055*rate:0;
                    double left=test(dx-a,dz-b,scale-m,2,3)*.58+details(dx-a,dz-b,scale-m)*.42;
                    double right=test(dx+a,dz+b,scale+m,2,3)*.58+details(dx+a,dz+b,scale+m)*.42;
                    if(best>=left&&best>=right)continue;
                    double sign=left>right?-1:1;
                    best=Math.max(left,right);dx+=sign*a;dz+=sign*b;scale+=sign*m;
                }
            }
        }
        if(best<.71||best-second<.095)return null;
        double texture=grain(dx,dz,scale);
        if(texture<.435)return null;
        var shift=local.minus(predicted).plus(new Vec2(dx*STEP,dz*STEP));
        var fit=new ContactPatch.Fit(shift,scale,best,best-second,ref.time);
        return new Result(fit,texture);
    }
}
