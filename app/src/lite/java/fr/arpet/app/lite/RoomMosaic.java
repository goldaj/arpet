package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Read-only second pass over older submaps, including archives made before
 * this version. Never update their poses, evidence counts or exclusions.
 * No indirect transform chains. A contradictory fit vetoes a proposed pair. */
final class RoomMosaic {
    record Key(long id,long zone,long[] sketch){}
    record Exposure(MetricView frame,Rigid toZone){}
    interface Reader {Exposure read(long id)throws IOException;}
    record Pair(long from,long to){}
    private record Trial(Key a,Key b,double score){}
    private record Fit(long a,long b,V left,V right,Rigid transform){}
    private static final class Proof {
        Fit first;
        Rigid accepted;
        boolean conflict;
        void offer(Fit next){
            if(first==null){first=next;return;}
            if(first.a==next.a||first.b==next.b||conflict)return;
            if(!first.transform.near(next.transform,first.left,.085,.045)||
               !first.transform.near(next.transform,next.left,.085,.045)){
                conflict=true;accepted=null;return;
            }
            if(first.left.minus(next.left).norm()<.15||first.right.minus(next.right).norm()<.15)return;
            accepted=first.transform;
        }
    }
    private static double similarity(long[] a,long[] b){
        int common=0,total=0;
        for(int i=0;i<16;i++){
            common+=Long.bitCount(a[i]&b[i]);total+=Long.bitCount(a[i]|b[i]);
        }
        return total==0?0:(double)common/total;
    }
    private static final int CANDIDATES=180;
    int eligible,compared;
    // At least seven double-sided inliers are necessary. Discard frames
    // incapable of such a fit before spending the comparison budget.
    // Thin the temporal sequence only after this check. Never truncate
    // the archive or the reconstruction of individual zones.
    static List<Key> sample(List<Key> keys){
        int n=keys.size(),limit=896;
        if(n<=limit)return keys;
        var out=new ArrayList<Key>(limit);
        for(int i=0;i<limit;i++)out.add(keys.get((int)((i+.5)*n/limit)));
        return out;
    }
    // The limit concerns the optional display pass only. Original
    // measurements continue to accumulate for the entire visit.
    Map<Pair,Rigid> align(List<Key> keys,Reader reader,Map<Long,? extends Set<Long>> retired)throws IOException{
        var shortlist=new java.util.PriorityQueue<Trial>(java.util.Comparator.comparingDouble(Trial::score));
        eligible=keys.size();
        var sample=sample(keys);
        // Keep undirected pairs only once. A second choice per frame
        // prevents one ambiguous thumbnail monopolising the search.
        for(int i=0;i<sample.size();i++){
            var a=sample.get(i);
            Trial best=null,second=null;
            for(int j=i+1;j<sample.size();j++){
                var b=sample.get(j);
                if(a.zone==b.zone)continue;
                double score=similarity(a.sketch,b.sketch);
                if(score==0||second!=null&&score<=second.score||
                    shortlist.size()>=CANDIDATES&&score<=shortlist.peek().score)continue;
                var trial=a.zone<b.zone?new Trial(a,b,score):new Trial(b,a,score);
                if(best==null||score>best.score){second=best;best=trial;}
                else second=trial;
            }
            if(best!=null)shortlist.add(best);
            if(second!=null)shortlist.add(second);
            while(shortlist.size()>CANDIDATES)shortlist.remove();
        }
        var proofs=new HashMap<Pair,Proof>();
        var loaded=new HashMap<Long,Exposure>();
        compared=0;
        for(var trial:shortlist){
            var pair=new Pair(trial.a.zone,trial.b.zone);
            if(!loaded.containsKey(trial.a.id))loaded.put(trial.a.id,reader.read(trial.a.id));
            if(!loaded.containsKey(trial.b.id))loaded.put(trial.b.id,reader.read(trial.b.id));
            var a=loaded.get(trial.a.id);var b=loaded.get(trial.b.id);
            if(a==null||b==null||a.frame.localized()<7||b.frame.localized()<7)continue;
            compared++;
            var links=MetricView.links(a.frame.features(),b.frame.features());
            var left=retired.get(pair.from);var right=retired.get(pair.to);
            for(int i=0;i<links.length;i++){
                int j=links[i];if(j<0)continue;
                var p=a.frame.point(i);var q=b.frame.point(j);
                // Old hypotheses are less trustworthy than a fresh pair.
                // Both rays must have depth. Never infer one from the other.
                if(p==null||q==null||left!=null&&left.contains(RoomMemory.key(a.toZone.apply(p)))||
                    right!=null&&right.contains(RoomMemory.key(b.toZone.apply(q))))links[i]=-1;
            }
            var fit=RoomRegistration.fit(a.frame,b.frame,Rigid.ID,null,links);
            if(fit==null||fit.measured()<7||fit.rms()>.05||fit.span()<.40)continue;
            var transform=b.toZone.after(fit.transform()).after(a.toZone.inverse());
            proofs.computeIfAbsent(pair,k->new Proof()).offer(new Fit(trial.a.id,trial.b.id,
                a.toZone.apply(a.frame.camera().centre()),b.toZone.apply(b.frame.camera().centre()),transform));
        }
        var result=new HashMap<Pair,Rigid>();
        for(var e:proofs.entrySet())if(e.getValue().accepted!=null){
            var p=e.getKey();var rigid=e.getValue().accepted;
            result.put(p,rigid);result.put(new Pair(p.to,p.from),rigid.inverse());
        }
        return result;
    }
}
