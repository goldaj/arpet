package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Random;

/** The image becomes larger by changing the viewpoint, never by animating a scale factor. */
public final class CloseEncounterTest {
    private static final Vec2 ORIGIN=new Vec2(0,0), POINT=new Vec2(0,-1.34);
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.36,.723,90);
    private static final long NS=1_000_000_000L;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static float[] pose(Vec2 lens,double h){
        var v=WorldAnchorTest.basis(Math.atan2(h-.24,POINT.distance(lens)));
        LiteGeometry.viewFromBasis(v,lens,h,v);return v;
    }
    private static void approach(int hz,boolean walking){
        var world=new LiteWorld(new Random(5));
        var centre=new WalkingCentre();
        world.step(0,ORIGIN,POINT,true);
        for(int i=0;i<4*hz;i++){
            double t=i/(double)hz,q=Math.min(1,Math.min(t,4-t));
            long stamp=NS+Math.round(t*NS);
            double height=1.58-.88*q;
            Vec2 camera=new Vec2(.12*q,-.85*q);
            int steps=walking?(int)(t+.5):0;
            Vec2 feet=centre.update(camera,steps,stamp,1.58-height);
            var view=pose(camera,height);
            world.encounter.update(POINT,feet,camera,height,1.58,view,CROP,stamp);
            var s=world.step(1./hz,feet,null,true);
            check(!s.moving()&&s.visible()&&s.position().equals(POINT),"pet dodged a close look "+hz+" t="+t);
            if(i==2*hz)check(world.encounter.watching()&&feet.distance(POINT)>.58,"unexpected overlap");
        }
        world.setMovementEnabled(false);
        check(!world.encounter.watching(),"attention survived mode change");
        var old=world.snapshot();
        for(int i=0;i<2*hz;i++){
            var s=world.step(1./hz,POINT,null,true);
            check(s.position().equals(POINT)&&s.heading()==old.heading(),"fixed pose moved");
        }
    }
    private static void walkThrough(int hz){
        var world=new LiteWorld(new Random(6));
        world.step(0,ORIGIN,POINT,true);
        double min=10;
        for(int i=0;i<2*hz;i++){
            double t=i/(double)hz;
            Vec2 foot=new Vec2(0,-1.1*t);
            world.encounter.update(world.snapshot().position(),foot,foot,1.5,1.5,
                pose(foot,1.5),CROP,NS+Math.round(t*NS));
            var s=world.step(1./hz,foot,null,true);
            min=Math.min(min,s.position().distance(foot));
            check(s.visible(),"late retreat");
        }
        check(min>.40&&world.snapshot().position().distance(POINT)>.6,"pass failed");
    }
    public static void main(String[] args){
        for(int rate:new int[]{15,30,60,90}){
            approach(rate,false);approach(rate,true);walkThrough(rate);
        }
        var encounter=new CloseEncounter();
        var v=pose(ORIGIN,1);
        check(encounter.update(POINT,ORIGIN,ORIGIN,1,1.6,v,CROP,NS),"low lens");
        check(encounter.update(POINT,ORIGIN,ORIGIN,1,1.6,v,CROP,NS),"repeat");
        check(!encounter.update(POINT,ORIGIN,ORIGIN,1.6,1.6,v,CROP,5*NS),"expired");
        System.out.println("PASS close view, lowering and walking through at four cadences");
    }
}
