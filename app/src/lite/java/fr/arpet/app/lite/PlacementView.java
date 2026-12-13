package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;

/** A tap consumes exactly the previously displayed camera projection, or fails.
 * The view matrix is a snapshot, never the GL thread's mutable matrix. */
record PlacementView(float[] view,LiteGeometry.Crop crop,Vec2 camera,double height,long time,int stream) {
    private boolean current(long now,int currentStream){
        return currentStream==stream && time>0&&now>=time&&now-time<=CaptureTiming.MAX_IMAGE_AGE;
    }

    boolean place(LiteWorld world,FixedPlacement.Target target,Ground ground,long now,int currentStream){
        return current(now,currentStream)&&
            FixedPlacement.place(world,target,view,crop,camera,height,ground);
    }

    /** Libre only, before the first spawn or after an explicit reset. Keep a
     * valid centre hit. Otherwise try just the nearest point of the owner's
     * preferred ring. The normal spawn check still owns obstacle clearance. */
    Vec2 initialFreeHit(Vec2 owner,long now,int currentStream){
        return initialFreeHit(owner,now,currentStream,PetTuning.PREFERRED_MAX);
    }
    Vec2 initialFreeHit(Vec2 owner,long now,int currentStream,double maximum){
        if(!current(now,currentStream)||owner==null)return null;
        Vec2 hit=LiteGeometry.groundHit(view,camera,height);
        if(hit==null)return null;
        Vec2 direction=hit.minus(owner);
        double d=direction.length();
        if(d>=PetTuning.PREFERRED_MIN&&d<=maximum)return hit;
        if(d<1e-6)return null;
        // Stay just inside the inclusive bounds despite floating-point roundoff.
        double range=d<PetTuning.PREFERRED_MIN?PetTuning.PREFERRED_MIN+.005:maximum-.005;
        Vec2 point=owner.plus(direction.times(range/d));
        double x=view[0]*point.x()+view[8]*point.z()+view[12];
        double y=view[1]*point.x()+view[9]*point.z()+view[13];
        double depth=-(view[2]*point.x()+view[10]*point.z()+view[14]);
        double tx=crop.tanX(),ty=crop.tanY();
        // Central half of the displayed image for the feet, and enough
        // clearance to show the full nominal sphere, including in portrait.
        if(!(depth>.04&&Math.abs(x)<=depth*tx*.5&&Math.abs(y)<=depth*ty*.5))return null;
        double r=PetTuning.DIAMETER*.5;
        depth-=view[6]*r;
        return depth>.04+r&&Math.abs(x+view[4]*r)+r*Math.hypot(1,tx)<=depth*tx
            &&Math.abs(y+view[5]*r)+r*Math.hypot(1,ty)<=depth*ty?point:null;
    }
}
