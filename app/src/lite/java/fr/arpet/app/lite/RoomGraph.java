package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomMosaic.Pair;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Only the plan reader uses these coordinates. Edges must come from
 * a common camera origin or a separately confirmed rigid alignment.
 * Contradictory cycles have no privileged first or last observation. */
final class RoomGraph {
    record Pose(long root,Rigid toRoot){}
    private final Map<Pair,Rigid> edges=new HashMap<>();
    private final Set<Pair> rejected=new HashSet<>();
    private static final V ORIGIN=new V(0,0,0);

    private static boolean compatible(Rigid a,Rigid b){
        return a.near(b,ORIGIN,.15,.062);
    }
    void link(long from,long to,Rigid transform){
        if(from==to||from==0||to==0)return;
        var ab=new Pair(from,to);var ba=new Pair(to,from);
        if(rejected.contains(ab))return;
        if(!Double.isFinite(transform.dx()+transform.dz())||
            !(Math.abs(Math.hypot(transform.cos(),transform.sin())-1)<.0001))return;
        var earlier=edges.get(ab);
        if(earlier!=null){
            if(!compatible(earlier,transform)){
                rejected.add(ab);rejected.add(ba);edges.remove(ab);edges.remove(ba);
            }
            return;
        }
        edges.put(ab,transform);edges.put(ba,transform.inverse());
    }
    void link(Map<Pair,Rigid> joins){
        for(var e:joins.entrySet())if(e.getKey().from()<e.getKey().to())
            link(e.getKey().from(),e.getKey().to(),e.getValue());
    }
    int rejected(){return rejected.size()/2;}
    int size(){return edges.size()/2;}

    // Build a deterministic spanning tree in each connected component.
    // If a round trip gives a different pose, set aside the conflicting
    // cycle and recompute. Branches that do not use it are unaffected.
    Map<Long,Pose> locate(Map<Long,Long> mass){
        var order=new ArrayList<>(mass.keySet());
        order.sort((a,b)->{
            int c=Long.compare(mass.get(b),mass.get(a));return c!=0?c:Long.compare(a,b);
        });
        while(true){
            var adjacent=new HashMap<Long,ArrayList<Long>>();
            for(var key:edges.keySet())if(mass.containsKey(key.from())&&mass.containsKey(key.to()))
                adjacent.computeIfAbsent(key.from(),k->new ArrayList<>()).add(key.to());
            for(var list:adjacent.values())list.sort(Long::compare);
            var poses=new HashMap<Long,Pose>();
            var paths=new HashMap<Long,Long>();
            var bad=new HashSet<Pair>();
            var queue=new ArrayDeque<Long>();
            for(long root:order){
                if(poses.containsKey(root))continue;
                poses.put(root,new Pose(root,Rigid.ID));queue.add(root);
                while(!queue.isEmpty()){
                    long a=queue.remove();
                    var links=adjacent.get(a);if(links==null)continue;
                    for(long b:links){
                        var t=poses.get(a).toRoot.after(edges.get(new Pair(b,a)));
                        var existing=poses.get(b);
                        if(existing==null){
                            paths.put(b,a);poses.put(b,new Pose(root,t));queue.add(b);
                        }else if(a<b&&!compatible(existing.toRoot,t))cycle(a,b,paths,bad);
                    }
                }
            }
            if(bad.isEmpty())return poses;
            for(var key:bad){
                var back=new Pair(key.to(),key.from());
                edges.remove(key);edges.remove(back);rejected.add(key);rejected.add(back);
            }
        }
    }
    private static void cycle(long a,long b,Map<Long,Long> parent,Set<Pair> bad){
        bad.add(new Pair(a,b));
        Set<Long> ancestors=new HashSet<>();
        for(long i=a;i!=0;i=parent.getOrDefault(i,0L))ancestors.add(i);
        while(!ancestors.contains(b)){long n=parent.get(b);bad.add(new Pair(b,n));b=n;}
        while(a!=b){long n=parent.get(a);bad.add(new Pair(a,n));a=n;}
    }
}
