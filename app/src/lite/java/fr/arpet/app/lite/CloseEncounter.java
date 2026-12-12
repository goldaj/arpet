package fr.arpet.app.lite;

import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;

/** Looking closely is an invitation to pause. It never sets a position, a
 * camera direction or a walking target. Only a new image can renew attention. */
final class CloseEncounter {
    private static final long NS=1_000_000_000L;
    private double previous=Double.NaN, outer;
    private long time=-1, lastSeen=-1, nearUntil=-1;
    private boolean watching;
    void reset(){
        previous=Double.NaN;time=lastSeen=nearUntil=-1;watching=false;
    }
    boolean watching(){return watching;}
    boolean update(Vec2 pet,Vec2 owner,Vec2 lens,double height,double initial,float[] view,
                   LiteGeometry.Crop crop,long stamp){
        if(pet==null||owner==null||lens==null||view==null||crop==null||stamp<=0){reset();return false;}
        if(stamp<=time)return watching;
        if(time>=0&&stamp-time>500_000_000L)reset();
        double distance=pet.distance(lens);
        double dt=time>0?(stamp-time)*1e-9:0;
        time=stamp;
        // A decaying maximum catches slow approaches as well as a quick lean.
        outer=Double.isNaN(previous)?distance:Math.max(distance,outer-.055*dt);
        previous=distance;
        boolean seen=LiteGeometry.inView(view,crop,pet,PetTuning.DIAMETER*.5)
            ||LiteGeometry.inView(view,crop,pet,0);
        if(seen)lastSeen=stamp;
        double feet=pet.distance(owner);
        boolean looking=lastSeen>0&&stamp-lastSeen<550_000_000L;
        boolean bent=initial-height>.105;
        if(looking&&distance<1.53&&feet<1.66
                &&(outer-distance>.055||distance<1.13||bent)){
            nearUntil=stamp+(bent?2*NS:NS);
        }
        // Keep voluntary navigation outside the usual personal space. A
        // physical pass through the companion always has priority over gaze.
        if(feet<.58||feet>=1.68||distance>1.82)nearUntil=-1;
        watching=nearUntil>=stamp;
        return watching;
    }
}
