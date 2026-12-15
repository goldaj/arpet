package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.app.lite.RoomMemory.Dot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** Display-only local surface reconstruction. Indices always refer to real
 * samples from one verified frame of reference. Never used for navigation,
 * visibility, place matching, persistence or training. */
final class RoomRelief {
    private RoomRelief(){}
    static final double STEP=.36;
    record Face(int a,int b,int c,boolean ground,boolean vertical,boolean firm,float light){}
    enum Need { CHANGE, HOLE, ANGLE, DENSITY, OK }
    record Tile(V point,Need need,int count,int firm,int neighbours){}
    record Model(List<Dot> points,List<Face> faces,List<Tile> tiles,List<Tile> targets,
                 V centre,double radius,double height,int missing,int weak,List<RoomEdge> edges){}
    private record Bin(int x,int y,int z){
        Bin offset(int a,int b,int c){return new Bin(x+a,y+b,z+c);}
        V centre(){return new V(x*STEP,y*STEP,z*STEP);}
    }
    private static Bin bin(V p){
        return new Bin((int)Math.round(p.x()/STEP),(int)Math.round(p.y()/STEP),(int)Math.round(p.z()/STEP));
    }
    private static final class Bucket {
        final ArrayList<Integer> ids=new ArrayList<>();
        int count,firm,changed,views;
        double height;
        void add(Dot d,int i){
            if(d.disputed()){changed++;return;}
            ids.add(i);count++;height+=d.point().y();
            if(d.weight()>0)firm++;
            views=Math.max(views,d.directions());
        }
    }
    private static boolean ground(V p){return Math.abs(p.y())<.074;}
    private static boolean compatible(Dot a,Dot b){
        return ground(a.point())==ground(b.point())&&
            (a.label()==0||b.label()==0||a.label()==b.label())&&
            (a.entity()==0||b.entity()==0||a.entity()==b.entity());
    }
    private static final int CAP=18;
    private static double distance2(V a,V b){
        double x=a.x()-b.x(),y=a.y()-b.y(),z=a.z()-b.z();return x*x+y*y+z*z;
    }
    // A local, bounded empty-circle test avoids stretching a hull across a
    // doorway. Only triangulate small planar patches with a fourth witness.
    private static void triangulate(List<Dot> dots,HashMap<Bin,Bucket> bins,ArrayList<Face> faces){
        int[] near=new int[CAP];double[] dist=new double[CAP];
        for(int i=0;i<dots.size();i++){
            if(Thread.currentThread().isInterrupted())return;
            Dot first=dots.get(i);if(first.disputed())continue;
            V a=first.point();Bin key=bin(a);boolean floor=ground(a);
            double max2=floor?.35*.35:.318*.318;
            int n=0;
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
                Bucket bucket=bins.get(key.offset(x,y,z));if(bucket==null)continue;
                for(int k:bucket.ids){
                    if(i==k)continue;
                    Dot other=dots.get(k);double d=distance2(a,other.point());
                    if(d>max2||d<.0025||n==CAP&&d>=dist[n-1]||!compatible(first,other))continue;
                    int at=Math.min(n,CAP-1);
                    while(at>0&&dist[at-1]>d){near[at]=near[at-1];dist[at]=dist[at-1];at--;}
                    near[at]=k;dist[at]=d;if(n<CAP)n++;
                }
            }
            if(n<3)continue;
            for(int j=0;j<n;j++){
                if(near[j]<=i)continue;
                Dot b=dots.get(near[j]);V ab=b.point().minus(a);
                for(int k=j+1;k<n;k++){
                    if(near[k]<=i)continue;
                    Dot c=dots.get(near[k]);
                    double bc2=distance2(b.point(),c.point());
                    if(bc2>max2||!compatible(b,c))continue;
                    V ac=c.point().minus(a),normal=ab.cross(ac);
                    double area2=normal.dot(normal);
                    if(area2<.09*dist[k]*Math.max(dist[j],bc2)||area2<.000035)continue;
                    V axis=normal.times(1/Math.sqrt(area2));
                    boolean vertical=Math.abs(axis.y())<.32;
                    if(vertical?floor:Math.abs(axis.y())<(floor?.88:.90))continue;
                    V centre=ac.cross(normal).times(dist[j]).plus(normal.cross(ab).times(dist[k])).times(.5/area2);
                    double r2=centre.dot(centre);
                    if(r2>max2*.39)continue;
                    V world=a.plus(centre);
                    boolean inside=false;int support=0;
                    for(int t=0;t<n;t++){
                        if(t==j||t==k)continue;
                        V p=dots.get(near[t]).point();
                        double h=axis.dot(p.minus(a));
                        if(Math.abs(h)>(floor?.046:.033))continue;
                        double delta=distance2(p,world)-h*h-r2;
                        // Co-circular samples use a fan at the smallest index.
                        // Reject a chord between b and c that separates a
                        // from another point on the very same circle.
                        if(delta<-.00001||delta<=.00001&&(near[t]<i||
                            ac.minus(ab).cross(p.minus(b.point())).dot(normal)<0)){
                            inside=true;break;
                        }
                        if(delta<.0625)support++;
                    }
                    if(inside||support==0)continue;
                    int strong=(first.weight()>0?1:0)+(b.weight()>0?1:0)+(c.weight()>0?1:0);
                    if(vertical&&support<2&&strong<2)continue;
                    float light=(float)Math.abs(axis.dot(new V(.39,.84,-.38)));
                    faces.add(new Face(i,near[j],near[k],floor,vertical,strong>=2,light));
                }
            }
        }
    }
    private static boolean present(HashMap<Bin,Bucket> bins,Bin k){
        Bucket b=bins.get(k);return b!=null&&b.count>0;
    }
    private static int directions(HashMap<Bin,Bucket> bins,Bin k){
        int mask=0;
        if(present(bins,k.offset(-1,0,0)))mask|=1;
        if(present(bins,k.offset(1,0,0)))mask|=2;
        if(present(bins,k.offset(0,0,1)))mask|=4;
        if(present(bins,k.offset(0,0,-1)))mask|=8;
        if(present(bins,k.offset(0,1,0)))mask|=16;
        if(k.y()>0&&present(bins,k.offset(0,-1,0)))mask|=32;
        return mask;
    }
    private static boolean opposite(int mask){
        return (mask&3)==3||(mask&12)==12;
    }
    static Model build(RoomMemory.Preview map){return build(map,Collections.emptyList());}
    static Model build(RoomMemory.Preview map,List<RoomEdge> edges){
        List<Dot> dots=map.dots();
        var bins=new HashMap<Bin,Bucket>();
        double x0=Double.POSITIVE_INFINITY,z0=x0,x1=-x0,z1=-z0,high=.12;
        for(int i=0;i<dots.size();i++){
            var d=dots.get(i);var p=d.point();
            bins.computeIfAbsent(bin(p),k->new Bucket()).add(d,i);
            x0=Math.min(x0,p.x());x1=Math.max(x1,p.x());
            z0=Math.min(z0,p.z());z1=Math.max(z1,p.z());high=Math.max(high,p.y());
        }
        // A reliable line can guide the next scan, but cannot supply a
        // vertex of a face. Empty buckets remain in need of observations.
        for(var edge:edges)for(int i=0;i<2;i++){
            V p=i==0?edge.a():edge.b();
            bins.computeIfAbsent(bin(p),k->new Bucket());
            x0=Math.min(x0,p.x());x1=Math.max(x1,p.x());
            z0=Math.min(z0,p.z());z1=Math.max(z1,p.z());high=Math.max(high,p.y());
        }
        var faces=new ArrayList<Face>();
        triangulate(dots,bins,faces);
        var tiles=new ArrayList<Tile>();int holes=0,weak=0;
        for(var e:bins.entrySet()){
            var k=e.getKey();var b=e.getValue();var p=k.centre();
            Need need=b.changed>0?Need.CHANGE:b.count==0?Need.DENSITY:b.firm==0&&b.views<2?Need.ANGLE:
                b.count<3||b.firm==0?Need.DENSITY:Need.OK;
            if(need!=Need.OK)weak++;
            tiles.add(new Tile(new V(p.x(),b.count==0?p.y():b.height/b.count,p.z()),need,
                b.count,b.firm,Integer.bitCount(directions(bins,k))));
            if(b.count==0)continue;
            // Only consider a missing tile between observed neighbours.
            // A hole might be empty air. It never counts as a surface.
            // Never use the vertical gap between a tabletop and the
            // floor as evidence of a scan hole. Look along one level.
            for(int axis=0;axis<2;axis++){
                Bin h=k.offset(axis==0?1:0,0,axis==1?1:0);
                if(bins.containsKey(h))continue;
                int mask=directions(bins,h)&15;
                if(!opposite(mask)||Integer.bitCount(mask)<3)continue;
                int first=(mask&3)==3?0:1;
                if(axis!=first)continue;
                tiles.add(new Tile(h.centre(),Need.HOLE,0,0,Integer.bitCount(mask)));holes++;
            }
        }
        tiles.sort(Comparator.comparing(Tile::need)
            .thenComparing(Comparator.comparingInt(Tile::neighbours).reversed())
            .thenComparingInt(Tile::count).thenComparingDouble(a->a.point().x())
            .thenComparingDouble(a->a.point().z()).thenComparingDouble(a->a.point().y()));
        var targets=new ArrayList<Tile>();
        for(var tile:tiles){
            if(tile.need()==Need.OK)break;
            if(tile.neighbours()==0&&tile.need()!=Need.CHANGE&&!targets.isEmpty())continue;
            boolean close=false;
            for(var prior:targets)if(distance2(prior.point(),tile.point())<.65*.65){close=true;break;}
            if(close)continue;
            targets.add(tile);
            if(targets.size()>=6)break;
        }
        V centre=bins.isEmpty()?new V(0,0,0):new V((x0+x1)/2,high/2,(z0+z1)/2);
        double radius=bins.isEmpty()?1:Math.max(.55,.5*Math.hypot(x1-x0,z1-z0)+.16);
        return new Model(dots,Collections.unmodifiableList(faces),Collections.unmodifiableList(tiles),
            Collections.unmodifiableList(targets),centre,radius,high,holes,weak,edges);
    }
}
