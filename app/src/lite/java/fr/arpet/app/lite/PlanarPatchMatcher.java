package fr.arpet.app.lite;

/** Floor-plane-aware patch correlation. The predicted patch is warped to the
 * current perspective rather than compared as an unchanged square of pixels.
 * Bounded search, normalized intensity and reverse check. Pure Java. */
final class PlanarPatchMatcher {
    private static final int R=2,N=(2*R+1)*(2*R+1);
    private static final double[] SCALES={1,.88,1.12};
    private static final ThreadLocal<Workspace> WORK=new ThreadLocal<>();
    record Hit(double x,double y,double cost){}
    private record Warp(double xx,double xy,double yx,double yy){}

    /** Every candidate centre is on an integer pixel. The fractional weights
     * and four neighbouring pixels relative to that centre depend only on
     * the warp, even for the final subpixel refinement. No frame is retained. */
    private static final class Workspace {
        final double[] template=new double[N],weights=new double[4*N];
        final int[] offsets=new int[N];
        double[] scores=new double[17*17];
        int left,right,bottom,top;

        void prepare(Warp w,int width,int height){
            left=bottom=0;
            right=width-2;top=height-2;
            int k=0;
            for(int j=-R;j<=R;j++)for(int i=-R;i<=R;i++){
                double dx=w.xx*i+w.xy*j,dy=w.yx*i+w.yy*j;
                int x=(int)Math.floor(dx),y=(int)Math.floor(dy);
                left=Math.max(left,-x);right=Math.min(right,width-2-x);
                bottom=Math.max(bottom,-y);top=Math.min(top,height-2-y);
                offsets[k]=x+width*y;
                double a=dx-x,b=dy-y;
                weights[4*k]=(1-b)*(1-a);
                weights[4*k+1]=(1-b)*a;
                weights[4*k+2]=b*(1-a);
                weights[4*k+3]=b*a;
                k++;
            }
        }
    }

    private PlanarPatchMatcher(){}
    static Hit match(GroundFlow.Frame old,LocalGroundAnchor.Feature f,GroundFlow.Frame current,
                     fr.arpet.core.Vec2 prior,double scalePrior,int radius){
        Workspace work=WORK.get();
        if(work==null){work=new Workspace();WORK.set(work);}
        if(!template(old,f.x(),f.y(),work.template))return null;
        Hit best=null;Warp bestWarp=null;
        // Multiple height hypotheses help when a hand moves vertically between samples.
        for(double multiplier:SCALES){
            double s=Math.max(.70,Math.min(1.30,scalePrior*multiplier));
            var center=project(old,current,f.x(),f.y(),prior,s);
            var right=project(old,current,f.x()+1,f.y(),prior,s);
            var up=project(old,current,f.x(),f.y()+1,prior,s);
            if(center==null||right==null||up==null)continue;
            Warp w=new Warp(right.x()-center.x(),up.x()-center.x(),right.y()-center.y(),up.y()-center.y());
            double determinant=w.xx*w.yy-w.xy*w.yx;
            if(determinant<.30||determinant>2.6)continue;
            Hit hit=search(work,current,center.x(),center.y(),w,radius);
            if(hit!=null&&(best==null||hit.cost()<best.cost())){best=hit;bestWarp=w;}
            if(best!=null&&best.cost()<.018)break;
        }
        if(best==null||bestWarp==null)return null;
        double det=bestWarp.xx*bestWarp.yy-bestWarp.xy*bestWarp.yx;
        Warp inverse=new Warp(bestWarp.yy/det,-bestWarp.xy/det,-bestWarp.yx/det,bestWarp.xx/det);
        if(!template(current,best.x(),best.y(),work.template))return null;
        Hit back=search(work,old,f.x(),f.y(),inverse,4);
        if(back==null||Math.hypot(back.x()-f.x(),back.y()-f.y())>1.8)return null;
        return best;
    }
    private static GroundFlow.Pixel project(GroundFlow.Frame old,GroundFlow.Frame current,
                                            double x,double y,fr.arpet.core.Vec2 prior,double scale){
        var ground=GroundFlow.ground(old,x,y);
        return ground==null?null:GroundFlow.project(current,ground.minus(prior).times(1/scale));
    }
    private static double sample(GroundFlow.Frame f,double x,double y){
        int ix=(int)Math.floor(x),iy=(int)Math.floor(y);
        if(ix<0||iy<0||ix+1>=f.width()||iy+1>=f.height())return -1;
        double a=x-ix,b=y-iy;
        return (1-b)*((1-a)*f.at(ix,iy)+a*f.at(ix+1,iy))+b*((1-a)*f.at(ix,iy+1)+a*f.at(ix+1,iy+1));
    }
    private static boolean template(GroundFlow.Frame f,double x,double y,double[] t){
        double sum=0;int k=0;
        for(int j=-R;j<=R;j++)for(int i=-R;i<=R;i++){
            double v=sample(f,x+i,y+j);if(v<0)return false;t[k++]=v;sum+=v;
        }
        double mean=sum/N,var=0;
        for(int i=0;i<N;i++){t[i]-=mean;var+=t[i]*t[i];}
        if(var<250)return false;
        double norm=Math.sqrt(var);for(int i=0;i<N;i++)t[i]/=norm;return true;
    }
    private static double cost(Workspace work,GroundFlow.Frame f,int x,int y){
        if(x<work.left||x>work.right||y<work.bottom||y>work.top)return 2;
        double sum=0,square=0,dot=0;
        int stride=f.width(),centre=x+y*stride;
        byte[] image=f.grey();
        double[] weights=work.weights;
        for(int k=0;k<N;k++){
            int p=centre+work.offsets[k],q=p+stride;
            double v=weights[4*k]*(image[p]&255)+weights[4*k+1]*(image[p+1]&255)
                +weights[4*k+2]*(image[q]&255)+weights[4*k+3]*(image[q+1]&255);
            sum+=v;square+=v*v;dot+=work.template[k]*v;
        }
        double var=square-sum*sum/N;
        return var<150?2:Math.max(0,1-dot/Math.sqrt(var));
    }
    private static Hit search(Workspace work,GroundFlow.Frame f,double cx,double cy,Warp w,int radius){
        int x0=Math.max(3,(int)Math.round(cx)-radius),x1=Math.min(f.width()-4,(int)Math.round(cx)+radius);
        int y0=Math.max(3,(int)Math.round(cy)-radius),y1=Math.min(f.height()-4,(int)Math.round(cy)+radius);
        if(x0>x1||y0>y1)return null;
        int width=x1-x0+1,count=width*(y1-y0+1);
        if(work.scores.length<count)work.scores=new double[count];
        double[] values=work.scores;
        work.prepare(w,f.width(),f.height());
        double best=2,second=2;int bx=0,by=0;
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
            if(x==x0&&Thread.currentThread().isInterrupted())return null;
            double c=cost(work,f,x,y);values[(y-y0)*width+x-x0]=c;
            if(c<best){best=c;bx=x;by=y;}
        }
        if(best>.31)return null;
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++)
            if((x-bx)*(x-bx)+(y-by)*(y-by)>9)second=Math.min(second,values[(y-y0)*width+x-x0]);
        if(second-best<.045)return null;
        if(best<1e-8)return new Hit(bx,by,best);
        double dx=parabolic(cost(work,f,bx-1,by),best,cost(work,f,bx+1,by));
        double dy=parabolic(cost(work,f,bx,by-1),best,cost(work,f,bx,by+1));
        return new Hit(bx+dx,by+dy,best);
    }
    private static double parabolic(double a,double b,double c){
        double curve=a+c-2*b;
        if(curve<.02||a>=2||c>=2)return 0;
        return Math.max(-.5,Math.min(.5,.5*(a-c)/curve));
    }
}
