package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import java.util.Random;

/** Flat synthetic floor plus optional transient obstacle evidence. */
final class LiteWorld {
    private static final Ground FLAT=p->true;
    private final PetController pet;
    LiteWorld(Random random){pet=new PetController(random);}
    final CloseEncounter encounter=new CloseEncounter();
    void reset(){pet.reset();encounter.reset();}
    void suspend(){pet.suspend();encounter.reset();}
    void setMovementEnabled(boolean enabled){pet.setMovementEnabled(enabled);encounter.reset();}
    boolean placeFixed(Vec2 point,Vec2 owner,Ground ground){return pet.placeFixed(point,owner,ground);}
    boolean movementEnabled(){return pet.movementEnabled();}
    boolean blocked(){return pet.blocked();}
    boolean placed(){return pet.hasPosition();}
    PetController.Snapshot snapshot(){return pet.snapshot();}
    PetController.Snapshot step(double dt,Vec2 owner,Vec2 centreHit,boolean ready){return step(dt,owner,centreHit,ready,FLAT);}
    PetController.Snapshot step(double dt,Vec2 owner,Vec2 centreHit,boolean ready,Ground ground){
        if(!ready||owner==null||ground==null){pet.suspend();return pet.snapshot();}
        if(!pet.hasPosition()&&!pet.spawnAt(owner,centreHit,ground))return pet.snapshot();
        return pet.tick(dt,owner,ground,encounter.watching());
    }
}
