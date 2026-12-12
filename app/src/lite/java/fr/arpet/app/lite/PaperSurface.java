package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.Arrays;

/** Recover the metric ray to an unmarked horizontal A4 sheet. This
 * geometry alone cannot identify paper, nor distinguish an object of
 * the same aspect ratio and a different size. User intent is required. */
final class PaperSurface {
    static final double A=.297,B=.210;
    record Detection(long time,Vec2 ray,double height,double angle,double x,double y,
                     double aspect,double error,double contrast,int samples){
        Vec2 at(double h){return ray.times(h);}
    }
    private int[] queue=new int[0];
    private byte[] visited=new byte[0];
    private final int[] histogram=new int[256];
    private final double[] xs=new double[1024],zs=new double[1024];
    private final double[] means=new double[4];
    private GroundFlow.Frame f;
    private int width,height;
    private double fx,fy,cx,cy;
    private float[] m;
    private double px,pz,angle,a,b;

    Detection find(GroundFlow.Frame frame){
        if(frame==null||frame.blurred()||frame.view()==null||frame.view().length<11||
                frame.view()[6]<.27||!GroundFlow.validCrop(frame.crop()))return null;
        f=frame;m=f.view();width=f.width();height=f.height();
        fx=width/(2*frame.crop().tanX());fy=height/(2*frame.crop().tanY());
        cx=(width-1)*.5;cy=(height-1)*.5;
        try{return detect();}
        finally{f=null;m=null;}
    }
    private int percentile(int amount){
        int n=0;
        for(int i=255;i>=0;i--)if((n+=histogram[i])>=amount)return i;
        return 0;
    }
    private Detection detect(){
        int size=width*height;
        if(width<32||height<32||size<1000||size>160000||f.grey()==null||f.grey().length<size)return null;
        if(queue.length<size){queue=new int[size];visited=new byte[size];}
        byte[] raw=f.grey();
        Arrays.fill(histogram,0);
        for(int k=0;k<size;k++)histogram[raw[k]&255]++;
        int bright=percentile(Math.max(32,size/350));
        int base=percentile(size/2);
        if(bright<90||bright-base<20)return null;
        Detection best=null;
        // A bright wall can be brighter than the sheet. Include a lower
        // threshold and ignore any component that touches the viewport.
        int last=0;
        for(int pass=0;pass<4;pass++){
            if(Thread.currentThread().isInterrupted())return null;
            int split=switch(pass){
                case 0->(base+bright)/2;
                case 1->(base+3*bright)/4;
                case 2->(3*base+bright)/4;
                default->base+16;
            };
            if(split<65||Math.abs(last-split)<5)continue;
            last=split;
            Arrays.fill(visited,(byte)0);
            for(int k=0;k<size;k++){
                if(visited[k]!=0||(raw[k]&255)<split)continue;
                int len=1,edge=0;
                queue[0]=k;visited[k]=1;
                boolean cut=false;
                int loX=width,hiX=0,loY=height,hiY=0;
                for(int j=0;j<len;j++){
                    int p=queue[j],y=p/width,x=p-y*width;
                    if(x<loX)loX=x;if(x>hiX)hiX=x;
                    if(y<loY)loY=y;if(y>hiY)hiY=y;
                    if(x<3||x>=width-3||y<3||y>=height-3)cut=true;
                    boolean boundary=false;
                    for(int i=0;i<4;i++){
                        if((i==0&&x==0)||(i==1&&x==width-1))continue;
                        int index=p+(i==0?-1:i==1?1:i==2?-width:width);
                        if(index<0||index>=size||visited[index]!=0)continue;
                        if((raw[index]&255)<split){boundary=true;continue;}
                        visited[index]=1;queue[len++]=index;
                    }
                    if(cut||!boundary||edge>=xs.length)continue;
                    double u=(x-cx)/fx,v=(y-cy)/fy,q=m[6]-m[4]*u-m[5]*v;
                    if(q<.22){cut=true;continue;}
                    xs[edge]=(m[0]*u+m[1]*v-m[2])/q;
                    zs[edge++]=(m[8]*u+m[9]*v-m[10])/q;
                }
                if(cut||edge<28||edge>=xs.length||len<97||len>size*.52||hiX-loX<9||hiY-loY<7||
                    len<.31*(hiX-loX)*(hiY-loY)||edge>8.6*Math.sqrt(len))continue;
                if(!box(edge))continue;
                Detection found=refine();
                if(found==null)continue;
                if(best!=null&&best.ray.distance(found.ray)>.045)return null;
                if(best==null||found.error<best.error)best=found;
            }
            if(best!=null)return best;
        }
        return null;
    }

    private boolean box(int n){
        double smallest=Double.POSITIVE_INFINITY;
        for(int i=0;i<36;i++){
            double t=i*Math.PI/72,c=Math.cos(t),s=Math.sin(t);
            double left=1e9,right=-1e9,bottom=1e9,top=-1e9;
            for(int j=0;j<n;j++){
                double x=c*xs[j]+s*zs[j],z=-s*xs[j]+c*zs[j];
                if(x<left)left=x;if(x>right)right=x;
                if(z<bottom)bottom=z;if(z>top)top=z;
            }
            double area=(right-left)*(top-bottom);
            if(area>=smallest)continue;
            smallest=area;
            px=.5*(c*(left+right)-s*(top+bottom));
            pz=.5*(s*(left+right)+c*(top+bottom));
            a=.5*(right-left);b=.5*(top-bottom);angle=t;
            if(a<b){angle+=Math.PI/2;double tmp=a;a=b;b=tmp;}
        }
        return a>.049&&a<.45&&b>.031&&a>=1.08*b&&a<=1.95*b;
    }
    private double projX(double x,double z){
        double depth=m[6]-m[2]*x-m[10]*z;
        return cx+fx*(m[0]*x-m[4]+m[8]*z)/depth;
    }
    private double projY(double x,double z){
        double depth=m[6]-m[2]*x-m[10]*z;
        return cy+fy*(m[1]*x-m[5]+m[9]*z)/depth;
    }
    private double read(double x,double y){
        if(!(x>=0&&y>=0&&x<width-1&&y<height-1))return Double.NaN;
        int i=(int)x,j=(int)y;
        x-=i;y-=j;
        double l=f.at(i,j),r=f.at(i+1,j),u=f.at(i,j+1),v=f.at(i+1,j+1);
        return (l+x*(r-l))*(1-y)+(u+x*(v-u))*y;
    }
    private final double[] strip=new double[13];
    private Detection refine(){
        double rms=0,contrast=0;
        int points=0;
        for(int pass=0;pass<3;pass++){
            double c=Math.cos(angle),s=Math.sin(angle);
            double numerator=0,denominator=0;
            rms=contrast=points=0;
            for(int side=0;side<4;side++){
                boolean minor=side>=2;
                double sign=(side&1)==0?1:-1;
                double nx=sign*(minor?-s:c),nz=sign*(minor?c:s);
                double half=minor?b:a,span=minor?a:b;
                double mx=px+nx*half,mz=pz+nz*half;
                double sum=0,square=0,mean=0,count=0,ls=0,l2=0,lq=0;
                // Sample sub-pixel transitions on all four long and
                // short sides. The tangent at each sample is orthogonal
                // to the OUTWARD normal in the rectified plane.
                int target=minor?15:11;
                for(int i=0;i<target;i++){
                    double t=span*(i*2./(target-1)-1)*.77;
                    double x=mx-t*nz,z=mz+t*nx;
                    double u=projX(x,z),v=projY(x,z);
                    double du=projX(x+.003*nx,z+.003*nz)-u;
                    double dv=projY(x+.003*nx,z+.003*nz)-v;
                    double norm=Math.hypot(du,dv);
                    if(!(norm>.055))continue;
                    du*=.5/norm;dv*=.5/norm;
                    for(int k=-6;k<=6;k++)strip[k+6]=read(u+du*k,v+dv*k);
                    double inside=(strip[0]+strip[1]+strip[2])/3;
                    double outside=(strip[10]+strip[11]+strip[12])/3;
                    double diff=inside-outside,l=(inside+outside)*.5;
                    if(!(inside>78&&diff>=19))continue;
                    double best=0,at=0;
                    for(int k=2;k<10;k++){
                        if(!(strip[k]>=l&&strip[k+1]<=l))continue;
                        double grad=strip[k]-strip[k+1];
                        if(grad>best){
                            best=grad;at=.5*(k-6+(strip[k]-l)/grad);
                        }
                    }
                    if(best<diff*.078||Math.abs(at)>(pass==0?1.95:1.04))continue;
                    double delta=at*.003/norm;
                    sum+=delta;square+=at*at;mean+=diff;count++;
                    ls+=t;l2+=t*t;lq+=t*delta;
                }
                if(count<target*(pass==0?.58:.72))return null;
                means[side]=sum/count;
                numerator-=lq-ls*sum/count;denominator+=l2-ls*ls/count;
                rms+=square;contrast+=mean;points+=(int)count;
            }
            double dx=(means[0]-means[1])*.5,dz=(means[2]-means[3])*.5;
            px+=c*dx-s*dz;pz+=s*dx+c*dz;
            a+=(means[0]+means[1])*.5;b+=(means[2]+means[3])*.5;
            angle+=Math.max(-.075,Math.min(.075,numerator/denominator));
        }
        rms=Math.sqrt(rms/points);contrast/=points;
        double aspect=a*B/(b*A)-1;
        double h=(A*A+B*B)/(2*(A*a+B*b));
        if(!(rms<.46&&contrast>=26&&Math.abs(aspect)<.083&&h>=.4&&h<=2.4))return null;
        return new Detection(f.time(),new Vec2(px,pz),h,angle,(projX(px,pz)+.5)/width,
            (projY(px,pz)+.5)/height,aspect,rms,contrast,points);
    }
}
