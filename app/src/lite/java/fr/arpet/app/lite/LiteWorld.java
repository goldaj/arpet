package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import fr.arpet.core.Together;
import java.util.Random;

/** Flat synthetic floor plus optional transient obstacle evidence. */
final class LiteWorld {
    private static final Ground FLAT=p->true;
    private final PetController pet;
    LiteWorld(Random random){pet=new PetController(random);}
    final CloseEncounter encounter=new CloseEncounter();
    final Together together=new Together();
    void reset(){pet.reset();encounter.reset();together.clear();}
    void suspend(){pet.suspend();encounter.reset();together.clear();}
    boolean call(Vec2 owner,Vec2 aim,Ground ground){
        if(!pet.call(owner,aim,ground))return false;
        together.greet();return true;
    }
    boolean called(){return pet.called();}
    void attend(){pet.attend();}
    void setMovementEnabled(boolean enabled){pet.setMovementEnabled(enabled);encounter.reset();together.clear();}
    boolean placeFixed(Vec2 point,Vec2 owner,Ground ground){return pet.placeFixed(point,owner,ground);}
    boolean placeFree(Vec2 point,Vec2 owner,Ground ground){
        if(!pet.placeFree(owner,point,ground))return false;
        encounter.reset();together.clear();
        return true;
    }
    boolean movementEnabled(){return pet.movementEnabled();}
    boolean blocked(){return pet.blocked();}
    Vec2 waypoint(){return pet.waypoint();}
    boolean placed(){return pet.hasPosition();}
    PetController.Snapshot snapshot(){return pet.snapshot();}
    fr.arpet.core.Attention attention(){return pet.attention();}
    void radius(double metres){pet.range(new fr.arpet.core.RoamRange(metres));}
    double radius(){return pet.range().metres();}
    double initialRange(){return pet.range().initial();}
    double framedRange(){return pet.range().framed();}
    double speed(){return pet.speed();}
    int discoveries(){return pet.discoveries();}
    int diversions(){return pet.diversions();}
    Ground.Navigation.Refuge refuge(){return pet.refuge();}
    int visits(){return pet.visits();}
    PetController.Snapshot step(double dt,Vec2 owner,Vec2 centreHit,boolean ready){return step(dt,owner,centreHit,ready,FLAT);}
    PetController.Snapshot step(double dt,Vec2 owner,Vec2 centreHit,boolean ready,Ground ground){
        if(!ready||owner==null||ground==null){pet.suspend();return pet.snapshot();}
        if(!pet.hasPosition()&&!pet.spawnAt(owner,centreHit,ground))return pet.snapshot();
        together.tick(dt);
        return pet.tick(dt,owner,ground,encounter.pausing(),together.attentive());
    }
}
