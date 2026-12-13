package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Sparse, rotation-compensated optical flow on an assumed horizontal ground.
 * Uses a transient pair. AnchorTrack keeps up to four references in session memory.
 * A match estimates relative translation, NOT absolute location or semantic floor detection.
 */
final class GroundFlow {
    private static final int PATCH=2,SEARCH=14;
    private static final int AREA=(2*PATCH+1)*(2*PATCH+1);
    // Work space for correlation scores only. Never retain camera pixels here.
    private static final ThreadLocal<double[]> SCORES=new ThreadLocal<>();
    private static final Vec2 ZERO=new Vec2(0,0);
    record Pixel(double x,double y){}
    record Frame(int width,int height,byte[] grey,float[] view,LiteGeometry.Crop crop,
                 double heightMetres,long time,Vec2 steps,double smear,byte[] chroma,SupportPlane.Snapshot surfaces){
        Frame(int w,int h,byte[] grey,float[] view,LiteGeometry.Crop crop,double height,long t,Vec2 steps,
              double smear,byte[] chroma){
            this(w,h,grey,view,crop,height,t,steps,smear,chroma,null);
        }
        Frame withSurfaces(SupportPlane.Snapshot value){
            return surfaces==value?this:new Frame(width,height,grey,view,crop,heightMetres,time,steps,smear,chroma,value);
        }
        Frame(int w,int h,byte[] grey,float[] view,LiteGeometry.Crop crop,double height,long t,Vec2 steps,double smear){
            this(w,h,grey,view,crop,height,t,steps,smear,null);
        }
        Frame(int w,int h,byte[] grey,float[] view,LiteGeometry.Crop crop,double height,long t,Vec2 steps){
            this(w,h,grey,view,crop,height,t,steps,Double.NaN);
        }
        // Three samples of the small Y image near the centre. Unavailable
        // timing must preserve the previous behaviour, including on idle.
        boolean blurred(){return smear>30;}
        int at(int x,int y){return grey[y*width+x]&255;}
    }
    record Result(Vec2 delta,int matches,int inliers,double residual,List<ObstacleInference.Observation> obstacles,
                  List<Candidate> rays){
        Result(Vec2 delta,int matches,int inliers,double residual,List<ObstacleInference.Observation> obstacles){
            this(delta,matches,inliers,residual,obstacles,java.util.Collections.emptyList());
        }
        boolean reliable(){return delta!=null;}
        static Result none(int matches){return new Result(null,matches,0,Double.NaN,java.util.Collections.emptyList());}
    }
    record Match(int x,int y,double cost){}
    record Candidate(Vec2 delta,int x,int y,Vec2 currentGround,double cost){
        Vec2 oldRay(double nominalHeight){return currentGround.plus(delta).times(1/nominalHeight);}
        Vec2 newRay(double nominalHeight){return currentGround.times(1/nominalHeight);}
    }
    private GroundFlow(){}
    static Vec2 ground(Frame f,double x,double y){
        float[] v=f.view();
        double nx=(2*(x+.5)/f.width()-1)*f.crop().tanX();
        double ny=(2*(y+.5)/f.height()-1)*f.crop().tanY();
        double dx=v[0]*nx+v[1]*ny-v[2],dy=v[4]*nx+v[5]*ny-v[6],dz=v[8]*nx+v[9]*ny-v[10];
        if(dy>=-.16)return null;
        double t=-f.heightMetres()/dy;
        Vec2 p=new Vec2(dx*t,dz*t);
        // A 30 cm exclusion around the vertical can consume nearly all
        // the width of a portrait crop. Keep at least a third of the
        // nominal height usable on each side in a top-down view if possible.
        // Leave the original margin unchanged when the field is wide enough.
        double margin=Math.min(.30,Math.max(0,f.heightMetres()*(f.crop().tanX()-1.0/3)));
        return p.length()>=margin&&p.length()<=3.8?p:null;
    }
    static Pixel project(Frame f,Vec2 p){
        float[] v=f.view();
        double x=v[0]*p.x()+v[8]*p.z()+v[12];
        double y=v[1]*p.x()+v[9]*p.z()+v[13];
        double depth=-(v[2]*p.x()+v[10]*p.z()+v[14]);
        if(depth<.12)return null;
        return new Pixel((x/depth/f.crop().tanX()+1)*f.width()/2-.5,
            (y/depth/f.crop().tanY()+1)*f.height()/2-.5);
    }
    private static boolean inside(Frame f,int x,int y){
        return x>=PATCH&&y>=PATCH&&x<f.width()-PATCH&&y<f.height()-PATCH;
    }
    static double dotAxis(float[] a,float[] b,int k){
        return a[k]*b[k]+a[k+4]*b[k+4]+a[k+8]*b[k+8];
    }
    /** Each ray is unprojected with its own image's crop. A newer focal length
     * or preview aspect estimate must not permanently invalidate older views. */
    static boolean compatible(Frame a,Frame b){
        return a!=null&&b!=null&&a.width()==b.width()&&a.height()==b.height()
            &&validCrop(a.crop())&&validCrop(b.crop())
            &&Math.abs(a.heightMetres()-b.heightMetres())<=.005
            &&dotAxis(a.view(),b.view(),0)>=.91&&dotAxis(a.view(),b.view(),2)>=.91;
    }
    static boolean validCrop(LiteGeometry.Crop crop){
        return crop!=null&&crop.tanX()>0&&crop.tanY()>0
            &&Double.isFinite(crop.tanX())&&Double.isFinite(crop.tanY());
    }
    static Result estimate(Frame prev,Frame curr){
        return estimate(prev,curr,true);
    }
    static Result estimate(Frame prev,Frame curr,boolean nominalObstacles){
        if(!compatible(prev,curr))return Result.none(0);
        double dt=(curr.time()-prev.time())/1e9;
        if(dt<.04||dt>.55)return Result.none(0);
        Vec2 prior=curr.steps().minus(prev.steps());
        if(prior.length()>.8)prior=ZERO;
        List<Candidate> found=new ArrayList<>();
        // One textured feature per cell: limits CPU and avoids consensus from one small object.
        int gridX=5,gridY=7;
        for(int gy=0;gy<gridY;gy++)for(int gx=0;gx<gridX;gx++){
            if(Thread.currentThread().isInterrupted())return Result.none(0);
            int left=5+gx*(prev.width()-10)/gridX,right=5+(gx+1)*(prev.width()-10)/gridX;
            int bottom=5+gy*(prev.height()-10)/gridY,top=5+(gy+1)*(prev.height()-10)/gridY;
            int px=0,py=0;double best=0;
            for(int y=bottom;y<top;y+=3)for(int x=left;x<right;x+=3){
                if(ground(prev,x,y)==null)continue;
                double s=texture(prev,x,y);
                if(s>best){best=s;px=x;py=y;}
            }
            if(best<105)continue;
            Vec2 oldGround=ground(prev,px,py);
            Pixel predicted=project(curr,oldGround.minus(prior)),stationary=project(curr,oldGround);
            Match m=search(prev,px,py,curr,predicted,stationary,SEARCH);
            if(m==null)continue;
            Vec2 newGround=ground(curr,m.x(),m.y());
            if(newGround==null)continue;
            Vec2 delta=oldGround.minus(newGround);
            if(delta.length()>Math.min(.85,3.8*dt+.12))continue;
            // Reverse check near original feature. Reject an inconsistent or ambiguous patch.
            Match back=search(curr,m.x(),m.y(),prev,new Pixel(px,py),null,5);
            if(back==null||Math.hypot(back.x()-px,back.y()-py)>2.25)continue;
            found.add(new Candidate(delta,px,py,newGround,m.cost()));
        }
        if(found.size()<6)return Result.none(found.size());
        Vec2 median=median(found);
        double tolerance=.065+.16*Math.min(.5,median.length());
        List<Candidate> inliers=new ArrayList<>();
        int minX=Integer.MAX_VALUE,maxX=0,minY=Integer.MAX_VALUE,maxY=0;
        for(Candidate c:found)if(c.delta().distance(median)<=tolerance){
            inliers.add(c);minX=Math.min(minX,c.x());maxX=Math.max(maxX,c.x());
            minY=Math.min(minY,c.y());maxY=Math.max(maxY,c.y());
        }
        if(inliers.size()<6||inliers.size()<found.size()*.66
            ||maxX-minX<prev.width()*.22||maxY-minY<prev.height()*.16)return Result.none(found.size());
        Vec2 refined=median(inliers);double error=0;
        for(Candidate c:inliers){
            error+=c.delta().distance(refined);
        }
        error/=inliers.size();
        if(error>.075){
            return Result.none(found.size());
        }
        if(refined.length()<.012)refined=ZERO;
        List<ObstacleInference.Observation> obstacles=new ArrayList<>();
        if(nominalObstacles&&error<=.055&&inliers.size()>=8){
            for(Candidate c:found){
                ObstacleInference.Observation observation=ObstacleInference.infer(
                    refined,c.delta(),c.currentGround(),curr.heightMetres(),c.cost());
                if(observation!=null)obstacles.add(observation);
            }
        }
        return new Result(refined,found.size(),inliers.size(),error,java.util.Collections.unmodifiableList(obstacles),
            java.util.Collections.unmodifiableList(found));
    }
    private static Vec2 median(List<Candidate> candidates){
        double[] x=new double[candidates.size()],z=new double[x.length];
        for(int i=0;i<x.length;i++){x[i]=candidates.get(i).delta().x();z[i]=candidates.get(i).delta().z();}
        Arrays.sort(x);Arrays.sort(z);int k=x.length/2;
        return new Vec2(x.length%2==0?(x[k]+x[k-1])/2:x[k],z.length%2==0?(z[k]+z[k-1])/2:z[k]);
    }
    static double texture(Frame f,int x,int y){
        if(!inside(f,x,y))return 0;
        double xx=0,yy=0,xy=0;
        for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){
            int dx=f.at(x+i+1,y+j)-f.at(x+i-1,y+j);
            int dy=f.at(x+i,y+j+1)-f.at(x+i,y+j-1);
            xx+=dx*dx;yy+=dy*dy;xy+=dx*dy;
        }
        return (xx+yy-Math.sqrt((xx-yy)*(xx-yy)+4*xy*xy))/18;
    }
    /** A high-contrast tile can be an ambiguous reference even at a perfect score. */
    static boolean distinct(Frame f,int x,int y){
        // Never seed an origin from patches too flat to be matched on the next
        // frame. Sensor noise may produce large isolated gradients in the dark.
        int sum=0,square=0;
        for(int j=-PATCH;j<=PATCH;j++)for(int i=-PATCH;i<=PATCH;i++){
            int z=f.at(x+i,y+j);
            sum+=z;square+=z*z;
        }
        if(square-sum*sum/(double)AREA<250)return false;
        for(int j=-12;j<=12;j++)for(int i=-12;i<=12;i++){
            if(i*i+j*j>9&&cost(f,x,y,f,x+i,y+j)<.065)return false;
        }
        return true;
    }
    static double cost(Frame a,int ax,int ay,Frame b,int bx,int by){
        if(!inside(b,bx,by))return 2;
        int sa=0,sb=0,aa=0,bb=0,ab=0;
        for(int j=-PATCH;j<=PATCH;j++)for(int i=-PATCH;i<=PATCH;i++){
            int x=a.at(ax+i,ay+j),y=b.at(bx+i,by+j);
            sa+=x;sb+=y;aa+=x*x;bb+=y*y;ab+=x*y;
        }
        double n=AREA;
        double va=aa-sa*sa/n,vb=bb-sb*sb/n;
        if(va<150||vb<150)return 2;
        return 1-(ab-sa*sb/n)/Math.sqrt(va*vb);
    }
    /** Refine a verified integer match without extending its search window. */
    static Pixel subpixel(Frame a,int ax,int ay,Frame b,Match m){
        if(m.cost()<1e-7)return new Pixel(m.x(),m.y());
        double dx=parabolic(cost(a,ax,ay,b,m.x()-1,m.y()),m.cost(),cost(a,ax,ay,b,m.x()+1,m.y()));
        double dy=parabolic(cost(a,ax,ay,b,m.x(),m.y()-1),m.cost(),cost(a,ax,ay,b,m.x(),m.y()+1));
        return new Pixel(m.x()+dx,m.y()+dy);
    }
    private static double parabolic(double a,double b,double c){
        double curvature=a+c-2*b;
        if(curvature<.02||a>=2||c>=2)return 0;
        return Math.max(-.5,Math.min(.5,.5*(a-c)/curvature));
    }
    static Match search(Frame a,int ax,int ay,Frame b,Pixel p,Pixel alternate,int radius){
        if(p==null&&alternate==null)return null;
        double best=2,second=2;int bx=0,by=0;
        // Full pixel search at low resolution, bounded by two predicted windows.
        // Track the best distinct location to reject repetitive floor texture.
        int minX=b.width(),maxX=0,minY=b.height(),maxY=0;
        for(Pixel centre:new Pixel[]{p,alternate})if(centre!=null){
            minX=Math.min(minX,(int)Math.floor(centre.x()-radius));maxX=Math.max(maxX,(int)Math.ceil(centre.x()+radius));
            minY=Math.min(minY,(int)Math.floor(centre.y()-radius));maxY=Math.max(maxY,(int)Math.ceil(centre.y()+radius));
        }
        minX=Math.max(PATCH,minX);maxX=Math.min(b.width()-PATCH-1,maxX);
        minY=Math.max(PATCH,minY);maxY=Math.min(b.height()-PATCH-1,maxY);
        if(minX>maxX||minY>maxY)return null;
        int w=maxX-minX+1,n=w*(maxY-minY+1);
        double[] scores=SCORES.get();
        if(scores==null||scores.length<n){
            scores=new double[Math.min(b.width()*b.height(),Math.max(1024,2*n))];
            SCORES.set(scores);
        }
        for(int y=minY;y<=maxY;y++){
            if(Thread.currentThread().isInterrupted())return null;
            for(int x=minX;x<=maxX;x++){
                boolean near=(p!=null&&Math.abs(x-p.x())<=radius&&Math.abs(y-p.y())<=radius)
                    ||(alternate!=null&&Math.abs(x-alternate.x())<=radius&&Math.abs(y-alternate.y())<=radius);
                double v=near?cost(a,ax,ay,b,x,y):2;
                scores[(y-minY)*w+x-minX]=v;
                if(v<best){best=v;bx=x;by=y;}
            }
        }
        if(best>.24)return null;
        for(int y=minY;y<=maxY;y++)for(int x=minX;x<=maxX;x++)if((x-bx)*(x-bx)+(y-by)*(y-by)>9)
            second=Math.min(second,scores[(y-minY)*w+x-minX]);
        if(second-best<.065)return null;
        return new Match(bx,by,best);
    }
}
