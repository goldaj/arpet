package fr.arpet.app.ar;

import fr.arpet.core.Vec2;
import java.util.function.UnaryOperator;

/** Separate frame timing, tracking discontinuities and body motion from the optical camera. */
final class ArContinuity {
    private long previous = -1;
    private long interruptedSince = -1;
    private boolean broken;
    private Vec2 owner;

    void reset() {
        previous = interruptedSince = -1;
        broken = false;
        owner = null;
    }

    void pause() { previous = interruptedSince = -1; }

    /** A terminal loss cannot be solved with the old pose. Only explicit restart clears it. */
    boolean interrupt(long nowMs, boolean terminal) {
        previous = -1;
        if (interruptedSince < 0) interruptedSince = nowMs;
        broken |= terminal;
        return broken || nowMs - interruptedSince >= 4_000;
    }
    boolean broken() { return broken; }
    Vec2 lastOwner() { return owner; }

    boolean repeated(long stamp) { return stamp <= previous; }

    double advance(long stamp) {
        if (broken || repeated(stamp)) return 0;
        double dt = previous < 0 ? 0 : (stamp - previous) * 1e-9;
        previous = stamp;
        interruptedSince = -1;
        return dt;
    }

    /** Small phone-only excursions should not provoke a chase. The offset is bounded
     * in metres, not a per-frame delay. This is a body proxy, never a camera filter. */
    Vec2 owner(Vec2 camera) {
        if (owner == null) owner = camera;
        Vec2 delta = camera.minus(owner);
        double reach = .22;
        if (delta.length() > reach) owner = camera.minus(delta.unit().times(reach));
        return owner;
    }

    void rebase(UnaryOperator<Vec2> transform) {
        if (owner != null) owner = transform.apply(owner);
    }

    static String framing(float[] vp, float[] centre) {
        double x=centre[0], y=centre[1], z=centre[2];
        double w=vp[3]*x+vp[7]*y+vp[11]*z+vp[15];
        if(w<=0)return "Compagnon derrière vous.";
        double u=(vp[0]*x+vp[4]*y+vp[8]*z+vp[12])/w;
        double v=(vp[1]*x+vp[5]*y+vp[9]*z+vp[13])/w;
        if(Math.max(Math.abs(u),Math.abs(v))<=1.05)return "";
        if(Math.abs(v)>Math.abs(u))return v>0?"Compagnon plus haut.":"Compagnon plus bas.";
        return u>0?"Compagnon à droite.":"Compagnon à gauche.";
    }
}
