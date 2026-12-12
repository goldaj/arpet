package fr.arpet.app.lite;
import java.util.List;

/** A repeated set of parallel joints on a level plane gives a relative
 * height measurement. All distances in this fit are divided by lens height.
 * The pitch in metres, if learned, belongs to one session only. */
final class FloorSpacing {
    record Pattern(double nx,double nz,double pitch,double phase,double error,
                   double coverage,int joints,int adjacent,double span,double strength,long members){
        boolean includes(int i){return i>=0&&i<CAP&&(members&(1L<<i))!=0;}
    }
    private static final int CAP=36;
    private static final double MAX_SLOPE=.075;
    private final double[] nx=new double[CAP],nz=new double[CAP],x=new double[CAP],z=new double[CAP];
    private final double[] weights=new double[CAP],d=new double[CAP],w=new double[CAP];
    private final int[] original=new int[CAP],order=new int[CAP];
    private final double[] vote=new double[20];
    private final boolean[] tried=new boolean[360];
    private int size;
    private double ax,az,mass;
    private Pattern best;
    Pattern solve(GroundFlow.Frame f,List<SceneEdges.Segment> segments){
        if(f==null||segments==null||segments.size()<5||f.view()[6]<.40||f.heightMetres()<=0)return null;
        int n=0;
        for(int index=0;index<Math.min(CAP,segments.size());index++){
            var s=segments.get(index);
            double pixels=Math.hypot(s.x1()-s.x0(),s.y1()-s.y0());
            if(!(pixels>=10))continue;
            var a=GroundFlow.ground(f,s.x0(),s.y0());
            var b=GroundFlow.ground(f,s.x1(),s.y1());
            if(a==null||b==null)continue;
            double h=f.heightMetres();
            var delta=b.minus(a);
            double length=delta.length();
            if(length<.047*h)continue;
            double px=(a.x()+b.x())/(2*h),pz=(a.z()+b.z())/(2*h);
            double distance=Math.hypot(px,pz);
            if(!(distance<=1.85))continue;
            nx[n]=-delta.z()/length;nz[n]=delta.x()/length;
            x[n]=px;z[n]=pz;
            original[n]=index;
            weights[n]=Math.min(1.35,pixels/43.)/(1+.38*distance*distance);
            n++;
        }
        if(n<5)return null;
        // A single dominant family. Short fragments cannot outvote longer
        // lines simply by being numerous.
        double score=0;
        for(int i=0;i<n;i++){
            double sx=0,sz=0,m=0;
            for(int j=0;j<n;j++){
                double cross=Math.abs(nx[i]*nz[j]-nz[i]*nx[j]);
                if(cross>MAX_SLOPE)continue;
                double weight=weights[j]*(1-.62*cross*cross/(MAX_SLOPE*MAX_SLOPE));
                double signed=Math.copySign(weight,nx[i]*nx[j]+nz[i]*nz[j]);
                sx+=nx[j]*signed;sz+=nz[j]*signed;m+=weight;
            }
            if(m>score){
                score=m;double r=Math.hypot(sx,sz);
                ax=sx/r;az=sz/r;
            }
        }
        if(score<2.8)return null;
        size=0;mass=0;
        for(int j=0;j<n;j++){
            if(Math.abs(ax*nz[j]-az*nx[j])>MAX_SLOPE)continue;
            double p=ax*x[j]+az*z[j];
            int i=size++;
            while(i>0&&d[i-1]>p){d[i]=d[i-1];w[i]=w[i-1];order[i]=order[i-1];i--;}
            d[i]=p;order[i]=original[j];w[i]=weights[j];mass+=w[i];
        }
        if(size<5||d[size-1]-d[0]<.19)return null;
        // Propose pitches from pairs. Vote once per frequency bin and
        // fit phase without assuming where the closest joint should be.
        best=null;java.util.Arrays.fill(tried,false);
        for(int i=0;i<size;i++)for(int j=i+1;j<size;j++){
            double gap=d[j]-d[i];
            if(gap<.042)continue;
            if(gap>1.8)break;
            for(int k=1;k<=Math.min(9,j-i+2);k++){
                double pitch=gap/k;
                if(pitch<.042)break;
                if(pitch>.335)continue;
                int bin=(int)(14/pitch);
                if(tried[bin])continue;
                tried[bin]=true;
                tryPitch(pitch);
            }
        }
        return best;
    }
    private void tryPitch(double pitch){
        final int count=vote.length;
        java.util.Arrays.fill(vote,0);
        for(int j=0;j<size;j++){
            int u=(int)Math.floor(d[j]/pitch*count+.5);
            vote[Math.floorMod(u,count)]+=w[j];
        }
        double high=0;int peak=0;
        for(int i=0;i<count;i++){
            double m=vote[i]+.90*(vote[(i+1)%count]+vote[(i+count-1)%count])
                +.65*(vote[(i+2)%count]+vote[(i+count-2)%count])
                +.32*(vote[(i+3)%count]+vote[(i+count-3)%count]);
            if(m>high){high=m;peak=i;}
        }
        if(high<mass*.44)return;
        double phase=pitch*peak/count;
        for(int it=0;it<2;it++){
            double ss=0,sd=0,sk=0,skd=0,skk=0;
            for(int j=0;j<size;j++){
                double u=(d[j]-phase)/pitch,k=Math.rint(u);
                double a=(u-k)*(it==0?4.7:6.1);
                if(a*a>=1)continue;
                double q=w[j]*(1-a*a);
                ss+=q;sd+=q*d[j];sk+=q*k;skd+=q*k*d[j];skk+=q*k*k;
            }
            double det=ss*skk-sk*sk;
            if(det<=.2)return;
            pitch=(ss*skd-sk*sd)/det;phase=(sd-sk*pitch)/ss;
        }
        if(!(pitch>=.042&&pitch<=.335))return;
        double sum=0,square=0,low=0,highD=0;
        long members=0;
        int last=-200,adjacent=0,joints=0;
        for(int j=0;j<size;j++){
            double u=(d[j]-phase)/pitch;
            int k=(int)Math.rint(u);
            double r=u-k;
            if(Math.abs(r)>.142)continue;
            members|=1L<<order[j];
            if(k!=last){
                if(joints==0)low=d[j];
                if(k==last+1)adjacent++;
                highD=d[j];last=k;joints++;
            }
            sum+=w[j];square+=w[j]*r*r;
        }
        if(joints<5||adjacent<3||adjacent*2<joints||sum<2.55||sum<mass*.59)return;
        double span=highD-low,rms=Math.sqrt(square/sum);
        if(span<.22||rms>.086)return;
        double coverage=sum/mass,density=joints/(1+Math.rint(span/pitch));
        if(density<.54)return;
        double strength=sum*(1-rms*3)*(.5+.5*density)*(.72+.28*adjacent/(joints-1.));
        if(best==null||strength>best.strength()){
            phase-=Math.rint(phase/pitch)*pitch;
            best=new Pattern(ax,az,pitch,phase,rms,coverage,joints,adjacent,span,strength,members);
        }
    }
}
