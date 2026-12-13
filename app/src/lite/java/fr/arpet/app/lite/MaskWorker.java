package fr.arpet.app.lite;

import android.os.Debug;
import android.os.Process;
import android.os.SystemClock;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One interpreter, one capture at a time, never an image queue. Creation,
 * inference and disposal all run on the same thread, including on pause. */
final class MaskWorker implements AutoCloseable {
    interface Engine extends AutoCloseable {
        SceneObjects.Mask detect(GroundFlow.Frame image);
        default long prepareNs(){return 0;}
        default long runNs(){return 0;}
        default long decodeNs(){return 0;}
        @Override void close();
    }
    interface Factory {Engine open() throws IOException;}
    record Output(SceneObjects.Mask mask,long start,long elapsed,long cost,long cpu,
                  long prepare,long run,long decode,String failure){}
    private final Factory factory;
    private final ExecutorService executor=Executors.newSingleThreadExecutor(r->{
        var thread=new Thread(()->{
            Process.setThreadPriority(7);r.run();
        },"ARPet-objects");
        thread.setDaemon(true);return thread;
    });
    private Engine engine;
    private boolean busy;

    MaskWorker(Factory factory){this.factory=factory;}
    synchronized CompletableFuture<Output> start(GroundFlow.Frame image){
        if(busy||executor.isShutdown())return null;
        busy=true;
        var future=new CompletableFuture<Output>();
        executor.execute(()->{
            Output result;
            try{
                long start=SystemClock.elapsedRealtimeNanos(),cpu=Debug.threadCpuTimeNanos();
                if(engine==null)engine=factory.open();
                long begin=SystemClock.elapsedRealtimeNanos();
                var mask=engine.detect(image);
                long end=SystemClock.elapsedRealtimeNanos();
                result=new Output(mask,start,end-start,end-begin,Debug.threadCpuTimeNanos()-cpu,
                    engine.prepareNs(),engine.runNs(),engine.decodeNs(),null);
            }catch(IOException|RuntimeException|LinkageError|OutOfMemoryError error){
                dispose();
                result=new Output(null,0,0,0,0,0,0,0,error.getClass().getSimpleName());
            }finally{
                synchronized(this){busy=false;}
            }
            future.complete(result);
        });
        return future;
    }
    private void dispose(){
        var old=engine;engine=null;
        if(old!=null)try{old.close();}catch(RuntimeException|LinkageError ignored){}
    }
    synchronized void release(){if(!executor.isShutdown())executor.execute(this::dispose);}
    @Override public synchronized void close(){release();executor.shutdown();}
}
