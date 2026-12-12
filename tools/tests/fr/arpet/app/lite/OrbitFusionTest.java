package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Gaps, duplicate draws, late steps and consistency of a returning protected view. */
public final class OrbitFusionTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static AnchoredPose.Pose at(double x){return new AnchoredPose.Pose(new Vec2(x,0),1.25);}
    private static LivePoseFusion start(){
        var f=new LivePoseFusion();f.reset(1.25);
        f.updateImage(ZERO,950*MS,1050*MS);
        check(f.observe(at(0),ZERO,1000*MS,1100*MS,19),"origin");
        return f;
    }
    private static void recovered(){
        var f=start();
        check(!f.observe(at(.10),ZERO,1150*MS,1280*MS,9),"single weak displacement");
        check(f.target().equals(ZERO),"weak displacement moved camera");
        check(f.confirmedBase(1150*MS,1300*MS,new Vec2(-.105,0))==null,"reversed");
        check(f.confirmedBase(1150*MS,1300*MS,new Vec2(.101,.25))==null,"outlier");
        check(f.confirmedBase(1190*MS,1300*MS,new Vec2(.105,0))==null,"different origin");
        check(f.confirmedBase(1150*MS,1490*MS,new Vec2(.105,0))==null,"old sample");
        var first=f.confirmedBase(1150*MS,1300*MS,new Vec2(.105,0));
        check(first!=null&&first.x()==.10,"missing confirmed segment");
        check(f.observe(at(first.x()+.105),ZERO,1300*MS,1430*MS,9),"two compatible intervals");
        check(f.confirmedBase(1150*MS,1300*MS,new Vec2(.105,0))==null,"duplicate composition");
        f.restartStream();
        check(f.motion.project(1450*MS)==null,"prediction survived pause");
    }
    private static void samples(){
        var m=new HorizontalMotion();
        for(int i=0;i<60;i++)m.sample((900+10*i)*MS,1.0,0);
        // Initial velocity 0.30 m/s, constant acceleration 1 m/s².
        m.observe(1000*MS,1150*MS,new Vec2(.05625,0),false);
        m.observe(1150*MS,1300*MS,new Vec2(.07875,0),false);
        var p=m.project(1450*MS);
        check(p!=null&&Math.abs(p.displacement().x()-.10125)<.004&&p.displacement().z()==0,"endpoint velocity");
        m.clearSamples();
        check(m.project(1450*MS).correction().equals(ZERO),"inertial extrapolation across gap");
        check(m.project(1950*MS)==null,"long prediction");
        m.observe(1300*MS,1450*MS,ZERO,false);
        check(m.project(1600*MS)==null,"inertial-only stride");
    }
    private static void repeated(){
        var f=start();
        var p=f.updateImage(ZERO,1130*MS,1210*MS);
        check(f.observe(at(.12),ZERO,1130*MS,1270*MS,15),"new solution");
        var same=f.updateImage(ZERO,1130*MS,1270*MS);
        check(p.equals(same),"sliding on same background image");
        check(f.updateImage(ZERO,1190*MS,1280*MS).horizontal().x()>0,"next texture frozen");
    }
    private static void delayed(){
        var f=start();Vec2 step=new Vec2(0,-.7);
        f.updateImage(step,1400*MS,1500*MS);
        check(f.target().equals(ZERO),"stride before displayed image expires");
        var paid=f.updateImage(step,1490*MS,1590*MS);
        check(f.target().length()>.25,"missed true fallback");
        check(f.observe(at(0),ZERO,1270*MS,1600*MS,18),"delayed fix");
        f.updateImage(step,1750*MS,1850*MS);
        check(f.target().equals(paid.horizontal()),"same stride applied twice");
        f.updateImage(step.times(2),1820*MS,1920*MS);
        check(f.target().length()>.25,"new stride ignored");
    }
    private static void returns(){
        var check=new ProtectedReturn();
        var a=new LocalGroundAnchor.Fit(ZERO,1,9,12,.016);
        var b=new LocalGroundAnchor.Fit(ZERO,1,10,12,.014);
        Vec2 d=new Vec2(.21,-.08);
        check(!check.agrees(1000*MS,9000*MS,d,-.11,a),"isolated return");
        check(!check.agrees(1000*MS,9300*MS,d,-.09,a),"premature match");
        check(!check.agrees(1000*MS,9300*MS,d,-.09,b),"same frame");
        check(!check.agrees(1500*MS,9600*MS,d,-.10,b),"different key");
        check(!check.agrees(1500*MS,9900*MS,d.times(-1),-.10,b),"opposite correction");
        check(!check.agrees(1500*MS,10200*MS,d,-.10,b),"opposite correction");
        check(!check.agrees(1500*MS,10500*MS,d,-.11,a),"too soon");
        check(check.agrees(1500*MS,10800*MS,d.times(1.09),-.09,b),"consistent old reference");
        check(!check.agrees(1500*MS,11500*MS,d,-.11,a),"stale observations");
    }
    public static void main(String[] args){
        recovered();samples();repeated();delayed();returns();
        System.out.println("Orbit fusion contracts: 5 passed");
    }
}
