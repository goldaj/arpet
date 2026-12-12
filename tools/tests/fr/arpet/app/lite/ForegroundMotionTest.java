package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

public final class ForegroundMotionTest {
    private static final long MS=1_000_000L,START=2000*MS,DT=33*MS;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final double SECONDS=.033,H=1.50;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static DirectFloor.Delta delta(int i,Vec2 d,double scale){
        return new DirectFloor.Delta(START+(i-1)*DT,START+i*DT,d,scale,200,12,.98,.12,.02);
    }
    private static void scale(){
        var scale=new RangeFit();
        var still=new RangeFit();
        var reverse=new RangeFit();
        RangeFit.Fit solved=null;
        double y=.71,vy=.044,v=.17;
        for(int i=1;i<=27;i++){
            // Non-uniform optical scale. Neither the speed at the
            // beginning nor the true clearance goes into the solver.
            double dt=SECONDS;
            double ax=.82*Math.cos(i*.061),ay=.26*Math.sin(i*.17);
            double dx=v*dt+.5*ax*dt*dt,dy=vy*dt+.5*ay*dt*dt;
            var flow=delta(i,new Vec2(dx/y,0),1+dy/y);
            var dv=new Vec2(ax*dt,0);
            var integral=dv.times(.5*dt);
            solved=scale.add(flow,dv,ay*dt,integral,.5*ay*dt*dt);
            check(reverse.add(flow,dv.times(-1),-ay*dt,integral.times(-1),-.5*ay*dt*dt)==null,
                "Opposition de mouvement");
            check(still.add(delta(i,new Vec2(.01,0),1),ZERO,0,ZERO,0)==null,
                "Échelle inobservable à vitesse constante");
            y+=dy;v+=ax*dt;vy+=ay*dt;
        }
        check(solved!=null&&Math.abs(solved.depth()-y)<1e-6&&Math.abs(solved.velocity().x()-v)<1e-6
            &&Math.abs(solved.rise()-vy)<1e-6&&solved.span()>420*MS,"Échelle et vitesse de fin");
        check(scale.add(null,ZERO,0,ZERO,0)==null&&scale.add(delta(40,ZERO,1),ZERO,0,ZERO,0)==null,
            "Échelle conservée après rupture");
    }
    private static void layers(){
        var motion=new HorizontalMotion();
        var up=new VerticalMotion();
        var rapid=new RapidTrack();
        rapid.anchor(START,new LivePoseFusion.Pose(ZERO,H));
        long next=START-20*MS;
        ForegroundMotion.Step step=null;
        // Steady sideways motion. A box halfway to the floor takes over
        // the dominant flow at exposure 11 and covers it for 1.65 s.
        for(int i=1;i<=67;i++){
            long time=START+i*DT;
            for(;next<=time+15*MS;next+=10*MS){
                motion.sample(next,0,0);up.sample(next,9.80665);
            }
            boolean box=i>=11&&i<61;
            var obs=delta(i,new Vec2(.42*SECONDS/(box?.75:H),0),1);
            step=rapid.foreground.filter(obs,time,motion,up,H,0);
            if(!box)check(step==null,"Sol corrigé sans cause "+i);
            if(i>=13&&i<61){
                check(step!=null&&step.source().equals("plane")&&Math.abs(step.clearance()-.75)<1e-6,
                    "Plan supérieur non résolu "+i);
            }
            rapid.add(time,obs,step);
        }
        long end=START+67*DT;
        var fused=rapid.estimate(end,false);
        check(fused!=null&&fused.filtered()==50&&Math.abs(fused.pose().horizontal().x()-.42*67*SECONDS)<1e-6,
            "Translation doublée en passant au-dessus de la boîte");
        check(RapidTrack.compare(fused,new AnchoredPose.Pose(ZERO,H),end,false)==null,"Faux veto");
        check(motion.integrate(end-DT,end)==null&&up.integral(end-DT,end)==null,"Autres intégrales modifiées");
        // No acceleration beyond the last timestamp.
        check(rapid.foreground.filter(delta(68,new Vec2(.08,0),1),end+DT,motion,up,H,0)==null,
            "Inertie inventée à travers une coupure");
        rapid.reset();
        check(rapid.estimate(end,true)==null,"Historique réutilisé après interruption");
    }
    private static void limited(){
        var motion=new HorizontalMotion();
        var up=new VerticalMotion();
        var fg=new ForegroundMotion();
        long next=START-20*MS;
        var speed=new Vec2(.2*SECONDS/H,0);
        int count=0;
        for(int i=1;i<=195;i++){
            long time=START+i*DT;
            for(;next<=time+15*MS;next+=10*MS){
                motion.sample(next,0,0);up.sample(next,9.80665);
            }
            var interval=i==10?null:delta(i,i>=22?speed.times(2):speed,1);
            var step=fg.filter(interval,time,motion,up,H,0);
            if(i<=21)check(step==null,"Relais injustifié");
            if(step!=null)count++;
            if(i>=165)check(step==null,"Référence prolongée indéfiniment");
        }
        check(count>8,"Filtre inactif");
        fg.reset();
    }
    private static void interruption(boolean plane){
        var motion=new HorizontalMotion();
        var up=new VerticalMotion();
        var fg=new ForegroundMotion();
        long next=START-20*MS;
        var speed=new Vec2(.42*SECONDS/H,0);
        // A featureless screen is a gap even with a perfect IMU.
        // An established layer can bridge a longer gap than one anomaly.
        int last=plane?16:11;
        for(int i=1;i<=45;i++){
            long time=START+i*DT;
            for(;next<=time+15*MS;next+=10*MS){
                motion.sample(next,0,0);up.sample(next,9.80665);
            }
            var interval=i>last?null:delta(i,i>=11?speed.times(2):speed,1);
            var step=fg.filter(interval,time,motion,up,H,0);
            if(i<=last)continue;
            boolean within=(i-last)*DT<=(plane?740:475)*MS;
            check((step!=null)==within,"Limite du relais "+plane+" "+i);
        }
    }
    private static void independent(){
        var track=new RapidTrack();
        track.anchor(START,new LivePoseFusion.Pose(ZERO,H));
        for(int i=1;i<=6;i++){
            var d=delta(i,new Vec2(.012,0),1);
            var blend=new ForegroundMotion.Step(d.from(),d.time(),new Vec2(.011,0),1,"blend",0,.08,.105,
                Double.NaN,0,null,false,9.81);
            track.add(d.time(),d,blend);
        }
        long end=START+6*DT;
        var fused=track.estimate(end,false);
        var raw=track.opticalCheck(end,fused);
        check(fused!=null&&fused.filtered()==6&&Math.abs(fused.pose().horizontal().x()-6*.011*H)<1e-8,
            "Estimation affichée");
        check(raw!=null&&raw.filtered()==0&&Math.abs(raw.pose().horizontal().x()-6*.012*H)<1e-8,
            "Vérification optique indépendante");
        var wrong=new AnchoredPose.Pose(new Vec2(.108,.44),H);
        check(RapidTrack.compare(fused,wrong,end,false)==null&&RapidTrack.compare(raw,wrong,end,false).conflict(),
            "Saut de motif masqué par le lissage");
        var d=delta(7,new Vec2(.024,0),1);
        var layer=new ForegroundMotion.Step(d.from(),d.time(),new Vec2(.012,0),1,"plane",DT,.38,.105,.75,5,null,false,9.81);
        track.add(d.time(),d,layer);
        var uncertain=track.estimate(d.time(),false);
        check(uncertain!=null&&track.opticalCheck(d.time(),uncertain)==null,"Confirmation issue d’un plan surélevé");
    }
    private static void direction(boolean agrees){
        var movement=new HorizontalMotion();
        var up=new VerticalMotion();
        var fg=new ForegroundMotion();
        long next=START-20*MS;
        var speed=new Vec2(.42*SECONDS/H,0);
        // A visible face keeps the direction but would report a false
        // change of height. A crossing motion gives no evidence at all.
        boolean limited=false;
        for(int i=1;i<=46;i++){
            long time=START+i*DT;
            for(;next<=time+15*MS;next+=10*MS){
                movement.sample(next,0,0);up.sample(next,9.80665);
            }
            var interval=delta(i,i>=11?speed.times(2):speed,1);
            if(i>16)interval=new DirectFloor.Delta(time-DT,time,
                agrees?speed.times(1.7):new Vec2(0,speed.length()*1.7),.968,250,10,.941,1.08,.015);
            var step=fg.filter(interval,time,movement,up,H,0);
            limited|=fg.driftLimited;
            if(i>16){
                check(fg.direction==agrees,"Sens du déplacement");
                if(agrees)check(step!=null&&step.source().equals("inertia")&&Math.abs(step.ratio()-1)<1e-8
                    &&Math.abs(step.motion().x()-speed.x())<1e-8,"Échelle empruntée à une paroi");
            }
        }
        check(limited!=agrees,"Mauvaise expiration après mouvement de travers");
    }
    private static void calibration(){
        var motion=new HorizontalMotion();
        var up=new VerticalMotion();
        var fg=new ForegroundMotion();
        long next=START-20*MS;
        var bias=new Vec2(.066,-.062);
        for(int i=1;i<=24;i++){
            long time=START+i*DT;
            for(;next<=time+15*MS;next+=10*MS){
                motion.sample(next,bias.x(),bias.z());up.sample(next,9.918);
            }
            fg.filter(delta(i,ZERO,1),time,motion,up,H,0);
            if(i<8)check(fg.horizontalBias().length()==0,"Calibration prématurée");
        }
        check(fg.horizontalBias().distance(bias)<1e-7&&fg.calibratedSeconds()>.65,"Calibration horizontale");
        fg.reset();
        check(fg.horizontalBias().length()==0&&fg.calibratedSeconds()==0,"Biais conservé entre sessions");
    }
    public static void main(String[] args)throws Exception{
        scale();layers();limited();interruption(false);interruption(true);independent();
        calibration();direction(true);direction(false);
        var result=RoomOcclusion.measure(101,true,true,true,false);
        check(result.rms()<.16&&result.p95()<180&&result.scale()<.20,"Meuble en tournant "+result);
        var behind=RoomOcclusion.measure(402,true,true,true,false);
        check(behind.rms()<.15&&behind.p95()<175&&behind.scale()<.16,"Premier plan dans le champ "+behind);
        var repeat=RoomOcclusion.measure(727,true,true,true,false);
        check(repeat.rms()<.16&&repeat.p95()<180&&repeat.scale()<.15,"Retour et motif répété "+repeat);
        var tall=RoomOcclusion.measure(415,true,true,true,false,true);
        check(tall.rms()<.16&&tall.p95()<180&&tall.scale()<.15,"Passage devant une paroi "+tall);
        var clean=RoomOcclusion.measure(514,true,true,true,false,true);
        check(clean.rms()<.04&&clean.p95()<18&&clean.scale()<.04,"Retour superflu "+clean);
        var slow=RoomOcclusion.measure(824,true,true,true,false);
        check(slow.rms()<.07&&slow.p95()<60&&slow.scale()<.09,"Flexion lente "+slow);
    }
}
