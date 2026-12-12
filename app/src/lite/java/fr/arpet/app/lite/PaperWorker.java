package fr.arpet.app.lite;
import java.util.ArrayDeque;

/** Optional worker. One current image and one replaceable waiting image.
 * Neither thread waits for analysis results. A change of stream also
 * invalidates a calculation already in progress. */
final class PaperWorker {
    record Result(long time,PaperSurface.Detection found,long costNs,long nextNs,boolean failed){}
    private static final long MS=1_000_000L;
    private final ArrayDeque<Result> done=new ArrayDeque<>(6);
    private Thread thread;
    private GroundFlow.Frame next;
    private long epoch,after,last;
    synchronized void clear(){
        epoch++;after=last=0;next=null;done.clear();
    }
    synchronized void active(boolean enabled){
        if(!enabled){
            clear();
            if(thread!=null)thread.interrupt();
            thread=null;notifyAll();
        }else if(thread==null){
            thread=new Thread(this::process,"ARPet-paper");
            thread.setDaemon(true);
            thread.start();
        }
    }
    synchronized void offer(GroundFlow.Frame frame){
        if(thread==null||frame.time()<after||frame.time()<=last)return;
        last=frame.time();next=frame;notifyAll();
    }
    synchronized Result poll(long through){
        return done.isEmpty()||done.peekFirst().time()>through?null:done.removeFirst();
    }
    private void process(){
        Thread self=Thread.currentThread();
        var detector=new PaperSurface();
        while(!self.isInterrupted()){
            GroundFlow.Frame source;
            long generation;
            synchronized(this){
                try{while(self==thread&&next==null)wait();}
                catch(InterruptedException stopped){return;}
                if(thread!=self)return;
                source=next;next=null;generation=epoch;
            }
            long start=System.nanoTime();
            PaperSurface.Detection found=null;
            boolean failed=false;
            try{found=detector.find(source);}catch(RuntimeException ignored){failed=true;}
            long cost=System.nanoTime()-start;
            long wait=Math.min(340*MS,Math.max(found==null?117*MS:30*MS,5*cost));
            var result=new Result(source.time(),found,cost,wait,failed);
            source=null;
            synchronized(this){
                if(thread!=self)return;
                if(epoch!=generation)continue;
                after=result.time()+wait;
                if(next!=null&&next.time()<after)next=null;
                if(done.size()>=6)done.removeFirst();
                done.addLast(result);
            }
        }
    }
}
