package fr.arpet.core;

import java.util.Random;

/** Dependency-free executable contract suite, runnable with JDK 17. */
public final class CoreContractTest {
    private static int cases;
    private static final Ground FLAT = p -> true;
    private static final Vec2 ORIGIN = new Vec2(0,0);
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void near(double a,double b) { check(Math.abs(a-b)<1e-7,a+" != "+b); }
    private static PetController newPet() {
        PetController p = new PetController(new Random(17)); p.tick(0,ORIGIN,FLAT); return p;
    }
    private static void test(String name,Runnable r) { r.run(); cases++; System.out.println("PASS "+name); }
    public static void main(String[] args) {
        test("validated constants",()->{
            near(PetTuning.DIAMETER,.48);near(PetTuning.RADIUS,2);
            near(PetTuning.CATCH_AT,1.75);near(PetTuning.RELEASE_AT,1.25);
            near(PetTuning.PREFERRED_MIN,.9);near(PetTuning.PREFERRED_MAX,1.65);near(PetTuning.PERSONAL_SPACE,.9);
        });
        test("no floor means no spawn",()->{
            var p=new PetController(new Random(1));check(!p.tick(.1,ORIGIN,q->false).visible(),"spawned");
        });
        test("spawn in preferred annulus",()->{
            double d=newPet().position().length();check(d>=.9 && d<=1.65,"spawn distance");
        });
        test("fixed owner, no voluntary excursion",()->{
            var p=newPet();for(int i=0;i<6000;i++){
                var s=p.tick(.1,ORIGIN,FLAT);check(s.position().length()<=2.00001&&s.position().length()>=.89999,"outside safe annulus");
            }
        });
        test("catch-up priority and hysteresis",()->{
            var p=newPet();var owner=p.position().plus(new Vec2(3.2,0));
            double before=p.position().distance(owner);
            check(p.tick(.1,owner,FLAT).state()==PetController.State.CATCH_UP,"no catch");
            check(p.position().distance(owner)<before,"no approach");
            for(int i=0;i<40;i++)p.tick(.1,owner,FLAT);
            check(p.snapshot().state()!=PetController.State.CATCH_UP,"never released");
            check(p.position().distance(owner)<=PetTuning.PREFERRED_MAX+.001,"release distance");
        });
        test("walking for ten simulated minutes",()->{
            var p=newPet();double max=0;for(int i=0;i<6000;i++){
                var owner=new Vec2(i*.12,0);var s=p.tick(.1,owner,FLAT);max=Math.max(max,s.position().distance(owner));
                if(s.visible())check(s.position().distance(owner)>=PetTuning.OVERLAP_RADIUS-1e-8,"visible during overlap");
            }check(max<3.2,"simulated recovery range "+max);
        });
        test("unreliable ground freezes time and position",()->{
            var p=newPet();var s=p.snapshot();var n=p.tick(99,ORIGIN,q->false);
            check(!n.visible(),"visible");check(n.position().equals(s.position()),"moved");near(n.age(),s.age());
        });
        test("unreliable tracking freezes time",()->{
            var p=newPet();double age=p.snapshot().age();p.tick(10,null,FLAT);near(p.snapshot().age(),age);
        });
        test("suspension and resume preserve active session",()->{
            var p=newPet();var before=p.snapshot();p.suspend();check(!p.snapshot().visible(),"visible");
            check(p.position().equals(before.position()),"position changed");near(p.snapshot().age(),before.age());
            var resumed=p.tick(0,ORIGIN,FLAT);check(resumed.visible(),"no resume");near(resumed.age(),before.age());
        });
        test("GPS context never changes pet simulation",()->{
            var p=newPet();var before=p.snapshot();var fix=new GeoFix(47,7,5,1000);
            check(fix.usable(1001,100,10),"fix");check(p.snapshot().equals(before),"GPS moved pet");
        });
        test("resume delta capped",()->{var p=newPet();double age=p.snapshot().age();p.tick(99,ORIGIN,FLAT);near(p.snapshot().age()-age,.1);});
        test("do not step across unsupported segment",()->{
            Ground g=q->q.x()<0;check(!g.supportsSegment(new Vec2(-.2,0),new Vec2(.2,0)),"crossed");
        });
        test("rebase preserves relative position",()->{
            var p=newPet();var old=p.position();p.rebase(q->q.plus(new Vec2(7,-2)));
            near(p.position().distance(new Vec2(7,-2)),old.length());
        });
        test("reset clears session",()->{var p=newPet();p.reset();check(!p.hasPosition()&&!p.snapshot().visible(),"saved state");});
        test("visual pose remains grounded",()->{
            var p=newPet();for(int i=0;i<1000;i++){var pose=PetPose.from(p.tick(.05,ORIGIN,FLAT));
                check(pose.elevation()>=0 && pose.verticalScale()>0 && pose.horizontalScale()>0 && pose.eyeOpen()>=0,"pose");
            }
        });
        test("no chord through the owner",()->{
            check(!PersonalSpace.allows(new Vec2(-1.3,0),new Vec2(1.3,0),ORIGIN),"through centre");
            check(!PersonalSpace.allows(new Vec2(-1,.4),new Vec2(1,.4),ORIGIN),"through exclusion disk");
            check(PersonalSpace.allows(new Vec2(-1.1,1),new Vec2(1.1,1),ORIGIN),"valid bypass rejected");
        });
        test("owner steps onto pet, visible retreat as soon as physical overlap clears",()->{
            var p=newPet();Vec2 owner=p.position();
            var s=p.tick(.1,owner,FLAT);check(!s.visible(),"contact rendered");
            check(s.position().distance(owner)>0,"stuck at centre");
            double previous=s.position().distance(owner);
            for(int i=0;i<30&&previous<.9;i++){
                s=p.tick(.1,owner,FLAT);check(s.position().distance(owner)>=previous,"retreat reversed");previous=s.position().distance(owner);
                check(s.visible()==(previous>=PetTuning.OVERLAP_RADIUS-1e-8),"wrong overlap mask");
                check(s.visible()!=s.proximityHidden(),"wrong invisibility reason");
            }
            check(previous>=.9,"never escaped");
        });
        test("visible beyond 2 m during catch-up, recover without teleport",()->{
            var p=newPet();Vec2 old=p.position(),owner=old.plus(new Vec2(4,0));
            var s=p.tick(.1,owner,FLAT);check(s.visible(),"pet must stay visible beyond 2 m");
            check(s.position().distance(old)<=PetTuning.FAST_SPEED*.1+1e-6,"teleport");
            boolean returned=false;
            for(int i=0;i<50;i++){s=p.tick(.1,owner,FLAT);if(s.position().distance(owner)<=2.00001)returned=true;check(s.visible(),"hidden while catching up");}
            check(returned,"no recovery");
        });
        test("slower hop timing and smaller wandering excursions",()->{
            check(PetTuning.NORMAL_PERIOD>=.9&&PetTuning.FAST_PERIOD>=.7,"rapid hops");
            check(PetTuning.NORMAL_SPEED<=.5&&PetTuning.WANDER_MAX_DISTANCE<=.8,"wandering too fast");
        });
        test("GPS freshness and privacy",()->{
            var fix=new GeoFix(0,0,9,1000);check(fix.usable(1500,1000,10),"fix");
            check(!fix.usable(3000,1000,10),"stale");check(!fix.toString().contains("latitude"),"leak");
        });
        test("fixed orbit, placement heading, blocked point and unlock",()->{
            var p=new PetController(new Random(412));
            p.setMovementEnabled(false);
            Vec2 point=new Vec2(1.3,0);
            check(p.placeFixed(point,ORIGIN,FLAT),"initial placement");
            var initial=p.snapshot();
            near(initial.heading(),-Math.PI/2);
            Ground occupied=new Ground(){
                public boolean supports(Vec2 q){return true;}
                public boolean canOccupy(Vec2 q){return false;}
            };
            boolean blink=false;
            for(int i=0;i<=360;i++){
                Vec2 owner=point.plus(Vec2.polar(Math.toRadians(i),i%4));
                var s=p.tick(1d/60,owner,occupied);
                near(s.heading(),initial.heading());
                check(s.position().equals(point)&&s.visible()&&!s.proximityHidden(),"fixed pose moved");
                blink|=s.pose().eyeOpen()<.1;
            }
            check(blink,"fixed mode suppressed blinking");
            p.setMovementEnabled(true);
            check(p.tick(0,ORIGIN,FLAT).position().equals(point),"unlock teleported");
        });
        test("slow walking anticipation independent of frame rate",()->{
            for(int hz:new int[]{15,30,60,90,120}){
                PetController p=new PetController(new Random(412));
                p.spawnAt(ORIGIN,new Vec2(0,1.3),FLAT);
                int starts=0;
                for(int i=1;i<=20*hz;i++){
                    Vec2 owner=new Vec2(0,-.4*i/hz);
                    var previous=p.snapshot();
                    var s=p.tick(1d/hz,owner,FLAT);
                    if(s.moving()&&!previous.moving()){
                        starts++;
                        double d=previous.position().distance(owner);
                        check(d>=1.45-1e-8&&d<=1.45+.4/hz,"late catch-up at "+hz);
                    }
                }
                check(starts==1,"stop-start at "+hz);
            }
        });
        test("approaching owner sees the retreat without crossing or disappearing",()->{
            for(int hz:new int[]{15,30,60,90}){
                PetController p=new PetController(new Random(412));
                p.spawnAt(ORIGIN,new Vec2(0,1.3),FLAT);
                for(int i=1;i<=hz*20;i++){
                    Vec2 owner=new Vec2(0,1.2*i/hz);
                    Vec2 old=p.position();
                    var s=p.tick(1d/hz,owner,FLAT);
                    check(s.visible()&&!s.proximityHidden(),"approach hidden at "+hz);
                    check(PersonalSpace.allows(old,s.position(),owner),"crossing at "+hz);
                    check(s.position().distance(old)<=PetTuning.FAST_SPEED/hz+1e-8,"retreat jump");
                }
            }
        });
        test("a duplicate frame or a new barrier never cancels a jump",()->{
            for(boolean lock:new boolean[]{false,true}){
                PetController p=new PetController(new Random(412));
                Vec2 owner=new Vec2(0,-2.8);
                p.spawnAt(ORIGIN,new Vec2(0,1.3),FLAT);
                for(int i=0;i<22;i++)p.tick(1d/60,owner,FLAT);
                var old=p.snapshot();
                check(old.pose().elevation()>.15,"did not reach apex");
                check(old.equals(p.tick(0,owner,FLAT)),"duplicate changed pose");
                if(lock)p.setMovementEnabled(false);
                Ground occupied=new Ground(){
                    public boolean supports(Vec2 q){return true;}
                    public boolean canOccupy(Vec2 q){return false;}
                };
                for(int i=0;i<60;i++){
                    var s=p.tick(1d/60,owner,occupied);
                    check(s.position().equals(old.position())&&!s.moving(),"drift while landing");
                    double drop=old.pose().elevation()-s.pose().elevation();
                    check(drop>=0&&drop<.016,"interrupted landing discontinuity");
                    old=s;
                }
                near(old.pose().elevation(),0);
                check(p.blocked()!=lock,"fixed versus blocked state confused");
            }
        });
        test("ten minutes of autonomous landings and posture changes",()->{
            PetController p=new PetController(new Random(412));
            p.spawnAt(ORIGIN,new Vec2(0,1.3),FLAT);
            int stops=0;
            double maxDrop=0,maxYaw=0,maxCentre=0;
            for(int i=0;i<36000;i++){
                var old=p.snapshot();
                var s=p.tick(1d/60,ORIGIN,FLAT);
                if(old.moving()&&!s.moving())stops++;
                maxDrop=Math.max(maxDrop,old.pose().elevation()-s.pose().elevation());
                maxYaw=Math.max(maxYaw,Math.abs(s.heading()-old.heading()));
                maxCentre=Math.max(maxCentre,Math.abs(old.pose().elevation()-s.pose().elevation()
                        +.24*(old.pose().verticalScale()-s.pose().verticalScale())));
            }
            check(stops>=70&&maxDrop<.01&&maxYaw<.081&&maxCentre<.02,"discontinuous pose");
            System.out.printf(java.util.Locale.ROOT,
                    "%d stops, max drop %.2f mm, nominal centre %.2f mm, turn %.2f degrees%n",
                    stops,maxDrop*1000,maxCentre*1000,Math.toDegrees(maxYaw));
        });
        System.out.println("Core contracts: "+cases+" passed");
    }
}
