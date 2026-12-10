package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Approximate raised-point triangulation using the established horizontal floor translation.
 * For a static point at height h, the apparent displacement projected on the floor is
 * H/(H-h) times the real horizontal camera translation. H is the estimated camera height.
 * Requires parallax, a static scene, and a trustworthy floor consensus.
 */
final class ObstacleInference {
    record Observation(Vec2 relativeFootprint,double heightMetres){}
    private ObstacleInference(){}
    static Observation infer(Vec2 baseline,Vec2 apparent,Vec2 currentFloorProjection,
                             double cameraHeight,double matchCost){
        double b=baseline.length();
        if(b<.075||b>.65||cameraHeight<.5||matchCost>.17)return null;
        double scale=(apparent.x()*baseline.x()+apparent.z()*baseline.z())/(b*b);
        if(scale<1.23||scale>3.5)return null;
        if(apparent.minus(baseline.times(scale)).length()>.025+.10*b)return null;
        if(apparent.minus(baseline).length()<.035)return null;
        double height=cameraHeight*(1-1/scale);
        if(height<.16||height>Math.min(.95,cameraHeight-.12))return null;
        Vec2 footprint=currentFloorProjection.times(1/scale);
        if(footprint.length()<.22||footprint.length()>3.0)return null;
        return new Observation(footprint,height);
    }
}
