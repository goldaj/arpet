package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;
import fr.arpet.core.RoamRange;
import fr.arpet.core.Vec2;
import java.util.Random;

/** Compare the camera frustum to a sampled 48 cm sphere independently of
 * the tangent-plane test. Verify that a failed manual request is a no-op. */
public final class FreeFramingTest {
    private static final long NOW=1_000_000_000L;
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static final PetTouch.Area STANDARD=new PetTouch.Area(540,125,721,0,0,0,0);
    private static final Ground CLEAR=p->true;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}

    private static PlacementView aim(Vec2 lens,double height,double pitch,double vertical){
        float s=(float)Math.sin(Math.toRadians(pitch)),c=(float)Math.cos(Math.toRadians(pitch));
        float[] view=new float[16];
        LiteGeometry.view(new float[]{1,0,0,0,s,-c,0,c,s},0,lens,height,view);
        return new PlacementView(view,new LiteGeometry.Crop(1,1,vertical*.50,vertical,90),lens,height,NOW,2);
    }
    private static FreeFraming.Aim target(PlacementView eye, double range,PetTouch.Area area){
        var ring=new RoamRange(range);
        return FreeFraming.choose(eye,ORIGIN,NOW+42_000_000,2,ring.initial(),ring.framed(),area,540,924);
    }
    private static void inside(PlacementView eye,Vec2 point,PetTouch.Area area){
        float[] view=eye.view();
        for(int lat=-6;lat<=6;lat++){
            double y=.24+.24*Math.sin(lat*Math.PI/12);
            double radius=.24*Math.cos(lat*Math.PI/12);
            for(int i=0;i<16;i++){
                double x=point.x()+radius*Math.sin(i*Math.PI/8);
                double z=point.z()+radius*Math.cos(i*Math.PI/8);
                double depth=-(view[2]*x+view[6]*y+view[10]*z+view[14]);
                double u=.5+.5*(view[0]*x+view[4]*y+view[8]*z+view[12])/(depth*eye.crop().tanX());
                double v=.5-.5*(view[1]*x+view[5]*y+view[9]*z+view[13])/(depth*eye.crop().tanY());
                check(depth>.04&&u>.01&&u<.99,"horizontal field");
                check(v*924>area.top()&&v*924<area.bottom(),"panel intersects sphere");
                check(u*540<area.left()||u*540>area.right()||v*924<area.upper()||v*924>area.lower(),
                    "map intersects sphere");
            }
        }
    }

    public static void main(String[] args){
        var low=aim(ORIGIN,1.8,6,.723);
        var down=target(low,2,STANDARD);
        check(down.reason()==FreeFraming.Reason.DOWN&&down.degrees()>0,"aim down");
        check(target(aim(ORIGIN,1.8,6+down.degrees(),.723),2,STANDARD).point()!=null,"follow hint");
        var room=target(low,5,STANDARD);
        check(room.point()!=null&&room.point().length()>1.65,"use explicitly extended range");
        double advice=FreeFraming.suggest(low,ORIGIN,NOW,2,2,STANDARD,540,924,CLEAR);
        check(advice>2&&target(low,advice,STANDARD).point()!=null,"suggested radius fits");
        check(FreeFraming.suggest(low,ORIGIN,NOW,2,2,STANDARD,540,924,p->false)==0,"blocked suggestion");
        check(FreeFraming.suggest(low,ORIGIN,NOW,2,5,STANDARD,540,924,CLEAR)==0,"no implicit decrease");
        check(target(aim(ORIGIN,.72,80,.72),2,STANDARD).arrow()==-1,"aim up");
        var horizon=aim(ORIGIN,.78,0,.723);
        check(LiteGeometry.groundHit(horizon.view(),ORIGIN,horizon.height())==null,"no central ray");
        check(target(horizon,2,STANDARD).point()==null,"horizon beyond selected radius");
        var lower=target(horizon,4,STANDARD);
        check(lower.point()!=null,"lower ray available");
        inside(horizon,lower.point(),STANDARD);
        check(target(aim(ORIGIN,1.8,-35,.723),6,STANDARD).point()==null,"no ground visible");
        var leftMap=new PetTouch.Area(540,125,721,10,488,238,716);
        var rightMap=new PetTouch.Area(540,125,721,302,488,530,716);
        var looking=aim(ORIGIN,1.24,29,.723);
        var left=target(looking,2,leftMap);
        var right=target(looking,2,rightMap);
        check(left.point()!=null&&right.point()!=null&&left.point().x()>0&&right.point().x()<0,"clear map");
        check(FreeFraming.choose(low,ORIGIN,NOW-1,2,1.65,4,null,0,0)==FreeFraming.WAIT,"future exposure");
        check(FreeFraming.choose(low,ORIGIN,NOW,4,1.65,4,null,0,0)==FreeFraming.WAIT,"stale stream");
        check(FreeFraming.choose(low,ORIGIN,NOW+500_000_000L,2,1.65,4,null,0,0)==FreeFraming.WAIT,"stale pose");
        var world=new LiteWorld(new Random(5));
        world.setMovementEnabled(true);
        var old=new Vec2(0,-1.16);
        check(world.placeFree(old,ORIGIN,CLEAR),"first place");
        world.step(.02,ORIGIN,null,true);
        var before=world.snapshot();
        check(!world.placeFree(null,ORIGIN,CLEAR)&&!world.placeFree(ORIGIN,ORIGIN,CLEAR)
              &&!world.placeFree(new Vec2(0,-1.4),ORIGIN,p->false)
              &&!world.placeFree(room.point(),ORIGIN,CLEAR),"unavailable target");
        check(before.equals(world.snapshot()),"lost companion after rejected placement");
        world.radius(5);
        check(world.placeFree(room.point(),ORIGIN,CLEAR),"new target");
        world.setMovementEnabled(false);
        var fixed=world.snapshot();
        check(!world.placeFree(old,ORIGIN,CLEAR)&&fixed.equals(world.snapshot()),"locked companion");

        int cases=0,accepted=0,wide=0;
        var areas=new PetTouch.Area[]{STANDARD,new PetTouch.Area(540,72,924,0,0,0,0),
            new PetTouch.Area(540,235,684,0,0,0,0),leftMap,rightMap};
        for(var area:areas)for(var lens:new Vec2[]{ORIGIN,new Vec2(.10,.06)})
        for(double height:new double[]{.68,1.25,1.75,2.4})for(double fy:new double[]{.58,.72,.95})
        for(double distance:new double[]{1.50,2,2.25,4,6})for(int pitch=-20;pitch<=90;pitch+=2){
            var image=aim(lens,height,pitch,fy);
            var result=target(image,distance,area);
            cases++;
            if(result.point()==null)continue;
            double d=result.point().distance(ORIGIN);
            check(d>=PetTuning.PREFERRED_MIN&&d<=new RoamRange(distance).framed(),"within radius");
            check(d<new RoamRange(distance).follow(),"no immediate catch-up");
            inside(image,result.point(),area);
            if(d>1.65)wide++;
            accepted++;
        }
        check(accepted>cases/5&&wide>100,"usable placement");
        System.out.printf("Free framing %d/%d visible, %d extended, no clipping or destructive retry%n",accepted,cases,wide);
    }
}
