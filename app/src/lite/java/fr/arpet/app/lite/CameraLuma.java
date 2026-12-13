package fr.arpet.app.lite;

import android.graphics.ImageFormat;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Size;
import fr.arpet.app.SessionLog;
import fr.arpet.app.render.VisualFrameReader;
import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Separate latest-image path. No YUV callback or CPU copy on GL or UI.
 * Buffer lookup always matches the camera timestamp. GLES is a fallback. */
final class CameraLuma {
    record Sample(long stamp,byte[] grey,long duration,long arrived,double mean,SceneLighting.Sample illumination,byte[] chroma){
        // A direct sample can be consumed again by the slower visual solver
        // after its first delivery to DirectFlow. Its two planes must remain
        // paired even if there is no GLES readback (or it is much older).
        GroundFlow.Frame frame(float[] basis,LiteGeometry.Crop crop,double height,long capture,Vec2 owner,double smear){
            return new GroundFlow.Frame(VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT,grey,
                basis.clone(),crop,height,capture,owner,smear,chroma);
        }
    }
    private record View(LiteGeometry.Optics optics,LiteGeometry.Crop crop,int stream,
                        ExposureHistory history,LitePoseSource sensors,int display){}
    private record Prepared(View layout,EarlyFrame early){}
    private volatile Prepared prepared;
    private volatile View view;
    private volatile ImageReader reader;
    private HandlerThread thread;
    private final ArrayDeque<Sample> recent=new ArrayDeque<>(6);
    private volatile long last;
    void configure(LiteGeometry.Optics optics,LiteGeometry.Crop crop,int stream,
                   ExposureHistory history,LitePoseSource sensors,int display){
        var old=view;
        if(old==null||old.stream!=stream||old.display!=display||!old.crop.equals(crop)||!old.optics.equals(optics)){
            synchronized(recent){
                recent.clear();last=0;
                view=new View(optics,crop,stream,history,sensors,display);
            }
        }
    }
    void disable(){
        synchronized(recent){recent.clear();view=null;prepared=null;last=0;}
    }
    void prepare(int stream,EarlyFrame early){
        var layout=view;
        if(layout!=null&&layout.stream()==stream&&layout.optics.realtime()&&layout.crop.equals(early.crop()))
            prepared=new Prepared(layout,early);
    }
    Sample exact(long timestamp){
        synchronized(recent){
            for(var frame:recent)if(frame.stamp==timestamp)return frame;
        }
        return null;
    }
    boolean recent(long now){return last>0&&now-last<190_000_000L;}
    static Size select(Size preview,Size[] choices){
        if(choices==null)return null;
        Size best=null;
        double ratio=preview.getWidth()/(double)preview.getHeight(),score=Double.MAX_VALUE;
        for(var s:choices){
            int w=s.getWidth(),h=s.getHeight();
            double a=w/(double)h;
            // Never upsample an unavailable portion of the preview.
            if(w<320||h<180||w>1280||h>720||w>preview.getWidth()||h>preview.getHeight()
                    ||a>ratio+.01||a<1.28)continue;
            double distance=Math.abs(Math.log(w/640.))+.16*Math.abs(a-ratio);
            if(distance<score){score=distance;best=s;}
        }
        return best;
    }
    android.view.Surface open(Size size){
        close();
        var source=ImageReader.newInstance(size.getWidth(),size.getHeight(),ImageFormat.YUV_420_888,3);
        reader=source;
        thread=new HandlerThread("ARPet-luma");
        thread.start();
        source.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener(){
            private PlaneSampler sampler;
            private View layout;
            private int failures;
            @Override public void onImageAvailable(ImageReader source){
                if(source!=reader)return;
                long start=SystemClock.elapsedRealtimeNanos();
                try(Image image=source.acquireLatestImage()){
                    View current=view;
                    if(source!=reader||image==null||current==null||failures>=3)return;
                    var planes=image.getPlanes();
                    var plane=planes[0];
                    int w=image.getWidth(),h=image.getHeight(),stride=plane.getRowStride(),step=plane.getPixelStride();
                    if(layout!=current||sampler==null||!sampler.matches(w,h,stride,step)){
                        sampler=new PlaneSampler(w,h,stride,step,current.optics,current.crop,
                            VisualFrameReader.WIDTH,VisualFrameReader.HEIGHT);
                        layout=current;
                    }
                    var plan=prepared;
                    long stamp=image.getTimestamp();
                    var choice=current.optics.realtime()?current.history.scan(stamp,start,current.sensors,
                        current.display,current.crop):null;
                    var warp=choice==null?null:choice.warp();
                    long copyStart=SystemClock.elapsedRealtimeNanos();
                    var grey=sampler.read(plane.getBuffer(),warp);
                    long copyNs=SystemClock.elapsedRealtimeNanos()-copyStart;
                    if(warp!=null)current.history.sampled(choice,copyNs);
                    int light=0;
                    for(int i=0;i<grey.length;i+=8)light+=grey[i]&255;
                    var u=planes[1];var v=planes[2];
                    var colour=SceneLighting.sample(grey,VisualFrameReader.WIDTH,
                        u.getBuffer(),u.getRowStride(),u.getPixelStride(),
                        v.getBuffer(),v.getRowStride(),v.getPixelStride(),w,h);
                    byte[] chroma=sampler.chroma(u.getBuffer(),u.getRowStride(),u.getPixelStride(),
                        v.getBuffer(),v.getRowStride(),v.getPixelStride(),warp);
                    long done=SystemClock.elapsedRealtimeNanos();
                    var s=new Sample(image.getTimestamp(),grey,done-start,done,light*8./grey.length,colour,chroma);
                    Sample previous;
                    synchronized(recent){
                        if(source!=reader||view!=current)return;
                        previous=recent.peekLast();
                        if(recent.size()==6)recent.removeFirst();
                        recent.addLast(s);last=done;
                    }
                    if(plan!=null&&plan.layout==current){
                        // Prefer the latest complete sample. Metadata or a
                        // bracketing IMU reading may still be in flight.
                        boolean fresh=plan.early.offer(s.stamp,s.grey,done);
                        if(!fresh&&previous!=null)plan.early.offer(previous.stamp,previous.grey,done);
                    }
                    failures=0;
                    SessionLog.event("lite.luma","stampNs",s.stamp,"readNs",s.duration,"mean",s.mean,"stream",current.stream,
                        "scan",warp!=null,"scanPaused",choice!=null&&choice.paused(),"sampleNs",copyNs,
                        "warmth",colour.warmth(),"blue",colour.blue(),"side",colour.side(),"neutral",colour.colors(),
                        "top",colour.top(),"contrast",colour.contrast());
                }catch(RuntimeException failure){
                    if(reader==source&&failures++<3)
                        SessionLog.event("lite.lumaError","error",failure.getClass().getSimpleName());
                }
            }
        },new Handler(thread.getLooper()));
        SessionLog.event("lite.lumaOpen","width",size.getWidth(),"height",size.getHeight());
        return source.getSurface();
    }
    void close(){
        var old=reader;reader=null;
        disable();
        if(old!=null){
            old.setOnImageAvailableListener(null,null);
            // Do not invalidate an acquired buffer while its worker reads it.
            if(thread==null||!thread.isAlive()||!new Handler(thread.getLooper()).post(old::close))old.close();
        }
        if(thread!=null){thread.quitSafely();thread=null;}
    }
}
