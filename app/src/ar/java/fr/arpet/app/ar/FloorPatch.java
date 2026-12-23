package fr.arpet.app.ar;

import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.List;

/** A convex ARCore boundary expressed in the current frame's world XZ plane, in metres. */
final class FloorPatch {
    // Experimental tolerances. Never step between two clearly different support levels.
    static final double LEVEL_TOLERANCE = .025;
    static final long STABLE_NS = 300_000_000L;
    private static final double RADIUS = PetTuning.DIAMETER / 2;
    private static final double MIN_FOOTPRINT = Math.PI * RADIUS * RADIUS;
    private static final double MIN_INITIAL_AREA = .65;
    private final double[] boundary;
    private final double winding;
    private final double area;
    final double height;
    final boolean stable;

    FloorPatch(double height, double[] xz, boolean stable) {
        this.height = height;
        this.boundary = xz;
        this.stable = stable;
        double twiceArea = 0;
        for (int i = 0, j = xz.length - 2; i < xz.length; j = i, i += 2)
            twiceArea += xz[j] * xz[i + 1] - xz[i] * xz[j + 1];
        winding = Math.signum(twiceArea);
        area = Math.abs(twiceArea) * .5;
    }

    int vertices(){return boundary.length/2;}
    float x(int vertex){return (float)boundary[2*vertex];}
    float z(int vertex){return (float)boundary[2*vertex+1];}

    // For a convex polygon the entire footprint fits iff it clears every edge.
    boolean supports(double x, double z, double y) {
        if (!stable || Math.abs(y - height) > LEVEL_TOLERANCE || area < MIN_FOOTPRINT)
            return false;
        for (int i = 0, j = boundary.length - 2; i < boundary.length; j = i, i += 2) {
            double dx = boundary[i] - boundary[j], dz = boundary[i + 1] - boundary[j + 1];
            double cross = dx * (z - boundary[j + 1]) - dz * (x - boundary[j]);
            if (winding * cross < RADIUS * Math.sqrt(dx * dx + dz * dz)) return false;
        }
        return true;
    }

    record Placement(int index, Vec2 point) {}

    /** Prefer the lowest plausible large plane. Do not select a tabletop just because
     * the lower plane has not stabilized or is temporarily out of view. */
    static Placement choose(List<FloorPatch> planes, Vec2 camera, double cameraY, float[] vp) {
        double lowest = Double.POSITIVE_INFINITY;
        for (FloorPatch p : planes) {
            double h = cameraY - p.height;
            // A lower fragment may be too small to spawn on yet still rule out a higher table.
            if (h >= .65 && h <= 2.2 && p.area >= MIN_FOOTPRINT) lowest = Math.min(lowest, p.height);
        }
        if (!Double.isFinite(lowest)) return null;
        Placement choice = null;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < planes.size(); i++) {
            FloorPatch p = planes.get(i);
            if (!p.stable || p.area < MIN_INITIAL_AREA || Math.abs(p.height - lowest) > LEVEL_TOLERANCE) continue;
            // Sample rays in screen space by intersecting the two clip equations
            // X = uW and Y = vW at the plane's known height.
            for (int row = -5; row <= 3; row++) for (int col = -4; col <= 4; col++) {
                double u = col * .16, v = row * .15;
                double ax = vp[0] - u * vp[3], az = vp[8] - u * vp[11];
                double bx = vp[1] - v * vp[3], bz = vp[9] - v * vp[11];
                double a = u * vp[15] - vp[12] + (u * vp[7] - vp[4]) * p.height;
                double b = v * vp[15] - vp[13] + (v * vp[7] - vp[5]) * p.height;
                double det = ax * bz - az * bx;
                if (Math.abs(det) < 1e-8) continue;
                double x = (a * bz - az * b) / det, z = (ax * b - a * bx) / det;
                double distance = Math.hypot(x - camera.x(), z - camera.z());
                if (distance < PetTuning.PREFERRED_MIN || distance > PetTuning.PREFERRED_MAX ||
                    !p.supports(x, z, p.height) || !inFrame(vp, x, p.height + RADIUS, z)) continue;
                double score = u * u + (v + .15) * (v + .15) + .25 * Math.abs(distance - 1.25);
                if (score < best) {
                    choice = new Placement(i, new Vec2(x, z));
                    best = score;
                }
            }
        }
        return choice;
    }

    // Sphere against all six frustum planes, using OpenGL column-major storage.
    private static boolean inFrame(float[] m, double x, double y, double z) {
        for (int i = 0; i < 3; i++) for (int sign = -1; sign <= 1; sign += 2) {
            double a = m[3] + sign * m[i], b = m[7] + sign * m[i + 4];
            double c = m[11] + sign * m[i + 8], d = m[15] + sign * m[i + 12];
            if (a*x + b*y + c*z + d < RADIUS * Math.sqrt(a*a + b*b + c*c)) return false;
        }
        return true;
    }
}
