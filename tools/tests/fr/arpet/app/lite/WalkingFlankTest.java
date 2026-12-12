package fr.arpet.app.lite;

import fr.arpet.core.PetController;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Random;

public final class WalkingFlankTest {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final long MS=1_000_000L;
    private static final float[] VIEW=WorldAnchorTest.basis(Math.toRadians(40));
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private record Trial(int starts,int proposals,int full,int outside,double min,double max,int switches){}
    private static boolean fullSphere(Vec2 relative){
        // Portrait camera pointed 40 degrees down at 1.25 m, looking along -Z.
        double c=Math.cos(Math.toRadians(40)),s=Math.sin(Math.toRadians(40));
        double depth=-relative.z()*c+1.01*s,up=-relative.z()*s-1.01*c;
        return depth*.36>=Math.abs(relative.x())+.24*Math.hypot(.36,1)
            &&depth*.78>=Math.abs(up)+.24*Math.hypot(.78,1);
    }

    private static Trial walk(int hz,double speed,boolean pulses,boolean enabled,int sign){
        var map=new RoomMap(new ObstacleMemory());
        var centre=new WalkingCentre();
        var pet=new PetController(new Random(34));
        check(pet.spawnAt(ZERO,new Vec2(sign*.20,1.28),map),"spawn");
        int full=0,outside=0,switches=0,last=0;
        double min=10,max=0;
        for(int i=0;i<12*hz;i++){
            double t=i/(double)hz;
            long now=1_000_000_000L+Math.round(t*1e9);
            double period=.70/speed;
            int steps=(int)(t/period);
            double distance=pulses?.70*(steps+Math.min(1,(t-steps*period)/.22)):t*speed;
            Vec2 camera=new Vec2(0,-distance);
            Vec2 owner=centre.update(camera,steps,now);
            map.flank.observe(owner,steps,now,enabled,VIEW);
            Vec2 old=pet.position();
            var s=pet.tick(1d/hz,owner,map);
            Vec2 p=s.position();
            check(old.distance(p)<=PetTuning.FAST_SPEED/hz+1e-8,"teleport");
            check(!ObstacleMemory.crosses(old,p,owner,Math.min(PetTuning.PERSONAL_SPACE,owner.distance(old))-1e-7),
                "crossed walker");
            min=Math.min(min,p.distance(owner));max=Math.max(max,p.distance(owner));
            if(p.distance(owner)>PetTuning.RADIUS)outside++;
            if(fullSphere(p.minus(camera)))full++;
            if(Math.abs(p.x())>.10){
                int side=p.x()<0?-1:1;
                if(last!=0&&side!=last)switches++;
                last=side;
            }
        }
        Trial result=new Trial(map.flank.starts(),map.flank.proposals(),full,outside,min,max,switches);
        for(int i=0;i<3*hz;i++){
            long now=13_000_000_000L+Math.round(i*1e9/hz);
            Vec2 owner=centre.update(new Vec2(0,-12*speed),(int)(12*speed/.70),now);
            map.flank.observe(owner,(int)(12*speed/.70),now,enabled,VIEW);
            pet.tick(1d/hz,owner,map);
        }
        check(pet.snapshot().state()!=PetController.State.CATCH_UP,"pass never released at stop");
        return result;
    }
    private static void decisions(){
        var map=new RoomMap(new ObstacleMemory());
        var flank=map.flank;
        var behind=new Vec2(.05,1.4);
        float[] turned=VIEW.clone();turned[2]=VIEW[10];turned[10]=0;
        for(int i=0;i<120;i++){
            // Turning, hand motion and a single step must not select a side.
            flank.observe(new Vec2(Math.sin(i*.05)*.35,0),i<60?0:1,(100+i*20L)*MS,true,i%2==0?VIEW:turned);
            check(flank.target(behind,ZERO,x->true)==null,"hand motion became walking");
        }
        flank.clear();
        for(int i=0;i<=75;i++){
            flank.observe(new Vec2(0,1.5-i*.02),i/25,(100+i*20L)*MS,true,VIEW);
            if(i<75)check(flank.target(behind,ZERO,x->true)==null,"acted before three coherent steps");
        }
        var ahead=new Vec2(.10,-1.23);
        check(flank.target(ahead,ZERO,x->true)==null,"steered an already leading pet");
        var pet=new PetController(new Random(34));
        pet.spawnAt(ZERO,behind,map);
        check(pet.tick(.02,ZERO,map).position().equals(behind)&&flank.starts()==0,"started a catch-up");
        // Close only the first side, then both. Never switch back through the walker.
        MarginExitTest.confirm(map,100,new Vec2(.59,1.21));
        Vec2 open=flank.target(behind,ZERO,to->map.supportsSegment(behind,to));
        check(open!=null&&open.x()<0,"did not take clear side");
        MarginExitTest.confirm(map,500,new Vec2(-.59,1.21));
        check(flank.target(behind,ZERO,to->map.supportsSegment(behind,to))==null,"walked through blocked arc");
        check(flank.target(behind,ZERO,to->to.x()>0)==null,"oscillated between sides");
        flank.observe(ZERO,3,1620*MS,true,turned);
        check(flank.target(behind,ZERO,x->true)==null,"looking away triggered a pass");
        for(int i=1;i<=25;i++)flank.observe(new Vec2(i*.02,0),3+i/25,(1620+i*20L)*MS,true,VIEW);
        check(flank.target(behind,ZERO,x->true)==null,"turn kept stale heading");
        flank.observe(ZERO,4,2700*MS,false,VIEW);
        check(flank.target(behind,ZERO,x->true)==null,"disabled mode kept steering");
        map.clear();
        check(flank.starts()==0&&flank.proposals()==0,"stale statistics");
    }

    public static void main(String[] args){
        decisions();
        int n=0,total=0,before=0,after=0;
        for(int hz:new int[]{15,30,60,90})for(double speed:new double[]{.90,1.20,1.40})
                for(boolean pulse:new boolean[]{false,true})for(int sign:new int[]{-1,1}){
            var base=walk(hz,speed,pulse,false,sign);
            var guided=walk(hz,speed,pulse,true,sign);
            check(guided.starts()==1&&guided.proposals()>0&&guided.switches()==0,"unstable side");
            check(guided.min()>=PetTuning.PERSONAL_SPACE&&guided.max()<=PetTuning.RADIUS
                &&guided.outside()<=base.outside(),"increased separation");
            check(guided.full()>base.full()+hz*6,"no useful visibility gain");
            n++;total+=hz*12;before+=base.full();after+=guided.full();
        }
        System.out.printf("PASS %d straight walks, whole sphere in view %d -> %d of %d frames%n",
            n,before,after,total);
    }
}
