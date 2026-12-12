package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import static fr.arpet.app.lite.RoomReplay.*;

public final class ParallaxProfileTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private static void pairs(boolean table){
        var box=new RoomOcclusion(table?6:0,true,true);
        var primary=new DirectFloor();
        var secondary=new DirectFloor();
        primary.allowLayers=false;
        var ratios=new ArrayList<Double>();
        int refined=0;
        for(int i=270;i<420;i++){
            var frame=image(i,at(i*.033,5,true),0,2,box);
            var d=secondary.track(frame);
            var raw=primary.track(frame);
            check(primary.profileNs()==0,"Travail supplémentaire pendant une suspension");
            if(raw==null||d==null){check(d==raw,"Résultat primaire masqué");continue;}
            // The profile is not allowed to alter the raw optical chain.
            check(raw.layer()==null&&d.motion().equals(raw.motion())&&d.ratio()==raw.ratio()
                &&d.samples()==raw.samples()&&d.bins()==raw.bins()&&d.correlation()==raw.correlation()
                &&d.error()==raw.error()&&d.spread()==raw.spread(),"Alignement primaire modifié");
            var p=d.layer();
            if(p==null||p.support()==0)continue;
            check(p.cells()!=0&&p.factor()>.1&&p.factor()<.86,"Profil invalide");
            ratios.add(p.factor());
            if(p.motion()!=null){
                check(Double.isFinite(p.rise()+p.motion().length())&&Long.bitCount(p.cells())>=6,"Plan dégénéré");
                refined++;
            }
        }
        if(table){
            Collections.sort(ratios);
            check(ratios.size()>60&&refined>30,"Peu de vues à deux vitesses "+ratios.size()+" / "+refined);
            double factor=ratios.get(ratios.size()/2);
            check(Math.abs(factor-(H-.63)/H)<.06,"Échelle du second plan "+factor);
        }else check(ratios.size()<=2,"Détections sur le sol seul "+ratios.size());
        secondary.reset();
        var f=image(426,at(.033*426,5,true),0,2,box);
        check(secondary.track(f)==null&&secondary.profileNs()==0,"Ancienne paire après remise à zéro");
    }

    private static void cadence(){
        var budget=new DirectWorker.Budget();
        for(int i=0;i<24;i++){
            boolean defer=budget.defer(stamp(i));
            check(defer==(i%2==1),"Suivi irrégulier à charge moyenne");
            budget.finish(stamp(i),17_000_000,0,defer);
        }
        budget.finish(stamp(24),28_000_000,0,false);
        for(int i=25;i<=30;i++){
            check(budget.defer(stamp(i)),"Travail supplémentaire pendant une surcharge");
            budget.finish(stamp(i),31_000_000,1,true);
        }
        check(!budget.defer(stamp(31)),"Fonctions optionnelles suspendues définitivement");
        budget.finish(stamp(31),10_000_000,2,false);
        check(budget.defer(stamp(36)),"Images perdues ignorées");
        budget.reset();
        check(!budget.defer(stamp(36)),"Charge reportée entre deux sessions");
        budget.finish(stamp(37),16_000_000,0,false);
        check(!budget.defer(stamp(52)),"Charge ancienne");
    }
    private static void diagonal(){
        for(int scenario=0;scenario<5;scenario++){
            var track=new RapidTrack();
            track.anchor(stamp(0),new LivePoseFusion.Pose(ZERO,H));
            double height=H;
            for(int i=1;i<=16;i++){
                double up=scenario==1?-.004:-.022;
                var d=new DirectFloor.Delta(stamp(i-1),stamp(i),new Vec2(.02,0),1,
                    230,10,.971,.2,.04);
                var step=new ForegroundMotion.Step(d.from(),d.time(),new Vec2(-.008/height,-.022/height),
                    1+up/height,scenario==2||scenario==3&&i>=2&&i<=5?"inertia":"plane",
                    1,.4,.1,.95,9,null,false,9.81);
                track.add(stamp(i),d,step);
                height+=up;
            }
            int i=scenario==4?16:5;
            var chain=track.estimate(stamp(i),false);
            var shift=track.rescale(stamp(i),chain,.05);
            if(scenario==0)check(shift!=null&&shift.distance(new Vec2(.008*.05/.022,.05))<1e-8,
                "La correction verticale casse la direction du mouvement");
            else check(shift==null,"Translation supposée sans mesure correspondante "+scenario);
            check(track.rescale(stamp(i+1),chain,.05)==null&&track.rescale(stamp(i),chain,.1)==null&&
                track.rescale(stamp(i),chain,-.05)==null,
                "Mesure désynchronisée ou disproportionnée");
            track.reset();
            check(track.rescale(stamp(i),chain,.05)==null,"Trajectoire d'un ancien flux");
        }
    }

    private static void histories(){
        var track=new RapidTrack();
        var origin=new AnchoredPose.Pose(ZERO,H);
        var frame=image(0,at(0,0),0,0);
        var key=new LocalWindow.Key(new LocalGroundAnchor.Reference(frame,Collections.emptyList(),false),origin);
        var table=new AnchoredPose.Pose(new Vec2(H*.018*5,0),H);
        var floor=new AnchoredPose.Pose(new Vec2(H*.011*5,0),H);
        for(int trial=0;trial<5;trial++){
            track.reset();
            for(int i=1;i<=6;i++){
                if(i==3&&trial==1)continue;
                boolean plane=trial!=2&&(trial!=4||i>5);
                var p=new ParallaxProfile.Layer(.61,10,9,0x33ff00,null,0);
                var d=new DirectFloor.Delta(stamp(i-(trial==3?2:1)),stamp(i),new Vec2(.018,0),1,
                    230,10,.971,.2,.04,p);
                var step=new ForegroundMotion.Step(stamp(i-1),stamp(i),new Vec2(.011,0),1,
                    plane?"plane":"inertia",1,.4,.1,.95,9,null,false,9.81);
                track.add(stamp(i),d,step);
            }
            check(track.raisedFit(stamp(5),key,table)==(trial==0),"Chronologie du rejet "+trial);
            check(!track.raisedFit(stamp(5),key,floor),"Mouvement du sol écarté");
            check(!track.raisedFit(stamp(7),key,table),"Extrapolation utilisée pour rejeter");
            check(!track.raisedFit(stamp(1),key,table),"Rejet sur une seule image");
            check(!track.raisedFit(stamp(5),key,new AnchoredPose.Pose(new Vec2(0,-.15),H)),
                "Direction opposée écartée sur la seule amplitude");
        }
        track.reset();
        check(!track.raisedFit(stamp(5),key,table),"Décision périmée");
    }

    public static void main(String[] args)throws Exception{
        pairs(true);pairs(false);histories();cadence();diagonal();
        var low=RoomOcclusion.measure(24,true,true,true,false);
        check(low.p95()<45&&low.scale()<.10,"Flexion derrière un meuble bas "+low);
        var pivot=RoomOcclusion.measure(124,true,true,true,false);
        check(pivot.p95()<34&&pivot.scale()<.115,"Trajet amplifié pendant le pivot "+pivot);
        var turn=RoomOcclusion.measure(526,true,true,true,false);
        check(turn.rms()<.11&&turn.p95()<115&&turn.scale()<.10,"Tour contre le meuble "+turn);
        var reverse=RoomOcclusion.measure(426,true,true,true,false);
        check(reverse.rms()<.10&&reverse.p95()<100&&reverse.scale()<.10,"Tour inverse "+reverse);
        var combined=RoomOcclusion.measure(322,true,true,true,false);
        check(combined.height()<.13&&combined.p95()<52,"Erreur verticale en revenant du meuble "+combined);
    }
}
