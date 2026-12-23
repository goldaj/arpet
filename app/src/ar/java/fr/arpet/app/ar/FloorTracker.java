package fr.arpet.app.ar;

import com.google.ar.core.Anchor;
import com.google.ar.core.Plane;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingState;
import fr.arpet.app.render.Guides;
import fr.arpet.core.Ground;
import fr.arpet.core.Vec2;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Sample only upward, tracked planes. Never use a stale polygon after a merge. */
final class FloorTracker {
    private record Level(float y, long since) {}
    private final Map<Plane,Level> levels = new HashMap<>();
    private final List<Plane> planes = new ArrayList<>();
    private final List<FloorPatch> patches = new ArrayList<>();

    void clear() {
        levels.clear();
        planes.clear();
        patches.clear();
    }

    void update(Session session, long frameTime) {
        planes.clear();
        patches.clear();
        for (Plane p : session.getAllTrackables(Plane.class)) {
            if (p.getTrackingState() != TrackingState.TRACKING || p.getSubsumedBy() != null ||
                p.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING) continue;
            Pose pose = p.getCenterPose();
            FloatBuffer vertices = p.getPolygon().duplicate();
            if (vertices.remaining() < 6 || (vertices.remaining() & 1) != 0) continue;
            Level level = levels.get(p);
            if (level == null || Math.abs(level.y - pose.ty()) > FloorPatch.LEVEL_TOLERANCE) {
                level = new Level(pose.ty(), frameTime);
                levels.put(p, level);
            }
            float[] matrix = new float[16];
            pose.toMatrix(matrix, 0);
            double[] xz = new double[vertices.remaining()];
            for (int j = 0; j < xz.length; j += 2) {
                float x = vertices.get(), z = vertices.get();
                xz[j] = matrix[0]*x + matrix[8]*z + matrix[12];
                xz[j+1] = matrix[2]*x + matrix[10]*z + matrix[14];
            }
            planes.add(p);
            patches.add(new FloorPatch(pose.ty(), xz, frameTime - level.since >= FloorPatch.STABLE_NS));
        }
        levels.keySet().retainAll(planes);
    }

    Anchor initialAnchor(Pose camera, float[] vp) {
        FloorPatch.Placement start = FloorPatch.choose(patches, new Vec2(camera.tx(), camera.tz()), camera.ty(), vp);
        return start == null ? null : anchorAt(start.index(), start.point().x(), start.point().z());
    }

    /** Same world-space boundaries as support testing. Stability only describes
     * the measured height, not whether the footprint fits at a given point. */
    void outline(Guides guides,float[] vp){
        for(FloorPatch patch:patches){
            float y=(float)patch.height;
            String layer=patch.stable?"ar.plane.stable":"ar.plane.pending";
            int color=patch.stable?0xFF47E596:0xFFFFB84A;
            for(int i=0,j=patch.vertices()-1;i<patch.vertices();j=i++)
                guides.world(layer,color,vp,patch.x(j),y,patch.z(j),patch.x(i),y,patch.z(i));
        }
    }

    private Anchor anchorAt(int i, double x, double z) {
        Anchor candidate = planes.get(i).createAnchor(Pose.makeTranslation((float)x, (float)patches.get(i).height, (float)z));
        if (candidate.getTrackingState() == TrackingState.TRACKING) return candidate;
        candidate.detach();
        return null;
    }

    private int support(double x, double y, double z) {
        for (int i = 0; i < patches.size(); i++)
            if (patches.get(i).supports(x, z, y)) return i;
        return -1;
    }

    Ground ground(Pose anchor) {
        float[] m = new float[16];
        anchor.toMatrix(m, 0);
        return p -> support(m[0]*p.x() + m[8]*p.z() + m[12],
            m[1]*p.x() + m[9]*p.z() + m[13], m[2]*p.x() + m[10]*p.z() + m[14]) >= 0;
    }

    Anchor nearbyAnchor(Pose current, Vec2 point) {
        float[] w = world(current, point);
        int i = support(w[0], w[1], w[2]);
        if (i < 0) return null;
        // Transfer XZ only. Preserve the old world height to avoid an abrupt vertical jump.
        Anchor next = planes.get(i).createAnchor(Pose.makeTranslation(w[0], w[1], w[2]));
        if (next.getTrackingState() == TrackingState.TRACKING) return next;
        next.detach();
        return null;
    }

    static float[] world(Pose pose, Vec2 point) {
        float[] out = new float[3];
        pose.transformPoint(new float[]{(float)point.x(), 0, (float)point.z()}, 0, out, 0);
        return out;
    }
    static Vec2 local(Pose inverse, float[] world) {
        float[] out = new float[3];
        inverse.transformPoint(world, 0, out, 0);
        return new Vec2(out[0], out[2]);
    }
}
