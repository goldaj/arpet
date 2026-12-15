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
    private static final ExecutorService PLANS=Executors.newSingleThreadExecutor(r->new Thread(()->{
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run();
    },"ARPet-plan"));
    private volatile long planGeneration;
    private final Context app;
    private final PlaceVault vault;
    final RoomRate rate=new RoomRate();
    private final RoomDensity density=new RoomDensity(this);
    private final Handler ui=new Handler(Looper.getMainLooper());
    private PlaceBook book;
    private boolean failed,spatialFailure;
    private long acceptAfter;
    private volatile RoomArchive.State geometry=RoomArchive.State.EMPTY;
    private static final DepthSweep.Result BRIDGE=new DepthSweep.Result(java.util.Collections.emptyList(),0,0,0,-1);
    private record Packet(long epoch,DepthSweep.View view,DepthSweep.Result stereo,java.util.List<SceneTracks.Line> lines,
                          CompletableFuture<MaskWorker.Output> mask,boolean detail){}
    private final java.util.ArrayDeque<Packet> pending=new java.util.ArrayDeque<>();
    private GroundFlow.Frame lastPrint;
    private PlacePrint.Signature lastSignature;
    RoomArchive.State geometry(){return geometry;}
    volatile boolean needsOriginal;
    private String announced="";
    private long sampled;
    private int frames,usable;
    private final AtomicBoolean busy=new AtomicBoolean();
    private volatile PlaceBook.Info[] summary=new PlaceBook.Info[0];
    record Status(String selected,String suggestion,int views,int frames,boolean ready,
                  String recognized,long confirmed,int metricDraft){
        Status(String selected,String suggestion,int views,int frames,boolean ready){
            this(selected,suggestion,views,frames,ready,"",0,0);
        }
        boolean recent(long now){return confirmed>0&&now>=confirmed&&now-confirmed<=3800_000_000L&&!recognized.isEmpty();}
    }
    private volatile Status status=new Status("","",0,0,false);
    private volatile PlaceBook.Reading reading;
    PlaceShelf(Context app){this.app=app;vault=new PlaceVault(app);}
    void note(String message){ui.post(()->Toast.makeText(app,message,Toast.LENGTH_SHORT).show());}
    PlaceBook.Info[] summary(){return summary.clone();}
    Status status(){return status;}
    PlaceBook.Reading latest(){return reading;}
    void schedule(Runnable command){IO.execute(command);}
    void after(Runnable callback){schedule(()->{drain(true);ui.post(callback);});}
    private void publish(){
        summary=book.summary();
        status=new Status(book.selection(),book.suggested(),book.captured(),frames,true,book.recognized(),book.confirmedAt(),
            vault.archive==null?0:vault.archive.drafts());
    }
    private void error(boolean read){
        failed=true;density.clear();pending.clear();geometry=RoomArchive.State.EMPTY;vault.close();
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
    void startVisit(){density.clear();open();if(!failed){vault.archive.startVisit();book.startVisit();frames=usable=0;announced="";publish();}}
    void discontinuity(){
        drain(true);density.clear();lastPrint=null;lastSignature=null;
        if(book!=null&&!failed){book.discontinuity();vault.archive.breakTrack();publish();}
        reading=null;geometry=RoomArchive.State.EMPTY;
    }
    void interrupt(){
        drain(true);density.clear();geometry=RoomArchive.State.EMPTY;lastPrint=null;lastSignature=null;
        acceptAfter=SystemClock.elapsedRealtimeNanos();
        if(book!=null&&!failed){vault.archive.interrupt();book.interrupt();frames=usable=0;announced="";publish();}
        reading=null;
    }
    void close(){planGeneration++;schedule(()->{interrupt();density.close();vault.close();book=null;});}
    void learn(String name){learn(name,SystemClock.elapsedRealtimeNanos());}
    void learn(String name,long chosen){
        open();if(failed)return;
        drain(true);
        var before=book.selection();
        if(!book.remember(name,SystemClock.elapsedRealtimeNanos())){note("Nom de lieu non valide");return;}
        if(!save())return;
        if(!before.isEmpty()&&!before.equals(book.selection())){
            acceptAfter=chosen;density.clear();
        }
        if(!spatialFailure)try{
            vault.archive.select(book.selection());
            geometry=vault.archive.status();
        }catch(IOException|RuntimeException invalid){spatialError();}
        reading=null;publish();
        note(book.selection()+" · apprentissage continu");
        event("select");
    }
    void forget(String name){
        planGeneration++;open();if(failed)return;
        try{
            drain(true);
            if(name!=null){
                var p=book.find(name);if(p==null)return;name=p.name;
            }
            if(name==null||name.equals(book.selection()))acceptAfter=SystemClock.elapsedRealtimeNanos();
            density.clear();vault.forget(name);needsOriginal=false;geometry=vault.archive.status();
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
        if(frame.time()<acceptAfter)return null;
        open();if(failed)return null;
        var print=PlacePrint.extract(frame,mask);
        lastPrint=frame;lastSignature=print;
        frames++;if(print.usable())usable++;
        PlaceBook.Reading result;
        try{result=book.observe(print,frame.time());}
        catch(RuntimeException invalid){error(true);return null;}
        if(result.changed()&&!save())return null;
        reading=result;publish();
        if(result.changed()||frames%12==1)event("sample");
        if(!result.learning()&&result.known()&&!result.name().equals(announced)){
            announced=result.name();
            note("Lieu reconnu · "+announced+" · confirme avec Lieu");
        }
        return result;
    }
    private void spatialError(){
        density.clear();pending.clear();spatialFailure=true;geometry=RoomArchive.State.EMPTY;
        note("Carte 3D indisponible · reconnaissance visuelle conservée");
        SessionLog.event("lite.roomError","archive",true);
    }
    void bridge(long token,DepthSweep.View view,java.util.List<SceneTracks.Line> lines,boolean detail){
        metric(token,view,BRIDGE,lines,null,detail);
    }
    void metric(long token,DepthSweep.View view,DepthSweep.Result stereo,java.util.List<SceneTracks.Line> lines,CompletableFuture<MaskWorker.Output> mask,boolean detail){
        // The archive never uses the depth texture or the other camera
        // images of a stereo sweep. Do not retain them behind disk writes.
        var points=stereo==BRIDGE?BRIDGE:new DepthSweep.Result(stereo.points(),stereo.tested(),stereo.checked(),stereo.baseline(),stereo.keyTime());
        schedule(()->{
            if(failed||spatialFailure||view.camera().time()<acceptAfter)return;
            open();if(failed)return;
            pending.addLast(new Packet(token,view,points,lines,mask,detail));
            drain(false);
            if(mask!=null&&!pending.isEmpty())mask.whenComplete((data,error)->schedule(()->drain(false)));
        });
    }
    private void drain(boolean flush){
        while(!pending.isEmpty()&&!failed&&!spatialFailure){
            var packet=pending.peekFirst();
            var view=packet.view;
            if(!flush&&packet.mask!=null&&!packet.mask.isDone()&&
               pending.peekLast().view.camera().time()-view.camera().time()<950_000_000L)return;
            pending.removeFirst();
            if(packet.mask!=null&&packet.mask.isDone()&&!packet.mask.isCompletedExceptionally()){
                var result=packet.mask.getNow(null);
                if(result!=null&&result.failure()==null)view=new DepthSweep.View(view.image(),view.camera(),result.mask());
            }
            try{
                var f=view.image();
                var shared=lastPrint!=null&&f.time()==lastPrint.time()&&f.grey()==lastPrint.grey()&&
                    f.crop().equals(lastPrint.crop())?lastSignature:null;
                var frame=MetricView.capture(packet.epoch,view,packet.stereo,shared);
                if(frame!=null){
                    var target=vault.archive.offer(frame.withEdges(packet.lines,view),packet.stereo==BRIDGE);
                    if(target!=null&&target.assigned())rate.add(SystemClock.elapsedRealtimeNanos(),target.rays);
                    density.add(vault.archive,target,packet.epoch,view,frame.samples().length,!flush&&packet.detail);
                }
                geometry=vault.archive.status();publish();
            }catch(IOException|RuntimeException invalid){spatialError();}
        }
    }
    void plan(String name,RoomAtlas.Edit edit,java.util.function.Consumer<RoomAtlas.Plan> ready){
        long request=planGeneration;
        schedule(()->{
            if(failed||vault.archive==null||spatialFailure){note("Plan indisponible");ui.post(()->ready.accept(null));return;}
            try{
                var selected=book.find(name);
                if(selected==null||request!=planGeneration){ui.post(()->ready.accept(null));return;}
                long start=System.nanoTime();
                if(edit!=null&&!vault.archive.edit(selected.name,edit))note("Le plan a changé. Vérifie le nouvel aperçu.");
                var atlas=vault.archive.snapshot(selected.name);
                // Alignment and point fusion run on a detached snapshot.
                // The camera writer can continue archiving observations.
                PLANS.execute(()->{
                    if(request!=planGeneration){ui.post(()->ready.accept(null));return;}
                    try{
                        var plan=RoomArchive.assemble(atlas,start);
                        ui.post(()->ready.accept(request==planGeneration?plan:null));
                    }catch(IOException|RuntimeException invalid){note("Plan impossible à ouvrir");ui.post(()->ready.accept(null));}
                });
            }catch(RuntimeException invalid){note("Plan impossible à ouvrir");ui.post(()->ready.accept(null));}
        });
    }
    void event(String action){
        if(book==null||failed)return;
        SessionLog.event("lite.visit","action",action,"assigned",book.learning(),"samples",frames,
            "usable",usable,"views",book.captured(),"metricViews",geometry.stored(),"metricDraft",status.metricDraft(),"places",book.size(),"suggested",!book.suggested().isEmpty());
    }
}
