package fr.arpet.app.lite;

import fr.arpet.core.PetController;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Locale;
import java.util.Random;

/** Slow pedometers, a quarter turn, a glance away, a stop and obstacles.
 * Geometry is known. A sensor or a view alone cannot authorise movement. */
public final class PassageTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.36,.78,90);
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}

    private static float[] view(Vec2 eye,double yaw){
        float[] v=WorldAnchorTest.basis(Math.toRadians(37));
        for(int i=0;i<3;i++){
            double x=v[i],z=v[i+8];
            v[i]=(float)(Math.cos(yaw)*x-Math.sin(yaw)*z);
            v[8+i]=(float)(Math.sin(yaw)*x+Math.cos(yaw)*z);
        }
        LiteGeometry.viewFromBasis(v,eye,1.3,v);
        return v;
    }
    private static void seen(){
        var map=new RoomMap(new ObstacleMemory());
        var floor=map.seenFloor;
        var front=new Vec2(0,-1.3);
        float[] v=view(ORIGIN,0);
        for(int i=0;i<80;i++)floor.observe(v,CROP,100*MS,true);
        check(floor.samples()==1&&floor.coverage(front)==0,"repeated frame counted");
        for(int i=1;i<=16;i++)floor.observe(v,CROP,(100+120*i)*MS,true);
        v[14]=60;
        check(floor.samples()==12&&floor.coverage(front)>.98&&floor.coverage(new Vec2(0,2))==0,
            "frustum history or copy");
        MarginExitTest.confirm(map,100,front);
        check(floor.coverage(front)>.98&&!map.canOccupy(front)&&!map.supportsSegment(ORIGIN,front),
            "view became free space");
        floor.observe(view(ORIGIN,0),CROP,3000*MS,true);
        check(floor.samples()==1&&floor.coverage(front)==0,"gap preserved warm state");
        floor.observe(v,CROP,3020*MS,false);
        check(floor.samples()==0,"fixe retained a free destination");
        floor.observe(v,CROP,3030*MS,true);map.clear();
        check(floor.samples()==0,"new world inherited old preference");
    }

    private static void arrival(){
        var map=new RoomMap(new ObstacleMemory());
        var flank=map.flank;
        for(int i=0;i<=150;i++){
            Vec2 centre=new Vec2(0,(150-i)*.01);
            flank.observe(centre,i/50,(1000+i*20L)*MS,true,view(centre,0));
            map.seenFloor.observe(view(centre,0),CROP,(1000+i*20L)*MS,true);
        }
        var place=new Vec2(.14,-1.11);
        Vec2 p=flank.target(place,ORIGIN,2,true,a->map.supportsSegment(place,a));
        check(p!=null&&flank.landing()&&p.length()<=2,"could not choose a landing");
        Vec2 step=new Vec2(0,-.04);
        flank.observe(step,3,4080*MS,true,view(step,.15));
        check(p.equals(flank.target(place,step,2,true,a->true)),"target slid with the lens");
        check(flank.target(place,step,2,true,a->false)==null,"unchecked landing after obstruction");
        flank.observe(step,3,4100*MS,false,view(step,0));
        check(!flank.walking()&&!flank.passing()&&!flank.landing(),"stale walk after Fixe");
    }

    private static final class Totals {
        int runs,withPass,hold,steps,near;
        double maxSpeed;
    }
    private static void trajectory(int hz,double speed,double seconds,double radius,int sign,
                                   boolean corridor,Totals totals){
        var map=new RoomMap(new ObstacleMemory());
        Vec2[] poles={new Vec2(-.68,-1.70),new Vec2(.68,-1.70),new Vec2(.83,-2.36)};
        if(corridor)MarginExitTest.confirm(map,100,poles);
        var world=new LiteWorld(new Random(117));
        world.radius(radius);
        world.setMovementEnabled(false);
        check(world.placeFixed(new Vec2(-sign*.12,1.13),ORIGIN,map),"initial");
        world.setMovementEnabled(true);
        var owner=ORIGIN;
        double dt=1./hz;
        int hold=0,moves=0;
        for(int i=0;i<21*hz;i++){
            double t=i*dt,walking=Math.min(t,17);
            long now=2_000_000_000L+Math.round(t*1e9);
            double yaw=sign*Math.max(0,Math.min(1,(walking-7)/2))*Math.PI*.5;
            if(t<17)owner=owner.plus(new Vec2(Math.sin(yaw),-Math.cos(yaw)).times(dt*speed));
            int count=(int)(walking/seconds);
            Vec2 eye=owner.plus(new Vec2(.045*Math.sin(t*7),0));
            float[] field=view(eye,yaw+(t>11&&t<11.65?1.85:.075*Math.sin(5*t)));
            map.flank.observe(owner,count,now,true,field);
            map.seenFloor.observe(field,CROP,now,true);
            Vec2 from=world.snapshot().position();
            world.encounter.update(from,owner,eye,1.3,1.3,field,CROP,now);
            var shot=world.step(dt,owner,null,true,map);
            Vec2 p=shot.position();
            double d=owner.distance(p),m=from.distance(p)/dt;
            totals.maxSpeed=Math.max(totals.maxSpeed,m);
            check(m<=PetTuning.FAST_SPEED+1e-6&&Math.abs(world.speed()-m)<1e-6,"speed mismatch");
            if(m>1e-6){
                moves++;
                check(map.supportsSegment(from,p),"path crossed a post");
                check(d<=radius+1e-7||d<owner.distance(from),"walked away outside radius");
                check(!ObstacleMemory.crosses(from,p,owner,Math.min(PetTuning.PERSONAL_SPACE,owner.distance(from))-1e-7),
                    "crossed personal space");
            }
            if(d<PetTuning.PERSONAL_SPACE)totals.near++;
            if(map.flank.landing()&&!shot.moving())hold++;
            if(t>19)check(!map.flank.walking()&&!map.flank.passing(),"walking after stop");
            if(t>20&&!corridor)check(shot.state()!=PetController.State.CATCH_UP,"still chasing after stop");
            totals.steps++;
        }
        check(moves>0,"no autonomous walk");
        if(map.flank.starts()>0)totals.withPass++;
        totals.hold+=hold;
        totals.runs++;
    }
    public static void main(String[] args){
        seen();arrival();
        var totals=new Totals();
        for(int hz:new int[]{15,30,60})for(double speed:new double[]{.4,.9,1.4})
            for(double period:new double[]{1.04,1.42})for(double range:new double[]{1.50,2,3,6})
                for(int sign:new int[]{-1,1})for(boolean corridor:new boolean[]{false,true})
                    trajectory(hz,speed,period,range,sign,corridor,totals);
        check(totals.hold>0&&totals.withPass>totals.runs/2,"did not exercise landings and passes");
        System.out.printf(Locale.ROOT,"PASS %d turns, %d passes, %d settled frames, %d/%d near, peak %.3f m/s%n",
                totals.runs,totals.withPass,totals.hold,totals.near,totals.steps,totals.maxSpeed);
    }
}
