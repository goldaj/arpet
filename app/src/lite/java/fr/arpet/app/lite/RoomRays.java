package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomMosaic.Exposure;
import fr.arpet.app.lite.RoomMosaic.Key;
import fr.arpet.app.lite.RoomMosaic.Pair;
import fr.arpet.app.lite.RoomMosaic.Reader;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** Last resort for the reader when different visits have too little
 * shared depth. Match a measured point to a bearing in the other walk.
 * No inferred depth is stored, drawn, used as a landmark or sent to the
 * tracker. Validate with exposures excluded from the pose calculation. */
final class RoomRays {
    record Eye(long frame,V centre,V ray,V point,long key){}
    record Hit(Eye a,Eye b,int distance){}
    record Trial(Key a,Key b,double score){}
    private final Map<Long,Long> sequence=new HashMap<>();
    private final Map<Pair,List<Hit>> votes=new HashMap<>();
    int compared;
    private static Eye eye(long ordinal,Exposure shot,int i){
        var frame=shot.frame();var local=frame.point(i);
        if(local!=null&&!shot.usable(local))return null;
        var c=frame.camera();var f=frame.features().points()[i];var t=shot.toZone();
        V start=t.apply(c.centre()),ray=c.ray(f.x(),f.y()).unit();
        V direction=new V(t.cos()*ray.x()-t.sin()*ray.z(),ray.y(),t.sin()*ray.x()+t.cos()*ray.z());
        var point=local==null?null:t.apply(local);
        if(point!=null&&(point.y()<-.07||point.y()>3.3))return null;
        return new Eye(ordinal,start,direction,point,point==null?0:RoomMemory.key(point));
    }
    private void pair(Key a,Key b,Exposure left,Exposure right){
        var f=left.frame();var g=right.frame();
        var links=MetricView.links(f.features(),g.features());
        var dest=votes.computeIfAbsent(new Pair(a.zone(),b.zone()),k->new ArrayList<>());
        for(int i=0;i<links.length;i++){
            int j=links[i];if(j<0||f.depth()[i]==0&&g.depth()[j]==0)continue;
            int d=f.features().points()[i].distance(g.features().points()[j]);
            if(d>29)continue;
            var x=eye(sequence.get(a.id()),left,i);var y=eye(sequence.get(b.id()),right,j);
            if(x==null||y==null)continue;
            if(x.point!=null&&y.point!=null&&Math.abs(x.point.y()-y.point.y())>.108)continue;
            dest.add(new Hit(x,y,d));
        }
    }
    Map<Pair,Rigid> align(List<Key> keys,Reader reader,Map<Long,RoomGraph.Pose> connected)throws IOException{
        var shortlist=new PriorityQueue<Trial>(Comparator.comparingDouble(Trial::score));
        var selection=RoomMosaic.sample(keys);
        var number=new HashMap<Long,Long>();
        for(var k:selection)sequence.put(k.id(),number.merge(k.zone(),1L,Long::sum));
        for(int i=0;i<selection.size();i++){
            var a=selection.get(i);var best=new PriorityQueue<Trial>(Comparator.comparingDouble(Trial::score));
            for(int j=i+1;j<selection.size();j++){
                var b=selection.get(j);if(connected.get(a.zone()).root()==connected.get(b.zone()).root())continue;
                double s=RoomMosaic.similarity(a.sketch(),b.sketch());
                if(s<=0||best.size()>=4&&s<=best.peek().score)continue;
                best.add(a.zone()<b.zone()?new Trial(a,b,s):new Trial(b,a,s));
                if(best.size()>4)best.remove();
            }
            shortlist.addAll(best);while(shortlist.size()>220)shortlist.remove();
        }
        var loaded=new HashMap<Long,Exposure>();
        while(!shortlist.isEmpty()){
            var t=shortlist.remove();var a=t.a;var b=t.b;
            if(!loaded.containsKey(a.id()))loaded.put(a.id(),reader.read(a.id()));
            if(!loaded.containsKey(b.id()))loaded.put(b.id(),reader.read(b.id()));
            compared++;pair(a,b,loaded.get(a.id()),loaded.get(b.id()));
        }
        var result=new HashMap<Pair,Rigid>();
        for(var e:votes.entrySet()){
            var t=solve(e.getValue());if(t!=null)result.put(e.getKey(),t);
        }
        return result;
    }
    // Gravity supplies a tentative height intersection for seeding
    // only. Scoring and refinement use the original bearing.
    private static V hint(Eye a,Eye b){
        if(a.point!=null)return a.point;
        if(Math.abs(a.ray.y())<.155)return null;
        double depth=(b.point.y()-a.centre.y())/a.ray.y();
        if(!(depth>.32&&depth<5.4))return null;
        return a.centre.plus(a.ray.times(depth));
    }
    // Normalised by a reprojection allowance and a metric ceiling.
    private static double error(Rigid t,V p,Eye target){
        var ray=target.ray;var centre=target.centre;
        double x=t.cos()*p.x()-t.sin()*p.z()+t.dx()-centre.x();
        double z=t.sin()*p.x()+t.cos()*p.z()+t.dz()-centre.z();
        double y=p.y()-centre.y();
        double depth=x*ray.x()+y*ray.y()+z*ray.z();if(depth<.26||depth>5.6)return 1e4;
        double limit=Math.min(.08,.013+.017*depth);
        if(target.point!=null){
            double a=x+centre.x()-target.point.x(),b=z+centre.z()-target.point.z();
            if(a*a+b*b>.135*.135)return 1e4;
        }
        return Math.max(0,(x*x+y*y+z*z-depth*depth)/(limit*limit));
    }
    private static double cost(Rigid t,Rigid inv,Hit h){
        double a=h.a.point==null?0:error(t,h.a.point,h.b);
        double b=h.b.point==null?0:error(inv,h.b.point,h.a);
        return Math.max(a,b);
    }
    // Point-to-ray least squares in the three free coordinates (X, Z,
    // yaw). Eliminate X and Z first and reject ill-conditioned angular fits.
    private static final class Normal {
        double xx,xz,xt,zz,zt,tt,gx,gz,gt;
        void add(Rigid t,V p,Eye target,boolean reverse){
            var v=t.apply(p);var delta=v.minus(target.centre);var d=target.ray;
            double dot=d.dot(delta);
            var r=delta.minus(d.times(dot));
            // Position derivatives of the transformed point, then
            // projection perpendicular to the corresponding camera ray.
            double a=reverse?-t.cos():1,b=reverse?-t.sin():0,c=-b,f=a;
            double u=reverse?v.z():t.dz()-v.z(),w=reverse?-v.x():v.x()-t.dx();
            double A=a*d.x()+b*d.z(),B=c*d.x()+f*d.z(),C=u*d.x()+w*d.z();
            double weight=1/Math.max(.7,dot);
            gx+=weight*(a*r.x()+b*r.z());gz+=weight*(c*r.x()+f*r.z());gt+=weight*(u*r.x()+w*r.z());
            xx+=weight*(1-A*A);xz-=weight*A*B;zz+=weight*(1-B*B);
            xt+=weight*(a*u+b*w-A*C);zt+=weight*(c*u+f*w-B*C);tt+=weight*(u*u+w*w-C*C);
        }
        Rigid step(Rigid t){
            double det=xx*zz-xz*xz;if(det<1e-5)return null;
            double ax=(zz*gx-xz*gz)/det,az=(xx*gz-xz*gx)/det;
            double bx=(zz*xt-xz*zt)/det,bz=(xx*zt-xz*xt)/det;
            double norm=tt-xt*bx-zt*bz;if(norm<.08)return null;
            double dt=(xt*ax+zt*az-gt)/norm;if(Math.abs(dt)>.13)return null;
            double angle=Math.atan2(t.sin(),t.cos())+dt;
            return new Rigid(Math.cos(angle),Math.sin(angle),t.dx()-ax-bx*dt,t.dz()-az-bz*dt);
        }
    }
    private static Rigid refine(List<Hit> hits,Rigid t){
        for(int iter=0;iter<5;iter++){
            var fit=new Normal();var inv=t.inverse();
            for(var h:hits){
                if(cost(t,inv,h)>(iter<2?2.25:1))continue;
                if(h.a.point!=null)fit.add(t,h.a.point,h.b,false);
                if(h.b.point!=null)fit.add(inv,h.b.point,h.a,true);
            }
            t=fit.step(t);if(t==null)return null;
        }
        return t;
    }
    // Require depth from both walks, some genuine two-sided samples,
    // several views and separated viewpoints. Count each cell only once.
    private static boolean check(List<Hit> all,Rigid t,boolean reserved){
        int n=0,ca=0,cb=0,both=0;double e=0,da=0,db=0,span=0;
        V a=null,b=null,p=null;
        var fa=new HashMap<Long,Integer>();var fb=new HashMap<Long,Integer>();
        var l=new HashSet<Long>();var r=new HashSet<Long>();
        var inv=t.inverse();
        for(var h:all){
            double x=cost(t,inv,h);if(x>1)continue;
            if(h.a.point!=null&&l.contains(h.a.key)||h.b.point!=null&&r.contains(h.b.key))continue;
            if(fa.getOrDefault(h.a.frame,0)>=4||fb.getOrDefault(h.b.frame,0)>=4)continue;
            fa.merge(h.a.frame,1,Integer::sum);fb.merge(h.b.frame,1,Integer::sum);
            if(h.a.point!=null){l.add(h.a.key);ca++;}if(h.b.point!=null){r.add(h.b.key);cb++;}
            if(h.a.point!=null&&h.b.point!=null)both++;
            e+=x;n++;
            V point=h.a.point!=null?h.a.point:inv.apply(h.b.point);
            if(a==null){a=h.a.centre;b=h.b.centre;p=point;}
            da=Math.max(da,h.a.centre.minus(a).norm());db=Math.max(db,h.b.centre.minus(b).norm());
            span=Math.max(span,point.minus(p).norm());
        }
        return n>=(reserved?7:14)&&ca>=(reserved?2:5)&&cb>=(reserved?2:5)&&both>=(reserved?1:2)&&
            (reserved||n*7>=all.size())&&e<(reserved?.60*.60:.55*.55)*n&&fa.size()>=3&&fb.size()>=3&&da>=.12&&db>=.12&&span>.48;
    }
    static Rigid solve(List<Hit> raw){
        if(raw.size()<21)return null;
        raw.sort(Comparator.comparingInt(Hit::distance));
        // Reserve every third exposure in each walk. A mixed pair would
        // leak one of the estimation images into verification, so skip it.
        // Repeat for all three offsets. One successful fit cannot win.
        Rigid result=null;int votes=0;
        for(int i=0;i<3;i++){
            var fit=one(raw,i);
            if(fit!=null){
                if(result!=null&&!result.near(fit,raw.get(0).a.centre,.075,.035))return null;
                if(result==null)result=fit;
                votes++;
            }
        }
        return votes>=2?result:null;
    }
    private static Rigid one(List<Hit> raw,int phase){
        var verify=new ArrayList<Hit>();var l=new HashSet<Long>();var r=new HashSet<Long>();var hits=new ArrayList<Hit>();
        var fa=new HashMap<Long,Integer>();var fb=new HashMap<Long,Integer>();
        for(var h:raw){
            if(h.a.point==null&&h.b.point==null)continue;
            if(h.a.frame%3==phase||h.b.frame%3==phase){
                if(h.a.frame%3==phase&&h.b.frame%3==phase)verify.add(h);
                continue;
            }
            if(hits.size()>=160)continue;
            if(h.a.point!=null&&l.contains(h.a.key)||h.b.point!=null&&r.contains(h.b.key))continue;
            if(fa.getOrDefault(h.a.frame,0)>=4||fb.getOrDefault(h.b.frame,0)>=4)continue;
            if(h.a.point!=null)l.add(h.a.key);if(h.b.point!=null)r.add(h.b.key);
            fa.merge(h.a.frame,1,Integer::sum);fb.merge(h.b.frame,1,Integer::sum);
            hits.add(h);
        }
        if(hits.size()<14||verify.size()<7)return null;
        var pairs=new ArrayList<RoomRegistration.Pair>();
        for(var h:hits){
            var a=hint(h.a,h.b);var b=hint(h.b,h.a);
            if(a!=null&&b!=null)pairs.add(new RoomRegistration.Pair(a,b,h.a.point!=null&&h.b.point!=null));
        }
        Rigid best=null;int tries=0;double score=0;
        for(int i=1;i<pairs.size()&&tries<800;i++)for(int j=0;j<i&&tries<800;j++){
            var t=RoomRegistration.seed(pairs.get(i),pairs.get(j));
            if(t==null)continue;tries++;double sum=0;var inv=t.inverse();
            for(var h:hits)sum+=Math.max(0,1-cost(t,inv,h)*.5);
            if(sum>score){best=t;score=sum;}
        }
        if(best==null||score<5)return null;
        var t=refine(hits,best);
        if(t==null)return null;
        if(!check(hits,t,false)||!check(verify,t,true))return null;
        return t;
    }
}
