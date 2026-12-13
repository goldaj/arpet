package fr.arpet.app.lite;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import fr.arpet.app.SessionLog;
import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Single writer across Lite activities. Only small summaries cross to the UI.
 * Work on a private low-priority thread, independent of the TFLite cadence. */
final class PlaceShelf {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->new Thread(()->{
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run();
    },"ARPet-places"));
    private final Context app;
    private final PlaceVault vault;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private PlaceBook book;
    private boolean failed;
    volatile boolean needsOriginal;
    private String announced="";
    private long sampled;
    private int frames,usable;
    private final AtomicBoolean busy=new AtomicBoolean();
    private volatile PlaceBook.Info[] summary=new PlaceBook.Info[0];
    record Status(String selected,String suggestion,int views,int frames,boolean ready){}
    private volatile Status status=new Status("","",0,0,false);
    private volatile PlaceBook.Reading reading;
    PlaceShelf(Context app){this.app=app;vault=new PlaceVault(app);}
    void note(String message){ui.post(()->Toast.makeText(app,message,Toast.LENGTH_SHORT).show());}
    PlaceBook.Info[] summary(){return summary.clone();}
    Status status(){return status;}
    PlaceBook.Reading latest(){return reading;}
    void schedule(Runnable command){IO.execute(command);}
    void after(Runnable callback){schedule(()->ui.post(callback));}
    private void publish(){
        summary=book.summary();
        status=new Status(book.selection(),book.suggested(),book.captured(),frames,true);
    }
    private void error(boolean read){
        failed=true;vault.close();
        status=new Status("","",0,0,false);reading=null;
        note("Mémoire des lieux indisponible · vérifie le stockage et relance Lite");
        SessionLog.event("lite.placeError","read",read);
    }
    void open(){
        if(book!=null||failed)return;
        try{book=vault.open();publish();}
        catch(IOException|RuntimeException ex){error(true);return;}
        try{
            int n=vault.recover(book);
            needsOriginal=n<0;
            if(n>0){publish();note(n+" vues récupérées des prises précédentes");}
            if(n!=0)SessionLog.event("lite.placeRestore","added",Math.max(0,n),"sourceAvailable",n>=0);
        }catch(Exception ex){
            needsOriginal=true;
            // A damaged optional envelope must not invalidate existing rooms.
            SessionLog.event("lite.placeRestore","added",0,"error",true);
            try{vault.close();book=vault.open();publish();}catch(IOException|RuntimeException e){error(true);}
        }
    }
    void restore(android.net.Uri source){
        if(!needsOriginal||failed)return;
        try{
            int n=vault.readMovie(book,source);
            if(n<0){note("Choisis un des quatre MP4 d’origine de la RC7");return;}
            needsOriginal=false;publish();
            note(n+" vues récupérées · lieux mis à jour");
            SessionLog.event("lite.placeRestore","added",n,"sourceAvailable",true);
        }catch(IOException|java.security.GeneralSecurityException|SecurityException ex){
            note("Impossible de lire la prise d’origine");
        }catch(RuntimeException ex){error(false);}
    }
    void startVisit(){open();if(!failed){book.startVisit();frames=usable=0;announced="";publish();}}
    void discontinuity(){if(book!=null)book.discontinuity();reading=null;}
    void interrupt(){
        if(book!=null&&!failed){book.interrupt();frames=usable=0;announced="";publish();}
        reading=null;
    }
    void close(){schedule(()->{interrupt();vault.close();book=null;});}
    void learn(String name){
        open();if(failed)return;
        if(!book.remember(name,SystemClock.elapsedRealtimeNanos())){note("Nom de lieu non valide");return;}
        if(!save())return;
        reading=null;publish();
        note(book.selection()+" · apprentissage continu");
        event("select");
    }
    void forget(String name){
        open();if(failed)return;
        try{
            vault.forget(name);needsOriginal=false;
            if(name==null)book.clear();else book.forget(name);
            reading=null;announced="";publish();event("forget");
            note(name==null?"Lieux oubliés":"Lieu oublié");
        }catch(RuntimeException e){error(false);}
    }
    private boolean save(){
        try{vault.commit(book,null);return true;}
        catch(RuntimeException e){error(false);return false;}
    }
    // Called at the camera input, even when depth has no baseline or the
    // classifier is still busy. Never queue a backlog of camera images.
    void sample(GroundFlow.Frame f,SceneObjects.Mask mask){
        if(f.blurred()||f.time()<=sampled||f.time()-sampled<250_000_000L||!busy.compareAndSet(false,true))return;
        sampled=f.time();
        schedule(()->{try{observe(f,mask);}finally{busy.set(false);}});
    }
    PlaceBook.Reading observe(DepthSweep.View view){return observe(view.image(),view.mask());}
    private PlaceBook.Reading observe(GroundFlow.Frame frame,SceneObjects.Mask mask){
        open();if(failed)return null;
        var print=PlacePrint.extract(frame,mask);
        frames++;if(print.usable())usable++;
        var result=book.observe(print,frame.time());
        if(result.changed()&&!save())return null;
        reading=result;publish();
        if(result.changed()||frames%12==1)event("sample");
        if(result.known()&&!result.name().equals(announced)){
            announced=result.name();
            note("Lieu reconnu · "+announced+" · confirme avec Lieu");
        }
        return result;
    }
    void event(String action){
        if(book==null||failed)return;
        SessionLog.event("lite.visit","action",action,"assigned",book.learning(),"samples",frames,
            "usable",usable,"views",book.captured(),"places",book.size(),"suggested",!book.suggested().isEmpty());
    }
}
