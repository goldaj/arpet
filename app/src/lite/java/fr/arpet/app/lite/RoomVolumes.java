package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.app.lite.SurfaceAtlas.Block;
import fr.arpet.app.lite.SurfaceAtlas.Patch;
import fr.arpet.app.lite.SurfaceAtlas.Surfel;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/** Gravity-aligned parts of measured objects. Low supports participate in
 * swept-body clearance. High faces remain useful to perception. A rectangle
 * or a single semantic outline is never turned into a solid box. */
final class RoomVolumes {
    static final double HEAD=PetTuning.DIAMETER+PetTuning.FAST_HEIGHT+.045;
    record Face(Vec2 a,Vec2 b,double low,double high,int columns,long seen){
        boolean reachesBody(){return low<HEAD&&high>.105;}
        double width(){return a.distance(b);}
        boolean wall(){return high-low>.66&&width()>.55;}
    }
    record Opening(Vec2 a,Vec2 b,boolean floor){
        // No wall is drawn through an unobserved gap. Crossing is a separate
        // decision: require floor on *this* route through the opening.
        boolean uncertain(Vec2 from,Vec2 to,List<Vec2> tiles){
            var d=b.minus(a);
            double u=cross(d,from.minus(a)),v=cross(d,to.minus(a));
            if(u*v>0||Math.abs(u-v)<1e-8)return false;
            var at=from.plus(to.minus(from).times(u/(u-v)));
            double f=dot(d,at.minus(a))/dot(d,d);
            if(f<=0||f>=1)return false;
            if(floor&&Math.abs(f-.5)*d.length()<.10)return false;
            return !supported(tiles,at,d.unit());
        }
    }
    private static boolean supported(List<Vec2> tiles,Vec2 at,Vec2 u){
        Vec2 normal=new Vec2(-u.z(),u.x()).times(.23);
        return support(tiles,at)>.54&&support(tiles,at.minus(normal))>.39&&support(tiles,at.plus(normal))>.39;
    }
    record Layout(List<Face> faces,List<Opening> openings,List<Block> occupied,int corners,
                  int legs,int low,int high,int unsupported){}
    private static final class Column {
        double x,z,bottom=9,top;
        int n,label;long time;
        Vec2 at;
        void add(Surfel q){
            var p=q.point();x+=p.x();z+=p.z();n++;
            bottom=Math.min(bottom,p.y());top=Math.max(top,p.y());time=Math.max(time,q.seen());
            if(q.label()>0)label=q.label();
        }
    }
    private static double dot(Vec2 d,Vec2 a){return d.x()*a.x()+d.z()*a.z();}
    private static double cross(Vec2 d,Vec2 a){return d.x()*a.z()-d.z()*a.x();}
    private static double sq(double x){return x*x;}
    private static boolean overlaps(Column a,Column b){
        return Math.min(a.top,b.top)-Math.max(a.bottom,b.bottom)>=.135;
    }
    private static List<Face> faces(List<Column> columns){
        var out=new ArrayList<Face>();
        // Grow from a pair of neighbouring uprights. Only adjacent supports
        // extend the span. Never join distant jambs through a door.
        int attempts=0;
        for(int i=0;i<columns.size()&&out.size()<32;i++){
            var a=columns.get(i);
            for(int j=i+1;j<columns.size()&&out.size()<32;j++){
                var b=columns.get(j);var vector=b.at.minus(a.at);
                if(!overlaps(a,b)||vector.length()<.135||vector.length()>.36)continue;
                var dir=vector.unit();
                boolean covered=false;
                for(var f:out){
                    if(ObstacleMemory.distance(f.a,f.b,a.at)<.092&&ObstacleMemory.distance(f.a,f.b,b.at)<.092&&
                        Math.abs(cross(dir,f.b.minus(f.a).unit()))<.24){covered=true;break;}
                }
                if(covered)continue;
                if(++attempts>128)return out;
                double left=0,right=vector.length();
                for(int pass=0;pass<14;pass++){
                    boolean more=false;
                    for(var q:columns){
                        if(!overlaps(a,q))continue;
                        double x=q.at.x()-a.at.x(),z=q.at.z()-a.at.z();
                        if(Math.abs(x*dir.z()-z*dir.x())>.075)continue;
                        double u=dir.x()*x+dir.z()*z;
                        if(u<left&&u>=left-.315){left=u;more=true;}
                        if(u>right&&u<=right+.315){right=u;more=true;}
                    }
                    if(!more)break;
                }
                if(right-left<.35)continue;
                Vec2 start=a.at.plus(dir.times(left)),end=a.at.plus(dir.times(right));
                int votes=0;double bottom=0,top=9;long stamp=0;
                for(var q:columns)if(overlaps(a,q)&&ObstacleMemory.distance(start,end,q.at)<.076){
                    votes++;bottom=Math.max(bottom,q.bottom);top=Math.min(top,q.top);stamp=Math.max(stamp,q.time);
                }
                if(votes>=3&&top-bottom>.13)out.add(new Face(start,end,bottom,top,votes,stamp));
            }
        }
        return out;
    }
    static boolean body(Block b){return b.top()>.075&&b.bottom()<HEAD;}
    static double support(List<Vec2> floor,Vec2 p){
        double quality=0;
        for(var f:floor){
            double d2=sq(f.x()-p.x())+sq(f.z()-p.z());
            if(d2<.065)quality+=.55*(1-d2/.065);
            if(quality>=1)return 1;
        }
        return quality;
    }
    private static void add(List<Block> occupied,Block q){
        for(var b:occupied)if(sq(q.at().x()-b.at().x())+sq(q.at().z()-b.at().z())<.105*.105)return;
        occupied.add(q);
    }
    static Layout build(List<Surfel> cloud,List<Vec2> floor,List<Block> blocks,List<Patch> shelves){
        var grid=new HashMap<Long,Column>();
        for(var q:cloud){
            var p=q.point();
            if(q.floor()||p.y()<.08||SceneObjects.moving(q.label()))continue;
            long key=(Math.round(p.x()/.145)<<32)^(Math.round(p.z()/.145)&0xffffffffL);
            grid.computeIfAbsent(key,unused->new Column()).add(q);
        }
        var upright=new ArrayList<Column>();int legs=0;
        var occupied=new ArrayList<Block>();
        for(var b:blocks)if(body(b))occupied.add(b);
        for(var c:grid.values())if(c.n>=2&&c.top-c.bottom>=.21){
            c.at=new Vec2(c.x/c.n,c.z/c.n);
            upright.add(c);
            if(c.bottom<HEAD&&c.n>=3&&c.top-c.bottom>=.24){
                add(occupied,new Block(c.at,.09,c.bottom,c.top,c.label,c.time));
                if(c.bottom<.26&&c.top<1.17)legs++;
            }
        }
        var faces=faces(upright);
        for(var face:faces)if(face.reachesBody()){
            // Discretization step < radius. Endpoints stop at the last
            // supported column so a wider opening remains traversable.
            int n=(int)Math.ceil(face.width()/.14);
            var step=face.b.minus(face.a).times(1./n);
            for(int i=0;i<=n;i++)add(occupied,new Block(face.a.plus(step.times(i)),.094,face.low,face.high,0,face.seen));
        }
        var doors=new ArrayList<Opening>();int corners=0;
        for(int i=0;i<faces.size();i++)for(int j=0;j<i;j++){
            var a=faces.get(i);var b=faces.get(j);
            if(!a.wall()||!b.wall())continue;
            var u=a.b.minus(a.a).unit();var v=b.b.minus(b.a).unit();
            var x=a.a;var y=b.a;
            for(var p:new Vec2[]{a.a,a.b})for(var q:new Vec2[]{b.a,b.b})
                if(p.distance(q)<x.distance(y)){x=p;y=q;}
            if(Math.abs(dot(u,v))<.32&&x.distance(y)<.29){corners++;continue;}
            if(Math.abs(cross(u,v))>.16||Math.abs(cross(u,y.minus(x)))>.13||
                x.distance(y)<.83||x.distance(y)>2.35||a.low>.48||b.low>.48)continue;
            Vec2 centre=x.plus(y).times(.5);
            boolean clear=supported(floor,centre,u);
            if(clear)for(var obstacle:occupied)if(obstacle.at().distance(centre)<RoomMap.BODY+obstacle.width()){clear=false;break;}
            doors.add(new Opening(x,y,clear));
        }
        int low=0,high=0,unsupported=0;
        for(var slab:shelves){
            if(slab.height()>1.35)continue;
            boolean over=slab.height()>=HEAD+.065;
            if(over)high++;else low++;
            for(var q:cloud){
                V p=q.point();
                if(Math.abs(p.y()-slab.height())>.054)continue;
                var at=new Vec2(p.x(),p.z());
                if(!slab.includes(at,-.025))continue;
                // Under a high slab, require a measured floor near *that*
                // part. One clear corner does not certify the whole passage.
                if(over&&support(floor,at)>.32)continue;
                if(over)unsupported++;
                add(occupied,new Block(at,over?.062:.092,0,Math.min(HEAD,slab.height()),q.label(),q.seen()));
            }
        }
        return new Layout(Collections.unmodifiableList(faces),Collections.unmodifiableList(doors),
            Collections.unmodifiableList(occupied),corners,legs,low,high,unsupported);
    }
}
