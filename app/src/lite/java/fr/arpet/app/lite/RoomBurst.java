package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.nio.ByteBuffer;
import java.util.ArrayList;

/** A rolling second pass over solved, unpainted camera images. Only a
 * single target is scheduled per arrival. An unarchived exposure can
 * corroborate a measurement, but cannot create a new archive entry. */
final class RoomBurst<T> {
    private static final long MS=1_000_000L;
    private static final int CAP=12;
    private final ArrayList<Shot<T>> shots=new ArrayList<>(CAP);
    private long epoch;
    private int phase;
    private static final class Shot<T> {
        final T id;
        final View view;
        final int samples;
        boolean done;
        Shot(T id,View view,int samples){this.id=id;this.view=view;this.samples=samples;}
    }
    record Work<T>(T id,View target,View key,View later,View fourth,int ox,int oy){
        DepthSweep.Result measure(DepthSweep sweep,int stride){
            return sweep.revisit(target,key,later,fourth,stride,ox,oy);
        }
    }
    void clear(){shots.clear();phase=0;}
    private static double cost(Camera a,Camera other){
        double cos=a.forward().dot(other.forward());
        if(cos<.87)return 10;
        var d=other.centre().minus(a.centre());
        double base=d.norm(),parallax=d.cross(a.forward()).norm();
        if(base<.075||base>.62||parallax<.045&&base<.15)return 10;
        return Math.abs(.215-base)+.95*(1-cos)+.25*(base-parallax);
    }
    Work<T> add(long generation,T id,View now,int samples,boolean free){
        var c=now.camera();
        if(c==null||now.image().blurred()||now.image().time()!=c.time())return null;
        if(!shots.isEmpty()){
            var old=shots.get(shots.size()-1).view;
            if(generation!=epoch||c.time()<=old.camera().time()||
                !RoomTimeline.sameOptics(now.image().crop(),old.image().crop()))clear();
        }
        epoch=generation;
        if(c.centre().y()<.45||c.centre().y()>2.35||now.mask()!=null&&now.mask().hasMotion()){
            clear();return null;
        }
        while(!shots.isEmpty()&&c.time()-shots.get(0).view.camera().time()>1_650*MS)shots.remove(0);
        Shot<T> target=null;View other=null;
        if(free&&shots.size()>=2){
            double best=1.2;
            for(var a:shots){
                if(a.id==null||a.done)continue;
                var eye=a.view.camera();
                if(c.time()-eye.time()<55*MS)continue;
                double right=cost(eye,c);if(right>=best)continue;
                for(var b:shots){
                    var key=b.view.camera();
                    if(a==b||Math.abs(eye.time()-key.time())<48*MS||
                        c.centre().minus(key.centre()).norm()<.078)continue;
                    double left=cost(eye,key);
                    double score=left+right+.014*Math.min(9,a.samples)
                        +(key.time()>eye.time()?.04:0)+.03*(c.time()-eye.time())*1e-9;
                    if(score<best){best=score;target=a;other=b.view;}
                }
            }
        }
        if(shots.size()>=CAP)shots.remove(0);
        shots.add(new Shot<>(id,now,samples));
        if(target==null)return null;
        target.done=true;
        // Interleave with the normal (4+6i, 4+6j) lattice.
        int offset=phase++%3;
        View fourth=null;double best=.52;
        for(var s:shots){
            if(s==target||s.view==other||s.view==now)continue;
            var eye=s.view.camera();
            double q=cost(target.view.camera(),eye);
            if(q>=best||eye.centre().minus(c.centre()).norm()<.052||
                eye.centre().minus(other.camera().centre()).norm()<.052)continue;
            best=q;fourth=s.view;
        }
        return new Work<>(target.id,target.view,other,now,fourth,offset==1?0:3,offset==2?0:3);
    }

    // Do not turn a single weak match across a depth boundary into an
    // isolated speck of furniture. A very strong, separately verified
    // match remains useful for thin objects even in a short glimpse.
    private static boolean supported(DepthSweep.Point p,DepthSweep.Result result,boolean independent){
        if(independent&&p.score()>.955)return true;
        for(var q:result.points()){
            if(p==q||!q.checked()||q.score()<.87)continue;
            int x=p.x()-q.x(),y=p.y()-q.y();
            if(x*x+y*y>21*21||Math.abs(p.depth()-q.depth())>.05+.068*p.depth())continue;
            return true;
        }
        return false;
    }

    /** Store only original pixel coordinates and verified depth, in mm.
     * Each row belongs to the target, never to the later witness. */
    static byte[] encode(Work<?> w,DepthSweep.Result result){
        if(result.checked()==0)return null;
        var c=w.target.camera();
        var out=ByteBuffer.allocate(6*result.checked());
        for(var p:result.points()){
            if(!p.checked()||p.score()<.89||p.depth()<.32||p.depth()>4.2||p.world().y()<-.065||p.world().y()>3.25||
               SceneObjects.moving(p.label())||p.label()==SceneObjects.SCREEN)continue;
            if(c.centre().plus(c.ray(p.x(),p.y()).times(p.depth())).minus(p.world()).norm()>.025||
                !supported(p,result,w.fourth!=null))continue;
            out.put((byte)p.x()).put((byte)p.y()).putShort((short)Math.round(1000*p.depth()));
            out.put((byte)p.label()).put((byte)Math.min(255,Math.round(255*p.score())));
        }
        return out.position()==0?null:java.util.Arrays.copyOf(out.array(),out.position());
    }
    interface Reader {void sample(V p,int label,double quality,int x,int y);}
    static boolean read(byte[] data,Camera c,Reader dest){
        if(data==null||data.length==0||data.length%6!=0||data.length>6*640)return false;
        // Fail closed on a malformed supplement. The original remains readable.
        var b=ByteBuffer.wrap(data);
        for(int pass=0;pass<2;pass++){
            b.rewind();
            while(b.hasRemaining()){
                int x=b.get()&255,y=b.get()&255;
                double depth=(b.getShort()&65535)*.001;
                int label=b.get()&255,score=b.get()&255;
                if(x>=128||y>=192||depth<.32||depth>4.2||label>=SceneObjects.CLASSES||
                    SceneObjects.moving(label)||label==SceneObjects.SCREEN||score<226)return false;
                var point=c.centre().plus(c.ray(x,y).times(depth));
                if(!(point.y()>=-.07&&point.y()<=3.26))return false;
                if(pass==1)dest.sample(point,label,score/255.,x,y);
            }
        }
        return true;
    }
}
