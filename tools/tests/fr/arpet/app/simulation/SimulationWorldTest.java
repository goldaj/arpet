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
        w.reset();var reference=w.tick(0);w.setWalking(true);w.setPreview(SimulationWorld.Preview.REST);
        w.setWalking(false);w.setFloor(false);w.advanceOwner();w.tick(.1);
        w.setPreview(SimulationWorld.Preview.AUTO);
        check(w.walking()&&w.floor()&&w.owner().equals(new Vec2(0,0)),"preview controls leaked into world");
        check(w.pet.snapshot().equals(reference),"preview advanced the controller");
        w.setFloor(false);w.advanceOwner();w.tick(.1);
        check(w.owner().equals(new Vec2(0,0)),"owner advanced while floor missing");
        System.out.println("PASS no hidden motion during preview or floor loss");
        w.reset();var path=new PetController.Snapshot[1000];
        for(int i=0;i<path.length;i++)path[i]=w.tick(.05);
        w.reset();
        for(int i=0;i<path.length;i++)check(path[i].equals(w.tick(.05)),"reset not reproducible at "+i);
        System.out.println("PASS reset reproduces the autonomous trajectory and poses");
        // The preview shows the settled shape. The live controller must ease
        // into that same shape while keeping the support on the ground.
        w.reset();
        var live=w.tick(0);
        for(int i=0;i<6000&&live.state()!=PetController.State.REST;i++)live=w.tick(.025);
        check(live.state()==PetController.State.REST,"no autonomous rest transition");
        var preview=new SimulationWorld();
        preview.setPreview(live.deepRest()?SimulationWorld.Preview.DEEP_REST:SimulationWorld.Preview.REST);
        double expected=preview.pose(preview.tick(0)).verticalScale();
        check(live.pose().verticalScale()>expected+.10,"rest snapped to preview");
        for(int i=0;i<40;i++)live=w.tick(.025);
        check(live.state()==PetController.State.REST&&Math.abs(live.pose().verticalScale()-expected)<.03,
            "rest did not converge to preview");
        System.out.println("PASS live entry to rest eases towards the preview shape");
        System.out.println("Simulation contracts: 8 passed");
    }
}
