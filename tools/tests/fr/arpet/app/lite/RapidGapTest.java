package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Optical endpoints, then a short camera outage with an independent IMU.
 * No accelerometer-only position can escape through the registration API. */
public final class RapidGapTest {
    private static final long MS=1_000_000L,T=3_000*MS;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final class Run {
        final RapidTrack chain=new RapidTrack();
        final HorizontalMotion x=new HorizontalMotion();
        final VerticalMotion y=new VerticalMotion();
        Run(double speed,double vy,boolean bad){
            chain.anchor(T-160*MS,new LivePoseFusion.Pose(ZERO,1.3-.16*vy));
            for(int i=-3;i<=0;i++){
                double h=1.3+vy*(i-1)*.040;
                double travel=speed*.040;
                if(bad&&i==0)travel*=-1;
                chain.add(T+i*40*MS,new DirectFloor.Delta(T+(i-1)*40*MS,T+i*40*MS,
                    new Vec2(travel/h,0),1+vy*.04/h,370,12,.98,.18,.06));
            }
            chain.add(T+40*MS,null);
        }
        void sample(double brakeX,double brakeY,boolean gap){
            for(int k=-185;k<=200;k+=5){
                if(gap&&k>15&&k<100)continue;
                double b=k>0&&k<=120?1:0;
                x.sample(T+k*MS,b*brakeX,0);
                y.sample(T+k*MS,9.80665+b*brakeY);
            }
        }
        RapidTrack.Estimate at(int dt){return chain.display(T+dt*MS,x,y);}
    }
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static void stops(){
        var run=new Run(.48,-.30,false);
        check(run.at(120)==null,"Absence de capteurs");
        run.sample(-4,2.5,false);
        var a=run.at(120);
        check(a!=null&&a.end()==T&&a.gap()!=null&&a.gap().samples()==3,"Freinage suivi");
        double idealX=.48*.060,idealY=-.30*.060;
        double dx=a.gap().displacement().distance(new Vec2(idealX,0));
        check(dx<.003&&Math.abs(a.gap().rise()-idealY)<.003,"Freinage trop faible");
        var b=run.at(160);
        check(b!=null&&b.pose().horizontal().distance(a.pose().horizontal())<.002&&
            Math.abs(b.pose().height()-a.pose().height())<.002,"Mouvement après freinage");
        check(run.at(180)==null&&run.at(400)==null,"Prolongement sans observation");
        check(run.chain.estimate(T+120*MS,false)==null&&run.chain.estimate(T+120*MS,true)==null,
            "Une estimation inertielle est devenue une mesure");
        check(RapidTrack.compare(a,new AnchoredPose.Pose(ZERO,1.3),T,false)==null,
            "Veto de l’estimation inertielle");
        check(a.equals(run.at(120)),"Prédiction cumulée plusieurs fois");
        run.chain.anchor(T+40*MS,new LivePoseFusion.Pose(ZERO,1.28));
        check(run.at(120)==null,"Double application sur le nouveau recalage");
    }
    private static void guards(){
        for(int i=0;i<5;i++){
            var invalid=new Run(i==0?.02:.44,0,i==1);
            invalid.sample(i==2?7.4:0,i==3?-8:0,i==4);
            check(invalid.at(120)==null,"Repos, désaccord, choc ou trou "+i);
        }
        var fast=new Run(1.74,0,false);
        fast.sample(0,0,false);
        var estimate=fast.at(160);
        check(estimate!=null&&estimate.gap().displacement().length()<=.18001,"Avance excessive");
        fast.chain.reset();
        check(fast.at(120)==null,"Ancienne session");
    }
    private static void room(int route)throws Exception{
        var hold=RoomReplay.run(true,true,route,3,false,1,false,null,true,true,false);
        var imu=RoomReplay.run(true,true,route,3,false,1,false,null,true,true,true);
        check(imu.peak()<.65*hold.peak()&&imu.scale()<.50*hold.scale()&&imu.rms()<=hold.rms()&&
              imu.peakPx()<=hold.peakPx()+1,"Flexion pendant la perte de trois images, trajet "+route);
    }
    public static void main(String[] args)throws Exception{
        stops();
        guards();
        room(0);
        room(1);
    }
}
