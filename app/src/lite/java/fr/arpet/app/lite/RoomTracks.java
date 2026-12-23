package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.List;

/** Re-read a short track with a view on either side of the middle image.
 * No bitmap is required. Only measurements from one uninterrupted camera
 * trajectory can meet. A visual match alone never becomes a landmark. */
final class RoomTracks {
    private record Shot(MetricView frame,Rigid t) {
        Camera eye(){return frame.camera();}
        PlacePrint.Feature feature(int i){return frame.features().points()[i];}
        V ray(int i){
            var f=feature(i);
            return eye().ray(f.x(),f.y()).unit();
        }
        boolean agrees(int i,V p){
            var v=p.minus(eye().centre());
            double z=v.dot(eye().forward());
            if(!(z>.32&&z<4.2))return false;
            double prior=frame.depth()[i];
            if(prior>0&&Math.abs(z-prior)>.045+.061*z)return false;
            var f=feature(i);
            double dx=eye().cx()+eye().fx()*v.dot(eye().right())/z-f.x();
            double dy=eye().cy()+eye().fy()*v.dot(eye().up())/z-f.y();
            return dx*dx+dy*dy<1.12*1.12;
        }
    }
    private Shot first,mid;
    private int[] back;
    private RoomSurvey owner;
    private long visit;
    void clear(){first=mid=null;back=null;owner=null;}
    private static boolean same(Rigid a,Rigid b){
        return Math.abs(a.dx()-b.dx())<.001&&Math.abs(a.dz()-b.dz())<.001&&a.angle(b)<.001;
    }
    List<V> add(RoomSurvey survey,MetricView frame,Rigid t,long visit){
        if(!frame.features().usable()||frame.camera().centre().y()<.45||frame.camera().centre().y()>2.35)return java.util.Collections.emptyList();
        var now=new Shot(frame,t);
        if(owner!=survey||this.visit!=visit||mid!=null&&(
            frame.generation()!=mid.frame.generation()||!RoomTimeline.sameOptics(frame.crop(),mid.frame.crop())||
            !same(t,mid.t)||frame.time()<=mid.frame.time()||frame.time()-mid.frame.time()>1_250_000_000L||
            now.eye().forward().dot(mid.eye().forward())<.87))clear();
        owner=survey;this.visit=visit;
        List<V> recovered=java.util.Collections.emptyList();
        if(mid!=null){
            double step=now.eye().centre().minus(mid.eye().centre()).norm();
            if(step<.055)return java.util.Collections.emptyList();
            if(step>.55){first=null;back=null;mid=now;return java.util.Collections.emptyList();}
            int[] links=MetricView.links(frame.features(),mid.frame.features());
            if(first!=null&&frame.time()-first.frame.time()<=2_100_000_000L)recovered=complete(now,links);
            first=mid;back=links;
        }
        mid=now;return recovered;
    }
    private List<V> complete(Shot last,int[] links){
        V a=first.eye().centre(),b=mid.eye().centre(),c=last.eye().centre();
        V delta=c.minus(a);
        double span=delta.norm();
        if(span<.135||span>.85)return java.util.Collections.emptyList();
        var supported=new ArrayList<V>();
        var unknown=new ArrayList<V>();
        for(int k=0;k<links.length;k++){
            int j=links[k];if(j<0)continue;
            int i=back[j];if(i<0)continue;
            var f=first.feature(i);var m=mid.feature(j);var l=last.feature(k);
            if(f.distance(m)>28||l.distance(m)>28||f.distance(l)>32)continue;
            V u=first.ray(i),v=mid.ray(j),w=last.ray(k);
            double cos=u.dot(w),det=1-cos*cos;
            if(det<.009||cos<.81||u.cross(v).norm()<.035||w.cross(v).norm()<.035)continue;
            double da=(delta.dot(u)-cos*delta.dot(w))/det;
            double dc=(cos*delta.dot(u)-delta.dot(w))/det;
            if(da<=.32||dc<=.32)continue;
            V p=a.plus(u.times(da)),q=c.plus(w.times(dc));
            if(p.minus(q).norm()>.008+.007*da)continue;
            var centre=p.plus(q).times(.5);
            if(centre.y()<-.065||centre.y()>3.25||
               !first.agrees(i,centre)||!mid.agrees(j,centre)||!last.agrees(k,centre))continue;
            // Keep the third view independent of the two-ray estimate.
            if(centre.minus(b).cross(v).norm()>.006+.006*da)continue;
            boolean measured=first.frame.depth()[i]>0||mid.frame.depth()[j]>0||last.frame.depth()[k]>0;
            (measured?supported:unknown).add(mid.t.apply(centre));
        }
        // A lone unmeasured moving motif cannot create a surface.
        if(supported.size()+unknown.size()>=4)supported.addAll(unknown);
        return supported;
    }
}
