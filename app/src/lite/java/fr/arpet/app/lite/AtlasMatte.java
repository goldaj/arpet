package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.Arrays;

/** Build small triangles around current depth observations, using the confirmed
 * 3-D neighbourhood. Never rasterise a patch's bounding rectangle. No history
 * of its own: a held pose, delayed class or remembered object cannot add depth. */
final class AtlasMatte {
    private static final long MS=1_000_000L;
    private static final int CAP=SurfaceAtlas.CAP;
    private static final ThreadLocal<AtlasMatte> WORK=ThreadLocal.withInitial(AtlasMatte::new);
    private final double[] u=new double[CAP],v=new double[CAP],z=new double[CAP];
    private final int[] plane=new int[CAP],tone=new int[CAP],nearest=new int[8];
    private final double[] distances=new double[8];
    private final V[] points=new V[CAP];
    private final boolean[] fresh=new boolean[CAP],confirmed=new boolean[CAP];
    private int budget;
    private AtlasMatte(){}

    static int add(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model,byte[] field){
        if(model==null||model.time()!=view.camera().time()||stereo.points().isEmpty())return 0;
        return WORK.get().raster(view,stereo,model,field);
    }

    private int raster(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model model,byte[] field){
        var camera=view.camera();var f=view.image();var mask=view.mask();
        int w=f.width(),h=f.height(),n=0;
        // A checked point is triangulated on three separate exposures. It
        // can support this frame even before it qualifies for the room map.
        for(var p:stereo.points()){
            if(p.score()<.84||p.world().y()<.185||p.depth()<.24||p.depth()>5||
                    SceneObjects.moving(p.label())||mask!=null&&SceneObjects.moving(mask.label(p.x(),p.y())))continue;
            plane[n]=patch(model,p.world());
            if(!p.checked()&&(plane[n]<0||p.score()<.935))continue;
            points[n]=p.world();fresh[n]=true;confirmed[n]=false;
            if(p.checked())for(var cell:model.cloud()){
                if(!cell.floor()&&cell.sampled()==camera.time()&&squared(cell.point(),p.world())<.0081){
                    confirmed[n]=true;break;
                }
            }u[n]=p.x();v[n]=p.y();z[n]=p.depth();
            tone[n++]=f.at(p.x(),p.y());
            if(n>=CAP)break;
        }
        for(var s:model.cloud()){
            if(n>=CAP)break;
            long age=camera.time()-s.sampled();
            if(s.tone()<0||age<=0||age>1800*MS||s.hits()<2||s.point().y()<.14||s.floor()
                    ||SceneObjects.moving(s.label()))continue;
            var p=s.point().minus(camera.centre());
            double depth=p.dot(camera.forward());
            if(depth<.24||depth>5)continue;
            double x=camera.cx()+camera.fx()*p.dot(camera.right())/depth;
            double y=camera.cy()+camera.fy()*p.dot(camera.up())/depth;
            int a=(int)Math.round(x),b=(int)Math.round(y);
            if(a<1||b<1||a>=w-1||b>=h-1||mask!=null&&SceneObjects.moving(mask.label(a,b)))continue;
            int value=f.at(a,b);
            if(Math.abs(value-s.tone())>29)continue;
            int other=field[b*w+a]&255;
            if(other>0&&Math.abs(other*.025-depth)>.26+.09*depth)continue;
            plane[n]=patch(model,s.point());
            points[n]=s.point();fresh[n]=false;confirmed[n]=true;u[n]=x;v[n]=y;z[n]=depth;tone[n++]=value;
            if(n>=CAP)break;
        }
        int written=0;
        budget=3*w*h;
        for(int i=0;i<n&&budget>0;i++){
            // Each triangle has at least one vertex independently checked
            // on this exposure. The remaining vertices must agree in view.
            if(!fresh[i])continue;
            Arrays.fill(nearest,-1);Arrays.fill(distances,Double.MAX_VALUE);
            for(int j=0;j<n;j++){
                if(i==j||Math.abs(z[i]-z[j])>.24)continue;
                double du=u[j]-u[i],dv=v[j]-v[i];
                double d=du*du+dv*dv;
                if(d<3||d>2025)continue;
                double max=plane[i]>=0&&plane[i]==plane[j]?.39:.26;
                if(squared(points[i],points[j])>max*max)continue;
                // Centre the eight sectors on the cardinal and diagonal rays.
                // A tiny reprojection error near a grid axis is not a new sector.
                double au=Math.abs(du),av=Math.abs(dv);
                int sector=av<.414*au?(du>=0?0:1):au<.414*av?(dv>=0?2:3):
                    4+(du>=0?1:0)+(dv>=0?2:0);
                if(d<distances[sector]){distances[sector]=d;nearest[sector]=j;}
            }
            for(int a=0;a<8&&budget>0;a++){
                int j=nearest[a];if(j<0||fresh[j]&&j<i)continue;
                for(int b=a+1;b<8&&budget>0;b++){
                    int k=nearest[b];
                    if(k<0||fresh[k]&&k<i)continue;
                    boolean slab=plane[i]>=0&&plane[j]==plane[i]&&plane[k]==plane[i];
                    if(squared(points[j],points[k])>(slab?.39*.39:.26*.26))continue;
                    boolean horizontal=Math.max(Math.abs(points[i].y()-points[j].y()),
                        Math.abs(points[i].y()-points[k].y()))<.053;
                    int anchors=(confirmed[i]?1:0)+(confirmed[j]?1:0)+(confirmed[k]?1:0);
                    if(anchors<2||!slab&&anchors<3&&points[i].y()<.32)continue;
                    if(!horizontal&&anchors<3&&Math.min(points[i].y(),Math.min(points[j].y(),points[k].y()))<.24)continue;
                    if(!slab&&!horizontal&&Math.max(Math.abs(z[i]-z[j]),Math.abs(z[i]-z[k]))>.105)continue;
                    written+=triangle(view,field,i,j,k);
                }
            }
        }
        Arrays.fill(points,0,n,null);
        return written;
    }

    private int triangle(DepthSweep.View view,byte[] field,int a,int b,int c){
        double ax=u[a],ay=v[a],bx=u[b]-ax,by=v[b]-ay,cx=u[c]-ax,cy=v[c]-ay;
        double det=bx*cy-cx*by;
        if(Math.abs(det)<5)return 0;
        int left=(int)Math.ceil(Math.min(ax,Math.min(u[b],u[c]))),right=(int)Math.max(ax,Math.max(u[b],u[c]));
        int bottom=(int)Math.ceil(Math.min(ay,Math.min(v[b],v[c]))),top=(int)Math.max(ay,Math.max(v[b],v[c]));
        int lo=Math.min(tone[a],Math.min(tone[b],tone[c])),hi=Math.max(tone[a],Math.max(tone[b],tone[c]));
        if(hi-lo>74)return 0;
        int changed=0;var frame=view.image();int w=frame.width();
        budget-=(right-left+1)*(top-bottom+1);
        for(int y=bottom;y<=top;y++)for(int x=left;x<=right;x++){
            int ix=y*w+x;
            if(field[ix]!=0)continue;
            double rb=((x-ax)*cy-(y-ay)*cx)/det,rc=((y-ay)*bx-(x-ax)*by)/det;
            if(rb<0||rc<0||rb+rc>1)continue;
            int grey=frame.at(x,y);
            if(grey<lo-19||grey>hi+19||view.mask()!=null&&SceneObjects.moving(view.mask().label(x,y)))continue;
            double range=1/((1-rb-rc)/z[a]+rb/z[b]+rc/z[c]);
            double far=range+.058+.032*range;
            var cam=view.camera();
            double dy=cam.forward().y()+cam.right().y()*(x-cam.cx())/cam.fx()+cam.up().y()*(y-cam.cy())/cam.fy();
            if(cam.centre().y()+far*dy<.14)continue;
            field[ix]=(byte)Math.ceil(far/DepthMatte.STEP);changed++;
        }
        return changed;
    }
    private static int patch(SurfaceAtlas.Model model,V point){
        if(!model.shelves().isEmpty()){
            var pos=new fr.arpet.core.Vec2(point.x(),point.z());
            int i=0;
            for(var p:model.shelves()){
                if(Math.abs(p.height()-point.y())<.05&&p.includes(pos,-.045))return i;
                i++;
            }
        }
        return -1;
    }
    private static double squared(V a,V b){
        double x=a.x()-b.x(),y=a.y()-b.y(),z=a.z()-b.z();return x*x+y*y+z*z;
    }
}
