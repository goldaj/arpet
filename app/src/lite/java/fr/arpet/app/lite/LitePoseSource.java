package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Replacement boundary: V1 has orientation only; V2 can supply estimated translation,
 * V3 can correct that translation from visual observations. No ARCore dependency.
 */
interface LitePoseSource {
    record Estimate(float[] deviceToEnu,Vec2 owner,long timestampNanos){}
    boolean start();
    void stop();
    Estimate sample(long nowNanos);
}
