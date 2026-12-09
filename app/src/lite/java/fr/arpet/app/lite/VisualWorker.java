package fr.arpet.app.lite;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CancellationException;

/** Bounded background feature computation: at most one pair in flight, no image queue.
 * All frames are transient in memory; cancellation/reset prevents stale results crossing sessions.
 */
final class VisualWorker {
    record Measurement(GroundFlow.Frame old,GroundFlow.Frame next,GroundFlow.Result result){}
    private ExecutorService executor;
    private Future<Measurement> pending;
    private GroundFlow.Frame previous;
    private boolean running;
    synchronized void start(){
        if(running)return;
        running=true;
        executor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"ARPet-visual");t.setDaemon(true);return t;});
    }
    synchronized void clear(){
        if(pending!=null)pending.cancel(true);
        pending=null;previous=null;
    }
    synchronized void stop(){
        running=false;clear();
        if(executor!=null){executor.shutdownNow();executor=null;}
    }
    synchronized boolean canCapture(){return running&&pending==null;}
    synchronized void offer(GroundFlow.Frame frame){
        if(!canCapture())return;
        if(previous==null){previous=frame;return;}
        GroundFlow.Frame old=previous;previous=frame;
        pending=executor.submit(()->new Measurement(old,frame,GroundFlow.estimate(old,frame)));
    }
    synchronized Measurement poll(){
        if(pending==null||!pending.isDone())return null;
        Future<Measurement> finished=pending;pending=null;
        try{return finished.get();}
        catch(InterruptedException e){Thread.currentThread().interrupt();return null;}
        catch(java.util.concurrent.ExecutionException|CancellationException e){previous=null;return null;}
    }
}
