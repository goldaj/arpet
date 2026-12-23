package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import static fr.arpet.app.lite.RoomReplay.*;

public final class PairDirectionTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static final long DT=33_000_000L;
    private static void arbitraryDepth(){
        var box=new RoomOcclusion(5,true,true);
        var solver=new DirectFloor();
        var errors=new ArrayList<Double>();
        for(int i=214;i<=315;i++){
            var c=at(i*.033,4,true);
            var prior=at((i-1)*.033,4,true);
            var d=solver.track(image(i,c,0,0,box));
            if(d==null||d.bearing()==null||!d.bearing().usable())continue;
            var estimate=d.bearing();
            var step=c.pos().minus(prior.pos());
            double rise=c.height()-prior.height();
            double norm=Math.hypot(step.length(),rise);
            check(Math.abs(Math.hypot(estimate.axis().length(),estimate.up())-1)<.00001,"Norme de la direction");
            double error=Math.hypot(estimate.axis().distance(step.times(1/norm)),estimate.up()-rise/norm);
            errors.add(error);
            check(estimate.segments().length==estimate.count()*4,"Nombre de segments");
            for(float q:estimate.segments())check(Float.isFinite(q),"Projection non finie");
        }
        Collections.sort(errors);
        check(errors.size()>40&&errors.get(errors.size()/2)<.055,"Paroi verticale "+errors.size());
        solver.reset();
        check(solver.close()==null&&solver.directionNs()==0,"Mémoire de direction entre deux flux");
    }

    private static void window(boolean curve){
        var history=new BearingWindow();
        double dt=DT*1e-9;
        var start=new Vec2(.91,-.44);
        var accel=curve?new Vec2(-.37,1.19):ZERO;
        double lift=curve?.46:0;
        var seed=new Vec2(.04,-.04);
        for(int i=1;i<=28;i++){
            double t=dt*(i-.5);
            var v=start.plus(accel.times(t));
            double dy=.13+lift*t,norm=Math.hypot(v.length(),dy);
            var axis=new PairDirection.Estimate(v.times(1/norm),dy/norm,50,.08,.008,new float[0]);
            history.add(stamp(i-1),stamp(i),axis,accel.times(dt),lift*dt,
                accel.times(dt*dt*.5),lift*dt*dt*.5);
            var truth=start.plus(accel.times(i*dt));
            double rise=.13+lift*i*dt;
            var fit=history.fit(truth.plus(seed),rise-.025);
            if(!curve||i<=8)check(fit==null,"Mesure sans virage suffisant");
            else if(i==28)check(fit!=null&&fit.velocity().distance(truth)<1e-7&&Math.abs(fit.rise()-rise)<1e-7,
                "Estimation avec virage "+fit);
        }
        history.add(stamp(28),stamp(29),null,ZERO,0,ZERO,0);
        check(history.fit(start,.13)==null,"Recyclage de la dernière mesure");
        history.reset();
        check(history.fit(start,.13)==null,"Fenêtre entre deux flux");
    }

    private static void close(int mode){
        var fg=new ForegroundMotion();
        var motion=new HorizontalMotion();
        var vertical=new VerticalMotion();
        var travel=new Vec2(.45*.033/H,0);
        boolean aligned=false,stopped=false;
        long next=stamp(0)-15_000_000L;
        for(int i=0;i<32;i++){
            long time=stamp(i);
            for(;next<=time+18_000_000L;next+=10_000_000L){
                motion.sample(next,0,0);vertical.sample(next,9.80665);
            }
            var d=i<=11?new DirectFloor.Delta(time-DT,time,i==11?travel.times(3):travel,
                1,230,11,.96,.26,.02):null;
            var close=i<=11?null:new DirectFloor.Close(time-(mode==2?2:1)*DT,time,
                mode==1?new Vec2(0,.15):new Vec2(.15,0),0,200,.96,.004);
            var step=fg.filter(d,time,motion,vertical,H,0,close);
            if(i<=11)continue;
            stopped|=fg.driftLimited;
            aligned|=fg.closeAligned;
            if(step!=null)check(step.source().equals("inertia")&&step.motion().distance(travel)<1e-8
                &&step.ratio()==1,"Translation empruntée à une surface trop proche");
        }
        check(aligned==(mode==0)&&stopped==(mode!=0),"Direction et dates "+mode);
    }

    private static void age(){
        for(int mode=0;mode<3;mode++){
            var track=new RapidTrack();
            track.anchor(stamp(0),new LivePoseFusion.Pose(ZERO,H));
            for(int i=1;i<=165;i++){
                var d=new DirectFloor.Delta(stamp(i-1),stamp(i),new Vec2(.012,0),1,
                    230,10,.971,.2,.04,new ParallaxProfile.Layer(.61,10,9,0x33ff00,null,0));
                var step=new ForegroundMotion.Step(d.from(),d.time(),new Vec2(.0073,0),1,
                    mode==2&&i<=120?"inertia":"plane",DT,.4,.1,.95,9,null,false,9.81);
                if(mode!=1)track.foreground.layerAt=d.time();
                track.add(stamp(i),d,step);
            }
            check((track.estimate(stamp(120),false)!=null)==(mode==0),"Appui récent ou daté du futur "+mode);
            check(track.estimate(stamp(163),false)==null,"Prolongement sans limite");
        }
    }

    public static void main(String[] args)throws Exception{
        arbitraryDepth();window(false);window(true);age();
        for(int i=0;i<3;i++)close(i);
        var tall=RoomOcclusion.measure(405,true,true,true,false);
        check(tall.p95()<105&&tall.scale()<.08,"Paroi pendant le tour "+tall);
    }
}
