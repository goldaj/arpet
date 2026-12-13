package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.io.*;
import java.util.Locale;
import java.util.Random;

/** End-to-end test of the actual phone integrals, protocol, Python solver
 * and Java late correction. No network or user data. The camera has a
 * known trajectory and a controlled optical error, including recovery. */
public final class DelayedAssistTest {
    private static final long MS=1_000_000L;
    private static final long START=10_000*MS;
    private static final int STEP=33;
    private static final int SAMPLE=4;
    private static final int ANALYSIS=66;
    private enum Case { CLEAN, OFFSET, DROP, BRIEF, SMALL, MEDIUM, NOISY, SOFT, CONFIDENT }
    private static int phase;
    private record Pose(Vec2 point,double height){
        double error(LivePoseFusion.Pose p){
            return Math.hypot(point.distance(p.horizontal()),height-p.height());
        }
    }
    private static Pose at(double t){
        var c=RoomReplay.at(t,0);
        return new Pose(c.pos(),c.height());
    }
    static final class Solver implements AutoCloseable {
        private final Process task;
        Solver()throws IOException{
            String python=System.getProperty("os.name").startsWith("Windows")?"python":"python3";
            task=new ProcessBuilder(python,"-B","-u","tools/tests/pose-solver.py")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        }
        PoseWindow.Reply solve(PoseWindow.Query q,int lag)throws Exception{
            var input=task.getOutputStream();
            input.write(q.packet());input.flush();
            var response=task.getInputStream().readNBytes(PoseWindow.REPLY_SIZE);
            var result=PoseWindow.parse(q,response,lag*MS);
            if(result==null)throw new AssertionError("Format de réponse");
            return result;
        }
        public void close()throws Exception{
            task.getOutputStream().close();
            if(task.waitFor()!=0)throw new AssertionError("Calcul distant");
        }
    }
    private static Pose optical(int i,Case scenario){
        int from=i>=132+phase?132+phase:60+phase;
        int n=i-from;
        var p=at(i*STEP*.001);
        double t=(i/SAMPLE)*SAMPLE*.033;
        double dy=.003*Math.sin(t*18.3);
        double x=.002*Math.sin(t*11.8);
        if(n>=0){
            if(scenario==Case.SMALL&&n<28){dy+=.025;x-=.008;}
            if(scenario==Case.MEDIUM&&n<28){dy+=.05;x-=.017;}
            if(scenario==Case.NOISY){dy+=.011*Math.cos(t*25.8);x+=.013*Math.sin(t*35.2);}
            if(scenario==Case.SOFT&&n<28){dy+=.10*(1-Math.cos(2*Math.PI*n/28))*.5;x-=.020;}
            if(scenario==Case.OFFSET&&n<28){dy+=.102;x-=.034;}
            if(scenario==Case.CONFIDENT&&n<28){dy+=.065;x-=.028;}
            if(scenario==Case.DROP&&n<8)return at((from-1)*STEP*.001);
            if(scenario==Case.BRIEF&&n<4){dy+=.12;x+=.07;}
        }
        return new Pose(p.point.plus(new Vec2(x,0)),p.height+dy);
    }
    private static double confidence(int i,Case scenario){
        int n=i-(i>=132+phase?132+phase:60+phase);
        if(n>=0){
            boolean low=scenario==Case.OFFSET||scenario==Case.SMALL||scenario==Case.MEDIUM||scenario==Case.SOFT;
            if(low&&n<8||scenario==Case.BRIEF&&n<4)return .25;
            if(scenario==Case.DROP&&n<8)return 0;
        }
        return .92;
    }
    private static void sensors(HorizontalMotion xz,VerticalMotion y,int ms,Random rand){
        var a=at(ms*.001-.008);
        var b=at(ms*.001);
        var c=at(ms*.001+.008);
        double k=1/(.008*.008);
        Vec2 accel=c.point.plus(a.point).minus(b.point.times(2)).times(k);
        long stamp=START+ms*MS;
        xz.sample(stamp,accel.x()+.07*rand.nextGaussian()+.027,accel.z()+.06*rand.nextGaussian()-.031);
        y.sample(stamp,9.80665+(c.height-2*b.height+a.height)*k+.046*rand.nextGaussian()+.015);
    }
    private static void run(Solver service,Case scenario,int lag)throws Exception{
        var w=new PoseWindow();
        var ctrl=new PoseAdjustment();
        var xz=new HorizontalMotion();
        var y=new VerticalMotion();
        var random=new Random(429);
        int imu=-30,count=0;
        double local2=0,shown2=0,tail=0,maxLocal=0,maxAssist=0;
        PoseWindow.Reply pending=null;
        long arrival=-1;
        ctrl.reset(w.epoch());
        for(int i=0;i<200;i++){
            int ms=i*STEP;
            long time=START+ms*MS;
            while(imu<=ms+33){sensors(xz,y,imu,random);imu+=11;}
            int j=i-ANALYSIS/STEP;
            if(j>=0&&j%SAMPLE==0){
                Pose seen=optical(j,scenario);
                var q=w.observe(START+j*STEP*MS,new LivePoseFusion.Pose(seen.point,seen.height),
                    confidence(j,scenario),xz,y,"1".equals(System.getenv("ARPET_BASELINE"))?Double.NaN:.09);
                if(q!=null&&pending==null){
                    pending=service.solve(q,lag);
                    arrival=time+lag*MS;
                }
            }
            if(pending!=null&&time>=arrival){
                ctrl.accept(pending,time,time+87*MS);
                pending=null;
            }
            var p=optical(i,scenario);
            var local=new LivePoseFusion.Pose(p.point,p.height);
            var shown=ctrl.render(local,time,xz,y);
            if(i<52)continue;
            var truth=at(ms*.001);
            double a=truth.error(local),b=truth.error(shown);
            local2+=a*a;shown2+=b*b;count++;
            maxLocal=Math.max(maxLocal,a);maxAssist=Math.max(maxAssist,b);
            if(a<=.005)tail=Math.max(tail,b);
        }
        System.out.printf(Locale.US,"%s %dms, RMS %.2f -> %.2f cm, peak %.2f -> %.2f, after %.2f, used %d%n",
            scenario,lag,100*Math.sqrt(local2/count),100*Math.sqrt(shown2/count),maxLocal*100,maxAssist*100,tail*100,ctrl.used());
        if(!Double.isFinite(shown2)||tail>.009||shown2>local2*1.01||maxAssist>maxLocal+.001)
            throw new AssertionError("Correction obsolète ou régression "+scenario+" "+lag);
        if(lag==600&&(ctrl.used()!=0||local2!=shown2))
            throw new AssertionError("Réponse trop ancienne");
        if(phase==0&&scenario==Case.OFFSET&&lag<=120&&shown2>local2*.58)
            throw new AssertionError("Décalage durable non corrigé");
        if(phase==0&&scenario==Case.CONFIDENT&&lag<=120&&!"1".equals(System.getenv("ARPET_BASELINE"))&&shown2>local2*.70)
            throw new AssertionError("Rupture cohérente à forte confiance");
        if(phase==0&&scenario==Case.DROP&&lag==32&&maxAssist>maxLocal*.91)
            throw new AssertionError("Mouvement interrompu");
    }
    public static void main(String[] args)throws Exception{
        try(var solver=new Solver()){
            boolean sweep=args.length>0&&"--sweep".equals(args[0]);
            int[] lags=sweep?new int[]{32,83,120,172,240,366,600}:new int[]{32,120,240,600};
            for(phase=0;phase<(sweep?8:1);phase++)
                for(var c:Case.values())for(int lag:lags)run(solver,c,lag);
        }
    }
}
