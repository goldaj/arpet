package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A measured 3D segment, drawn only in the archive viewer. It cannot
 * fill a gap, vote for an occupied volume or anchor the camera. */
record RoomEdge(int track,V a,V b,int quality){
    RoomEdge transform(Rigid pose){return new RoomEdge(track,pose.apply(a),pose.apply(b),quality);}
    boolean valid(){
        double d=b.minus(a).norm();
        return d>=.10&&d<=3.6&&Math.min(a.y(),b.y())>=-.08&&Math.max(a.y(),b.y())<=3.35;
    }
    boolean excluded(java.util.Set<Long> retired){
        if(retired==null||retired.isEmpty())return false;
        int n=(int)Math.ceil(b.minus(a).norm()/.067);
        for(int i=0;i<=n;i++)if(retired.contains(RoomMemory.key(a.plus(b.minus(a).times((double)i/n)))))return true;
        return false;
    }
    private boolean visible(DepthSweep.View view){
        var c=view.camera();var m=view.mask();
        int n=(int)Math.ceil(b.minus(a).norm()/.045);
        for(int i=0;i<=n;i++){
            V v=a.plus(b.minus(a).times((double)i/n)).minus(c.centre());
            double z=v.dot(c.forward());
            if(!(z>=.25&&z<=5))return false;
            int x=(int)Math.round(c.cx()+c.fx()*v.dot(c.right())/z);
            int y=(int)Math.round(c.cy()+c.fy()*v.dot(c.up())/z);
            if(x<0||y<0||x>=view.image().width()||y>=view.image().height())return false;
            if(m!=null&&(SceneObjects.moving(m.label(x,y))||m.label(x,y)==SceneObjects.SCREEN))return false;
        }
        return true;
    }
    static List<RoomEdge> measure(List<SceneTracks.Line> lines,DepthSweep.View view){
        if(lines.isEmpty())return Collections.emptyList();
        var out=new ArrayList<RoomEdge>();
        for(var line:lines){
            double[] p=line.xyz();
            if(p==null||p.length!=6||!(line.views()>=4&&line.residualPx()<.85&&line.parallaxDeg()>5.5))continue;
            int score=(int)Math.round(Math.min(line.views(),12)*8+Math.min(line.parallaxDeg(),20)*4+60*(1-line.residualPx()));
            var e=new RoomEdge(line.id(),new V(p[0],p[1],p[2]),new V(p[3],p[4],p[5]),score);
            if(e.valid()&&e.visible(view))out.add(e);
        }
        return Collections.unmodifiableList(out);
    }
}
