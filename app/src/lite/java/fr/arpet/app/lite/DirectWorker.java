package fr.arpet.app.lite;

import java.util.ArrayDeque;

/** Only the last waiting frame can be picked up. No back pressure on the
 * camera thread, GL, or the independent full reference search. */
final class DirectWorker {
    record Result(long time,DirectFloor.Delta delta,long costNs,int skipped,boolean failed,boolean early,
                  long profileNs,long directionNs,boolean deferred,DirectFloor.Close close,
                  DirectFloor.Probe probe){}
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
    // On a slow device preserve a regular sample of the two optical
    // measurements. Disabling them indefinitely after a single expensive
    // frame loses the scale of a long turn. Never queue deferred work.
    static final class Budget {
        private static final long MS=1_000_000L;
        private long blocked,alternate;
        private boolean attempted;
        void reset(){blocked=alternate=0;attempted=false;}
        boolean defer(long time){
            return time<blocked||time<alternate&&attempted;
        }
        void finish(long time,long elapsed,int lost,boolean deferred){
            attempted=!deferred;
            if(elapsed>15*MS||lost>0&&elapsed>8*MS)alternate=time+490*MS;
            // Under severe load, leave the base tracker alone for at
            // least six 30 Hz frames before probing the optional fits.
            if(!deferred&&(elapsed>26*MS||lost>1||lost>0&&elapsed>20*MS))
                blocked=time+220*MS;
        }
    }
    private void process(){
        DirectFloor align=new DirectFloor();
        Budget budget=new Budget();
        long token=-1;
        Thread self=Thread.currentThread();
        while(!self.isInterrupted()){
            GroundFlow.Frame frame;
            int lost;
            boolean direct;
            synchronized(this){
                try{
                    while(self==thread&&next==null){
                        if(token!=epoch){align.reset();budget.reset();token=epoch;}
                        wait();
                    }
                }catch(InterruptedException e){return;}
                if(self!=thread)return;
                if(token!=epoch){align.reset();budget.reset();token=epoch;}
                frame=next;next=null;lost=skipped;skipped=0;direct=early;
            }
            // The camera is real time. If this device falls behind, give
            // priority to the primary alignment. Probe again after a short
            // cooldown measured on the camera clock.
            boolean deferred=budget.defer(frame.time());
            align.allowLayers=!deferred;
            long start=System.nanoTime();
            DirectFloor.Delta delta=null;
            boolean failed=false;
            try{delta=align.track(frame);}
            catch(RuntimeException e){failed=true;align.reset();}
            long elapsed=System.nanoTime()-start;
            budget.finish(frame.time(),elapsed,lost,deferred);
            Result result=new Result(frame.time(),delta,elapsed,lost,failed,direct,
                                     align.profileNs(),align.directionNs(),deferred,align.close(),failed?null:align.probe());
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
