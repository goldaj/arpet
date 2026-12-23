package fr.arpet.app.lite;
import fr.arpet.core.*;
import java.util.Random;

public final class CompanionTest {
    private static final Vec2 OWNER=new Vec2(0,0),PET=new Vec2(0,-1.56);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        var b=new Bond(null,-5,0);
        check(b.name().equals(Bond.DEFAULT_NAME)&&b.points()==0&&!b.dance(),"Initialisation");
        b=b.rename("  Flocon  \n  de\u202e nuit  ");
        check(b.name().equals("Flocon de nuit"),"Nom et séparateurs");
        var name=b.rename("Étoile \uD83C\uDF1F autour de toi !").name();
        check(name.codePointCount(0,name.length())<=18&&!Character.isHighSurrogate(name.charAt(name.length()-1)),"Unicode");
        var bounded=new Bond("  ",Integer.MAX_VALUE,Integer.MAX_VALUE).add(Bond.Reward.GAME);
        check(bounded.points()==10_000_000&&bounded.progress()==1&&bounded.next()==0,"Bornes");
        var world=new LiteWorld(new Random(124));
        world.setMovementEnabled(false);
        check(world.placeFixed(PET,OWNER,p->true),"Placement");
        var play=world.together;
        var reward=play.stroke();
        b=b.add(reward);
        check(reward==Bond.Reward.CUDDLE&&play.stroke()==null&&b.points()==2,"Geste unique");
        double h=world.snapshot().heading();
        for(int i=0;i<60;i++){
            var frame=world.step(.032,OWNER,null,true);
            var body=play.react(frame.pose());
            check(body.elevation()==0&&PET.equals(frame.position())&&frame.heading()==h,"Ancre caressée");
            if(i==10)check(body.eyeOpen()<.1&&body.verticalScale()<.95,"Réaction absente");
        }
        check(!world.call(OWNER,PET,p->true),"Commande en fixe");
        play.play();
        float[] projection=new float[16];
        LiteGeometry.projection(MotionFixture.CROP,projection,.04f,30f);
        float[] view=MotionFixture.orientation(0,.64,0);
        LiteGeometry.viewFromBasis(view,OWNER,1.35,view);
        for(int i=0;i<3;i++){
            var spot=PetTouch.project(1000,3,1080,2176,view,projection,PET,.24f,new PetPose(0,1,1,1),play);
            check(spot!=null&&spot.hitPet(spot.cx(),spot.cy(),48)&&!spot.hitPet(0,0,48),"Toucher projeté");
            check(!spot.current(1001,4)&&!spot.current(500000000,3),"Vue périmée");
            check(spot.hitStar(spot.starX(),spot.starY(),48),"Cible");
            var moved=spot.confine(new PetTouch.Area(1080,1270,1600,0,0,0,0));
            for(int side:new int[]{0,1}){
                int left=side==0?0:600;
                var test=new PetTouch(1000,3,200,500,130,130,spot.mood(),0,0,1,true,true,
                    left+190,1330,65);
                var safe=test.confine(new PetTouch.Area(1080,1270,1600,left,1280,left+480,1590));
                check((safe.starX()<left-84||safe.starX()>left+564)&&safe.starY()>1354&&
                    safe.starY()<1516&&safe.hitStar(safe.starX(),safe.starY(),48),"Carte sur étoile");
            }
            check(PetTouch.pickStar(spot,moved,400000000,3,spot.starX(),spot.starY(),0,0,48)==spot,"Étoile déjà dessinée");
            check(spot.actionable(420000000,3)&&!spot.actionable(420000000,4)&&!spot.actionable(900000000,3),
                "Commande de jeu après un rendu lent");
            check(PetTouch.pickStar(spot,moved,400000000,4,spot.starX(),spot.starY(),0,0,48)==null,"Flux périmé");
            check(PetTouch.pickStar(spot,null,900000000,3,spot.starX(),spot.starY(),0,0,48)==null,"Étoile trop ancienne");
            check(moved.starY()>1270&&moved.starY()<1600,"Panneaux en jeu");
            check(play.catchStar(spot.target())&&!play.catchStar(spot.target()),"Étoile obsolète");
            for(int j=0;j<20;j++)world.step(.033,OWNER,null,true);
        }
        check(!play.playing()&&play.action()==Together.Action.WON,"Fin de jeu");
        check(PET.equals(world.snapshot().position())&&h==world.snapshot().heading(),"Fixe pendant le jeu");
        b=b.add(Bond.Reward.GAME);
        check(b.dance()&&b.points()==10&&b.games()==1&&b.cuddles()==1&&b.level()==2,"Progression");
        play.rest();
        for(int i=0;i<50;i++)world.step(.03,OWNER,null,true);
        check(play.react(world.snapshot().pose()).eyeOpen()==0,"Repos");
        play.rest();check(play.action()==Together.Action.GREET,"Réveil");
        play.play();world.suspend();check(!play.playing(),"Jeu interrompu");
        world.setMovementEnabled(true);
        check(!world.call(OWNER,PET,p->p.z()<-1.36),"Traversée d'un obstacle");
        check(world.call(OWNER,PET,p->true)&&world.called(),"Rappel");
        var previous=PET;
        for(int i=0;i<60;i++){
            var next=world.step(.033,OWNER,null,true).position();
            check(next.distance(previous)<=.033*PetTuning.NORMAL_SPEED+.0001,"Téléportation au rappel");
            previous=next;
        }
        check(!world.called()&&previous.length()<1.13&&previous.length()>=1.08-.001,"Arrivée");
        System.out.println("Compagnon · profil, réactions, jeu, ancre, rappel et obstacles vérifiés");
    }
}
