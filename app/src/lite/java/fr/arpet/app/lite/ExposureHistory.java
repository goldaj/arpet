package fr.arpet.app.lite;

/** Link Camera2 metadata to the acquired texture in the producer clock.
 * Centered crop, so the middle row starts at half the rolling shutter skew.
 * A late capture result can use the preceding exposure, never a future one. */
final class ExposureHistory {
    private static final long MS=1_000_000L;
    private static final int CAPACITY=16;
    record Sample(long start,long midpointOffset,long rowsNs,long exposureNs){}
    record Choice(long stamp,int display,LiteGeometry.Crop crop,ScanWarp warp,boolean paused,double smear){}
    private final Choice[] chosen=new Choice[CAPACITY];
    private int next;
    // A few expensive Y reads must not turn a motion into a sustained
    // backlog. A decision is shared with GL, including across a pause.
    private long pauseUntil,lastSample;
    private int slow,backoff,fast;
    synchronized void sampled(Choice frame,long cost){
        if(frame==null||frame.warp==null||frame.stamp<=lastSample||cost<=0)return;
        boolean known=false;
        for(var c:chosen)if(c==frame){known=true;break;}
        if(!known)return; // callback from a previous stream
        if(frame.stamp-lastSample>1000*MS)slow=0;
        lastSample=frame.stamp;
        if(cost>12*MS){
            slow++;fast=0;
            if(slow>=3){
                pauseUntil=lastSample+(2500L<<backoff)*MS;
                backoff=Math.min(backoff+1,2);
                slow=0;
            }
        }else{
            slow=Math.max(0,slow-1);
            if(++fast>=8){backoff=0;fast=0;}
        }
    }
    // Freeze the readout for both Camera2 outputs and repeated draws. A
    // missing clock or metadata on the first arrival means no correction.
    synchronized Choice scan(long stamp,long now,LitePoseSource sensors,int display,LiteGeometry.Crop crop){
        if(stamp<=0)return null;
        for(var c:chosen){
            if(c!=null&&c.stamp==stamp&&c.display==display&&c.crop.equals(crop))return c;
        }
        boolean paused=stamp<pauseUntil;
        var estimate=ScanWarp.at(lookup(stamp),stamp,now,sensors,display,crop);
        var choice=new Choice(stamp,display,crop,paused||estimate==null?null:estimate.warp(),
            paused,estimate==null?Double.NaN:estimate.smear());
        chosen[next]=choice;
        next=(next+1)%CAPACITY;
        return choice;
    }
    private final Sample[] history=new Sample[CAPACITY];
    private int index;
    synchronized void clear(){
        java.util.Arrays.fill(chosen,null);java.util.Arrays.fill(history,null);next=index=0;
        slow=backoff=fast=0;pauseUntil=lastSample=0;
    }
    void add(Long stamp,Long exposure,Long skew){add(stamp,exposure,skew,0);}
    synchronized void add(Long stamp,Long exposure,Long skew,long rowsNs){
        if(stamp==null||stamp<=0||exposure==null||exposure<=0||exposure>150*MS)return;
        long readout=skew!=null&&skew>=0&&skew<=100*MS?skew:0;
        history[index]=new Sample(stamp,(exposure+readout)/2,rowsNs,exposure);
        index=(index+1)%CAPACITY;
    }
    synchronized Sample lookup(long stamp){
        Sample best=null;
        for(var sample:history){
            if(sample==null||sample.start()>stamp||stamp-sample.start()>140*MS)continue;
            if(sample.start()==stamp)return sample;
            if(best==null||best.start()<sample.start())best=sample;
        }
        return best;
    }
}
