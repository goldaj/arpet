package fr.arpet.app.lite;
import fr.arpet.core.PetController;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Random;

public final class LiteWalkingTest {
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static void near(double a,double b){check(Math.abs(a-b)<.00001,"Expected "+b+", got "+a);}
    private static final long MS=1_000_000L;
    private static final Vec2 ORIGIN=new Vec2(0,0),NORTH=new Vec2(0,-1),EAST=new Vec2(1,0);
    public static void main(String[] args){
        Vec2 h=StepOdometer.heading(new float[]{1,0,0,0,0,-1,0,1,0});
        near(h.x(),0);near(h.z(),-1);
        h=StepOdometer.heading(new float[]{0,0,-1,-1,0,0,0,1,0});
        near(h.x(),1);near(h.z(),0);
        h=StepOdometer.heading(new float[]{1,0,0,0,1,0,0,0,1});
        near(h.x(),0);near(h.z(),-1);
        check(StepOdometer.heading(new float[]{1,0,0,0,-1,0,0,0,-1})==null,"upward heading should be unavailable");
        System.out.println("PASS walking azimuth for portrait, turn and downward view");
        StepOdometer o=new StepOdometer();
        near(o.position(1000*MS).length(),0);
        check(o.accept(1000*MS,1000*MS,NORTH),"first step");
        near(o.position(1000*MS).z(),0);
        near(o.position(1110*MS).z(),-.35);
        near(o.position(1220*MS).z(),-.70);
        near(o.position(20_000*MS).z(),-.70);
        check(o.steps()==1,"step count");near(o.distance(),.70);
        System.out.println("PASS step interpolation, exact endpoint and no motion during silence");
        check(!o.accept(1100*MS,1100*MS,NORTH),"refractory interval");
        check(!o.accept(1000*MS,2000*MS,NORTH),"duplicate timestamp");
        check(!o.accept(1500*MS,5000*MS,NORTH),"stale event");
        check(!o.accept(1600*MS,1600*MS,null),"no heading");
        check(o.accept(1500*MS,1500*MS,EAST),"turn with accepted step");
        near(o.position(1800*MS).x(),.70);near(o.position(1800*MS).z(),-.70);
        check(o.steps()==2,"only accepted events");
        System.out.println("PASS duplicate/stale/invalid filtering and change of direction");
        o.stride(.55);check(o.accept(2000*MS,2000*MS,EAST),"calibrated stride");
        near(o.position(2300*MS).x(),1.25);near(o.distance(),1.95);
        o.reset();near(o.position(6000*MS).length(),0);check(o.steps()==0,"reset steps");near(o.stride(),.55);
        System.out.println("PASS adjustable step length and session reset");
        var d=new StepPulseDetector();int found=0;
        for(int i=0;i<100;i++)found+=d.accept(i*20*MS,9.81+.03*Math.sin(i)).length;
        check(found==0,"stationary noise produced steps");
        found+=d.accept(2000*MS,12.1).length;
        for(int i=1;i<=24;i++)found+=d.accept((2000+i*20)*MS,9.75).length;
        check(found==0,"single jerk counted");
        found+=d.accept(2500*MS,12.1).length;
        check(found==2,"two cadence-confirmed pulses");
        for(int i=1;i<=24;i++)found+=d.accept((2500+i*20)*MS,9.75).length;
        found+=d.accept(3000*MS,12.0).length;
        check(found==3,"continued cadence");
        d.reset();check(d.accept(10000*MS,9.81).length==0,"fallback reset");
        System.out.println("PASS accelerometer fallback rejects isolated pulse and confirms cadence");
        var world=new LiteWorld(new Random(5));
        o=new StepOdometer();
        var s=world.step(0,ORIGIN,new Vec2(0,-1.25),true);
        check(s.visible(),"spawn");
        boolean catchup=false;int withinRadius=0;double max=0;long now=1000*MS;
        for(int i=0;i<1200;i++){
            now+=50*MS;
            if(i%10==0)o.accept(now,now,NORTH);
            Vec2 owner=o.position(now);
            s=world.step(.05,owner,null,true);
            if(s.state()==PetController.State.CATCH_UP)catchup=true;
            max=Math.max(max,s.position().distance(owner));if(s.position().distance(owner)<=2.00001)withinRadius++;
            if(s.position().distance(owner)>2)check(s.visible(),"pet hidden beyond radius");
            if(s.visible())check(s.position().distance(owner)>=PetTuning.OVERLAP_RADIUS-1e-8,"visible during overlap");
            else check(s.proximityHidden(),"unexpected disappearance");
        }
        check(catchup,"shared follow rules not exercised");
        check(withinRadius>1000,"too often beyond target during nominal walking: "+withinRadius);
        check(max<2.8,"simulation diverged: "+max);
        System.out.printf("Walking: %d/1200 frames within radius, max estimated separation %.2f m%n",withinRadius,max);
        Vec2 stopped=o.position(now+1000*MS);
        for(int i=0;i<120;i++)s=world.step(.05,stopped,null,true);
        check(s.state()!=PetController.State.CATCH_UP,"never released after walking stopped");
        near(o.position(now+10000*MS).distance(stopped),0);
        near(PetTuning.DIAMETER,.48);near(PetTuning.RADIUS,2);
        System.out.println("PASS end-to-end synthetic steps, companion catch-up and stop with 48 cm avatar");
        System.out.println("Lite V2 walking contracts: 6 passed");
    }
}
