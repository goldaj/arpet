package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.core.Vec2;

/** Gravity-aligned rigid transform. A room name is never a correspondence.
 * At least one measured depth per pair, several non-collinear inliers and
 * confirmation on a different pair of exposures are required. No scale fit. */
final class RoomRegistration {
    // Preserve visual retrieval even with no depths on the archived side.
    // Reward useful geometry most when the current view lacks it.
    static int rank(long[] query,long[] archived,int live,int saved){
        int common=0,total=0;
        for(int j=0;j<16;j++){
            common+=Long.bitCount(query[j]&archived[j]);total+=Long.bitCount(query[j]|archived[j]);
        }
        int boost=Math.min(saved,12)*(live<6?72:22);
        return (4096+boost)*common/Math.max(1,total);
    }
    record Rigid(double cos,double sin,double dx,double dz){
        static final Rigid ID=new Rigid(1,0,0,0);
        V apply(V p){return new V(cos*p.x()-sin*p.z()+dx,p.y(),sin*p.x()+cos*p.z()+dz);}
        Vec2 apply(Vec2 p){return new Vec2(cos*p.x()-sin*p.z()+dx,sin*p.x()+cos*p.z()+dz);}
        Rigid inverse(){return new Rigid(cos,-sin,-cos*dx-sin*dz,sin*dx-cos*dz);}
        Rigid after(Rigid r){
            return new Rigid(cos*r.cos-sin*r.sin,sin*r.cos+cos*r.sin,cos*r.dx-sin*r.dz+dx,sin*r.dx+cos*r.dz+dz);
        }
        double angle(Rigid other){return Math.abs(Math.atan2(cos*other.sin-sin*other.cos,cos*other.cos+sin*other.sin));}
        boolean near(Rigid other,V eye,double radius,double radians){
            return angle(other)<radians&&apply(eye).minus(other.apply(eye)).norm()<radius;
        }
    }
    record Fit(Rigid transform,int inliers,int measured,double rms,double span){}
    record Match(long root,long source,Fit fit){}
    private record Pair(V a,V b,boolean both){}
    private static double sq(double x){return x*x;}
    private static V plane(MetricView frame,int i,double y){
        var f=frame.features().points()[i];var c=frame.camera();
        var r=c.ray(f.x(),f.y());
        if(Math.abs(r.y())<.19)return null;
        double z=(y-c.centre().y())/r.y();
        if(!(z>.32&&z<4.8))return null;
        return c.centre().plus(r.times(z));
    }
    private static double error(Rigid t,Pair q){
        var a=q.a;var b=q.b;
        return sq(t.cos*a.x()-t.sin*a.z()+t.dx-b.x())+
            sq(t.sin*a.x()+t.cos*a.z()+t.dz-b.z())+.5*sq(a.y()-b.y());
    }
    private static Rigid seed(Pair p,Pair q){
        double x=p.a.x()-q.a.x(),z=p.a.z()-q.a.z(),u=p.b.x()-q.b.x(),v=p.b.z()-q.b.z();
        double a=Math.hypot(x,z),b=Math.hypot(u,v);
        if(a<.29||b<.29||Math.abs(a-b)>.10+.05*a)return null;
        double co=(x*u+z*v)/(a*b),si=(x*v-z*u)/(a*b);
        return new Rigid(co,si,p.b.x()-co*p.a.x()+si*p.a.z(),p.b.z()-si*p.a.x()-co*p.a.z());
    }
    /** Current frame to earlier frame. One-sided depths must also be
     * geometrically consistent with the estimated height of the other lens. */
    static Fit fit(MetricView current,MetricView old){return fit(current,old,Rigid.ID,null,MetricView.links(current.features(),old.features()));}
    static Fit fit(MetricView current,MetricView old,Rigid toRoom,java.util.Set<Long> retired,int[] links){
        if(!current.reliable()||!old.reliable()||!current.features().usable()||!old.features().usable())return null;
        Pair[] pairs=new Pair[links.length];int n=0;
        for(int i=0;i<links.length;i++){
            int j=links[i];if(j<0)continue;
            var a=current.point(i);var b=old.point(j);
            if(a==null&&b==null)continue;
            boolean measured=a!=null&&b!=null;
            if(a==null)a=plane(current,i,b.y());
            if(b==null)b=plane(old,j,a.y());
            if(a==null||b==null||Math.abs(a.y()-b.y())>.118)continue;
            if(retired!=null&&retired.contains(RoomMemory.key(toRoom.apply(b))))continue;
            pairs[n++]=new Pair(a,b,measured);
        }
        return solve(pairs,n,current.camera().centre());
    }

    /** Fuse only measurements that agree in the old coordinate system.
     * Each descriptor of the query contributes at most one pair, even
     * when it was visible from many earlier angles. */
    static final class Pool {
        private final MetricView current;
        private final V[] point;
        private final int[] votes;
        Pool(MetricView current){
            this.current=current;point=new V[current.features().size()];votes=new int[point.length];
        }
        boolean add(MetricView old,Rigid toRoom,java.util.Set<Long> retired,int[] links){
            if(!old.reliable()||!current.reliable())return false;
            boolean used=false;
            for(int i=0;i<links.length;i++){
                if(links[i]<0||votes[i]<0)continue;
                var p=old.point(links[i]);if(p==null)continue;
                V q=toRoom.apply(p);
                if(retired!=null&&retired.contains(RoomMemory.key(q)))continue;
                if(point[i]==null){point[i]=q;votes[i]=1;used=true;continue;}
                if(q.minus(point[i]).norm()>.14){votes[i]=-1;continue;}
                point[i]=point[i].times(votes[i]).plus(q).times(1./(1+votes[i]));votes[i]++;used=true;
            }
            return used;
        }
        Fit fit(){
            Pair[] pairs=new Pair[point.length];int n=0,repeat=0;
            for(int i=0;i<point.length;i++){
                if(votes[i]<=0)continue;
                V a=current.point(i),b=point[i];
                boolean both=a!=null;
                if(!both)a=plane(current,i,b.y());
                if(a==null||Math.abs(a.y()-b.y())>.118)continue;
                pairs[n++]=new Pair(a,b,both);if(votes[i]>1)repeat++;
            }
            V eye=current.camera().centre();
            var direct=repeat<2&&n<9?null:solve(pairs,n,eye);
            if(direct!=null||n<3)return direct;
            // A corner at lens height has no useful intersection with its
            // horizontal plane. Use measured landmarks and the query rays
            // directly. Keep the unobserved ranges local to this fit.
            int count=0,repeated=0;
            for(int i=0;i<votes.length;i++)if(votes[i]>0){count++;if(votes[i]>1)repeated++;}
            if(count<9||repeated<3)return null;
            var rays=new V[point.length];
            for(int i=0;i<votes.length;i++)if(votes[i]>0){
                var f=current.features().points()[i];rays[i]=current.camera().ray(f.x(),f.y()).unit();
            }
            Rigid best=null;int high=0,trials=0;double cost=Double.MAX_VALUE;
            for(int i=0;i<n&&trials<48;i++)for(int j=i+1;j<n&&trials<48;j++){
                var guess=seed(pairs[i],pairs[j]);if(guess==null)continue;
                trials++;
                var inverse=guess.inverse();
                int hits=0;double error=0;
                for(int k=0;k<rays.length;k++){
                    if(rays[k]==null)continue;
                    var diff=inverse.apply(point[k]).minus(eye);
                    double d=diff.dot(rays[k]);
                    if(d<.32||d>5.5)continue;
                    double e=diff.dot(diff)-d*d;
                    if(e>sq(.027+.017*d))continue;
                    hits++;error+=e;
                }
                if(hits>high||hits==high&&error<cost){best=guess;high=hits;cost=error;}
            }
            if(best==null||high<9||high*2<count)return null;
            Fit next=null;
            for(int pass=0;pass<2;pass++){
                var inverse=best.inverse();n=0;int witnesses=0;
                for(int i=0;i<rays.length;i++){
                    if(rays[i]==null)continue;
                    V a=current.point(i),b=point[i];
                    boolean both=a!=null;
                    if(!both){
                        var diff=inverse.apply(b).minus(eye);double d=diff.dot(rays[i]);
                        if(d<.32||d>5.5||diff.dot(diff)-d*d>sq(.027+.017*d))continue;
                        a=eye.plus(rays[i].times(d));
                    }
                    var pair=new Pair(a,b,both);pairs[n++]=pair;
                    if(votes[i]>1&&error(best,pair)<sq(.062))witnesses++;
                }
                if(witnesses<3)return null;
                next=solve(pairs,n,eye);
                if(next==null||next.inliers<9||next.span<.47||next.rms>.045||
                    !best.near(next.transform,eye,.055,.04))return null;
                best=next.transform;
            }
            return next;
        }
    }

    private static Fit solve(Pair[] pairs,int n,V eye){
        if(n<6)return null;
        Rigid best=null;int support=0,attempt=0;double cost=1e6;
        final double limit=.108*.108;
        for(int i=0;i<n&&attempt<360;i++)for(int j=i+1;j<n&&attempt<360;j++){
            var h=seed(pairs[i],pairs[j]);if(h==null)continue;
            attempt++;
            int count=0;double sum=0;
            for(int k=0;k<n;k++){
                double e=error(h,pairs[k]);if(e>limit)continue;
                count++;sum+=e;
            }
            if(count>support||count==support&&sum<cost){best=h;support=count;cost=sum;}
        }
        if(best==null||support<6||support*2<n)return null;
        // Refine rotation and translation from all agreeing pairs. Reject
        // narrow rows of tiles and matches concentrated on one small corner.
        double x=0,z=0,u=0,v=0;int m=0;
        for(int k=0;k<n;k++){
            var p=pairs[k];if(error(best,p)>limit)continue;
            x+=p.a.x();z+=p.a.z();u+=p.b.x();v+=p.b.z();m++;
        }
        x/=m;z/=m;u/=m;v/=m;
        double cross=0,dot=0,xx=0,xz=0,zz=0,span=0;
        for(int k=0;k<n;k++){
            var p=pairs[k];if(error(best,p)>limit)continue;
            double ax=p.a.x()-x,az=p.a.z()-z,bx=p.b.x()-u,bz=p.b.z()-v;
            xx+=ax*ax;zz+=az*az;xz+=ax*az;span=Math.max(span,Math.hypot(ax,az));
            dot+=ax*bx+az*bz;cross+=ax*bz-az*bx;
        }
        if(span<.34||(xx*zz-xz*xz)<.0035*m*(xx+zz))return null;
        double norm=Math.hypot(cross,dot);if(norm<.02)return null;
        double co=dot/norm,si=cross/norm;
        var refined=new Rigid(co,si,u-co*x+si*z,v-si*x-co*z);
        double total=0;int votes=0,both=0;
        for(int k=0;k<n;k++){
            double e=error(refined,pairs[k]);if(e>limit)continue;
            votes++;total+=e;if(pairs[k].both)both++;
        }
        if(votes<6||votes*2<n||both<2&&votes<9)return null;
        double rms=Math.sqrt(total/votes);
        // A good fit across a small patch far from the camera can still
        // move the lens substantially. Propagate the residual through the
        // lever arm of the fit, retaining a pixel/triangulation noise floor.
        double arm2=sq(x-eye.x())+sq(z-eye.z());
        double lensError=Math.hypot(.018,rms)*Math.sqrt(1./votes+arm2/(xx+zz));
        if(lensError>(both<2?.071:.092))return null;
        return rms<.072?new Fit(refined,votes,both,rms,span):null;
    }

    /** Compare hypotheses in a common room frame before picking the best.
     * A competing region with nearly the same support defeats the lock. */
    static final class Search {
        private final MetricView frame;
        private final java.util.HashMap<Long,Pool> groups=new java.util.HashMap<>();
        private final java.util.HashMap<Long,Long> sources=new java.util.HashMap<>();
        private final java.util.ArrayList<Match> matches=new java.util.ArrayList<>();
        Search(MetricView frame){this.frame=frame;}
        void consider(long zone,long source,MetricView old,Rigid toRoom){
            consider(zone,source,old,toRoom,null);
        }
        void consider(long zone,long source,MetricView old,Rigid toRoom,java.util.Set<Long> retired){
            if(!old.reliable()||!old.features().usable())return;
            int[] links=MetricView.links(frame.features(),old.features());
            if(groups.computeIfAbsent(zone,k->new Pool(frame)).add(old,toRoom,retired,links))
                sources.putIfAbsent(zone,source);
            var fit=RoomRegistration.fit(frame,old,toRoom,retired,links);
            if(fit!=null)matches.add(new Match(zone,source,new Fit(toRoom.after(fit.transform()),
                fit.inliers(),fit.measured(),fit.rms(),fit.span())));
        }
        Match best(){
            var matches=new java.util.ArrayList<>(this.matches);
            for(var entry:groups.entrySet()){
                var fit=entry.getValue().fit();
                if(fit!=null)matches.add(new Match(entry.getKey(),sources.get(entry.getKey()),fit));
            }
            Match best=null;
            for(var m:matches)if(best==null||m.fit.inliers()>best.fit.inliers())best=m;
            if(best==null)return null;
            for(var m:matches)if(m!=best&&m.fit.inliers()+3>best.fit.inliers()&&
                (m.root!=best.root||!m.fit.transform.near(best.fit.transform,frame.camera().centre(),.19,.12)))return null;
            return best;
        }
    }

    /** Always give the eight best signatures a chance. Expand a failed
     * lookup once, within the background worker budget. Never combine two
     * matches on the same exposure as evidence of a second viewpoint. */
    static final class Lookup {
        private final RoomRegistration normal=new RoomRegistration(),wide=new RoomRegistration();
        private Match first,answer;
        private int pass;
        void clear(){normal.clear();wide.clear();first=answer=null;pass=0;}
        boolean start(Search search){
            first=search.best();answer=normal.confirm(search.frame,first);
            pass=answer==null?0:1;
            return answer==null;
        }
        void more(Search search){
            if(answer!=null)return;
            var alternate=search.best();
            if(alternate==null||first!=null&&(first.root!=alternate.root||
                    !first.fit.transform.near(alternate.fit.transform,search.frame.camera().centre(),.13,.072)))return;
            var next=wide.confirm(search.frame,alternate);
            if(next!=null){answer=next;pass=2;}
        }
        Match result(){return answer;}
        int pass(){return pass;}
    }

    private Match pending;
    private V lastEye;
    private long last;
    void clear(){pending=null;lastEye=null;last=0;}
    /** Require two independently localized camera positions. A single
     * archived view cannot replay itself into a confirmed alignment. */
    Match confirm(MetricView current,Match candidate){
        if(candidate==null)return null;
        V eye=current.camera().centre();long t=current.time();
        if(pending==null||pending.root!=candidate.root||t<=last||t-last>2400_000_000L||
            !pending.fit.transform.near(candidate.fit.transform,eye,.135,.082)){
            pending=candidate;lastEye=eye;last=t;return null;
        }
        if(pending.source==candidate.source||eye.minus(lastEye).norm()<.115)return null;
        // A small patch can have a low distance residual but still
        // rotate the whole room. Check angular uncertainty at both eyes.
        var a=pending.fit;var b=candidate.fit;
        pending=candidate;V previous=lastEye;lastEye=eye;last=t;
        if(!a.transform.near(b.transform,previous,.135,.082))return null;
        if(Math.max(a.rms/a.span,b.rms/b.span)>.08&&!a.transform.near(b.transform,eye,.082,.041))return null;
        // Interpolate around the lens, not an arbitrary room origin.
        double qa=confidence(a),qb=confidence(b),w=qb/(qa+qb);
        var u=a.transform;var v=b.transform;
        double co=u.cos*(1-w)+v.cos*w,si=u.sin*(1-w)+v.sin*w,len=Math.hypot(co,si);
        co/=len;si/=len;
        V at=u.apply(eye).times(1-w).plus(v.apply(eye).times(w));
        var aligned=new Rigid(co,si,at.x()-co*eye.x()+si*eye.z(),at.z()-si*eye.x()-co*eye.z());
        return new Match(candidate.root,candidate.source,new Fit(aligned,b.inliers,b.measured,b.rms,b.span));
    }
    private static double confidence(Fit f){
        return Math.sqrt(f.inliers+f.measured)*Math.min(1,f.span)/Math.max(.018,f.rms);
    }
}
