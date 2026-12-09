package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Replacement boundary: V1 has orientation only; V2 can supply estimated translation,
 * V3 can correct that translation from visual observations. No ARCore dependency.
 */
interface LitePoseSource {
    record Estimate(float[] deviceToEnu,Vec2 owner,long timestampNanos){}
    record MotionStatus(String source,int steps,double distanceMetres){}
    default MotionStatus motionStatus(){return new MotionStatus("Orientation seule",0,0);}
    boolean start();
    void stop();
    Estimate sample(long nowNanos);
    default Estimate sampleAt(long frameNanos,long nowNanos){return sample(nowNanos);}
}
