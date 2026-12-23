package fr.arpet.app.lite;
import fr.arpet.app.SessionLog;
import fr.arpet.core.Bond;
import fr.arpet.core.Together;
import fr.arpet.core.Vec2;
import java.util.function.Consumer;
import android.os.SystemClock;

/** Gesture interpretation on GL. The UI captures the projected target of the
 * visible image before dispatch. No profile string enters the renderer. */
final class LiteInteraction {
    enum Command { CUDDLE, GAME, CALL, NAP, DANCE }
    interface Listener {
        void met();
        void reward(Bond.Reward award);
        void mode(boolean playing,boolean resting);
    }
    private final LiteWorld world;
    private final Together play;
    private final Consumer<String> message;
    private Listener listener;
    private CompanionEffects effects;
    private volatile PetTouch spot;
    private boolean lastPlaying,lastResting;
    private boolean dance,seen;
    LiteInteraction(LiteWorld world, Consumer<String> message){
        this.world=world;this.play=world.together;this.message=message;
    }
    void attach(CompanionEffects layer,Listener listener,boolean dance){
        effects=layer;this.listener=listener;this.dance=dance;
    }
    void unlock(){dance=true;}
    void clear(){
        play.clear();project(null);mode();
    }
    PetTouch displayed(){return spot;}
    void project(PetTouch next){
        spot=next;
        if(!seen&&spot!=null&&listener!=null){seen=true;listener.met();}
        if(effects!=null)effects.update(next);
        mode();
    }
    void mode(){
        boolean playing=play.playing(),resting=play.action()==Together.Action.NAP;
        if(lastPlaying!=playing||lastResting!=resting){
            lastPlaying=playing;lastResting=resting;
            if(listener!=null)listener.mode(playing,resting);
        }
    }
    /** Returns true whenever the gesture must not become a ground placement. */
    boolean touch(PetTouch pressed,PetTouch captured,long released,int stream,float x,float y,float endX,float endY,float minimum){
        if(play.playing()||captured!=null&&captured.playing()||pressed!=null&&pressed.playing()){
            // A glint belongs to a game generation, not a physical anchor.
            // Test the actually drawn target on DOWN before the newer one.
            var hit=PetTouch.pickStar(pressed,captured,released,stream,x,y,endX,endY,minimum);
            boolean success=hit!=null&&play.catchStar(hit.target());
            SessionLog.event("lite.starTouch","drawn",pressed==null?-1:pressed.target(),
                "latest",captured==null?-1:captured.target(),"hit",hit!=null,"success",success);
            if(success){
                SessionLog.event("lite.star","caught",play.caught(),"complete",!play.playing());
                if(!play.playing()){
                    if(listener!=null)listener.reward(Bond.Reward.GAME);
                    message.accept("Trois étoiles attrapées !  +8");
                }else message.accept(play.caught()+" sur 3  ·  Attrape la suivante");
                mode();
            }
            return true;
        }
        if(captured==null||!captured.hitPet(x,y,minimum)&&!captured.hitPet(endX,endY,minimum))return false;
        if(captured.current(released,stream)&&world.snapshot().visible())cuddle();
        return true;
    }
    private void cuddle(){
        world.attend();
        var award=play.stroke();
        SessionLog.event("lite.cuddle","reward",award!=null);
        if(award!=null&&listener!=null)listener.reward(award);
        if(award!=null)message.accept("Câlin  ·  +2 en complicité");
        mode();
    }
    void command(Command command,Vec2 owner,PlacementView image,int stream,RoomMap room){
        SessionLog.event("lite.command","action",command);
        if(command==Command.GAME&&play.playing()){
            clear();message.accept("Partie terminée");return;
        }
        if(!world.placed()||owner==null){
            message.accept("Vise le sol pour retrouver ton compagnon");return;
        }
        long now=SystemClock.elapsedRealtimeNanos();
        if(command==Command.CALL){
            if(!world.movementEnabled()){
                message.accept("Le rappel est disponible en mode Libre");return;
            }
            if(image==null||image.stream()!=stream||now<image.time()||now-image.time()>CaptureTiming.MAX_IMAGE_AGE){
                message.accept("Attends une image nette du sol avant de le rappeler");return;
            }
            var aim=LiteGeometry.groundHit(image.view(),image.camera(),image.height());
            if(aim==null){message.accept("Vise un endroit dégagé sur le sol");return;}
            if(!world.call(owner,aim,room))message.accept("Passage incertain  ·  Essaie un peu plus loin");
            else message.accept(world.called()?"En chemin !":"Déjà tout près");
            mode();return;
        }
        var target=spot;
        if(target==null){message.accept("Suis la flèche pour le retrouver");return;}
        if(!target.actionable(now,stream)){message.accept("Image en retard · réessaie dans un instant");return;}
        switch(command){
            case CUDDLE -> {
                if(play.playing())clear();
                cuddle();
            }
            case GAME -> {
                world.attend();play.play();
                message.accept("Touche les trois étoiles");
            }
            case NAP -> {
                world.attend();play.rest();
                message.accept(play.action()==Together.Action.NAP?"Un moment de repos":"Bien réveillé !");
            }
            case DANCE -> {
                if(!dance){message.accept("La danse arrive à 10 points de complicité");return;}
                world.attend();play.dance();
                message.accept("Une petite danse !");
            }
            default -> { }
        }
        mode();
    }
}
