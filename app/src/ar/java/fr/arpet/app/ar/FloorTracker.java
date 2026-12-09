package fr.arpet.app.ar;

import com.google.ar.core.Anchor;
import com.google.ar.core.Plane;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingState;
import fr.arpet.core.Ground;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Only detected upward planes are accepted. Floor identity is a heuristic, not semantic recognition. */
final class FloorTracker {
    private static final float MIN_CAMERA_HEIGHT=.65f,MAX_CAMERA_HEIGHT=2.2f;
    private static final float LEVEL_TOLERANCE=.16f;
    private final List<Plane> planes=new ArrayList<>();
    void update(Session session) {
        planes.clear();
        Collection<Plane> all=session.getAllTrackables(Plane.class);
        for(Plane p:all) if(p.getTrackingState()==TrackingState.TRACKING &&
            p.getSubsumedBy()==null && p.getType()==Plane.Type.HORIZONTAL_UPWARD_FACING) planes.add(p);
    }
    private Plane surfaceAt(float x,float z,float y) {
        Plane best=null;float error=Float.POSITIVE_INFINITY;
        for(Plane p:planes){
            float height=p.getCenterPose().ty();
            float delta=Math.abs(height-y);
            if(delta<=LEVEL_TOLERANCE && delta<error &&
                p.isPoseInPolygon(Pose.makeTranslation(x,height,z))){
                best=p;error=delta;
            }
        }
        return best;
    }
    Anchor initialAnchor(Pose camera) {
        // Prefer a sufficiently low horizontal surface with a supported spawn point.
        Plane best=null;float bestX=0,bestZ=0,score=Float.POSITIVE_INFINITY;
        for(Plane p:planes){
            float y=p.getCenterPose().ty(),h=camera.ty()-y;
            if(h<MIN_CAMERA_HEIGHT || h>MAX_CAMERA_HEIGHT)continue;
            for(int i=0;i<16;i++){
                double a=i*Math.PI/8;
                float x=camera.tx()+(float)(1.15*Math.sin(a)),z=camera.tz()+(float)(1.15*Math.cos(a));
                if(!p.isPoseInPolygon(Pose.makeTranslation(x,y,z)))continue;
                float s=Math.abs(h-1.25f);
                if(s<score){score=s;best=p;bestX=x;bestZ=z;}
            }
        }
        if(best==null)return null;
        return best.createAnchor(Pose.makeTranslation(bestX,best.getCenterPose().ty(),bestZ));
    }
    Ground ground(Pose anchor) {
        return point -> {
            float[] w=world(anchor,point);
            return surfaceAt(w[0],w[2],w[1])!=null;
        };
    }
    Anchor nearbyAnchor(Pose current,Vec2 point) {
        float[] w=world(current,point);
        Plane p=surfaceAt(w[0],w[2],w[1]);
        if(p==null)return null;
        // Rebase at the old ground point. Do not select a new height discontinuously.
        return p.createAnchor(Pose.makeTranslation(w[0],w[1],w[2]));
    }
    static float[] world(Pose pose,Vec2 point) {
        float[] out=new float[3];
        pose.transformPoint(new float[]{(float)point.x(),0,(float)point.z()},0,out,0);
        return out;
    }
    static Vec2 local(Pose inverse,float[] world) {
        float[] out=new float[3];inverse.transformPoint(world,0,out,0);
        return new Vec2(out[0],out[2]);
    }
}
