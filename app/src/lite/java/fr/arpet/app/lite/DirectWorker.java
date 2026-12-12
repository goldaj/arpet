package fr.arpet.app.lite;

import java.util.ArrayDeque;

/** Only the last waiting frame can be picked up. No back pressure on the
 * camera thread, GL, or the independent full reference search. */
final class DirectWorker {
    record Result(long time,DirectFloor.Delta delta,long costNs,int skipped,boolean failed){}
    private final ArrayDeque<Result> done=new ArrayDeque<>(12);
    private Thread thread;
    private long epoch,last;
    private GroundFlow.Frame next;
    private int skipped;
    synchronized void start(){
        if(thread!=null)return;
        thread=new Thread(this::process,"ARPet-direct");
        thread.setDaemon(true);
        thread.start();
    }
    synchronized void stop(){
        clear();
        Thread old=thread;thread=null;
        if(old!=null)old.interrupt();
        notifyAll();
    }
    synchronized void clear(){
        epoch++;next=null;last=0;skipped=0;done.clear();notifyAll();
    }
    synchronized boolean offer(GroundFlow.Frame f){
        if(thread==null||f.time()<=last)return false;
        if(next!=null)skipped++;
        last=f.time();next=f;notifyAll();return true;
    }
    synchronized Result poll(){return done.pollFirst();}
    private void process(){
        DirectFloor align=new DirectFloor();
        long token=-1;
        Thread self=Thread.currentThread();
        while(!self.isInterrupted()){
            GroundFlow.Frame frame;
            int lost;
            synchronized(this){
                try{
                    while(self==thread&&next==null){
                        if(token!=epoch){align.reset();token=epoch;}
                        wait();
                    }
                }catch(InterruptedException e){return;}
                if(self!=thread)return;
                if(token!=epoch){align.reset();token=epoch;}
                frame=next;next=null;lost=skipped;skipped=0;
            }
            long start=System.nanoTime();
            DirectFloor.Delta delta=null;
            boolean failed=false;
            try{delta=align.track(frame);}
            catch(RuntimeException e){failed=true;align.reset();}
            Result result=new Result(frame.time(),delta,System.nanoTime()-start,lost,failed);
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
