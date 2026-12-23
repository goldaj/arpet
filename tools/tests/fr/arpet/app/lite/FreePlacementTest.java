package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Random;

/** Unplaced or explicitly reset only. The lens can move independently of the walker. */
public final class FreePlacementTest {
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static final long MS=1_000_000L,NOW=1100*MS;
    private static final LiteGeometry.Crop PORTRAIT=new LiteGeometry.Crop(1,1,.36,.78,90);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static PlacementView aim(Vec2 lens,double height,double range){
        float s=(float)Math.sin(Math.atan2(height,range)),c=(float)Math.cos(Math.atan2(height,range));
        float[] view=new float[16];
        LiteGeometry.view(new float[]{1,0,0,0,s,-c,0,c,s},0,lens,height,view);
        return new PlacementView(view,PORTRAIT,lens,height,1000*MS,3);
    }

    public static void main(String[] args){
        var near=aim(ORIGIN,1.25,.62);
        var far=aim(ORIGIN,1.25,1.93);
        var centre=aim(ORIGIN,1.25,1.20);
        Vec2 at=centre.initialFreeHit(ORIGIN,NOW,3);
        check(at.equals(LiteGeometry.groundHit(centre.view(),ORIGIN,centre.height())),"changed valid ray");
        Vec2 close=near.initialFreeHit(ORIGIN,NOW,3),away=far.initialFreeHit(ORIGIN,NOW,3);
        check(close!=null&&close.length()>=PetTuning.PREFERRED_MIN&&close.length()<.91,"steep view");
        check(away!=null&&away.length()<=PetTuning.PREFERRED_MAX&&away.length()>1.64,"shallow view");
        Vec2 owner=new Vec2(3.2,1.1),lens=owner.plus(new Vec2(.12,0));
        Vec2 offset=aim(lens,1.25,.73).initialFreeHit(owner,NOW,3);
        check(offset!=null&&offset.distance(owner)>=PetTuning.PREFERRED_MIN&&offset.distance(lens)<.9,
            "used the lens as the distance centre");
        check(near.initialFreeHit(ORIGIN,NOW,4)==null&&near.initialFreeHit(ORIGIN,1301*MS,3)==null
            &&near.initialFreeHit(ORIGIN,999*MS,3)==null,"stale stream or clock");
        check(aim(ORIGIN,1.25,0).initialFreeHit(ORIGIN,NOW,3)==null,"invented a direction");
        check(aim(ORIGIN,1.25,30).initialFreeHit(ORIGIN,NOW,3)==null,"no ground ray");
        check(aim(ORIGIN,1.25,7).initialFreeHit(ORIGIN,NOW,3)==null,"feet away from centre");
        check(aim(ORIGIN,.72,.44).initialFreeHit(ORIGIN,NOW,3)==null,"sphere clipped");

        var world=new LiteWorld(new Random(5));
        Ground blocked=new Ground(){
            public boolean supports(Vec2 p){return true;}
            public boolean canOccupy(Vec2 p){return false;}
        };
        check(world.step(0,ORIGIN,close,true,blocked).position()==null,"occupied placement");
        check(world.step(0,ORIGIN,close,true).position().equals(close),"initial free placement");
        check(world.step(0,ORIGIN,away,true).position().equals(close),"automatic replacement");
        world.reset();
        check(world.step(0,ORIGIN,away,true).position().equals(away),"explicit replacement");
        world.setMovementEnabled(false);
        check(near.place(world,FixedPlacement.CENTRE,x->true,NOW,3),"fixed placement");
        check(world.snapshot().position().distance(new Vec2(0,-.62))<1e-6,"clamped a fixed ray");
        System.out.println("PASS visible free spawn and explicit reset, distinct owner, obstacles and unchanged fixed ray");
    }
}
