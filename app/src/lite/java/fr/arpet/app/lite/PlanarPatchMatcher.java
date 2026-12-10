package fr.arpet.app.lite;

/** Floor-plane-aware patch correlation. The predicted patch is warped to the
 * current perspective rather than compared as an unchanged square of pixels.
 * Bounded search, normalized intensity and reverse check. Pure Java. */
final class PlanarPatchMatcher {
    private static final int R=2,N=(2*R+1)*(2*R+1);
    record Hit(double x,double y,double cost){}
    private record Warp(double xx,double xy,double yx,double yy){}
    private PlanarPatchMatcher(){}
    static Hit match(GroundFlow.Frame old,LocalGroundAnchor.Feature f,GroundFlow.Frame current,
                     fr.arpet.core.Vec2 prior,double scalePrior){
        double[] template=template(old,f.x(),f.y());
        if(template==null)return null;
        Hit best=null;Warp bestWarp=null;
        // Multiple height hypotheses help when a hand moves vertically between samples.
        for(double multiplier:new double[]{1,.88,1.12}){
            double s=Math.max(.70,Math.min(1.30,scalePrior*multiplier));
            var center=project(old,current,f.x(),f.y(),prior,s);
            var right=project(old,current,f.x()+1,f.y(),prior,s);
            var up=project(old,current,f.x(),f.y()+1,prior,s);
            if(center==null||right==null||up==null)continue;
            Warp w=new Warp(right.x()-center.x(),up.x()-center.x(),right.y()-center.y(),up.y()-center.y());
            double determinant=w.xx*w.yy-w.xy*w.yx;
            if(determinant<.30||determinant>2.6)continue;
            int radius=multiplier==1?12:8;
            Hit hit=search(template,current,center.x(),center.y(),w,radius);
            if(hit!=null&&(best==null||hit.cost()<best.cost())){best=hit;bestWarp=w;}
            if(best!=null&&best.cost()<.018)break;
        }
        if(best==null||bestWarp==null)return null;
        double det=bestWarp.xx*bestWarp.yy-bestWarp.xy*bestWarp.yx;
        Warp inverse=new Warp(bestWarp.yy/det,-bestWarp.xy/det,-bestWarp.yx/det,bestWarp.xx/det);
        double[] backTemplate=template(current,best.x(),best.y());
        if(backTemplate==null)return null;
        Hit back=search(backTemplate,old,f.x(),f.y(),inverse,4);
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
    private static double[] template(GroundFlow.Frame f,double x,double y){
        double[] t=new double[N];double sum=0;int k=0;
        for(int j=-R;j<=R;j++)for(int i=-R;i<=R;i++){
            double v=sample(f,x+i,y+j);if(v<0)return null;t[k++]=v;sum+=v;
        }
        double mean=sum/N,var=0;
        for(int i=0;i<N;i++){t[i]-=mean;var+=t[i]*t[i];}
        if(var<250)return null;
        double norm=Math.sqrt(var);for(int i=0;i<N;i++)t[i]/=norm;return t;
    }
    private static double cost(double[] template,GroundFlow.Frame f,double x,double y,Warp w){
        double sum=0,square=0,dot=0;int k=0;
        for(int j=-R;j<=R;j++)for(int i=-R;i<=R;i++){
            double v=sample(f,x+w.xx*i+w.xy*j,y+w.yx*i+w.yy*j);
            if(v<0)return 2;
            sum+=v;square+=v*v;dot+=template[k++]*v;
        }
        double var=square-sum*sum/N;
        return var<150?2:Math.max(0,1-dot/Math.sqrt(var));
    }
    private static Hit search(double[] t,GroundFlow.Frame f,double cx,double cy,Warp w,int radius){
        int x0=Math.max(3,(int)Math.round(cx)-radius),x1=Math.min(f.width()-4,(int)Math.round(cx)+radius);
        int y0=Math.max(3,(int)Math.round(cy)-radius),y1=Math.min(f.height()-4,(int)Math.round(cy)+radius);
        if(x0>x1||y0>y1)return null;
        int width=x1-x0+1;double[] values=new double[width*(y1-y0+1)];
        double best=2,second=2;int bx=0,by=0;
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
            if(x==x0&&Thread.currentThread().isInterrupted())return null;
            double c=cost(t,f,x,y,w);values[(y-y0)*width+x-x0]=c;
            if(c<best){best=c;bx=x;by=y;}
        }
        if(best>.31)return null;
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++)
            if((x-bx)*(x-bx)+(y-by)*(y-by)>9)second=Math.min(second,values[(y-y0)*width+x-x0]);
        if(second-best<.045)return null;
        if(best<1e-8)return new Hit(bx,by,best);
        double dx=parabolic(cost(t,f,bx-1,by,w),best,cost(t,f,bx+1,by,w));
        double dy=parabolic(cost(t,f,bx,by-1,w),best,cost(t,f,bx,by+1,w));
        return new Hit(bx+dx,by+dy,best);
    }
    private static double parabolic(double a,double b,double c){
        double curve=a+c-2*b;
        if(curve<.02||a>=2||c>=2)return 0;
        return Math.max(-.5,Math.min(.5,.5*(a-c)/curve));
    }
}
