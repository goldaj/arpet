package fr.arpet.app.lite;

import fr.arpet.app.SceneSettings;
import fr.arpet.app.BuildConfig;
import fr.arpet.app.SessionLog;

/** Network I/O is owned by PoseLink. Window and adjustment run on GL. */
final class LiveAssist {
    private static final long MS=1_000_000L;
    private final PoseWindow window=new PoseWindow();
    private final PoseAdjustment adjustment=new PoseAdjustment();
    private volatile PoseLink link;
    private volatile boolean active;
    private boolean wanted;
    private volatile long cycle;
    private long knownCycle=-1,epoch=-1,lastArrival=-1;
    private int errors;
    private long latency;
    synchronized void enable(boolean value){
        wanted=value&&SceneSettings.remote();sync();
    }
    synchronized void active(boolean value){active=value;sync();}
    private void sync(){
        if(active&&wanted){
            if(link==null){
                cycle++;
                link=new PoseLink(BuildConfig.POSE_ADDRESS,BuildConfig.POSE_CERTIFICATE);
                SessionLog.event("lite.assist","enabled",true);
            }
        }else if(link!=null){
            PoseLink old=link;
            link=null;cycle++;old.close();
            SessionLog.event("lite.assist","enabled",false);
        }
    }
    void reset(){
        window.reset();
        epoch=window.epoch();
        adjustment.reset(epoch);
        knownCycle=cycle;
        lastArrival=-1;latency=0;errors=0;
    }
    void offer(long exposure,LivePoseFusion.Pose p,double confidence,TrackingLoop tracking){
        if(knownCycle!=cycle)reset();
        var l=link;
        if(l==null)return;
        var q=window.observe(exposure,p,confidence,tracking.fusion.motion,tracking.vertical,tracking.forecast.risk());
        if(window.epoch()!=epoch){epoch=window.epoch();adjustment.reset(epoch);}
        if(window.deferred())SessionLog.event("lite.remoteDeferred","captureNs",exposure,
            "risk",tracking.forecast.risk(),"innovationM",window.innovation(),"saved",window.saved());
        if(q!=null){
            boolean sent=l.offer(q);
            SessionLog.event("lite.remoteRequest","captureNs",exposure,"epoch",q.epoch(),"serial",q.serial(),
                "samples",window.size(),"trust",confidence,"queued",sent,"bytes",q.packet().length,
                "protocol",3,"risk",tracking.forecast.risk(),"innovationM",window.innovation(),"saved",window.saved());
        }
    }
    double remaining(){return adjustment.remaining();}
    boolean compared(){return adjustment.compared();}
    LivePoseFusion.Pose render(LivePoseFusion.Pose local,long frame,long now,boolean still,TrackingLoop tracking){
        if(knownCycle!=cycle)reset();
        PoseLink connection=link;
        if(connection==null)return local;
        var result=connection.poll();
        if(result!=null){
            latency=result.roundtripNs();
            lastArrival=now;
            boolean ok=adjustment.accept(result,frame,now);
            SessionLog.event("lite.remoteResult","captureNs",result.time(),"epoch",result.epoch(),"serial",result.serial(),
                "roundtripNs",latency,"computeUs",result.cpuMicros(),"accepted",ok,"reason",adjustment.decision(),
                "decisionAgeNs",now-result.time(),"lagNs",frame-result.time(),"confidence",result.trust(),
                "residualM",result.residual(),"horizontalM",result.shift(),"heightM",result.height(),
                "velocityMs",result.velocity(),"riseMs",result.riseRate());
        }
        if(errors!=connection.failures()){
            errors=connection.failures();
            SessionLog.event("lite.remoteStatus","failures",errors,"issue",connection.issue(),
                "submitted",connection.offered(),"received",connection.received());
        }
        if(still)return new LivePoseFusion.Pose(local.horizontal().plus(adjustment.shift()),
            Math.max(.40,Math.min(2.40,local.height()+adjustment.rise())));
        return adjustment.render(local,frame,tracking.fusion.motion,tracking.vertical);
    }
    String status(long now){
        var l=link;
        if(l==null)return "Local";
        if(l.failures()>0)return "Local · VPS indisponible";
        if(lastArrival<0||now-lastArrival>2000*MS)return "Local · VPS en attente";
        return "VPS · "+latency/MS+" ms";
    }
    String report(long now){
        return link==null?"":status(now)+" · "+adjustment.used()+" retenues · "+adjustment.rejected()+" écartées";
    }
}
