package fr.arpet.app.simulation;

import fr.arpet.core.Ground;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Random;

/** Test-only environment. The controller and pose computation are the production implementations. */
final class SimulationWorld {
    enum Preview { AUTO, BREATH, BLINK, NORMAL_HOP, FAST_HOP, REST, DEEP_REST }
    private static final long SEED = 412;
    static final double WALK_SPEED=1.2;
    private final Random random = new Random(SEED);
    final PetController pet = new PetController(random);
    private final Ground flat = p -> true;
    private Vec2 owner = new Vec2(0,0);
    private boolean walking, floor = true;
    private Preview preview=Preview.AUTO;
    private double previewTime;
    void reset(){
        random.setSeed(SEED);
        pet.reset();owner=new Vec2(0,0);walking=false;floor=true;preview=Preview.AUTO;previewTime=0;
    }
    void setWalking(boolean value){if(preview==Preview.AUTO)walking=value;}
    void setFloor(boolean value){if(preview==Preview.AUTO)floor=value;}
    void advanceOwner(){if(preview==Preview.AUTO && floor)owner=owner.plus(new Vec2(0,3.5));}
    void setPreview(Preview value){preview=value;previewTime=0;}
    Preview preview(){return preview;}
    boolean floor(){return preview!=Preview.AUTO || floor;}
    boolean walking(){return walking;}
    Vec2 owner(){return preview==Preview.AUTO?owner:new Vec2(0,1.3);}
    PetController.Snapshot tick(double dt){
        if(!Double.isFinite(dt)||dt<0)dt=0;
        dt=Math.min(.10,dt);
        if(preview==Preview.AUTO){
            if(walking&&floor)owner=owner.plus(new Vec2(0,dt*WALK_SPEED));
            return pet.tick(dt,owner,floor?flat:null);
        }
        previewTime+=dt;
        boolean moving=preview==Preview.NORMAL_HOP||preview==Preview.FAST_HOP;
        boolean deep=preview==Preview.DEEP_REST;
        PetController.State state=switch(preview){
            case NORMAL_HOP -> PetController.State.WANDER;
            case FAST_HOP -> PetController.State.CATCH_UP;
            case REST, DEEP_REST -> PetController.State.REST;
            default -> PetController.State.IDLE;
        };
        double age=preview==Preview.BLINK?previewTime%1.5:previewTime;
        double period=preview==Preview.FAST_HOP?PetTuning.FAST_PERIOD:PetTuning.NORMAL_PERIOD;
        return new PetController.Snapshot(new Vec2(0,0),state,0,age,(previewTime/period)%1,moving,deep,true);
    }
    PetPose pose(PetController.Snapshot snapshot){return PetPose.from(snapshot);}
}
