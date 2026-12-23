package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Sensor orientation and pedestrian odometry, independent of ARCore. */
interface LitePoseSource {
    record Estimate(float[] deviceToEnu,Vec2 owner,long timestampNanos){}
    record MotionStatus(String source,int steps,double distanceMetres,int ignoredSteps){
        MotionStatus(String source,int steps,double distanceMetres){this(source,steps,distanceMetres,0);}
    }
    default MotionStatus motionStatus(){return new MotionStatus("Orientation seule",0,0);}
    boolean start();
    void stop();
    Estimate sample(long nowNanos);
    default Estimate sampleAt(long frameNanos,long nowNanos){return sample(nowNanos);}
}
