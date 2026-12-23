package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Pair;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pool localized corners from different exposures of the same room.
 * An exposure with two good corners is useful even though it could not
 * determine a transform by itself. No image, inferred face or unlocated
 * ray enters this pass. Its result has no route to camera tracking. */
final class RoomLandmarks {
    record Mark(long source,long frame,V eye,V point,PlacePrint.Feature bit){}
    private record Link(Mark a,Mark b,int distance){}
    private final ArrayList<Mark> marks=new ArrayList<>();
    private int stride=1,seen;
    int compared,accepted;
    private static final int LIMIT=6400;
    void add(long source,long id,MetricView view,Rigid pose,Set<Long> retired){
        if(!view.reliable()||!view.features().usable())return;
        V eye=pose.apply(view.camera().centre());
        for(int i=0;i<view.depth().length;i++){
            double z=view.depth()[i];if(!(z>=.32&&z<=4.2))continue;
            var point=pose.apply(view.point(i));
            if(point.y()<-.07||point.y()>3.3||retired!=null&&retired.contains(RoomMemory.key(point)))continue;
            // Decimate only the search index, not a single source measurement.
            if(seen++%stride!=0)continue;
            if(marks.size()==LIMIT){
                for(int j=0;j<LIMIT/2;j++)marks.set(j,marks.get(2*j));
                marks.subList(LIMIT/2,LIMIT).clear();stride*=2;
            }
            marks.add(new Mark(source,id,eye,point,view.features().points()[i]));
        }
    }
    void align(Map<Long,RoomGraph.Pose> origins,RoomGraph graph){
        var groups=new HashMap<Long,List<Mark>>();
        for(var m:marks){
            var origin=origins.get(m.source);if(origin==null)continue;
            Rigid t=origin.toRoot();
            groups.computeIfAbsent(origin.root(),k->new ArrayList<>()).add(
                new Mark(origin.root(),m.frame,t.apply(m.eye),t.apply(m.point),m.bit));
        }
        var ids=new ArrayList<>(groups.keySet());ids.sort(Long::compare);
        for(int i=0;i<ids.size();i++)for(int j=i+1;j<ids.size();j++){
            long a=ids.get(i),b=ids.get(j);
            var left=groups.get(a);var right=groups.get(b);
            if(left.size()<9||right.size()<9)continue;
            compared++;
            Rigid t=match(left,right);
            if(t!=null){graph.link(a,b,t);accepted++;}
        }
    }
    // A second observation of the same corner is not a competing object.
    // Repeated motifs at distinct locations, even with identical bits,
    // fail the distance ratio in at least one direction.
    private static final class Choice {
        Mark best;
        int first=129,second=129;
        void offer(Mark m,int d){
            if(d>=second)return;
            boolean distinct=best==null||best.point.minus(m.point).norm()>.115;
            if(d<first){
                if(distinct)second=first;
                first=d;best=m;
            }else if(distinct)second=d;
        }
        boolean unique(){return first<=30&&first*10<second*8;}
    }
    private static Choice[] choices(int n){
        var a=new Choice[n];for(int i=0;i<n;i++)a[i]=new Choice();return a;
    }
    static Rigid match(List<Mark> left,List<Mark> right){
        var a=choices(left.size());var b=choices(right.size());
        for(int i=0;i<left.size();i++){
            var p=left.get(i);
            for(int j=0;j<right.size();j++){
                var q=right.get(j);
                if(Math.abs(p.point.y()-q.point.y())>.108)continue;
                int d=p.bit.distance(q.bit);if(d>38)continue;
                a[i].offer(q,d);b[j].offer(p,d);
            }
        }
        var reverse=new HashMap<Mark,Mark>();
        for(int j=0;j<b.length;j++)if(b[j].unique())reverse.put(right.get(j),b[j].best);
        var links=new ArrayList<Link>();
        for(int i=0;i<a.length;i++)if(a[i].unique()&&left.get(i)==reverse.get(a[i].best))
            links.add(new Link(left.get(i),a[i].best,a[i].first));
        if(links.size()<9)return null;
        links.sort(Comparator.comparingInt(Link::distance));
        // One vote per physical cell and at most four per exposure. Avoid
        // fitting an entire room to a single detailed book cover or rug.
        var from=new HashSet<Long>();var to=new HashSet<Long>();
        var fa=new HashMap<Long,Integer>();var fb=new HashMap<Long,Integer>();
        var used=new ArrayList<Link>();
        for(var hit:links){
            var x=hit.a;var y=hit.b;long k=RoomMemory.key(x.point),l=RoomMemory.key(y.point);
            if(from.contains(k)||to.contains(l)||fa.getOrDefault(x.frame,0)>=4||fb.getOrDefault(y.frame,0)>=4)continue;
            from.add(k);to.add(l);fa.merge(x.frame,1,Integer::sum);fb.merge(y.frame,1,Integer::sum);
            used.add(hit);if(used.size()==128)break;
        }
        if(used.size()<9)return null;
        var pairs=new Pair[used.size()];
        for(int i=0;i<pairs.length;i++)pairs[i]=new Pair(used.get(i).a.point,used.get(i).b.point,true);
        var fit=RoomRegistration.solve(pairs,pairs.length,used.get(0).a.eye);
        if(fit==null||fit.inliers()<9||fit.span()<.48)return null;
        // A broad consensus may include a thick stereo error tail. Refit
        // its compact centre, then verify the independent outer ring.
        // Never accept a small cluster inside two inconsistent rooms.
        if(fit.inliers()>=15&&fit.rms()>.040){
            var core=new Pair[pairs.length];int n=0;
            for(var p:pairs)if(fit.transform().apply(p.a()).minus(p.b()).norm()<=.074)core[n++]=p;
            if(n>=10&&n*2>=fit.inliers()){
                // Evaluate the shift at the observed object, not at an
                // arbitrary camera chosen by descriptor sort order.
                V centre=new V(0,0,0);
                for(int i=0;i<n;i++)centre=centre.plus(core[i].a());
                centre=centre.times(1./n);
                var refined=RoomRegistration.solve(core,n,used.get(0).a.eye);
                if(refined!=null&&refined.inliers()>=10&&refined.span()>=.48&&refined.rms()<fit.rms()&&
                    refined.transform().near(fit.transform(),centre,.045,.038)){
                    int outer=0,agree=0;
                    for(var p:pairs){
                        double e=fit.transform().apply(p.a()).minus(p.b()).norm();
                        if(e<=.074||e>.12)continue;
                        outer++;
                        if(refined.transform().apply(p.a()).minus(p.b()).norm()<.125)agree++;
                    }
                    if(outer>=4&&agree*10>=outer*9)fit=refined;
                }
            }
        }
        if(fit.rms()>.055)return null;
        V u=null,v=null;double spreadA=0,spreadB=0;
        fa.clear();fb.clear();
        for(var hit:used){
            if(fit.transform().apply(hit.a.point).minus(hit.b.point).norm()>.095)continue;
            if(u==null){u=hit.a.eye;v=hit.b.eye;}
            spreadA=Math.max(spreadA,u.minus(hit.a.eye).norm());spreadB=Math.max(spreadB,v.minus(hit.b.eye).norm());
            fa.put(hit.a.frame,1);fb.put(hit.b.frame,1);
        }
        return fa.size()>=3&&fb.size()>=3&&spreadA>=.16&&spreadB>=.16?fit.transform():null;
    }
}
