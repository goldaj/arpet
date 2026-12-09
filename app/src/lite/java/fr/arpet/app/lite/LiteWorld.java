package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import java.util.Random;

/** Flat synthetic floor and the same autonomous controller as the other two flavors. */
final class LiteWorld {
    private static final Ground FLAT=p->true;
    private final PetController pet;
    LiteWorld(Random random){pet=new PetController(random);}
    void reset(){pet.reset();}
    void suspend(){pet.suspend();}
    boolean placed(){return pet.hasPosition();}
    PetController.Snapshot snapshot(){return pet.snapshot();}
    PetController.Snapshot step(double dt,Vec2 owner,Vec2 centreHit,boolean ready){
        if(!ready||owner==null){pet.suspend();return pet.snapshot();}
        if(!pet.hasPosition()&&!pet.spawnAt(owner,centreHit,FLAT))return pet.snapshot();
        return pet.tick(dt,owner,FLAT);
    }
}
