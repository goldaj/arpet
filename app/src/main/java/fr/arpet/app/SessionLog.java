package fr.arpet.app;

import android.app.Application;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.JsonWriter;
import android.widget.Toast;
import fr.arpet.core.Vec2;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/** Local telemetry only. No images, microphone, location or device identifiers.
 * Rendering, sensors and the UI never write to storage or wait for compression. */
public final class SessionLog {
    private static volatile SessionLog current;
    @FunctionalInterface public interface CaptureMetrics {
        void mark(boolean start,java.util.function.BiConsumer<String,Object[]> write);
    }
    private static volatile CaptureMetrics activeMetrics;
    public static void metrics(CaptureMetrics source){activeMetrics=source;}
    private static final AtomicLong frames=new AtomicLong();
    private static final ThreadLocal<Frame> frame=new ThreadLocal<>();
    private record Frame(long number,String mode,long startNs){}
    private record Sample(long seq,long tNs,long utcMs,Frame render,String name,Object[] data,long lost,
                          CompletableFuture<Snapshot> cut){}
    record Snapshot(Uri uri,long bytes){}
    private static final Snapshot MISSING=new Snapshot(null,0);
    private final String key,versionName;
    private final Long versionCode;
    private final long start=SystemClock.elapsedRealtimeNanos();
    private final Application app;
    // Keep room for the single recorder's start, stop and result, even if
    // rendering and sensors have saturated their normal queue.
    private static final int CAPACITY=2048;
    private final ArrayBlockingQueue<Sample> queue=new ArrayBlockingQueue<>(CAPACITY+3);
    private long sequence,lost;
    private int deferred;
    private volatile boolean closing,failed;
    private volatile Uri uri;
    @SuppressWarnings("deprecation")
    private SessionLog(Application app){
        this.app=app;
        String name=null;
        Long code=null;
        try{
            var info=app.getPackageManager().getPackageInfo(app.getPackageName(),0);
            name=info.versionName;
            code=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():(long)info.versionCode;
        }catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        versionName=name==null||name.trim().isEmpty()?null:name;
        versionCode=code;
        // ScreenVideo uses this same key before appending its start time.
        String safe=versionName==null?"unknown":versionName.replaceAll("[^A-Za-z0-9._+-]+","_");
        key="v"+safe.substring(0,Math.min(safe.length(),48))+"-c"+(code==null?"unknown":code)+"-"
            +DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS",java.util.Locale.ROOT).withZone(ZoneOffset.UTC)
                .format(Instant.now())+"-"+UUID.randomUUID().toString().substring(0,6);
    }

    static void start(Application app){
        if(current!=null)return;
        SessionLog log=new SessionLog(app);
        current=log;
        var screen=app.getResources().getDisplayMetrics();
        event("session.start","schema",1,"session",log.key,"startNs",log.start,
            "version",log.versionName,"versionName",log.versionName,"versionCode",log.versionCode,
            "api",Build.VERSION.SDK_INT,"model",Build.MODEL,
            "widthPx",screen.widthPixels,"heightPx",screen.heightPixels,"density",screen.density);
        new Thread(log::write,"ARPet-journal").start();
    }
    static void finish(){
        SessionLog log=current;
        if(log==null)return;
        synchronized(log){
            current=null;
            log.closing=log.deferred==0;
        }
    }
    /** Bind at MP4 creation. Activity shutdown and a new launch may precede
     * recorder.stop(), so never look up the current session at delivery time. */
    static Recording recording(String file){
        SessionLog log=current;
        if(log!=null)synchronized(log){
            if(current==log&&!log.failed&&!log.closing&&
                (file.isEmpty()||file.startsWith("ARPet-"+log.key+"-"))){
                log.deferred++;
                return new Recording(log,file);
            }
        }
        return new Recording(null,file);
    }
    static final class Recording {
        private final SessionLog log;
        private final String file;
        private boolean started,stopped,finished;
        private CaptureMetrics metrics;
        // A recording may finish after a pause or the next log has opened.
        // Pin both snapshots to its own writer. Never delay the encoder for I/O.
        void metrics(boolean begin){
            if(log==null)return;
            if(begin)metrics=activeMetrics;
            if(metrics!=null)try{
                metrics.mark(begin,this::event);
            }catch(RuntimeException invalid){event("video.metricsError","start",begin);}
        }
        private Recording(SessionLog log,String file){this.log=log;this.file=file;}
        long elapsedMs(){return log==null?0:(SystemClock.elapsedRealtimeNanos()-log.start)/1_000_000L;}
        void event(String name,Object... pairs){
            if(log==null)return;
            synchronized(log){
                if(finished||log.failed)return;
                boolean start=name.equals("video.start"),stop=name.equals("video.stop");
                boolean accepted=log.enqueue(name,pairs,start||stop||name.equals("lite.learningClip"),null);
                if(start)started=accepted;
                if(stop)stopped=started&&accepted;
            }
        }
        /** Called only on the recorder's I/O worker. A stalled journal must
         * never indefinitely hold a published MP4 or the foreground service. */
        Snapshot result(long bytes,String failure){
            if(log==null)return MISSING;
            CompletableFuture<Snapshot> cut;
            synchronized(log){
                if(finished)return MISSING;
                finished=true;
                cut=bytes>0&&stopped&&!file.isEmpty()&&!log.failed?new CompletableFuture<>():null;
                boolean queued=!log.failed&&log.enqueue("video.result",new Object[]{
                    "file",file,"saved",bytes>0,"bytes",bytes,"finalizeError",failure,"snapshot",cut!=null},true,cut);
                if(--log.deferred==0&&current!=log)log.closing=true;
                if(!queued||cut==null)return MISSING;
            }
            try{return cut.get(8,TimeUnit.SECONDS);}
            catch(InterruptedException e){Thread.currentThread().interrupt();return MISSING;}
            catch(ExecutionException|TimeoutException e){return MISSING;}
        }
    }
    public static boolean enabled(){SessionLog s=current;return s!=null&&!s.failed;}
    public static String id(){SessionLog s=current;return s!=null?s.key:"ARPet";}
    public static long elapsedMs(){SessionLog s=current;return s==null?0:(SystemClock.elapsedRealtimeNanos()-s.start)/1_000_000L;}
    public static void beginFrame(String mode,long timeNs){frame.set(new Frame(frames.incrementAndGet(),mode,timeNs));}
    public static void endFrame(){frame.remove();}
    static String installedVersion(){
        SessionLog s=current;
        return s!=null&&s.versionName!=null?s.versionName+" · "+s.versionCode:"développement";
    }
    static String fileName(){return "ARPet-"+id()+".jsonl.gz";}
    static Uri file(){SessionLog s=current;return s==null?null:s.uri;}
    public static void event(String name,Object... pairs){
        SessionLog s=current;
        if(s==null||s.failed)return;
        for(int i=1;i<pairs.length;i+=2){
            Object v=pairs[i];
            if(v instanceof float[] a)pairs[i]=a.clone();
            else if(v instanceof double[] a)pairs[i]=a.clone();
            else if(v instanceof long[] a)pairs[i]=a.clone();
            else if(v instanceof int[] a)pairs[i]=a.clone();
        }
        synchronized(s){
            if(current==s&&!s.closing&&!s.failed)s.enqueue(name,pairs,false,null);
        }
    }
    private boolean enqueue(String name,Object[] pairs,boolean essential,CompletableFuture<Snapshot> cut){
        Sample next=sample(name,pairs,cut);
        if((essential||queue.size()<CAPACITY)&&queue.offer(next))return true;
        lost++;
        return false;
    }
    private Sample sample(String name,Object[] pairs,CompletableFuture<Snapshot> cut){
        return new Sample(++sequence,SystemClock.elapsedRealtimeNanos(),System.currentTimeMillis(),
            frame.get(),name,pairs,lost,cut);
    }

    private OutputStream open() throws IOException{
        String name="ARPet-"+key+".jsonl.gz";
        if(Build.VERSION.SDK_INT>=29){
            ContentValues v=new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
            v.put(MediaStore.MediaColumns.MIME_TYPE,"application/gzip");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/ARPet");
            uri=app.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
            if(uri==null)throw new IOException("Downloads");
            OutputStream out=app.getContentResolver().openOutputStream(uri,"w");
            if(out==null)throw new IOException("Downloads stream");
            return out;
        }
        File base=app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if(base==null)throw new IOException("Documents");
        File f=new File(base,name);
        uri=Uri.fromFile(f);
        return new FileOutputStream(f);
    }

    /** Count compressed bytes, including member headers and trailers. Each
     * gzip close flushes the prefix and leaves the same file open for append. */
    private static final class Members extends FilterOutputStream {
        long bytes;
        Members(OutputStream target){super(target);}
        @Override public void write(int b)throws IOException{out.write(b);bytes++;}
        @Override public void write(byte[] b,int off,int n)throws IOException{out.write(b,off,n);bytes+=n;}
        @Override public void close()throws IOException{out.flush();}
    }
    /** Finish a complete gzip member periodically and at foreground transitions.
     * Earlier blocks remain readable even if Android kills the process abruptly. */
    private static final class Block extends GZIPOutputStream {
        Block(OutputStream out)throws IOException{
            super(out,16384);
            def.setLevel(Deflater.BEST_SPEED);
        }
    }
    private void write(){
        Sample next=null;
        try(OutputStream target=new BufferedOutputStream(open(),32768)){
            Members members=new Members(target);
            boolean done=false;
            while(!done){
                next=queue.poll(150,TimeUnit.MILLISECONDS);
                if(next==null&&!closing)continue;
                long end=SystemClock.elapsedRealtime()+1000;
                try(Writer out=new BufferedWriter(new OutputStreamWriter(new Block(members),StandardCharsets.UTF_8),16384)){
                    boolean first=true;
                    while(true){
                        if(next==null){
                            if(closing&&queue.isEmpty()){
                                next=sample("session.end",new Object[0],null);done=true;
                            }else break;
                        }
                        line(out,new JsonWriter(out),next,first);
                        first=false;
                        if(done||next.cut!=null||SystemClock.elapsedRealtime()>=end||next.name.equals("app.pause")
                            ||next.name.equals("app.resume")||next.name.startsWith("video.stop"))break;
                        next=queue.poll(80,TimeUnit.MILLISECONDS);
                    }
                }
                if(next!=null&&next.cut!=null)next.cut.complete(new Snapshot(uri,members.bytes));
            }
        }catch(IOException|RuntimeException|InterruptedException e){
            synchronized(this){failed=true;}
            if(next!=null&&next.cut!=null)next.cut.complete(MISSING);
            while((next=queue.poll())!=null)if(next.cut!=null)next.cut.complete(MISSING);
            new Handler(Looper.getMainLooper()).post(()->Toast.makeText(app,
                "Journal interrompu · vérifie l’espace disponible.",Toast.LENGTH_LONG).show());
        }
    }
    private void line(Writer out,JsonWriter j,Sample s,boolean first)throws IOException{
        j.beginObject().name("seq").value(s.seq).name("utcMs").value(s.utcMs).name("tNs").value(s.tNs)
            .name("elapsedMs").value((s.tNs-start)/1_000_000L).name("event").value(s.name)
            .name("dropped").value(s.lost);
        // A surviving gzip member remains identifiable without session.start.
        // Keep the original event, its data and the sequence number intact.
        if(first&&!s.name.equals("session.start")){
            j.name("apk").beginObject().name("versionName").value(versionName);
            value(j.name("versionCode"),versionCode);
            j.endObject();
        }
        if(s.render!=null)j.name("mode").value(s.render.mode).name("frame").value(s.render.number)
            .name("frameNs").value(s.render.startNs);
        j.name("data").beginObject();
        for(int i=0;i+1<s.data.length;i+=2)value(j.name(String.valueOf(s.data[i])),s.data[i+1]);
        j.endObject().endObject();
        out.write('\n');
    }
    private static void value(JsonWriter j,Object v)throws IOException{
        if(v==null)j.nullValue();
        else if(v instanceof Boolean b)j.value(b);
        else if(v instanceof Number n){if(Double.isFinite(n.doubleValue()))j.value(n);else j.nullValue();}
        else if(v instanceof Vec2 p){j.beginArray();value(j,p.x());value(j,p.z());j.endArray();}
        else if(v instanceof float[] a){j.beginArray();for(float x:a){if(Float.isFinite(x))j.value(Float.valueOf(x));else j.nullValue();}j.endArray();}
        else if(v instanceof double[] a){j.beginArray();for(double x:a){if(Double.isFinite(x))j.value(x);else j.nullValue();}j.endArray();}
        else if(v instanceof long[] a){j.beginArray();for(long x:a)j.value(x);j.endArray();}
        else if(v instanceof int[] a){j.beginArray();for(int x:a)j.value(x);j.endArray();}
        else j.value(v.toString());
    }
}
