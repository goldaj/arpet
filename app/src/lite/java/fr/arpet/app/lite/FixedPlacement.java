package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.Vec2;

/** Touch placement is explicitly a diagnostic action, never an autonomous move.
 * Coordinates are normalized to the actual camera viewport. */
final class FixedPlacement {
    record Target(double x,double y){
        Target{
            if(!Double.isFinite(x)||!Double.isFinite(y)||x<0||x>1||y<0||y>1)
                throw new IllegalArgumentException("Invalid touch");
        }
    }
    static final Target CENTRE=new Target(.5,.5);
    private FixedPlacement(){}
    static Vec2 hit(Target target,float[] view,LiteGeometry.Crop crop,Vec2 owner,double height){
        return LiteGeometry.groundHit(view,crop,owner,height,target.x(),target.y());
    }
    static boolean place(LiteWorld world,Target target,float[] view,LiteGeometry.Crop crop,Vec2 owner,double height,Ground ground){
        if(world.movementEnabled())return false;
        Vec2 hit=hit(target,view,crop,owner,height);
        return hit!=null&&world.placeFixed(hit,owner,ground);
    }
}
