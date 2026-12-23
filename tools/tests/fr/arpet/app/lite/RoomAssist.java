package fr.arpet.app.lite;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Properties;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

/** Local solver by default. Only --live-assist enables a private connection.
 * All paths share identical optical observations. The server sees relative
 * positions and integrated accelerations. Truth is used only for grading. */
final class RoomAssist implements AutoCloseable {
    private static final long MS=1_000_000L;
    private static final class Path {
        final PoseAdjustment control=new PoseAdjustment();
        final int latency;
        final ArrayList<Double> errors=new ArrayList<>();
        PoseWindow.Reply pending;
        long arrival;
        double sum,peak,offset;
        int sent,active,neutral,rejected;
        final ArrayList<Double> pixels=new ArrayList<>();
        double size;
        Path(int delay){latency=delay;}
    }
    private static final int LIVE=-2;
    private final Path[] trials;
    private final PoseWindow window=new PoseWindow();
    private final DelayedAssistTest.Solver server;
    private final PoseLink link;
    private final ArrayList<Long> duration=new ArrayList<>(),age=new ArrayList<>();
    private boolean started;
    private long clock,stamp,maxLate;

    RoomAssist()throws Exception{this(false);}
    RoomAssist(boolean live)throws Exception{
        if(live){
            String file=System.getenv("ARPET_TEST_POSE");
            if(file==null||file.isBlank())throw new IllegalArgumentException("Configuration privée ARPET_TEST_POSE absente");
            var config=new Properties();
            try(var in=Files.newInputStream(java.nio.file.Path.of(file))){config.load(in);}
            link=new PoseLink(config.getProperty("address"),config.getProperty("certificate"));
            server=null;
            trials=new Path[]{new Path(-1),new Path(LIVE)};
        }else{
            server=new DelayedAssistTest.Solver();
            link=null;
            trials=new Path[]{new Path(-1),new Path(32),new Path(120),new Path(240),new Path(600)};
        }
        reset();
    }

    // Only the real connection runs at display pace. The network worker
    // remains asynchronous. Report scheduling lateness separately from RTT.
    void pace(long now)throws InterruptedException{
        if(link==null)return;
        if(!started){clock=System.nanoTime();stamp=now;started=true;}
        long due=clock+(now-stamp);
        long left=due-System.nanoTime();
        if(left>0)TimeUnit.NANOSECONDS.sleep(left);
        maxLate=Math.max(maxLate,System.nanoTime()-due);
    }
    private void reset(){
        window.reset();
        for(Path trial:trials)trial.control.reset(window.epoch());
    }
    void observe(TrackingLoop loop,long exposure,long now)throws Exception{
        if(loop.contact.recovered||loop.revisited||loop.protectedReturn||exposure==RoomReplay.stamp(0))reset();
        if(loop.sampledPose==null)return;
        long epoch=window.epoch();
        double trust=loop.accepted?Math.min(.98,.44+loop.fusion.inliers()*.026):0;
        boolean baseline="1".equals(System.getenv("ARPET_BASELINE"));
        var q=window.observe(exposure,loop.sampledPose,trust,loop.fusion.motion,loop.vertical,
            baseline?Double.NaN:loop.forecast.risk());
        if(epoch!=window.epoch())for(Path trial:trials)trial.control.reset(window.epoch());
        if(q==null)return;
        if(link!=null){
            if(link.offer(q))trials[1].sent++;
            return;
        }
        PoseWindow.Reply response=null;
        for(Path trial:trials)if(trial.latency>=0&&trial.pending==null){
            if(response==null)response=server.solve(q,0);
            trial.pending=response;trial.arrival=now+trial.latency*MS;trial.sent++;
        }
    }
    void grade(TrackingLoop loop,LivePoseFusion.Pose p,RoomReplay.Camera truth,long frame,long now,GroundFlow.Frame image){
        if(link!=null){
            var result=link.poll();
            if(result!=null){
                trials[1].pending=result;
                duration.add(result.roundtripNs());
                age.add(now-result.time());
            }
        }
        for(Path trial:trials){
            var control=trial.control;
            if(trial.pending!=null&&now>=trial.arrival){
                if(!control.accept(trial.pending,frame,now))trial.rejected++;
                else if(control.decision().equals("applied"))trial.active++;
                else trial.neutral++;
                trial.pending=null;
            }
            var shown=control.render(p,frame,loop.fusion.motion,loop.vertical);
            double n=Math.hypot(truth.pos().distance(shown.horizontal()),truth.height()-shown.height());
            var projection=RoomReplay.project(truth,shown,image);
            trial.pixels.add(projection.foot());
            trial.size=Math.max(trial.size,projection.size());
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
            var label=trial.latency==LIVE?"private":trial.latency<0?"local":trial.latency+" ms";
            var px=trial.pixels;
            px.sort(null);
            System.out.printf(Locale.US,"Assist %s · RMS %.3f p95 %.3f peak %.3f cm · used %d/%d shown %.3f cm · footP95 %.2fpx peak %.2fpx size %.2f%% · neutral %d rejected %d%n",
                label,Math.sqrt(trial.sum/v.size())*100,v.get(v.size()*95/100)*100,
                trial.peak*100,trial.active,trial.sent,trial.offset*100,px.get(px.size()*95/100),
                px.get(px.size()-1),100*trial.size,trial.neutral,trial.rejected);
        }
        if(link!=null){
            if(duration.isEmpty()||link.failures()!=0)
                throw new AssertionError("Aucune mesure de liaison exploitable");
            duration.sort(null);age.sort(null);
            int n=duration.size();
            System.out.printf(Locale.US,
                "Private samples %d RTT p50 %.2fms p95 %.2fms age p50 %.2fms p95 %.2fms clock max %.2fms%n",
                n,duration.get(n/2)*1e-6,duration.get(n*95/100)*1e-6,
                age.get(n/2)*1e-6,age.get(n*95/100)*1e-6,maxLate*1e-6);
        }
    }
    void verify(){
        Path local=trials[0];
        for(Path t:trials){
            if(t.latency<0)continue;
            if(t.sent==0||t.pixels.size()!=local.pixels.size()||!Double.isFinite(t.size)||!Double.isFinite(t.sum)||t.sum>local.sum*1.02||t.peak>local.peak+.003)
                throw new AssertionError("Recalage de la trajectoire optique "+t.latency);
            if(t.latency==600&&(t.active!=0||t.offset>0||t.sum!=local.sum||t.size!=local.size||!t.pixels.equals(local.pixels)))
                throw new AssertionError("Résidu d'une réponse tardive");
        }
    }
    @Override public void close()throws Exception{
        if(link!=null)link.close();
        if(server!=null)server.close();
    }
}
