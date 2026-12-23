package fr.arpet.app.lite;

import android.content.Context;
import android.os.Process;
import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** The geometry worker owns the map and all published results. A slower
 * interpreter can enrich the original capture without delaying the next
 * baseline. An IMU-only preview never creates a stereo measurement. */
final class ScenePerception {
    static final long MS=1_000_000L;
    record Semantic(DepthSweep.View view,List<ObjectRanges.Range> objects,DepthMatte.Layer matte,long elapsed){}
    record Timing(long inference,long prepare,long run,long decode,long depth,long finish,long cpu,int stride,
                  long startLag,long nextMeasurement){}
    record Result(long stamp,SurfaceAtlas.Model model,Semantic segmentation,DepthMatte.Layer geometry,
                  PlaceBook.Reading place,int points,long duration,long nextNs,boolean loaded,
                  UprightSweep.Review uprights,BaseContour.Review contacts,Timing timing){}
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
    private final java.util.ArrayDeque<DepthSweep.View> intermediate=new java.util.ArrayDeque<>();
    private synchronized void keep(DepthSweep.View view,List<SceneTracks.Line> lines,boolean strained){
        if(view==null||view.image().blurred())return;
        if(!intermediate.isEmpty()){
            var old=intermediate.peekLast().camera();
            if(view.camera().time()<=old.time()||view.camera().centre().minus(old.centre()).norm()<.05)return;
        }
        if(intermediate.size()>=6)intermediate.removeFirst();
        intermediate.addLast(view);
        // A selected auxiliary lens has already passed the pose solver.
        // Match descriptors on the archive worker. Never schedule a
        // extra geometry work on this thread or accept an IMU-only preview.
        if(places&&!busy){
            // A newer auxiliary must never overtake a measured frame
            // that is still in flight on the geometry worker.
            var latest=ready;var s=latest==null?null:latest.segmentation();
            if(s==null||s.view().mask()==null||!s.view().mask().hasMotion()||
                view.camera().time()-s.view().camera().time()>850*MS)
                shelf.bridge(generation,view,lines,!strained);
        }
    }
    private synchronized List<DepthSweep.View> witnesses(){
        return new java.util.ArrayList<>(intermediate);
    }
    private final StereoBudget budget=new StereoBudget();
    private final HeldSurface still=new HeldSurface();
    private final SurfaceAtlas atlas=new SurfaceAtlas();
    private final SpatialLearning learning;
    private final MaskWorker detector;
    private boolean loaded;
    private volatile Ticket flight;
    private volatile boolean disabled;
    private volatile long nextInfer;
    private long epoch=-1,inferCost,geometryCost;
    private volatile long generation;
    private volatile Result ready;
    private boolean busy,foreground,destroyed,enabled=true;
    private long next,lastMeasured,lastPreview;
    private record Request(DepthSweep.View raw,List<SceneTracks.Line> lines,boolean measured,
                           boolean strained,boolean held,long token){}
    private record Evidence(Request request,DepthSweep.Result stereo,SurfaceAtlas.Model model,
                            UprightSweep.Review uprights,BaseContour.Review contacts,int lost,long delay){}
    /** Only the geometry worker can replace a preview with a measurement
     * of the same pixels. The interpreter receives no mutable mapping state. */
    private static final class Ticket {
        final Request first;
        final CompletableFuture<MaskWorker.Output> output;
        Evidence evidence;
        Ticket(Request q,CompletableFuture<MaskWorker.Output> result){first=q;output=result;}
    }
    private Request pending;
    private int dropped,failed;
    private Semantic semantic;
    private PlaceBook.Reading familiar;
    private SurfaceAtlas.Model model=SurfaceAtlas.Model.EMPTY;
    private volatile boolean places;
    private boolean startedVisit;

    ScenePerception(Context context){
        this(context,()->new LocalSegmenter(context.getApplicationContext().getAssets()));
    }
    ScenePerception(Context context,MaskWorker.Factory factory){
        detector=new MaskWorker(factory);
        var app=context.getApplicationContext();shelf=new PlaceShelf(app);
        learning=new SpatialLearning(LearningStore.get(app).model);
        atlas.learning=learning;
        var prefs=app.getSharedPreferences("scene",0);
        enabled=prefs.getBoolean("localObjects",true);
        places=prefs.getBoolean("usePlaces",true);
    }
    synchronized void active(boolean yes){
        if(destroyed||foreground==yes)return;
        foreground=yes;reset();
        if(yes&&places&&!startedVisit){startedVisit=true;shelf.schedule(shelf::startVisit);}
        if(!yes){shelf.schedule(shelf::discontinuity);worker.execute(this::release);}
    }
    synchronized void close(){
        if(destroyed)return;
        active(false);destroyed=true;
        worker.execute(detector::close);
        shelf.close();worker.shutdown();still.close();
    }
    synchronized void reset(){
        generation++;intermediate.clear();lastMeasured=next=lastPreview=nextInfer=0;pending=null;ready=null;dropped=0;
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
        places=on;startedVisit=on;reset();
        shelf.schedule(()->{if(on)shelf.startVisit();else shelf.interrupt();});
    }
    PlaceBook.Info[] places(){return shelf.summary();}
    PlaceShelf.Status visit(){return shelf.status();}
    String rate(long now){return shelf.rate.label(now);}
    RoomArchive.State geometry(){
        var s=shelf.geometry();return places&&s.token()==generation?s:RoomArchive.State.EMPTY;
    }
    void plan(String name,RoomAtlas.Edit edit,java.util.function.Consumer<RoomAtlas.Plan> ready){shelf.plan(name,edit,ready);}
    boolean placesEnabled(){return places;}
    synchronized void remember(String name){
        long at=SystemClock.elapsedRealtimeNanos();
        if(!destroyed&&places)shelf.schedule(()->shelf.learn(name,at));
    }
    synchronized void discard(){
        if(!destroyed)shelf.schedule(shelf::interrupt);
    }
    synchronized void forget(String name){
        if(!destroyed)shelf.schedule(()->shelf.forget(name));
    }
    boolean needsOriginal(){return places&&shelf.needsOriginal;}
    synchronized void restore(android.net.Uri source){
        if(!destroyed&&places)shelf.schedule(()->shelf.restore(source));
    }
    void visitComplete(Runnable callback){shelf.after(callback);}
    private void release(){
        detector.release();loaded=false;resetWorker();inferCost=geometryCost=0;disabled=false;
    }
    private void resetWorker(){
        flight=null;semantic=null;familiar=null;learning.clear();atlas.clear();sweep.clear();budget.reset();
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
        if(!foreground||destroyed||frame==null||pose==null)return;
        if(places&&!measured){
            var recent=ready==null?null:ready.segmentation();
            boolean same=recent!=null&&frame.time()==recent.view().camera().time()&&
                frame.grey()==recent.view().image().grey()&&frame.crop().equals(recent.view().image().crop());
            shelf.sample(frame,same?recent.view().mask():null);
        }
        if(!enabled)return;
        long time=frame.time(),now=SystemClock.elapsedRealtimeNanos();
        if(now-time>370*MS||frame.blurred()){dropped++;return;}
        if(measured){
            if(time<=lastMeasured)return;
            lastMeasured=time;
            if(now<next){
                // The stereo and classifier budgets remain unchanged.
                var auxiliary=SceneTriangulation.Camera.from(frame,pose);
                if(auxiliary!=null)keep(new DepthSweep.View(frame,auxiliary,null),lines,strained);
                dropped++;return;
            }
        }else{
            // A busy detector must never postpone the continuity check.
            if(held)still.offer(frame,pose);
            else still.interrupt(time);
            boolean maintain=held&&ready!=null&&!ready.model.cloud().isEmpty()&&time-ready.model.time()>675*MS;
            var job=flight;
            boolean inProgress=job!=null&&job.first.token==generation;
            if(time<=lastPreview||!maintain&&(disabled||inProgress||now<nextInfer)
                    ||lastMeasured>0&&time-lastMeasured<260*MS)return;
            if(busy){dropped++;return;}
            lastPreview=time;
        }
        var camera=SceneTriangulation.Camera.from(frame,pose);
        if(camera==null)return;
        var q=new Request(new DepthSweep.View(frame,camera,null),lines,measured,strained,held,generation);
        if(busy){
            if(pending!=null){if(pending.measured)keep(pending.raw,pending.lines,pending.strained);dropped++;}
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
                run(q,lost);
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
    private Ticket start(Request q,long start){
        if(flight!=null)return q.raw.sameImage(flight.first.raw)?flight:null;
        if(disabled||start<nextInfer||semantic!=null&&q.raw.camera().time()<=semantic.view.camera().time())return null;
        var future=detector.start(q.raw.image());
        if(future==null)return null; // still unloading an obsolete camera
        var job=new Ticket(q,future);
        flight=job;
        future.thenAccept(result->{
            synchronized(this){
                if(!destroyed&&generation==q.token&&flight==job)worker.execute(()->complete(job,result));
            }
        });
        return job;
    }

    // Only the geometry worker can wait. Prefer the actual labels during
    // matching when inexpensive, cap the wait for a cold or busy interpreter.
    private MaskWorker.Output early(Ticket job,long t,boolean strained){
        if(job==null)return null;
        long age=SystemClock.elapsedRealtimeNanos()-t;
        long wait=Math.min((strained?52:122)*MS,210*MS-age);
        if(inferCost>185*MS)wait=0;
        try{
            var output=job.output.get(Math.max(0,wait),TimeUnit.NANOSECONDS);
            return take(job,output)?output:null;
        }catch(TimeoutException timeout){return null;}
        catch(InterruptedException stopped){Thread.currentThread().interrupt();return null;}
        catch(ExecutionException error){flight=null;throw new IllegalStateException(error);}
    }

    private boolean take(Ticket job,MaskWorker.Output output){
        if(flight!=job||generation!=job.first.token)return false;
        flight=null;
        if(output.failure()!=null){
            disabled=true;loaded=false;
            shelf.note("Reconnaissance indisponible · relief local actif");
            SessionLog.event("lite.segmentError","error",output.failure());
            return false;
        }
        loaded=true;
        inferCost=inferCost==0?output.cost():(3*inferCost+output.cost())/4;
        boolean strained=job.first.strained;
        // Limit CPU usage, without leaving a gap of a full second after
        // each mask on mid-range devices. Still only one inference at a time.
        long period=Math.max(strained?445*MS:265*MS,Math.min(2100*MS,inferCost*(strained?4:3)));
        synchronized(this){
            if(generation!=job.first.token)return false;
            long end=output.start()+output.elapsed();
            nextInfer=Math.max(end+65*MS,end-output.cost()+period);
        }
        return true;
    }

    private Semantic classify(DepthSweep.View view,DepthSweep.Result stereo,SurfaceAtlas.Model evidence,
                              long elapsed,boolean reuse){
        var ranges=ObjectRanges.solve(view,stereo,evidence);
        var matte=DepthMatte.build(view,stereo,ranges,evidence);
        familiar=places?shelf.latest():null;
        return new Semantic(view,ranges,matte,elapsed);
    }

    private record Revision(boolean key,int pixels,int withdrawn){}

    /** A delayed result can withdraw provisional geometry on its own
     * exposure. It can never create points, advance a pose or rewind a map. */
    private void complete(Ticket job,MaskWorker.Output output){
        if(!take(job,output)||job.evidence==null)return;
        long cpu=android.os.Debug.threadCpuTimeNanos(),begin=SystemClock.elapsedRealtimeNanos();
        var e=job.evidence;
        var q=e.request;
        long t=q.raw.camera().time();
        try{
            var view=new DepthSweep.View(q.raw.image(),q.raw.camera(),output.mask());
            boolean key=q.measured&&sweep.label(view);
            int pixels=q.measured?sweep.exclude(view):0;
            int withdrawn=q.measured?atlas.exclude(view,e.stereo):0;
            int labelled=q.measured?atlas.annotate(view,e.stereo):0;
            boolean revised=withdrawn>0||labelled>0;
            if(revised)model=atlas.snapshot();
            if(pixels>0||q.measured&&view.mask()!=null&&view.mask().hasMotion()){
                synchronized(this){
                    if(generation!=q.token)return;
                    still.correct(sweep.snapshot());
                }
            }
            var layer=classify(view,e.stereo,e.model,output.elapsed(),false);
            long finish=SystemClock.elapsedRealtimeNanos();
            cpu=android.os.Debug.threadCpuTimeNanos()-cpu+output.cpu();
            var span=new Timing(output.elapsed(),output.prepare(),output.run(),output.decode(),
                0,finish-begin,cpu,0,output.start()-t,0);
            synchronized(this){
                if(generation!=q.token)return;
                var latest=ready;
                boolean newer=latest!=null&&latest.stamp()>t;
                if(!newer||latest.stamp()-t<=850*MS)semantic=layer;
                if(latest!=null&&latest.stamp()>=t){
                    // The measured pass already published its timing and its
                    // points. Keep any newer geometry in its own coordinates.
                    ready=new Result(latest.stamp(),revised?model:latest.model(),semantic,newer?latest.geometry():null,
                        familiar,latest.points(),latest.duration(),nextInfer,loaded,latest.uprights(),
                        latest.contacts(),latest.timing());
                }else{
                    ready=new Result(t,revised?model:e.model,semantic,null,familiar,0,finish-output.start(),nextInfer,
                        loaded,e.uprights,e.contacts,span);
                }
            }
            if(SessionLog.enabled())log(e,span,layer,null,false,new Revision(key,pixels,withdrawn),
                finish,finish-output.start());
        }catch(RuntimeException error){
            if(failed++<3)SessionLog.event("lite.spatialError","error",error.getClass().getSimpleName());
        }
    }

    private void run(Request q,int lost){
        familiar=places?shelf.latest():null;
        var raw=q.raw;
        boolean measured=q.measured,strained=q.strained,held=q.held;
        long start=SystemClock.elapsedRealtimeNanos(),t=raw.camera().time();
        long cpu=android.os.Debug.threadCpuTimeNanos();
        boolean reuse=measured&&semantic!=null&&semantic.view.sameImage(raw);
        var job=reuse?null:start(q,start);
        var output=measured?early(job,t,strained):null;
        var mask=reuse?semantic.view.mask():output!=null?output.mask():null;
        boolean deferred=job!=null&&flight==job;
        if(generation!=q.token)return;
        long before=SystemClock.elapsedRealtimeNanos();
        var view=new DepthSweep.View(raw.image(),raw.camera(),mask);
        // Protect the first baseline while the initial inference is cold.
        boolean firstPair=sweep.lacksThirdView();
        int stride=measured?budget.choose(strained,before-t,inferCost,
            flight!=null&&inferCost==0,firstPair):0;
        var stereo=measured?sweep.measure(view,stride,witnesses()):
            new DepthSweep.Result(Collections.emptyList(),0,0,0,-1);
        long solved=SystemClock.elapsedRealtimeNanos();
        if(generation!=q.token)return;
        if(measured){
            learning.observe(view,stereo,model);
            model=atlas.update(raw.camera(),stereo,q.lines,raw.image());
        }
        else if(held&&!model.cloud().isEmpty()&&t-model.time()>675*MS)
            model=atlas.hold(raw.camera());
        else if(!held&&t-model.time()>1_800*MS){model=SurfaceAtlas.Model.EMPTY;atlas.clear();sweep.clear();}
        if(generation!=q.token)return;
        DepthMatte.Layer mesh=null;
        if(mask!=null){
            semantic=classify(view,stereo,model,reuse?semantic.elapsed:output.elapsed(),reuse);
        }else if(stereo.field()!=null||stereo.pause()!=null||!stereo.points().isEmpty()||
                stereo.challenge()!=null&&(!model.shelves().isEmpty()||!model.recent().isEmpty())){
            mesh=DepthMatte.build(view,stereo,Collections.emptyList(),model);
        }
        if(semantic!=null&&t-semantic.view.camera().time()>1_900*MS)semantic=null;
        var uprights=sweep.uprights();
        var contacts=sweep.contacts();
        long finish=SystemClock.elapsedRealtimeNanos(),cost=finish-before;
        cpu=android.os.Debug.threadCpuTimeNanos()-cpu+(output==null?0:output.cpu());
        if(measured&&stereo.tested()>0&&(!firstPair||cost>=(strained?11:17)*MS))
            budget.observe(stride,cost,strained);
        if(measured)geometryCost=geometryCost==0?cost:(3*geometryCost+cost)/4;
        long resume=measured?StereoBudget.nextMeasurement(t,start,geometryCost,strained):0;
        long delay=measured?resume-t:0;
        var evidence=new Evidence(q,stereo,model,uprights,contacts,lost,delay);
        if(deferred){
            job.evidence=evidence;
            // Do not publish an empty preview while waiting for its labels.
            if(!measured&&model.cloud().isEmpty())return;
        }
        var span=new Timing(output!=null?output.elapsed():0,output!=null?output.prepare():0,
            output!=null?output.run():0,output!=null?output.decode():0,solved-before,finish-solved,cpu,stride,
            start-t,resume);
        synchronized(this){
            if(generation!=q.token)return;
            if(measured){
                next=resume;
                still.remember(t,sweep.snapshot(mask==null?mesh:semantic.matte()));
                if(places)shelf.metric(q.token,view,stereo,q.lines,deferred?job.output:null,!strained&&geometryCost<73*MS);
            }
            ready=new Result(t,model,semantic,mesh,familiar,stereo.points().size(),finish-start,nextInfer,
                loaded,uprights,contacts,span);
        }
        // An early result can include part of the preview that preceded a
        // measured pose. Account for the whole interval in the session log.
        long began=output==null?start:Math.min(output.start(),start);
        if(SessionLog.enabled())log(evidence,span,mask==null?null:semantic,mesh,reuse,null,finish,finish-began);
    }

    private void log(Evidence e,Timing timing,Semantic layer,DepthMatte.Layer mesh,boolean reuse,
                     Revision revision,long finish,long elapsed){
        var q=e.request;
        long t=q.raw.camera().time();
        boolean asynchronous=revision!=null;
        boolean measured=q.measured&&!asynchronous;
        var stereo=e.stereo;
        var uprights=e.uprights;
        var contacts=e.contacts;
        var model=e.model;
        var matte=layer==null?mesh:layer.matte();
        SessionLog.event("lite.spatial","captureNs",t,"measured",measured,"supportedView",q.held,
            "asyncMask",asynchronous,"labelledKey",asynchronous&&revision.key,"maskPending",flight!=null,
            "mobileCleared",asynchronous?revision.pixels:0,"tentativeRemoved",asynchronous?revision.withdrawn:0,
            "skipped",asynchronous&&q.measured?0:e.lost,"elapsedNs",elapsed,
            "latencyNs",finish-t,"stereoNs",timing.depth()+timing.finish(),
            "inferenceNs",timing.inference(),"cpuNs",timing.cpu(),"maskReused",reuse,
            "prepareNs",timing.prepare(),"modelRunNs",timing.run(),"decodeNs",timing.decode(),
            "depthNs",timing.depth(),"surfacesNs",timing.finish(),
            "intervalNs",measured?e.delay:0,"exposureToStartNs",timing.startLag(),
            "nextMeasurementNs",timing.nextMeasurement(),"nextInferenceNs",nextInfer,
            "slow",q.strained,"stereoStride",timing.stride(),
            "baselineM",measured?stereo.baseline():0,"tested",measured?stereo.tested():0,
            "keyNs",measured?stereo.keyTime():-1,
            "detailTrials",measured?sweep.detailTrials:0,"detailPoints",measured?sweep.detailPoints:0,
            "laterTrials",measured?sweep.laterTrials:0,"laterPoints",measured?sweep.laterPoints:0,
            "bandPixels",measured&&stereo.band()!=null?stereo.band().pixels:0,
            "floorVeto",measured&&stereo.challenge()!=null?stereo.challenge().vetoed+stereo.challenge().groundPixels:0,
            "epipolarFits",measured?sweep.alignment.lineFits:0,"epipolarPairs",measured?sweep.alignment.linePairs:0,
            "refinedPairs",measured?sweep.alignment.fits:0,"pairGroundMatches",measured?sweep.alignment.samples:0,
            "maxPairCorrectionM",measured?sweep.alignment.longest:0,"maxPairAngleRad",measured?sweep.alignment.turn:0,
            "planeComparedPx",matte==null?0:matte.verifiedPixels(),"topPixels",matte==null?0:matte.topPixels(),
            "topData",layer==null?null:tops(layer),
            "verticals",measured?uprights.detected():0,"verticalData",measured?uprights.spans():null,
            "panels",measured?uprights.panels():0,"panelPixels",measured?uprights.pixels():0,
            "baseTrials",measured?contacts.tried():0,"baseColumns",measured?contacts.columns():0,
            "basePixels",measured?contacts.pixels():0,"baseChecks",measured?contacts.rechecks():0,
            "baseLimited",measured&&contacts.limited(),"baseNs",measured?contacts.elapsed():0,
            "baseSpans",measured?contacts.spans():null,
            "points",measured?stereo.points().size():0,"checked",measured?stereo.checked():0,
            "retained",model.cloud().size(),"waiting",model.waiting(),"retired",model.retired(),
            "contradictions",model.conflicts(),"floor",model.floor().size(),"blocks",model.blocks().size(),
            "faces",model.layout().faces().size(),"corners",model.layout().corners(),"gaps",model.layout().openings().size(),
            "extraEyes",measured?sweep.extraEyes():0,"extraSamples",measured?sweep.extraSamples():0,
            "legs",model.layout().legs(),"lowTops",model.layout().low(),"highTops",model.layout().high(),
            "clearanceUnknown",model.layout().unsupported(),"navigationBodies",model.layout().occupied().size(),
            "shelves",model.shelves().size(),"shelfData",patches(model),"shelfTiles",footprints(model),
            "atlasPixels",layer!=null?layer.matte.atlasPixels():mesh==null?0:mesh.atlasPixels(),
            "objectData",layer==null?null:objects(layer),"matte",layer==null?null:layer.matte.covered(),
            "mesh",layer!=null?layer.matte.geometry():mesh==null?0:mesh.geometry(),
            "pauseTested",measured&&stereo.pause()!=null?stereo.pause().pixels():0,
            "pauseSourceAgeNs",measured&&stereo.pause()!=null?stereo.pause().age():0,
            "revalidated",measured?sweep.restored():0,
            "sourceAgeNs",measured?sweep.sourceAge():0,
            "placeCount",familiar==null?0:familiar.places(),"views",familiar==null?0:familiar.views(),
            "agreement",familiar==null?0:familiar.score(),"second",familiar==null?0:familiar.next(),
            "repeat",familiar==null?0:familiar.repeat(),"known",familiar!=null&&familiar.known(),
            "learning",familiar!=null&&familiar.learning(),"placeTimeout",familiar!=null&&familiar.timedOut());
    }
    private static long[] footprints(SurfaceAtlas.Model model){
        long[] tiles=new long[model.shelves().size()];int i=0;
        for(var p:model.shelves())tiles[i++]=p.tiles();
        return tiles;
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
    // Instance, height, near, far, supporting observations, full-patch fit.
    private static float[] tops(Semantic layer){
        int n=0;
        for(var obj:layer.objects())if(obj.top()!=null)n++;
        if(n==0)return null;
        float[] data=new float[n*6];int i=0;
        for(var obj:layer.objects()){
            var top=obj.top();if(top==null)continue;
            data[i++]=obj.shape().id();data[i++]=(float)top.height();data[i++]=(float)top.near();
            data[i++]=(float)top.far();data[i++]=top.votes();data[i++]=top.photometric()?1:0;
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
