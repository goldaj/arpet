package fr.arpet.app.lite;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import fr.arpet.app.BuildConfig;
import fr.arpet.app.SceneSettings;
import fr.arpet.app.SessionLog;
import fr.arpet.core.Vec2;
import java.io.Closeable;
import java.util.function.Consumer;

/** On-demand check using two synthetic windows. The first includes TLS
 * setup. No camera, sensor, profile or user measurement is used. */
public final class ServerCheck implements Closeable {
    private static final Vec2 ZERO=new Vec2(0,0);
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final PoseWindow trial=new PoseWindow();
    private PoseLink link;
    private long started,cold;
    private Consumer<String> result;
    private final Runnable tick=this::check;

    private PoseWindow.Query sample(){
        trial.reset();
        PoseWindow.Query q=null;
        for(int i=0;i<10;i++){
            // A uniform motion, except for a known untrusted 6.5 cm outlier.
            Vec2 point=new Vec2(i*.025+(i==9?.065:0),0);
            q=trial.append(new PoseWindow.Row((1000+120L*i)*1_000_000L,point,1.30,i==9?0:.90,ZERO,0,ZERO,0));
        }
        return q;
    }
    public void start(Consumer<String> completion){
        close();
        if(!SceneSettings.remote())return;
        result=completion;cold=0;started=SystemClock.elapsedRealtime();
        link=new PoseLink(BuildConfig.POSE_ADDRESS,BuildConfig.POSE_CERTIFICATE);
        link.offer(sample());ui.postDelayed(tick,55);
    }
    private void check(){
        if(link==null)return;
        long elapsed=SystemClock.elapsedRealtime()-started;
        var reply=link.poll();
        if(reply!=null){
            boolean valid=reply.trust()>.55&&Math.abs(reply.shift().x()+.065)<.009
                &&Math.abs(reply.shift().z())<.005&&Math.abs(reply.height())<.005;
            long ms=Math.max(1,reply.roundtripNs()/1_000_000L);
            SessionLog.event("menu.poseCheck","warm",cold>0,"success",valid,"roundtripNs",reply.roundtripNs(),
                "computeUs",reply.cpuMicros(),"synthetic",true);
            if(!valid){finish("Réponse inattendue. Le suivi local reste disponible.");return;}
            if(cold==0){
                cold=ms;
                ui.postDelayed(()->{
                    if(link==null)return;
                    link.offer(sample());ui.postDelayed(tick,40);
                },105);
                return;
            }
            finish("VPS disponible · "+ms+" ms aller-retour sur une trajectoire de test."+
                (ms>320?" Liaison lente, les réponses trop tardives seront ignorées.":""));
        }else if(link.failures()>0||elapsed>5500){
            SessionLog.event("menu.poseCheck","warm",cold>0,"success",false,"synthetic",true,"elapsedMs",elapsed);
            finish("VPS inaccessible. Vérifie que Tailscale est connecté. AR Lite fonctionne aussi hors ligne.");
        }else ui.postDelayed(tick,55);
    }
    private void finish(String message){
        var callback=result;close();if(callback!=null)callback.accept(message);
    }
    @Override public void close(){
        ui.removeCallbacksAndMessages(null);result=null;
        if(link!=null){link.close();link=null;}
    }
}
