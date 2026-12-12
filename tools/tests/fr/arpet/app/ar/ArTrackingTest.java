package fr.arpet.app.ar;

import fr.arpet.core.GeoFix;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Random;
import java.util.function.UnaryOperator;

/** Replays the decisions fed by ARCore without claiming an Android tracking test. */
public final class ArTrackingTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static FloorPatch rectangle(double y, double halfWidth, boolean stable) {
        return new FloorPatch(y, new double[]{-halfWidth, -.5, halfWidth, -.5,
            halfWidth, -3, -halfWidth, -3}, stable);
    }

    /** Pinhole looking at the floor along negative Z at 45 degrees. */
    private static float[] viewProjection(double height) {
        float c = (float)Math.sqrt(.5), h = (float)height*c;
        return new float[]{
            1.5f, 0, 0, 0,
            0, c, -c, -c,
            0, -c, -c, -c,
            0, -h, h-.1f, h
        };
    }

    public static void main(String[] args) {
        Vec2 zero = new Vec2(0,0);
        FloorPatch floor = rectangle(0, 2, true), table = rectangle(.75, 1, true);
        float[] vp = viewProjection(1.70);
        var choice = FloorPatch.choose(List.of(table, floor), zero, 1.70, vp);
        check(choice != null && choice.index()==1 && choice.point().z()<0, "table selected over floor");
        check(FloorPatch.choose(List.of(table, rectangle(0,2,false)),zero,1.70,vp)==null,
                "unstable lower floor should delay placement");
        check(FloorPatch.choose(List.of(table,rectangle(0,.1,true)),zero,1.70,vp)==null,
                "small lower fragment should rule out the higher table");
        check(FloorPatch.choose(List.of(rectangle(0,.18,true)),zero,1.70,vp)==null,
                "too narrow for the companion");
        FloorPatch behind = new FloorPatch(0,new double[]{-2,.4,2,.4,2,3,-2,3},true);
        check(FloorPatch.choose(List.of(behind),zero,1.70,vp)==null, "spawn behind camera");
        check(!floor.supports(1.85,-1,0) && floor.supports(1.7,-1,0), "footprint overhang");
        check(!floor.supports(0,-1,.1), "different level accepted");
        check(new FloorPatch(0,new double[]{-2,-3,2,-3,2,0,-2,0},true).supports(0,-1,0),
                "opposite polygon winding rejected");
        System.out.println("PASS visible stable floor, table, boundary, height and narrow surfaces");

        float[] projection={1,0,0,0, 0,1,0,0, 0,0,-1,-1, 0,0,-.1f,0};
        check(ArContinuity.framing(projection,new float[]{0,0,-1}).isEmpty(),"in view");
        check(ArContinuity.framing(projection,new float[]{0,0,1}).contains("derrière"),"behind");
        check(ArContinuity.framing(projection,new float[]{3,0,-1}).contains("droite"),"right");
        check(ArContinuity.framing(projection,new float[]{-3,0,-1}).contains("gauche"),"left");
        check(ArContinuity.framing(projection,new float[]{0,3,-1}).contains("haut"),"above");
        check(ArContinuity.framing(projection,new float[]{0,-3,-1}).contains("bas"),"below");
        System.out.println("PASS behind and all four viewport edges");

        PetController pet = new PetController(new Random(5));
        check(pet.spawnAt(zero,choice.point(),p->floor.supports(p.x(),p.z(),0)), "chosen point lost");
        check(pet.position().equals(choice.point()), "random spawn after floor choice");
        ArContinuity clock = new ArContinuity();
        long start = 10_000_000L;
        check(clock.advance(start)==0 && clock.repeated(start), "duplicate request");
        check(!clock.interrupt(120,false) && clock.interrupt(4200,false), "delayed retry");
        check(!clock.broken() && clock.advance(start+5_000_000_000L)==0,"advanced during interruption");
        check(clock.interrupt(5200,true) && clock.broken(),"terminal loss");
        clock.pause();
        check(clock.broken() && clock.advance(start+6_000_000_000L)==0,"terminal recovery invented a pose");
        clock.reset();
        check(!clock.broken() && clock.owner(zero).equals(zero),"new session");
        check(clock.owner(new Vec2(.18,0)).equals(zero),"hand motion moved owner");
        Vec2 body = clock.owner(new Vec2(1,0));
        check(body.x()>.75 && body.x()<=1,"walking suppressed");
        System.out.println("PASS explicit spawn, clock, interruption, terminal loss and owner estimate");

        Vec2 far = new Vec2(0,4);
        for (int i=0; i<4; i++) pet.tick(.08,far,p->true);
        var before = pet.snapshot();
        UnaryOperator<Vec2> rotate = p -> new Vec2(p.z()+7, -p.x()-3);
        clock.rebase(rotate);
        pet.rebase(rotate);
        var after = pet.snapshot();
        check(after.position().distance(rotate.apply(before.position()))<1e-8,"transfer displaced pet");
        check(after.phase()==before.phase() && before.pose().equals(after.pose()),"transfer interrupted pose");
        check(Vec2.polar(after.heading(),1).distance(Vec2.polar(before.heading()+Math.PI/2,1))<1e-8,
                "transfer changed physical heading");
        check(clock.owner(rotate.apply(body)).distance(rotate.apply(body))<1e-8,"owner not transferred");
        PetController control = new PetController(new Random(5));
        check(control.spawnAt(zero,choice.point(),p->true),"reference placement");
        for(int i=0;i<4;i++) control.tick(.08,far,p->true);
        for(int i=0;i<16;i++){
            var baseline=control.tick(.04,far,p->true);
            var transferred=pet.tick(.04,rotate.apply(far),p->true);
            check(rotate.apply(baseline.position()).distance(transferred.position())<1e-7,
                    "trajectory diverged after transfer");
            check(baseline.state()==transferred.state()&&Math.abs(baseline.phase()-transferred.phase())<1e-7,
                    "animation diverged after transfer");
        }
        System.out.println("PASS same-frame transfer with translation and rotation preserves heading and phase");

        GeoFix gps = new GeoFix(0,0,3,2000,GeoFix.Source.GPS);
        GeoFix network = new GeoFix(0,0,30,3000,GeoFix.Source.NETWORK);
        check(!network.supersedes(gps) && network.source()!=gps.source(), "confused sources");
        check(new GeoFix(0,0,25,8000,GeoFix.Source.NETWORK).supersedes(gps), "stuck on old GPS");
        check(!gps.usable(18_000,15_000,100) && !gps.usable(1000,15_000,100), "freshness");
        check(!gps.toString().contains("latitude") && !network.toString().contains("longitude"),"location log");
        System.out.println("PASS location provider, selection and expiry");
        System.out.println("AR tracking contracts: 5 passed");
    }
}
