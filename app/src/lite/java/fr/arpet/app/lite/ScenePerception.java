package fr.arpet.app.lite;

import android.content.Context;
import android.os.Process;
import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A single low priority detector, no backlog of camera frames. Strong
 * measurements feed the map. A held lens may refresh semantics and people,
 * but cannot fabricate stereo from IMU-only extrapolation. */
final class ScenePerception {
    static final long MS=1_000_000L;
    record Semantic(DepthSweep.View view,List<ObjectRanges.Range> objects,DepthMatte.Layer matte,long elapsed){}
    record Result(long stamp,SurfaceAtlas.Model model,Semantic segmentation,DepthMatte.Layer geometry,
                  PlaceBook.Reading place,int points,long duration,long nextNs,boolean loaded,
                  UprightSweep.Review uprights){}
    private final Context app;
    private final PlaceShelf shelf;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(()->{
            // Foreground camera utility at lower priority than tracking.
            // Background scheduling can starve the whole mask for seconds.
            Process.setThreadPriority(6);r.run();
        },"ARPet-perception");
        t.setDaemon(true);return t;
    });
    private final DepthSweep sweep=new DepthSweep();
    private final StereoBudget budget=new StereoBudget();
    private final HeldSurface still=new HeldSurface();
    private final SurfaceAtlas atlas=new SurfaceAtlas();
    private LocalSegmenter detector;
    private volatile boolean disabled;
    private volatile long nextInfer;
    private long epoch=-1,inferCost,geometryCost;
    private volatile long generation;
    private volatile Result ready;
    private boolean busy,foreground,destroyed,enabled=true;
    private long next,lastMeasured,lastPreview;
    private record Request(DepthSweep.View raw,List<SceneTracks.Line> lines,boolean measured,
                           boolean strained,boolean held,long token){}
    private Request pending;
    private int dropped,failed;
    private Semantic semantic;
    private PlaceBook.Reading familiar;
    private SurfaceAtlas.Model model=SurfaceAtlas.Model.EMPTY;
    private volatile boolean places;

    ScenePerception(Context context){
        app=context.getApplicationContext();shelf=new PlaceShelf(app);
        var prefs=app.getSharedPreferences("scene",0);
        enabled=prefs.getBoolean("localObjects",true);
        places=prefs.getBoolean("usePlaces",true);
    }
    synchronized void active(boolean yes){
        if(destroyed||foreground==yes)return;
        foreground=yes;reset();
        if(yes)worker.execute(shelf::startVisit);
        else worker.execute(this::release);
    }
    synchronized void close(){
        if(destroyed)return;
        active(false);destroyed=true;
        worker.shutdown();still.close();
    }
    synchronized void reset(){
        generation++;lastMeasured=next=lastPreview=nextInfer=0;pending=null;ready=null;dropped=0;
        still.clear();
    }
    synchronized void visionStopped(){
        reset();
        if(!destroyed)worker.execute(this::release);
    }
    synchronized void enable(boolean on){
        if(destroyed||enabled==on)return;
        enabled=on;reset();
        if(!on)worker.execute(this::release);
    }
    synchronized void places(boolean on){
        if(destroyed)return;
        places=on;reset();
        worker.execute(()->{if(on)shelf.startVisit();else shelf.interrupt();});
    }
    PlaceBook.Info[] places(){return shelf.summary();}
    String learningStatus(){return places?shelf.progress():"";}
    synchronized void remember(String name){
        if(destroyed||!foreground)return;
        if(!enabled||!places){shelf.note("Active les objets et les lieux dans Réglages");return;}
        worker.execute(()->{
            synchronized(this){if(destroyed||!foreground||!enabled||!places)return;}
            if(disabled){shelf.note("Reconnaissance indisponible · lieu non ajouté");return;}
            shelf.learn(name);
        });
    }
    synchronized void forget(String name){
        if(destroyed)return;
        reset();worker.execute(()->shelf.forget(name));
    }
    private void release(){
        if(detector!=null)detector.close();
        detector=null;resetWorker();shelf.interrupt();inferCost=geometryCost=0;disabled=false;
    }
    private void resetWorker(){
        semantic=null;familiar=null;shelf.discontinuity();atlas.clear();sweep.clear();budget.reset();
        model=SurfaceAtlas.Model.EMPTY;nextInfer=0;failed=0;
    }

    /** A preview starts inference on a held phone. The solver can later
     * supply a reliable pose for the very same exposure. Keep just the most
     * recent measured request while busy, never a queue of previews. */
    void offer(GroundFlow.Frame frame,AnchoredPose.Pose pose,List<SceneTracks.Line> lines,
               boolean measured,boolean strained){
        offer(frame,pose,lines,measured,strained,false);
    }
    synchronized void offer(GroundFlow.Frame frame,AnchoredPose.Pose pose,List<SceneTracks.Line> lines,
                            boolean measured,boolean strained,boolean held){
        if(!foreground||!enabled||destroyed||frame==null||pose==null)return;
        long time=frame.time(),now=SystemClock.elapsedRealtimeNanos();
        if(now-time>370*MS||frame.blurred()){dropped++;return;}
        if(measured){
            if(time<=lastMeasured)return;
            lastMeasured=time;
            if(now<next){dropped++;return;}
        }else{
            // A busy detector must never postpone the continuity check.
            if(held)still.offer(frame,pose);
            else still.interrupt(time);
            boolean maintain=held&&ready!=null&&!ready.model.cloud().isEmpty()&&time-ready.model.time()>675*MS;
            if(time<=lastPreview||!maintain&&(disabled||now<nextInfer)||lastMeasured>0&&time-lastMeasured<260*MS)return;
            if(busy){dropped++;return;}
            lastPreview=time;
        }
        var camera=SceneTriangulation.Camera.from(frame,pose);
        if(camera==null)return;
        var q=new Request(new DepthSweep.View(frame,camera,null),lines,measured,strained,held,generation);
        if(busy){
            if(pending!=null)dropped++;
            pending=q;return;
        }
        submit(q);
    }
    private void submit(Request q){
        busy=true;
        int lost=dropped;dropped=0;
        long token=q.token;
        worker.execute(()->{
            try{
                if(generation!=token)return;
                if(epoch!=token){resetWorker();epoch=token;}
                run(q.raw,q.lines,q.measured,token,lost,q.strained,q.held);
            }catch(RuntimeException failure){
                if(failed++<3)SessionLog.event("lite.spatialError","error",failure.getClass().getSimpleName());
                synchronized(this){if(token==generation)next=nextInfer=SystemClock.elapsedRealtimeNanos()+1_500*MS;}
            }finally{
                synchronized(this){
                    busy=false;
                    var follow=pending;pending=null;
                    long now=SystemClock.elapsedRealtimeNanos();
                    if(follow!=null&&follow.token==generation&&enabled&&foreground&&!destroyed){
                        if(now>=next&&now-follow.raw.camera().time()<=370*MS)submit(follow);
                        else dropped++;
                    }
                }
            }
        });
    }
    Result current(){return ready;}
    DepthMatte.Layer rechecked(){return still.current();}
    private void run(DepthSweep.View raw,List<SceneTracks.Line> lines,boolean measured,long token,int lost,
                     boolean strained,boolean held){
        long start=SystemClock.elapsedRealtimeNanos(),t=raw.camera().time();
        long cpu=android.os.Debug.threadCpuTimeNanos();
        boolean reuse=measured&&semantic!=null&&semantic.view.camera().time()==t;
        SceneObjects.Mask mask=reuse?semantic.view.mask():null;
        long inference=0;
        if(!reuse&&!disabled&&start>=nextInfer&&(semantic==null||t>semantic.view.camera().time())){
            try{
                if(detector==null)detector=new LocalSegmenter(app.getAssets());
                if(generation!=token)return;
                long begin=SystemClock.elapsedRealtimeNanos();
                mask=detector.detect(raw.image());
                long cost=SystemClock.elapsedRealtimeNanos()-begin;
                inference=SystemClock.elapsedRealtimeNanos()-start;
                inferCost=inferCost==0?cost:(3*inferCost+cost)/4;
                // Keep one core mostly available even when CPU inference is
                // expensive. A slower phone still updates the map in between.
                long period=Math.max(strained?445*MS:265*MS,Math.min(2100*MS,inferCost*(strained?6:4)));
                synchronized(this){if(generation!=token)return;nextInfer=begin+period;}
            }catch(IOException|RuntimeException|LinkageError|OutOfMemoryError ex){
                disabled=true;
                if(detector!=null)detector.close();
                detector=null;shelf.note("Reconnaissance indisponible · relief local actif");
                SessionLog.event("lite.segmentError","error",ex.getClass().getSimpleName());
            }
        }
        if(generation!=token)return;
        long before=SystemClock.elapsedRealtimeNanos();
        var view=new DepthSweep.View(raw.image(),raw.camera(),mask);
        int stride=measured?budget.choose(strained,before-t,inferCost):0;
        var stereo=measured?sweep.measure(view,stride):
            new DepthSweep.Result(Collections.emptyList(),0,0,0,-1);
        if(measured)model=atlas.update(raw.camera(),stereo,lines);
        else if(held&&!model.cloud().isEmpty()&&t-model.time()>675*MS)
            model=atlas.hold(raw.camera());
        else if(!held&&t-model.time()>1_800*MS){model=SurfaceAtlas.Model.EMPTY;atlas.clear();sweep.clear();}
        if(generation!=token)return;
        DepthMatte.Layer mesh=null;
        if(mask!=null){
            var ranges=ObjectRanges.solve(view,stereo,model);
            var matte=DepthMatte.build(view,stereo,ranges);
            semantic=new Semantic(view,ranges,matte,reuse?semantic.elapsed:inference);
            if(places&&!reuse)familiar=shelf.observe(view);
        }else if(stereo.field()!=null||!stereo.points().isEmpty()){
            mesh=DepthMatte.build(view,stereo,Collections.emptyList());
        }
        if(semantic!=null&&t-semantic.view.camera().time()>1_900*MS)semantic=null;
        var uprights=sweep.uprights();
        long finish=SystemClock.elapsedRealtimeNanos(),cost=finish-before;
        cpu=android.os.Debug.threadCpuTimeNanos()-cpu;
        if(measured&&stereo.tested()>0)budget.observe(stride,cost,strained);
        if(measured)geometryCost=geometryCost==0?cost:(3*geometryCost+cost)/4;
        long delay=Math.max(strained?230*MS:135*MS,Math.min(920*MS,geometryCost*5));
        synchronized(this){
            if(generation!=token)return;
            if(measured){
                next=start+delay;
                still.remember(t,sweep.snapshot());
            }
            ready=new Result(t,model,semantic,mesh,familiar,stereo.points().size(),finish-start,nextInfer,
                detector!=null,uprights);
        }
        if(SessionLog.enabled()){
            SessionLog.event("lite.spatial","captureNs",t,"measured",measured,"supportedView",held,
                "skipped",lost,"elapsedNs",finish-start,
                "latencyNs",finish-t,"stereoNs",cost,"inferenceNs",inference,"cpuNs",cpu,"maskReused",reuse,
                "intervalNs",delay,"nextInferenceNs",nextInfer,"slow",strained,"stereoStride",stride,
                "baselineM",stereo.baseline(),"tested",stereo.tested(),"keyNs",stereo.keyTime(),
                "verticals",measured?uprights.detected():0,"verticalData",measured?uprights.spans():null,
                "panels",measured?uprights.panels():0,"panelPixels",measured?uprights.pixels():0,
                "points",stereo.points().size(),"checked",stereo.checked(),"retained",model.cloud().size(),
                "waiting",model.waiting(),"retired",model.retired(),"contradictions",model.conflicts(),
                "floor",model.floor().size(),"blocks",model.blocks().size(),"shelves",model.shelves().size(),
                "shelfData",patches(model),"objectData",mask==null?null:objects(semantic),
                "matte",mask==null?null:semantic.matte.covered(),
                "mesh",mask!=null?semantic.matte.geometry():mesh==null?0:mesh.geometry(),
                "revalidated",measured?sweep.restored():0,
                "sourceAgeNs",measured?sweep.sourceAge():0,
                "placeCount",familiar==null?0:familiar.places(),"views",familiar==null?0:familiar.views(),
                "agreement",familiar==null?0:familiar.score(),"second",familiar==null?0:familiar.next(),
                "repeat",familiar==null?0:familiar.repeat(),"known",familiar!=null&&familiar.known(),
                "learning",familiar!=null&&familiar.learning(),"placeTimeout",familiar!=null&&familiar.timedOut());
        }
    }
    private static float[] patches(SurfaceAtlas.Model model){
        float[] data=new float[model.shelves().size()*10];int i=0;
        for(var p:model.shelves()){
            data[i++]=(float)p.centre().x();data[i++]=(float)p.centre().z();data[i++]=(float)p.height();
            data[i++]=(float)p.axis().x();data[i++]=(float)p.axis().z();
            data[i++]=(float)p.span();data[i++]=(float)p.depth();data[i++]=p.label();
            data[i++]=p.points();data[i++]=model.shelter(p)?1:0;
        }
        return data;
    }
    private static float[] objects(Semantic semantic){
        float[] data=new float[semantic.objects.size()*12];int i=0;
        for(var r:semantic.objects){
            var p=r.shape();
            data[i++]=p.label();data[i++]=p.left();data[i++]=p.bottom();data[i++]=p.right();data[i++]=p.top();
            data[i++]=(float)p.confidence();data[i++]=p.pixels();data[i++]=r.source().ordinal();
            data[i++]=(float)r.depth();data[i++]=(float)r.margin();data[i++]=r.samples();data[i++]=r.usable()?1:0;
        }
        return data;
    }
}
