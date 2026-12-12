package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

public final class GroundContactTest {
    private static final long MS=1_000_000L;
    private static final Vec2 POINT=new Vec2(0,-RoomReplay.D);
    private static final LivePoseFusion.Pose ORIGIN=new LivePoseFusion.Pose(new Vec2(0,0),RoomReplay.H);

    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static GroundFlow.Frame frame(long time,int scene){
        var m=MotionFixture.orientation(0,.84,0);
        return MotionFixture.image(time,ORIGIN.horizontal(),ORIGIN.height(),m,m,scene);
    }
    private static void controls(){
        var track=new GroundContact();
        var buffers=new ContactPatch.Scratch();
        var base=new AnchoredPose.Pose(ORIGIN.horizontal(),ORIGIN.height());
        long start=1_000*MS;
        check(track.request(start,false)==null,"Aucune analyse de cible en Libre");
        track.place(POINT);
        var key=track.request(start,false).measure(frame(start,0),ORIGIN,buffers);
        track.place(POINT);
        track.observe(key,start,ORIGIN,base,true,false);
        check(track.referenceTime()<0,"Ancienne génération sur la même position");
        track.observe(track.request(start,false).measure(frame(start,0),ORIGIN,buffers),start,ORIGIN,base,true,true);
        check(track.referenceTime()==start,"Pas de référence");
        check(track.request(start+330*MS,true)==null,"Analyse superflue au repos");
        var bad=new LivePoseFusion.Pose(new Vec2(.054,0),ORIGIN.height());
        var displaced=new AnchoredPose.Pose(bad.horizontal(),bad.height());
        for(int i=1;i<=5;i++){
            long time=start+i*340*MS;
            var obs=track.request(time,false).measure(frame(time,0),bad,buffers);
            var fixed=track.observe(obs,time,bad,displaced,i!=3,i==2);
            if(i<=4)check(fixed==displaced,"Correction sans confirmation ou pendant le repos");
            else check(fixed.horizontal().length()<.026&&track.referenceTime()==start,"Mauvais sens de correction");
            check(track.observe(obs,time,bad,displaced,true,false)==displaced,"Image payée deux fois");
        }
        track.interrupt();
        check(track.referenceTime()==start,"Référence perdue à la reprise");
        for(int scene:new int[]{4,5,6,8}){
            for(int i=1;i<=3;i++){
                long time=start+(3*scene+i)*340*MS;
                var obs=track.request(time,false).measure(frame(time,scene),bad,buffers);
                check(track.observe(obs,time,bad,displaced,true,false)==displaced,"Mauvais décor "+scene);
            }
        }
        // Simulate 35 ms of work, independent of host timing. Skip one
        // request at the normal cadence and resume on the next one.
        long at=start+20_000*MS;
        long[] clock={0};
        var slow=track.request(at,false).measure(frame(at,0),bad,buffers,()->clock[0]+=35*MS);
        track.observe(slow,at,bad,displaced,true,false);
        check(track.request(at+165*MS,false)==null&&track.request(at+330*MS,false)!=null,
              "Fréquence du contrôle sur appareil lent");
        track.place(null);
        check(track.referenceTime()<0&&track.target()==null,"Ancre conservée en Libre");
    }
    // A view can be three captures old by the time the full solve places
    // it. The learned texture must reflect that solve, not the earlier prior.
    private static void firstExposure(){
        var track=new GroundContact();
        var buffers=new ContactPatch.Scratch();
        var base=new AnchoredPose.Pose(ORIGIN.horizontal(),ORIGIN.height());
        long start=1_000*MS;
        track.place(POINT);
        double scale=1.038;
        Vec2 stale=POINT.plus(ORIGIN.horizontal().minus(POINT).times(scale)).plus(new Vec2(.047,-.021));
        var prior=new LivePoseFusion.Pose(stale,ORIGIN.height()*scale);
        var key=track.request(start,false).measure(frame(start,0),prior,buffers);
        track.observe(key,start,prior,base,true,false);
        check(track.referenceTime()==start,"Première grille absente");
        for(int i=1;i<=5;i++){
            long time=start+i*340*MS;
            var obs=track.request(time,false).measure(frame(time,0),ORIGIN,buffers);
            var fixed=track.observe(obs,time,ORIGIN,base,true,false);
            if(i==2){
                double shift=fixed.horizontal().length(),rise=Math.abs(fixed.height()-base.height());
                System.out.printf(Locale.US,"First grid drift %.2f/%.2f cm%n",shift*100,rise*100);
                check(track.recent(time),"Confirmation attendue");
                check(shift<.008&&rise<.010,"Une erreur de la première image a contaminé la référence");
            }
        }
    }
    private static GroundFlow.Frame sweep(long t,double smear){
        var f=frame(t,0);
        LiteGeometry.viewFromBasis(f.view(),f.steps(),f.heightMetres(),f.view());
        return new GroundFlow.Frame(f.width(),f.height(),f.grey(),f.view(),f.crop(),f.heightMetres(),
            f.time(),f.steps(),smear);
    }
    private static void learning(){
        var track=new GroundContact();
        var buffers=new ContactPatch.Scratch();
        var base=new AnchoredPose.Pose(ORIGIN.horizontal(),ORIGIN.height());
        long start=1_000*MS;
        track.place(POINT);
        var key=track.request(start,false).measure(sweep(start,44),ORIGIN,buffers);
        track.observe(key,start,ORIGIN,base,true,false);
        check(track.referenceTime()<0&&track.decision.equals("blur"),"Appui appris en mouvement rapide");
        var bad=new LivePoseFusion.Pose(new Vec2(.106,0),ORIGIN.height());
        long t=start+130*MS;
        track.observe(track.request(t,false).measure(sweep(t,7),bad,buffers),t,bad,base,true,false);
        check(track.referenceTime()<0&&track.decision.equals("unstable"),"Appui appris trop loin");
        t+=340*MS;
        track.observe(track.request(t,false).measure(sweep(t,7),ORIGIN,buffers),t,ORIGIN,base,true,false);
        check(track.referenceTime()==t,"Reprise de l’apprentissage");
        var store=new AnchorTrack();
        var attempt=store.copy();
        check(attempt.observe(sweep(start,48))==null,"Première image trop rapide");
        store.adoptSearchProgress(attempt);
        check(store.observe(sweep(start+225*MS,34))==null,"Attente trop brève");
        var first=store.observe(sweep(start+320*MS,35));
        check(first!=null&&first.seed(),"Attente excessive de l’origine");
        var sharper=store.observe(sweep(start+450*MS,6));
        check(sharper!=null&&sharper.fit()!=null&&sharper.renew(),"Pas de deuxième vue plus nette");
        var mem=new LocalMemory();
        for(double blur:new double[]{41,8}){
            var ref=LocalGroundAnchor.reference(sweep(start,blur));
            var m=new LocalWindow.Match(new LocalWindow.Key(ref,base),sharper.fit(),true);
            mem.remember(m);
            check(mem.size()==(blur>30?0:1),"Mémoire longue et flou");
        }
    }
    private static void orbit(int scene){
        var buffers=new ContactPatch.Scratch();
        ContactPatch key=null;
        ArrayList<Double> errors=new ArrayList<>();
        double worstScale=0;
        for(int i=0;i<535;i+=5){
            double t=.033*i;
            var c=RoomReplay.at(t,1);
            var truth=MotionFixture.orientation(c.yaw(),c.tilt(),c.roll());
            var basis=MotionFixture.orientation(c.yaw()-.0011*t,c.tilt()+.0017*Math.cos(t*2.7),c.roll());
            var f=scene<10?RoomReplay.image(i,c,0,scene):
                MotionFixture.image(RoomReplay.stamp(i),c.pos(),c.height(),truth,basis,scene-10);
            // Change the camera scale AND its horizontal origin. The
            // reference gets no information about the synthetic mistake.
            double scale=1+.049*Math.sin(.84*t);
            var shift=new Vec2(.049*Math.sin(.73*t),.054*Math.sin(.57*t));
            var pos=POINT.plus(c.pos().minus(POINT).times(scale)).plus(shift);
            var estimate=new LivePoseFusion.Pose(pos,c.height()*scale);
            if(key==null){
                key=new ContactPatch(POINT,f,estimate,new float[ContactPatch.N*ContactPatch.N]);
                continue;
            }
            var fit=key.fit(new ContactPatch(POINT,f,estimate,buffers.current),buffers);
            if(fit==null||fit.support()<.76||fit.margin()<.08)continue;
            // Where the physical point lands when seen through estimated
            // camera axes and height. This includes intentional IMU drift.
            var off=POINT.minus(c.pos());
            double d=c.height()*truth[6]-off.x()*truth[2]-off.z()*truth[10];
            double u=(truth[0]*off.x()+truth[8]*off.z()-truth[4]*c.height())/d;
            double v=(truth[1]*off.x()+truth[9]*off.z()-truth[5]*c.height())/d;
            double q=basis[6]-basis[4]*u-basis[5]*v;
            var ray=new Vec2(basis[0]*u+basis[1]*v-basis[2],basis[8]*u+basis[9]*v-basis[10]);
            var expected=pos.minus(POINT).plus(ray.times(estimate.height()/q));
            errors.add(fit.shift().distance(expected));
            worstScale=Math.max(worstScale,Math.abs(fit.scale()-scale));
        }
        if(scene>=14){
            check(errors.isEmpty(),"Correspondance sur rayures, aplat ou bruit "+scene);
            return;
        }
        Collections.sort(errors);
        int n=errors.size();
        check(n>=70,"Zone de contact rarement reconnue "+scene+" "+n);
        double p95=errors.get(n*95/100);
        System.out.printf(Locale.US,"Patch %d · %d/106 · p95 %.1f mm · peak %.1f mm · worst scale %.2f%%%n",
            scene,n,p95*1000,errors.get(n-1)*1000,worstScale*100);
        check(p95<.025&&errors.get(n-1)<.050&&worstScale<.045,"Appui ambigu "+scene);
    }
    public static void main(String[] args)throws Exception{
        controls();firstExposure();learning();
        for(int scene:new int[]{0,2,8,11,14,15,16})orbit(scene);
        var sample=RoomReplay.run(true,true,3,2,false,1,false,null,true);
        check(sample.rms()<.037&&sample.p95()<23&&sample.peakPx()<58&&sample.scale()<.055&&
            sample.corrections()>=52,"Recalage au retour "+sample);
    }
}
