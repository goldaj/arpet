package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import static fr.arpet.app.lite.RoomReplay.*;

/** Exercise the natural pipeline, then pass the same resulting camera
 * positions to an asynchronous A4 detector with a controlled delay.
 * No ground-truth position is supplied as a measurement to either. */
final class PaperReplay {
    private static final long MS=1_000_000L;
    record Run(double p95,double worst,double size,double height,double seen,double hidden,int placed,int recent,int lost,int found){}
    private static double[] project(Vec2 r,double height,float[] v){
        double z=height*v[6]-r.x()*v[2]-r.z()*v[10];
        return new double[]{(r.x()*v[0]+r.z()*v[8]-height*v[4])/z,
            (r.x()*v[1]+r.z()*v[9]-height*v[5])/z,z-.24*v[6]};
    }
    private static double contact(double[] actual,double[] shown){
        return Math.hypot((actual[0]-shown[0])*1080/(2*MotionFixture.CROP.tanX()),
            (actual[1]-shown[1])*2176/(2*MotionFixture.CROP.tanY()));
    }
    private static double p95(ArrayList<Double> errors){
        Collections.sort(errors);
        return errors.get(errors.size()*95/100);
    }
    static Run trial(int route,int kind,double nominal,int lag,boolean hide)throws Exception{
        var solver=new PaperSurface();
        boolean alt=Boolean.getBoolean("arpet.paper.alt");
        int stride=Math.max(1,Integer.getInteger("arpet.paper.stride",2));
        int begin=Integer.getInteger("arpet.paper.begin",226);
        int end=begin+Integer.getInteger("arpet.paper.frames",24);
        if(lag<0||lag>9||begin<20||end>=520||end<begin||stride>8)throw new IllegalArgumentException();
        var steps=new Sensors(true,alt);
        var direct=new DirectFloor();
        var loop=new TrackingLoop(budgetClock());
        loop.reset(nominal);
        var paper=loop.paper;
        paper.active(true);
        var after=new ArrayList<Double>();
        var present=new ArrayList<Double>();var absent=new ArrayList<Double>();
        PaperWorker.Result[] delay=new PaperWorker.Result[550];
        var naturalTarget=(Vec2)null;
        var truth=new Vec2(0,-D);
        int placed=0,visible=0,lost=0,found=0;
        double peak=0,size=0,height=0;
        var p=new LivePoseFusion.Pose(ZERO,nominal);
        DirectFloor.Delta delta=null;
        loop.worker.start();loop.scene.start();
        try{
            for(int i=0;i<530;i++){
                double t=i*.033;
                long stamp=stamp(i),now=stamp+87*MS;
                var c=at(t,route,true);
                steps.sensors(route,loop,i*33);
                if(i>0)loop.directResult(stamp(i-1),delta,null,direct.probe());
                if(i%5==2){
                    long deadline=System.nanoTime()+3_000*MS;
                    while(loop.scene.peek(stamp(i-2))==null&&System.nanoTime()<deadline)Thread.sleep(1);
                    while(loop.poll(now)==null){
                        if(System.nanoTime()>deadline)throw new AssertionError("Mesure manquante "+i);
                        Thread.sleep(1);
                    }
                    loop.pollScene(now);
                }
                var e=loop.rapid.display(stamp,loop.fusion.motion,loop.vertical);
                p=loop.fusion.updateImage(ZERO,stamp,now,e);
                var frame=PaperScene.sheet(i,c,.0041*Math.sin(t*1.24),-.0011*t-loop.floor.yaw(),
                    hide&&i>=begin&&i<end?kind+30:kind,nominal);
                delta=direct.track(frame);
                if(i%5==0)loop.offer(frame,p);
                paper.remember(stamp,p,loop.fusion.fresh(now)||(e!=null&&e.gap()==null),false);
                if(i%stride==0){
                    var sheet=solver.find(frame);
                    if(sheet!=null)found++;
                    delay[i+lag]=new PaperWorker.Result(stamp,sheet,2*MS,62*MS,false);
                }
                if(delay[i]!=null&&paper.observe(delay[i],stamp,false)){
                    placed++;
                    if(placed>1)throw new AssertionError("Repositionnement automatique");
                    naturalTarget=paper.target();loop.contact.place(naturalTarget);
                }
                if(!paper.locked())continue;
                if(!paper.target().equals(naturalTarget))throw new AssertionError("La cible a bougé");
                if(paper.recent(stamp))visible++;else lost++;
                var ideal=project(truth.minus(c.pos()),c.height(),MotionFixture.orientation(c.yaw(),c.tilt(),c.roll()));
                paper.update();
                var cam=paper.display(p);
                var display=project(paper.target().minus(cam.horizontal()),cam.height(),frame.view());
                double error=contact(ideal,display);
                after.add(error);
                (hide&&i>=begin&&i<end+lag+2*stride?absent:present).add(error);
                peak=Math.max(peak,error);
                size=Math.max(size,Math.abs(ideal[2]/display[2]-1));
                height=Math.max(height,Math.abs(c.height()-cam.height()));
                if(Boolean.getBoolean("arpet.paper.trace")&&i%8==0)System.out.printf(Locale.US,
                    "%d x%.2f z%.2f h%.2f display%.2f ref%.2f px%.0f s%.1f %s%n",i,p.horizontal().x(),p.horizontal().z(),p.height(),cam.height(),c.height(),error,
                    (ideal[2]/display[2]-1)*100,paper.decision);
            }
        }finally{loop.worker.stop();loop.scene.stop();}
        if(after.isEmpty())throw new AssertionError("Pas de placement");
        var result=new Run(p95(after),peak,size,height,p95(present),absent.isEmpty()?0:p95(absent),placed,visible,lost,found);
        System.out.printf(Locale.US,"Paper %d/%d h%.2f delay%d hide%b p95 %.1fpx worst %.1fpx size %.1f%% h %.1fcm seen %.1fpx missing %.1fpx place%d recent%d lost%d found%d%n",
            route,kind,nominal,lag,hide,result.p95,peak,size*100,height*100,result.seen,result.hidden,placed,visible,lost,found);
        return result;
    }
    public static void main(String[] args)throws Exception{
        for(String a:args){
            int k=Integer.parseInt(a);
            trial(k/10000,k/100%100,k/10%10==0?H:k/10%10==1?1.18:1.75,k%10,true);
        }
    }
}
