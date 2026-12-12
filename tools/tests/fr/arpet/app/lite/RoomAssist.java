package fr.arpet.app.lite;
import java.util.ArrayList;
import java.util.Locale;

/** Local binary exchange with the VPS solver, over actual image solutions.
 * All paths share identical optical observations. The server sees integrated
 * sensor samples only. Camera truth is used for grading the resulting poses. */
final class RoomAssist implements AutoCloseable {
    private static final long MS=1_000_000L;
    private static final class Path {
        final PoseAdjustment control=new PoseAdjustment();
        final int latency;
        final ArrayList<Double> errors=new ArrayList<>();
        PoseWindow.Reply pending;
        long arrival;
        double sum,peak,offset;
        int sent,active;
        Path(int delay){latency=delay;}
    }
    private final Path[] trials={new Path(-1),new Path(32),new Path(120),new Path(240),new Path(600)};
    private final PoseWindow window=new PoseWindow();
    private final DelayedAssistTest.Solver server;
    RoomAssist()throws Exception{
        server=new DelayedAssistTest.Solver();
        reset();
    }
    private void reset(){
        window.reset();
        for(Path trial:trials)trial.control.reset(window.epoch());
    }
    void observe(TrackingLoop loop,long exposure,long now)throws Exception{
        if(loop.revisited||loop.protectedReturn||exposure==RoomReplay.stamp(0))reset();
        if(loop.sampledPose==null)return;
        long epoch=window.epoch();
        double trust=loop.accepted?Math.min(.98,.44+loop.fusion.inliers()*.026):0;
        var q=window.observe(exposure,loop.sampledPose,trust,loop.fusion.motion,loop.vertical);
        if(epoch!=window.epoch())for(Path trial:trials)trial.control.reset(window.epoch());
        if(q==null)return;
        PoseWindow.Reply response=null;
        for(Path trial:trials)if(trial.latency>=0&&trial.pending==null){
            if(response==null)response=server.solve(q,0);
            trial.pending=response;trial.arrival=now+trial.latency*MS;trial.sent++;
        }
    }
    void grade(TrackingLoop loop,LivePoseFusion.Pose p,RoomReplay.Camera truth,long frame,long now){
        for(Path trial:trials){
            var control=trial.control;
            if(trial.pending!=null&&now>=trial.arrival){
                if(control.accept(trial.pending,frame,now)&&control.decision().equals("applied"))trial.active++;
                trial.pending=null;
            }
            var shown=control.render(p,frame,loop.fusion.motion,loop.vertical);
            double n=Math.hypot(truth.pos().distance(shown.horizontal()),truth.height()-shown.height());
            trial.sum+=n*n;
            trial.peak=Math.max(trial.peak,n);
            trial.errors.add(n);
            trial.offset=Math.max(trial.offset,Math.hypot(control.shift().length(),control.rise()));
        }
    }
    void report(){
        for(Path trial:trials){
            var v=trial.errors;
            v.sort(null);
            var label=trial.latency<0?"local":trial.latency+" ms";
            System.out.printf(Locale.US,"Assist %s · RMS %.3f p95 %.3f peak %.3f cm · used %d/%d shown %.3f cm%n",
                label,Math.sqrt(trial.sum/v.size())*100,v.get(v.size()*95/100)*100,
                trial.peak*100,trial.active,trial.sent,trial.offset*100);
        }
    }
    void verify(){
        Path local=trials[0];
        for(Path t:trials){
            if(t.latency<0)continue;
            if(t.sent==0||!Double.isFinite(t.sum)||t.sum>local.sum*1.02||t.peak>local.peak+.003)
                throw new AssertionError("Recalage de la trajectoire optique "+t.latency);
            if(t.latency==600&&(t.active!=0||t.offset>0||t.sum!=local.sum))
                throw new AssertionError("Résidu d'une réponse tardive");
        }
    }
    @Override public void close()throws Exception{server.close();}
}
