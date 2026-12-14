package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** A small, volatile cloud anchored in the current Lite frame. No semantics
 * can create a surface. A cell needs a spatial baseline and repeat evidence.
 * Navigation uses a compact read-only projection of the cloud. */
final class SurfaceAtlas {
    private static final long MS=1_000_000L;
    static final int CAP=1280;
    private static final double STEP=.115;
    record Surfel(V point,int label,int hits,long seen,boolean floor,int tone,long sampled){
        Surfel(V point,int label,int hits,long seen,boolean floor){this(point,label,hits,seen,floor,-1,-1);}
    }
    record Block(Vec2 at,double width,double bottom,double top,int label,long seen){}
    record Patch(Vec2 centre,Vec2 axis,double span,double depth,double height,int label,int points,long seen,
                 long tiles,float[] rim){
        Patch(Vec2 centre,Vec2 axis,double span,double depth,double height,int label,int points,long seen){
            this(centre,axis,span,depth,height,label,points,seen,-1L,outline(-1L));
        }
        boolean includes(Vec2 p,double margin){
            return includes(p.x(),p.z(),margin);
        }
        boolean includes(double px,double pz,double margin){
            double x=px-centre.x(),z=pz-centre.z();
            double a=x*axis.x()+z*axis.z(),b=z*axis.x()-x*axis.z();
            if(Math.abs(a)>span/2-margin||Math.abs(b)>depth/2-margin)return false;
            int k=Math.max(0,Math.min(7,(int)(8*a/span+4)));
            int j=Math.max(0,Math.min(7,(int)(8*b/depth+4)));
            return (tiles&(1L<<(j*8+k)))!=0;
        }
        private static boolean filled(long v,int x,int y){
            return x>=0&&y>=0&&x<8&&y<8&&(v&(1L<<(8*y+x)))!=0;
        }
        // Contiguous sections of the boundary, including inner holes,
        // expressed in local coordinates so the map and overlay agree.
        static float[] outline(long tiles){
            var lines=new float[4*8*9*2];int n=0;
            for(int d=0;d<2;d++)for(int j=0;j<=8;j++){
                int start=-1;
                for(int i=0;i<=8;i++){
                    boolean line=i<8&&(d==0?filled(tiles,i,j-1)!=filled(tiles,i,j):
                        filled(tiles,j-1,i)!=filled(tiles,j,i));
                    if(line){if(start<0)start=i;continue;}
                    if(start<0)continue;
                    float a=start*.125f-.5f,b=i*.125f-.5f,z=j*.125f-.5f;
                    lines[n++]=d==0?a:z;lines[n++]=d==0?z:a;
                    lines[n++]=d==0?b:z;lines[n++]=d==0?z:b;
                    start=-1;
                }
            }
            return java.util.Arrays.copyOf(lines,n);
        }
    }
    record Model(long time,List<Surfel> cloud,List<Vec2> floor,List<Block> blocks,List<Patch> shelves,
                 int waiting,int retired,int conflicts,RoomVolumes.Layout layout,List<Surfel> recent){
        Model(long time,List<Surfel> cloud,List<Vec2> floor,List<Block> blocks,List<Patch> shelves,
              int waiting,int retired,int conflicts){
            this(time,cloud,floor,blocks,shelves,waiting,retired,conflicts,RoomVolumes.build(cloud,floor,blocks,shelves),Collections.emptyList());
        }
        static final Model EMPTY=new Model(0,Collections.emptyList(),Collections.emptyList(),
            Collections.emptyList(),Collections.emptyList(),0,0,0);
        double support(Vec2 p){return RoomVolumes.support(floor,p);}
        // A visible horizontal slab and clear ground underneath it are
        // separate observations. Never invite the pet onto a bounding box.
        boolean shelter(Patch p){
            if(!p.includes(p.centre(),0)||p.label()!=SceneObjects.TABLE||p.height()<.765||p.height()>1.35
                    ||p.span()<.57||p.depth()<.46||support(p.centre())<.59)return false;
            for(var b:layout.occupied())if(b.at().distance(p.centre())<.32+b.width())return false;
            int near=0;
            for(var s:cloud)if(Math.abs(s.point().y()-p.height())<.055&&
                sq(s.point().x()-p.centre().x())+sq(s.point().z()-p.centre().z())<.078)near++;
            if(near<3)return false;
            return true;
        }
        private static double sq(double x){return x*x;}
    }
    private static final class Cell {
        V p,view,clearView;
        long seen=-1,cleared,labelTime=-1;
        int hits,label,votes,tone=-1;
        long sampled=-1;
        boolean verified;
        Cell(V p){this.p=p;}
        boolean active(){return hits>=2&&verified;}
        void observe(V point,Camera c,int type,boolean checked){
            if(seen==c.time()){
                // The first sample of this voxel may be a two-view match.
                // Keep stronger evidence without inventing a second visit.
                verified|=checked;
                if(checked&&SceneObjects.fixed(type))vote(type,c.time());
                return;
            }
            double weight=1./Math.min(5,hits+1);
            p=p.times(1-weight).plus(point.times(weight));
            if(view==null||view.minus(c.centre()).norm()>=.055){
                view=c.centre();hits=Math.min(50,hits+1);
                if(SceneObjects.fixed(type))vote(type,c.time());
            }
            verified|=checked;
            seen=c.time();clearView=null;
        }
        boolean vote(int type,long stamp){
            if(stamp<=labelTime)return false;
            labelTime=stamp;
            if(label==0||label==type){label=type;votes=Math.min(6,votes+1);}
            else if(--votes<=0){label=type;votes=1;}
            return true;
        }
        int type(){return votes>=2?label:0;}
        boolean floor(){return Math.abs(p.y())<=.065;}
    }
    private final HashMap<Long,Cell> cells=new HashMap<>();
    private int retired,conflicts;
    SpatialLearning learning;
    private long time=-1;
    void clear(){cells.clear();retired=conflicts=0;time=-1;}
    private static long key(V v){
        int x=(int)Math.round(v.x()/STEP),y=(int)Math.round(v.y()/.09),z=(int)Math.round(v.z()/STEP);
        return (long)(x&0xffffff)<<40|(long)(z&0xffffff)<<16|(y&0xffff);
    }

    /** A supported view can only age the existing evidence. Preserve the
     * last actual observation time even while the pose solver is at rest. */
    Model hold(Camera c){
        return update(c,new DepthSweep.Result(Collections.emptyList(),0,0,0,-1),Collections.emptyList());
    }
    Model update(Camera c,DepthSweep.Result stereo,List<SceneTracks.Line> lines){
        return update(c,stereo,lines,null);
    }
    Model update(Camera c,DepthSweep.Result stereo,List<SceneTracks.Line> lines,GroundFlow.Frame frame){
        if(time>=0&&(c.time()<=time||c.time()-time>2_000*MS))clear();
        time=c.time();
        ArrayList<V> positive=new ArrayList<>();
        for(var p:stereo.points()){
            if(learning!=null?!learning.usable(stereo,p):p.score()<.81||SceneObjects.moving(p.label())||!p.checked()&&p.score()<.93)continue;
            Cell sample=observe(p.world(),c,p.label(),p.checked());
            if(sample!=null&&frame!=null&&p.checked()&&sample.sampled!=c.time()){
                sample.tone=frame.at(p.x(),p.y());sample.sampled=c.time();
            }
            if(p.checked()&&Math.abs(p.world().y())<=.055)positive.add(p.world());
        }
        // Strong line tracks add details on thin uprights and table rims.
        for(var line:lines){
            double[] p=line.xyz();
            if(p==null||p.length!=6||!(line.views()>=4&&line.residualPx()<.85&&line.parallaxDeg()>5.5))continue;
            V a=new V(p[0],p[1],p[2]),b=new V(p[3],p[4],p[5]);
            double length=a.minus(b).norm();
            if(!(length>.10&&length<3.6))continue;
            int n=(int)Math.ceil(length/.105);
            for(int i=0;i<=n;i++)observe(a.plus(b.minus(a).times((double)i/n)),c,0,true);
        }
        prune(c,positive);
        return snapshot();
    }
    /** A label can withdraw a tentative observation of the same exposure.
     * Do not erase established surfaces or later independent measurements. */
    int exclude(DepthSweep.View source,DepthSweep.Result stereo){
        var mask=source.mask();
        if(mask==null||!mask.hasMotion())return 0;
        int count=0;
        for(var point:stereo.points()){
            if(!SceneObjects.moving(mask.label(point.x(),point.y())))continue;
            long id=key(point.world());
            var cell=cells.get(id);
            if(cell!=null&&cell.seen==source.camera().time()&&cell.hits<=2&&cell.type()==0&&!cell.floor()){
                cells.remove(id);count++;
            }
        }
        return count;
    }
    // A class arriving after stereo may tag an existing sample. It cannot
    // generate a hit, change its geometry, resurrect a cell or refresh seen.
    int annotate(DepthSweep.View source,DepthSweep.Result stereo){
        var mask=source.mask();
        if(mask==null||mask.objects().isEmpty())return 0;
        long stamp=source.camera().time();
        int labelled=0;
        for(var p:stereo.points()){
            if(!p.checked()||p.world().y()<.11)continue;
            int k=p.y()*mask.w()+p.x(),id=mask.groups()[k]&255;
            if(id==0)continue;
            var shape=mask.objects().get(id-1);
            if(!SceneObjects.fixed(shape.label())||shape.confidence()<.76||
                    !ObjectRanges.inside(mask,shape,p.x(),p.y()))continue;
            var cell=cells.get(key(p.world()));
            if(cell!=null&&cell.sampled==stamp&&cell.seen==stamp&&cell.vote(shape.label(),stamp))
                labelled++;
        }
        return labelled;
    }
    Model snapshot(){
        ArrayList<Surfel> visible=new ArrayList<>(),recent=new ArrayList<>();
        ArrayList<Vec2> ground=new ArrayList<>();
        for(var cell:cells.values())if(cell.active()){
            visible.add(new Surfel(cell.p,cell.type(),cell.hits,cell.seen,cell.floor(),cell.tone,cell.sampled));
            if(cell.floor())ground.add(xz(cell.p));
        }else if(cell.verified&&cell.sampled>=0&&cell.sampled<time&&time-cell.sampled<=1_800*MS&&
                cell.p.y()>.18&&cell.p.y()<1.4&&!SceneObjects.moving(cell.label)){
            recent.add(new Surfel(cell.p,cell.label,cell.hits,cell.seen,false,cell.tone,cell.sampled));
        }
        var blocks=obstacles(visible);var patches=patches(visible);
        return new Model(time,Collections.unmodifiableList(visible),Collections.unmodifiableList(ground),
            blocks,patches,cells.size()-visible.size(),retired,conflicts,RoomVolumes.build(visible,ground,blocks,patches),
            Collections.unmodifiableList(recent));
    }
    private static Vec2 xz(V p){return new Vec2(p.x(),p.z());}
    private Cell observe(V p,Camera c,int label,boolean checked){
        if(!(p.y()>=-.075&&p.y()<=2.7&&p.minus(c.centre()).norm()<5.2))return null;
        Cell v=cells.computeIfAbsent(key(p),i->new Cell(p));
        v.observe(p,c,label,checked);
        return v;
    }
    private void prune(Camera c,ArrayList<V> positive){
        var it=cells.values().iterator();
        while(it.hasNext()){
            var old=it.next();
            if(time-old.seen>(old.active()?old.type()>0?24_000:14_000:2_100)*MS){
                it.remove();retired++;continue;
            }
            if(old.floor()||old.p.y()>.55||time-old.seen<450*MS||!old.active())continue;
            // Measured rays to floor beyond an old low obstacle must pass
            // THROUGH it from two new viewpoints before carving it away.
            double dh=c.centre().y()-old.p.y();
            if(dh<.15)continue;
            double t=dh/c.centre().y();
            for(var p:positive){
                double dx=c.centre().x()+(p.x()-c.centre().x())*t-old.p.x();
                double dz=c.centre().z()+(p.z()-c.centre().z())*t-old.p.z();
                if(dx*dx+dz*dz>.0064)continue;
                if(old.clearView==null||time-old.cleared>1300*MS){
                    old.clearView=c.centre();old.cleared=time;
                }else if(old.clearView.minus(c.centre()).norm()>.10){
                    it.remove();conflicts++;
                }
                break;
            }
        }
        if(cells.size()>CAP){
            var sorted=new ArrayList<>(cells.entrySet());
            sorted.sort(Comparator.comparingLong(e->e.getValue().seen+(e.getValue().active()?3_000*MS:0)));
            for(int i=0;i<sorted.size()-CAP;i++){cells.remove(sorted.get(i).getKey());retired++;}
        }
    }

    private static List<Block> obstacles(List<Surfel> cloud){
        ArrayList<Block> blocks=new ArrayList<>();
        for(var a:cloud){
            V p=a.point;
            if(a.floor||p.y()<.105||p.y()>.685)continue;
            int count=0;
            double lo=p.y(),hi=lo;
            // Isolated outliers never obstruct navigation.
            for(var b:cloud){
                if(b.floor||Math.abs(b.point.y()-p.y())>.29)continue;
                double x=p.x()-b.point.x(),z=p.z()-b.point.z();
                if(x*x+z*z>.042)continue;
                count++;lo=Math.min(lo,b.point.y());hi=Math.max(hi,b.point.y());
            }
            if(count<3||hi-lo<.08&&count<4)continue;
            Vec2 centre=xz(p);
            boolean nearby=false;
            for(var b:blocks)if(centre.distance(b.at)<.135){nearby=true;break;}
            if(!nearby)blocks.add(new Block(centre,.115,lo,hi,a.label,a.seen));
            if(blocks.size()>=96)break;
        }
        return Collections.unmodifiableList(blocks);
    }

    /** Connected components of near-horizontal points. Select a dominant
     * height and use a two-dimensional covariance fit, not the camera axes. */
    private static List<Patch> patches(List<Surfel> cloud){
        ArrayList<Patch> patches=new ArrayList<>();
        int n=cloud.size();
        boolean[] used=new boolean[n];
        int[] queue=new int[n];
        // Start near the dominant heights, not at an arbitrary point
        // from the hash map. A noisy rim then cannot consume the middle
        // of a shelf as an incomplete component.
        int[] heights=new int[150];
        for(var s:cloud)if(!s.floor&&s.point.y()>=.18&&s.point.y()<=1.45){
            int bin=(int)Math.round(100*s.point.y());
            for(int d=-4;d<=4;d++)heights[bin+d]+=(5-Math.abs(d))*Math.min(s.hits,4);
        }
        var order=new ArrayList<Integer>(n);
        for(int i=0;i<n;i++)if(!cloud.get(i).floor&&cloud.get(i).point.y()>=.18&&cloud.get(i).point.y()<=1.45)order.add(i);
        order.sort(Comparator.comparingInt(i->-heights[(int)Math.round(100*cloud.get(i).point.y())]));
        for(int i:order){
            var seed=cloud.get(i);double y=seed.point.y();
            if(used[i]||seed.floor||y<.18||y>1.45)continue;
            queue[0]=i;used[i]=true;
            int length=1;
            for(int j=0;j<length;j++){
                var a=cloud.get(queue[j]);
                for(int k=0;k<n;k++){
                    if(used[k])continue;
                    var b=cloud.get(k);
                    if(Math.abs(b.point.y()-y)>.045||Math.abs(b.point.y()-a.point.y())>.04)continue;
                    double dx=a.point.x()-b.point.x(),dz=a.point.z()-b.point.z();
                    double reach=a.hits>=3&&b.hits>=3&&Math.abs(a.point.y()-b.point.y())<.024?.30:.235;
                    if(a.label>0&&b.label>0&&a.label!=b.label)continue;
                    if(dx*dx+dz*dz<reach*reach){queue[length++]=k;used[k]=true;}
                }
            }
            if(length<7)continue;
            var p=plane(cloud,queue,length);
            if(p!=null)patches.add(p);
        }
        return Collections.unmodifiableList(patches);
    }
    private static Patch plane(List<Surfel> cloud,int[] queue,int n){
        double x=0,z=0,h=0,xx=0,xz=0,zz=0;
        long last=0;
        int[] votes=new int[SceneObjects.CLASSES];int type=0;
        for(int i=0;i<n;i++){
            var a=cloud.get(queue[i]);var p=a.point;
            x+=p.x();z+=p.z();h+=p.y();
            xx+=p.x()*p.x();zz+=p.z()*p.z();xz+=p.x()*p.z();last=Math.max(last,a.seen);
            if(a.label>0&&++votes[a.label]>votes[type])type=a.label;
        }
        x/=n;z/=n;h/=n;
        double angle=.5*Math.atan2(2*(xz/n-x*z),xx/n-x*x-zz/n+z*z);
        double ax=Math.cos(angle),az=Math.sin(angle);
        double l=1e6,r=-1e6,b=1e6,t=-1e6;
        int zones=0;
        for(int i=0;i<n;i++){
            var p=cloud.get(queue[i]).point;
            double u=(p.x()-x)*ax+(p.z()-z)*az,v=(p.z()-z)*ax-(p.x()-x)*az;
            l=Math.min(l,u);r=Math.max(r,u);b=Math.min(b,v);t=Math.max(t,v);
            zones|=1<<((u<0?2:0)+(v<0?1:0));
        }
        if(h<.18||zones!=15||r-l<.31||t-b<.18||n<16*(r-l)*(t-b))return null;
        if(votes[type]<3||votes[type]<.26*n)type=0;
        var centre=new Vec2(x+ax*(r+l)*.5-az*(t+b)*.5,z+az*(r+l)*.5+ax*(t+b)*.5);
        double width=r-l+STEP*.5,depth=t-b+STEP*.5;
        long tiles=0;
        for(int i=0;i<n;i++){
            var p=cloud.get(queue[i]).point;
            double dx=p.x()-centre.x(),dz=p.z()-centre.z();
            double u=dx*ax+dz*az,v=dz*ax-dx*az;
            int col=(int)(8*u/width+4),row=(int)(8*v/depth+4);
            for(int j=Math.max(0,row-1);j<=Math.min(7,row+1);j++)
                for(int k=Math.max(0,col-1);k<=Math.min(7,col+1);k++){
                    double a=u-width*((k+.5)/8-.5),e=v-depth*((j+.5)/8-.5);
                    if(k==col&&j==row||a*a+e*e<.103*.103)tiles|=1L<<(j*8+k);
                }
        }
        return new Patch(centre,new Vec2(ax,az),width,depth,h,type,n,last,tiles,Patch.outline(tiles));
    }
}
