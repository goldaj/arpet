package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** No Android SDK. Cover history, clocks, losses, rest, reset and the
 * asynchronous image path independently from the projected scenes. */
public final class PaperAnchorTest {
    private static final long MS=1_000_000L,T=4000*MS;
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }
    private static LivePoseFusion.Pose p(double x,double height){
        return new LivePoseFusion.Pose(new Vec2(x,0),height);
    }
    private static PaperWorker.Result seen(long t,double rx,double h,double angle,double cx){
        var hit=new PaperSurface.Detection(t,new Vec2(rx,-.7),h,angle,cx,.5,.002,.22,80,40);
        return new PaperWorker.Result(t,hit,2*MS,30*MS,false);
    }
    private static void history(){
        var paper=new PaperAnchor(null,null);
        var local=p(.10,1.20);
        check(paper.display(local)==local&&!paper.enabled(),"opt-in");
        paper.active(true);
        var centered=seen(T,.1,1.5,.4,.5);
        check(!paper.observe(centered,T-1,false),"observation future");
        check(!paper.observe(centered,T,false)&&"unpaired".equals(paper.decision),"pose absente");
        paper.remember(T+33*MS,local,true,false);
        check(!paper.observe(seen(T+33*MS,.1,1.5,.4,.92),T+34*MS,false)
            &&"centre".equals(paper.decision),"démarrage à côté du cadre");
        for(int i=1;i<=3;i++){
            // GL missed the intermediate exposure in each pair.
            var time=T+100*i*MS;
            paper.remember(time-20*MS,p(.08,1.20),true,false);
            paper.remember(time+20*MS,p(.12,1.20),true,false);
            var view=seen(time,.1,1.5,i==2?.4+Math.PI:.4,.5);
            check(paper.observe(view,time+20*MS,false)==(i==3),"accords "+i);
            check(!paper.observe(view,time+20*MS,false),"mesure déjà utilisée");
        }
        check(paper.locked()&&paper.target().distance(new Vec2(.22,-.84))<1e-8,"interpolation au milieu");
        var target=paper.target();
        paper.update();
        var cam=paper.display(p(.12,1.2));
        check(Math.abs(cam.height()-1.50)<1e-8&&cam.horizontal().distance(new Vec2(.095,.21))<1e-8,"échelle et mouvement depuis la capture");
        var placed=paper.display(local);
        for(int i=0;i<5;i++){
            long time=T+(400+i*60)*MS;
            paper.remember(time,local,false,true);
            check(!paper.observe(seen(time,.22,1.5,.4,.5),time,true)&&"moved".equals(paper.decision),"feuille déplacée");
            paper.update();
            check(paper.display(local).equals(placed)&&target.equals(paper.target()),"appui au repos");
        }
        paper.remember(T+800*MS,local,false,false);
        check(!paper.observe(seen(T+800*MS,.1,1.5,1.4,.5),T+810*MS,false)
            &&"angle".equals(paper.decision),"autre rectangle");
        check(!paper.observe(seen(T+900*MS,.1,1.5,.4,.5),T+1140*MS,false)
            &&"late".equals(paper.decision),"résultat périmé");
        check(!paper.recent(T+1200*MS)&&paper.display(local).equals(placed),"perte sans remise à zéro");
        paper.interrupt();
        check(target.equals(paper.target())&&!paper.recent(T+1250*MS),"reprise du flux");
        for(int i=1;i<=3;i++){
            long time=T+(1200+66*i)*MS;
            paper.remember(time,local,true,false);
            check(!paper.observe(seen(time,.1,1.5,.4,.5),time,false),"reprise sans replacement");
            check(paper.recent(time)==(i==3),"nouveaux accords");
        }
        check("recovered".equals(paper.decision)&&paper.target().equals(target),"même cible");
        for(int i=1;i<=3;i++){
            long time=T+(2000+66*i)*MS;
            paper.remember(time,local,false,true);
            check(!paper.observe(seen(time,.1,1.5,.4,.5),time,true),"retour sur support");
            check(paper.recent(time)==(i==3)&&paper.display(local).equals(placed),"confirmation au repos");
        }
        paper.active(false);
        check(!paper.enabled()&&paper.target()==null&&paper.display(local)==local,"fin explicite");
    }
    private static void worker()throws Exception{
        var w=new DirectWorker();
        var f=PaperScene.sheet(5,RoomReplay.at(.16,1),0,0,0);
        w.paper(true);w.start();
        try{
            w.offer(f);
            w.clear();
            check(w.paper.poll(Long.MAX_VALUE)==null,"résultat précédent");
            var next=PaperScene.sheet(11,RoomReplay.at(.36,1),0,0,0);
            w.offer(next);
            long until=System.nanoTime()+3_000*MS;
            PaperWorker.Result result;
            while((result=w.paper.poll(next.time()))==null&&System.nanoTime()<until)Thread.sleep(2);
            check(result!=null&&result.time()==next.time()&&!result.failed()&&result.found()!=null,"détection indépendante");
            w.paper(false);
            check(w.paper.poll(Long.MAX_VALUE)==null,"file vide");
            w.paper(true);w.stop();
            check(!w.offer(f)&&w.paper.poll(Long.MAX_VALUE)==null,"arrêt définitif");
        }finally{w.stop();}
    }
    private static void motion(){
        var x=new HorizontalMotion();
        var y=new VerticalMotion();
        var model=new PaperTrajectory(x,y);
        for(int i=0;i<80;i++){
            // 30 cm/s at known constant height, weak bias on two axes.
            x.sample(T+i*20*MS,.025,0);
            y.sample(T+i*20*MS,9.80665+.05);
        }
        for(int i=0;i<=10;i++)model.observe(seen(T+i*80*MS,-.3*i*.08/1.5,1.5,.4,.5).found());
        var ahead=model.project(T+1050*MS);
        check(ahead!=null&&ahead.horizontal().distance(new Vec2(.315,1.05))<.005&&Math.abs(ahead.height()-1.5)<.005,
            "projection avec biais");
        check(model.project(T+1900*MS)==null,"prédiction bornée");
        y.clearSamples();
        check(model.project(T+1200*MS)==null,"couverture des trois axes requise");
        model.clear();
        check(model.project(T+800*MS)==null,"aucune inertie après arrêt");
    }
    public static void main(String[] args)throws Exception{
        history();motion();worker();
        var slow=PaperReplay.trial(8,2,1.18,2,true);
        var orbit=PaperReplay.trial(1,13,1.56,1,true);
        for(var r:new PaperReplay.Run[]{slow,orbit}){
            check(r.placed()==1&&r.lost()>=10&&r.recent()>460,"reprise sur la même position");
            check(r.p95()<11&&r.seen()<8&&r.size()<.06&&r.height()<.075,"projection du point de contact et du diamètre");
        }
        check(orbit.worst()<105&&slow.worst()<35,"limite pendant la perte");
        System.out.println("PaperAnchorTest passed");
    }
}
