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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/** Local telemetry only. No images, microphone, location or device identifiers.
 * Rendering, sensors and the UI never write to storage or wait for compression. */
public final class SessionLog {
    private static volatile SessionLog current;
    private static final AtomicLong frames=new AtomicLong();
    private static final ThreadLocal<Frame> frame=new ThreadLocal<>();
    private record Frame(long number,String mode,long startNs){}
    private record Sample(long seq,long tNs,long utcMs,Frame render,String name,Object[] data,long lost){}
    private final String key,versionName;
    private final Long versionCode;
    private final long start=SystemClock.elapsedRealtimeNanos();
    private final Application app;
    private final ArrayBlockingQueue<Sample> queue=new ArrayBlockingQueue<>(2048);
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
    /** A video finalizer may complete after the next launch has started. */
    public static java.util.function.Consumer<Object[]> defer(String name){
        SessionLog log=current;
        if(log==null)return pairs->{};
        synchronized(log){
            if(log.closing)return pairs->{};
            log.deferred++;
        }
        var once=new java.util.concurrent.atomic.AtomicBoolean();
        return pairs->{
            if(!once.compareAndSet(false,true))return;
            synchronized(log){
                log.enqueue(name,pairs);
                if(--log.deferred==0&&current!=log)log.closing=true;
            }
        };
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
            if(!s.closing)s.enqueue(name,pairs);
        }
    }
    private void enqueue(String name,Object[] pairs){
        if(!queue.offer(sample(name,pairs)))lost++;
    }
    private Sample sample(String name,Object[] pairs){
        return new Sample(++sequence,SystemClock.elapsedRealtimeNanos(),System.currentTimeMillis(),
            frame.get(),name,pairs,lost);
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

    /** Finish a complete gzip member periodically and at foreground transitions.
     * Earlier blocks remain readable even if Android kills the process abruptly. */
    private static final class Block extends GZIPOutputStream {
        Block(OutputStream out)throws IOException{
            super(new FilterOutputStream(out){
                @Override public void write(byte[] b,int off,int n)throws IOException{out.write(b,off,n);}
                @Override public void close()throws IOException{out.flush();}
            },16384);
            def.setLevel(Deflater.BEST_SPEED);
        }
    }
    private void write(){
        try(OutputStream target=new BufferedOutputStream(open(),32768)){
            boolean done=false;
            while(!done){
                Sample next=queue.poll(150,TimeUnit.MILLISECONDS);
                if(next==null&&!closing)continue;
                long end=SystemClock.elapsedRealtime()+1000;
                try(Writer out=new BufferedWriter(new OutputStreamWriter(new Block(target),StandardCharsets.UTF_8),16384)){
                    boolean first=true;
                    while(true){
                        if(next==null){
                            if(closing&&queue.isEmpty()){
                                next=sample("session.end",new Object[0]);done=true;
                            }else break;
                        }
                        line(out,new JsonWriter(out),next,first);
                        first=false;
                        if(done||SystemClock.elapsedRealtime()>=end||next.name.equals("app.pause")
                            ||next.name.equals("app.resume")||next.name.startsWith("video.stop"))break;
                        next=queue.poll(80,TimeUnit.MILLISECONDS);
                    }
                }
            }
        }catch(IOException|RuntimeException|InterruptedException e){
            failed=true;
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
