package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import fr.arpet.core.Ground;

/** A tap consumes exactly the previously displayed camera projection, or fails.
 * The view matrix is a snapshot, never the GL thread's mutable matrix. */
record PlacementView(float[] view,LiteGeometry.Crop crop,Vec2 camera,double height,long time,int stream) {
    boolean place(LiteWorld world,FixedPlacement.Target target,Ground ground,long now,int currentStream){
        return currentStream==stream && time>0&&now>=time&&now-time<=CaptureTiming.MAX_IMAGE_AGE&&
            FixedPlacement.place(world,target,view,crop,camera,height,ground);
    }
}
