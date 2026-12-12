package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Approximate raised-point triangulation. Requires parallax, a static scene,
 * two camera poses in the same local world and a trustworthy floor consensus. */
final class ObstacleInference {
    record Observation(Vec2 relativeFootprint,double heightMetres){}
    private ObstacleInference(){}
    /** A point at height h projects at camera + (cameraHeight - h) * ray.
     * Solve the two equations with the actual heights of both acquisitions.
     * The baseline is the physical displacement between the two solved poses. */
    static Observation calibrated(Vec2 baseline,Vec2 oldRay,Vec2 newRay,
                                  double oldHeight,double newHeight,double matchCost){
        double b=baseline.length();
        if(!Double.isFinite(oldHeight+newHeight+matchCost)||
            b<.075||b>.65||oldHeight<.5||newHeight<.5||matchCost>.17)return null;
        Vec2 disparity=oldRay.minus(newRay);
        double separation=disparity.length();
        if(separation*Math.min(oldHeight,newHeight)<.075)return null;
        Vec2 excess=oldRay.times(oldHeight).minus(newRay.times(newHeight)).minus(baseline);
        double h=(excess.x()*disparity.x()+excess.z()*disparity.z())/(separation*separation);
        double lower=Math.min(oldHeight,newHeight);
        if(!Double.isFinite(h)||h<Math.max(.16,.18*lower)||h>Math.min(.95,.71*lower))return null;
        if(h*separation<.035||excess.minus(disparity.times(h)).length()>.018+.08*b)return null;
        Vec2 footprint=newRay.times(newHeight-h);
        if(footprint.length()<.22||footprint.length()>3.0)return null;
        return new Observation(footprint,h);
    }

    /** Horizontal, constant-height observation used by the standalone flow tests. */
    static Observation infer(Vec2 baseline,Vec2 apparent,Vec2 currentFloorProjection,
                             double cameraHeight,double matchCost){
        if(!Double.isFinite(cameraHeight)||cameraHeight<.5)return null;
        return calibrated(baseline,currentFloorProjection.plus(apparent).times(1/cameraHeight),
            currentFloorProjection.times(1/cameraHeight),cameraHeight,cameraHeight,matchCost);
    }
}
