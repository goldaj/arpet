package fr.arpet.app.lite;

import java.util.ArrayDeque;

/** Only the last waiting frame can be picked up. No back pressure on the
 * camera thread, GL, or the independent full reference search. */
final class DirectWorker {
    record Result(long time,DirectFloor.Delta delta,long costNs,int skipped,boolean failed,boolean early){}
    private final ArrayDeque<Result> done=new ArrayDeque<>(12);
    private Thread thread;
    final PaperWorker paper=new PaperWorker();
    private boolean paperOn;
    synchronized void paper(boolean enabled){
        paperOn=enabled;paper.active(enabled&&thread!=null);
    }
    private long epoch,last,producer;
    private boolean early;
    private GroundFlow.Frame next;
    private int skipped;
    synchronized void start(){
        if(thread!=null)return;
        thread=new Thread(this::process,"ARPet-direct");
        thread.setDaemon(true);
        thread.start();
        if(paperOn)paper.active(true);
    }
    synchronized void stop(){
        clear();
        Thread old=thread;thread=null;
        paper.active(false);
        if(old!=null)old.interrupt();
        notifyAll();
    }
    synchronized void clear(){
        if(paperOn)paper.clear();
        epoch++;next=null;last=producer=0;skipped=0;done.clear();notifyAll();
    }
    synchronized long generation(){return epoch;}
    synchronized boolean pending(long stamp,long token){
        return thread!=null&&token==epoch&&stamp>producer;
    }
    synchronized boolean offer(GroundFlow.Frame f){
        return offer(f,f.time());
    }
    synchronized boolean offer(GroundFlow.Frame f,long stamp){
        return offer(f,stamp,epoch,false);
    }
    synchronized boolean offer(GroundFlow.Frame f,long stamp,long token,boolean fromCamera){
        // The GL and Y channels can finish in either order. De-duplicate
        // by the original timestamp, even if a midpoint was clamped by GL.
        if(!pending(stamp,token)||f.time()<=last)return false;
        if(paperOn)paper.offer(f);
        if(next!=null)skipped++;
        producer=stamp;last=f.time();next=f;early=fromCamera;notifyAll();return true;
    }
    synchronized Result poll(){return done.pollFirst();}
    synchronized Result poll(long through){
        if(done.isEmpty()||done.peekFirst().time()>through)return null;
        return done.removeFirst();
    }
    private void process(){
        DirectFloor align=new DirectFloor();
        long token=-1;
        Thread self=Thread.currentThread();
        while(!self.isInterrupted()){
            GroundFlow.Frame frame;
            int lost;
            boolean direct;
            synchronized(this){
                try{
                    while(self==thread&&next==null){
                        if(token!=epoch){align.reset();token=epoch;}
                        wait();
                    }
                }catch(InterruptedException e){return;}
                if(self!=thread)return;
                if(token!=epoch){align.reset();token=epoch;}
                frame=next;next=null;lost=skipped;skipped=0;direct=early;
            }
            long start=System.nanoTime();
            DirectFloor.Delta delta=null;
            boolean failed=false;
            try{delta=align.track(frame);}
            catch(RuntimeException e){failed=true;align.reset();}
            Result result=new Result(frame.time(),delta,System.nanoTime()-start,lost,failed,direct);
            synchronized(this){
                if(self!=thread)return;
                if(token==epoch){
                    if(done.size()==12)done.removeFirst();
                    done.addLast(result);
                }
            }
        }
    }
}
