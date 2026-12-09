package fr.arpet.app.simulation;
import fr.arpet.core.PetController;
import fr.arpet.core.PetPose;
import fr.arpet.core.Vec2;

public final class SimulationWorldTest {
    private static void check(boolean value,String msg){if(!value)throw new AssertionError(msg);}
    private static void near(double a,double b){check(Math.abs(a-b)<1e-8,"Expected "+b+", got "+a);}
    public static void main(String[] args){
        SimulationWorld w=new SimulationWorld();
        var first=w.tick(0);check(first.visible(),"initial spawn");
        check(first.position().distance(w.owner())>=.9&&first.position().distance(w.owner())<=1.65,"spawn range");
        w.advanceOwner();var moved=w.tick(.1);
        // The displacement has an arbitrary angle relative to the spawn; force catch-up if necessary.
        if(moved.state()!=PetController.State.CATCH_UP){w.advanceOwner();moved=w.tick(.1);}
        check(moved.state()==PetController.State.CATCH_UP,"catch-up");
        for(int i=0;i<60;i++)w.tick(.1);
        check(w.pet.snapshot().state()!=PetController.State.CATCH_UP,"catch-up release");
        System.out.println("PASS simulation movement and catch-up");
        var before=w.pet.snapshot();w.setFloor(false);
        var hidden=w.tick(.1);check(!hidden.visible(),"lost floor should hide");
        near(before.age(),hidden.age());check(before.position().equals(hidden.position()),"pet moved without floor");
        w.setFloor(true);check(w.tick(.1).visible(),"floor recovery");
        System.out.println("PASS simulation floor loss and recovery");
        w.reset();w.setWalking(true);w.tick(.1);near(w.owner().z(),.12);
        w.setWalking(false);w.tick(.1);near(w.owner().z(),.12);
        System.out.println("PASS simulation walking controls");
        w.reset();var auto=w.tick(.1);
        for(var mode:SimulationWorld.Preview.values()){
            if(mode==SimulationWorld.Preview.AUTO)continue;
            w.setPreview(mode);var pose=w.pose(w.tick(.1));
            check(pose.verticalScale()>0&&pose.horizontalScale()>0&&pose.elevation()>=0,"preview "+mode);
        }
        check(w.pet.snapshot().equals(auto),"preview mutated autonomous state");
        w.setPreview(SimulationWorld.Preview.REST);PetPose rest=w.pose(w.tick(0));
        w.setPreview(SimulationWorld.Preview.DEEP_REST);PetPose deep=w.pose(w.tick(0));
        check(deep.verticalScale()<rest.verticalScale(),"distinct rest poses");
        w.setPreview(SimulationWorld.Preview.AUTO);check(w.tick(0).position().equals(auto.position()),"preview changed position");
        System.out.println("PASS all six visual previews and isolated state");
        w.reset();check(!w.pet.hasPosition()&&w.preview()==SimulationWorld.Preview.AUTO&&w.floor()&&!w.walking(),"reset");
        check(w.owner().equals(new Vec2(0,0)),"owner reset");check(w.tick(0).visible(),"spawn again");
        System.out.println("PASS simulation reset");
        System.out.println("Simulation contracts: 5 passed");
    }
}
