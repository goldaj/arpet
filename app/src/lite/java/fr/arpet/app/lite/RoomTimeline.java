package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.HashSet;
import java.util.Set;

/** Loss of stereo does not necessarily mean a new camera coordinate
 * system. The origin only has meaning within the very same visit and
 * camera generation. This does not restore a live tracking lock. */
final class RoomTimeline {
    record Capture(long source,long visit,long epoch,long time,V eye,V forward,LiteGeometry.Crop crop,
                   Rigid toSource,long basis){}
    final RoomGraph joins=new RoomGraph();
    private final Set<Long> visits=new HashSet<>();
    private Capture previous,anchor;
    int recoveredHeight;
    int visits(){return visits.size();}
    void interrupt(){previous=anchor=null;}
    private static double distance(V a,V b){return Math.hypot(a.x()-b.x(),a.z()-b.z());}

    // Early releases did not record the horizontal origin separately.
    // Height calibration explicitly preserves horizontal position. Recover
    // this case for the viewer only if the lens, attitude, adjacent stream,
    // height setting and a nonzero position all support the same handoff.
    private static boolean legacyHeight(Capture old,Capture now){
        if(old.basis!=0||now.basis!=0||old.epoch+1!=now.epoch||now.time-old.time>10_000_000_000L)return false;
        double height=now.eye.y();
        return height>=.64&&height<=1.86&&Math.abs(Math.rint(height*20)-height*20)<.25&&
            Math.abs(old.eye.y()-height)>.23&&distance(old.eye,now.eye)<.085&&
            Math.hypot(old.eye.x(),old.eye.z())>.60&&old.forward.dot(now.forward)>.90;
    }

    // A view without an assigned source can still contain a measured
    // edge or a few localized corners. Keep it in its own camera axes if
    // necessary. Negative values exist only in this drawing, never in SQL.
    Capture placeOrphan(long id,Capture now){
        var old=anchor;
        if(old!=null&&plausible(old,now))
            return new Capture(old.source,now.visit,now.epoch,now.time,now.eye,now.forward,now.crop,old.toSource,now.basis);
        var result=new Capture(-id,now.visit,now.epoch,now.time,now.eye,now.forward,now.crop,now.toSource,now.basis);
        if(anchor==null)anchor=result;
        return result;
    }
    private static boolean plausible(Capture old,Capture now){
        long dt=now.time-old.time;
        return dt>0&&old.eye.y()>.34&&old.eye.y()<2.5&&now.eye.y()>.34&&now.eye.y()<2.5&&
            Math.abs(old.eye.y()-now.eye.y())<1.6&&
            distance(old.eye,now.eye)<Math.min(5.5,.4+dt*1.65e-9);
    }

    void add(Capture now){
        visits.add(now.visit);
        var prev=previous;previous=now;
        if(prev==null||prev.visit!=now.visit||now.time<=prev.time||!sameOptics(prev.crop,now.crop))anchor=null;
        if(anchor!=null&&prev.basis!=now.basis)anchor=null;
        if(anchor!=null&&prev.epoch!=now.epoch&&now.basis==0){
            if(legacyHeight(prev,now))recoveredHeight++;
            else anchor=null;
        }
        // Keep the last actually placed observation during an interval
        // without relief. The last raw position is still useful above.
        if(now.source==0)return;
        var old=anchor;anchor=now;
        if(old==null||old.source==now.source)return;
        long dt=now.time-old.time;
        // A short split within one epoch may be a conflict/jump, not a
        // depth gap. A change of stereo epoch can keep the original axes.
        if(old.source>0&&old.epoch==now.epoch&&dt<=2_000_000_000L)return;
        if(!plausible(old,now))return;
        joins.link(old.source,now.source,now.toSource.after(old.toSource.inverse()));
    }
    static boolean sameOptics(LiteGeometry.Crop a,LiteGeometry.Crop b){
        return a!=null&&b!=null&&a.desiredRotation()==b.desiredRotation()&&
            Math.abs(a.x()-b.x())<.0001&&Math.abs(a.y()-b.y())<.0001&&
            Math.abs(a.tanX()-b.tanX())<.0001&&Math.abs(a.tanY()-b.tanY())<.0001;
    }
}
