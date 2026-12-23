package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** The camera may go down by more than a metre. Only the consistency of
 * adjacent velocities and independent contradictions are tested here. */
public final class RapidHeightCheckTest {
    private static final long START=1_000_000_000L,DT=40_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
    private static double ratio(double speed){return 1+speed*.04/1.6;}
    private static DirectFloor.Delta delta(int i,double speed){
        return new DirectFloor.Delta(START+(i-1)*DT,START+i*DT,ZERO,ratio(speed),240,12,.98,.15,.01);
    }
    private static VerticalMotion gravity(){
        var v=new VerticalMotion();
        for(int i=-2;i<=98;i++)v.sample(START+i*10_000_000L,9.80665);
        return v;
    }
    private static void discontinuity(double sign){
        var v=gravity();
        var c=new RapidHeightCheck();
        for(int i=1;i<=5;i++)check(c.accept(v,1.6,START+i*DT,delta(i,0),null),"still");
        check(!c.accept(v,1.6,START+6*DT,delta(6,sign*1.35),null)
                &&c.result==RapidHeightCheck.Result.IMPULSE,"invented vertical impulse");
        // Later filtered links still depend on the same initial speed.
        for(int i=7;i<=15;i++)check(!c.accept(v,START+(i-1)*DT,START+i*DT,1.6,
                ratio(sign),0,true,true,(i-6)*DT)&&c.result==RapidHeightCheck.Result.CONTINUATION,
                "same velocity accepted");
        check(c.accept(v,1.6,START+16*DT,delta(16,0),null),"new optical result blocked");
        check(c.accept(v,START+16*DT,START+17*DT,1.6,ratio(.08),0,true,true,DT),"old quarantine");
        c.clear();
        check(c.accept(v,1.6,START+8*DT,delta(8,-sign*1.2),null),"crossed reset");
        var track=new RapidTrack();
        track.anchor(START,new LivePoseFusion.Pose(ZERO,1.6));
        for(int i=1;i<=4;i++)track.review(START+i*DT,delta(i,i==4?sign*1.35:0),null,v,1.6);
        check(track.estimate(START+3*DT,false)!=null,"lost good past");
        check(track.estimate(START+4*DT,true)==null,"rejected step extrapolated");
        track.anchor(START+4*DT,new LivePoseFusion.Pose(ZERO,1.6));
        track.review(START+5*DT,delta(5,0),null,v,1.6);
        check(track.estimate(START+5*DT,false)!=null,"new anchor not available");
    }
    private static void opposed(){
        var c=new RapidHeightCheck();var v=gravity();
        boolean hit=false;
        for(int i=1;i<=7;i++){
            boolean accepted=c.accept(v,START+(i-1)*DT,START+i*DT,1.6,ratio(.78),
                ratio(i%2==0?-.3:-.1),true,true,i*DT);
            if(i<=4)check(accepted,"cut ordinary gap");
            if(c.result==RapidHeightCheck.Result.CONFLICT)hit=true;
        }
        check(hit,"repeated contradictions ignored");
        c.clear();
        for(int i=1;i<=14;i++){
            check(c.accept(v,START+(i-1)*DT,START+i*DT,1.6,ratio(-.68),
                i==4?ratio(.25):0,true,true,i*DT),"absent evidence was treated as disagreement");
        }
        var missing=new VerticalMotion();
        for(int i=1;i<=14;i++){
            check(c.accept(missing,1.6,START+i*DT,delta(i,i%2==0?.64:-.76),null),"no IMU samples");
        }
    }
    private static void crouch(double sign){
        var v=new VerticalMotion();
        var c=new RapidHeightCheck();
        // Full metre in 1.44 s with a smooth rise or descent and no
        // unsupported discontinuity. Feed the sensors as the scene runs.
        double height=sign<0?1.72:.66;
        long from=START;
        double span=1.44;
        for(int i=0;i<=144;i++){
            double t=i*.01;
            double acc=sign*.5*Math.pow(Math.PI/span,2)*Math.cos(Math.PI*t/span);
            v.sample(START+i*10_000_000L,9.80665+acc);
            if(i==0||i%4!=0)continue;
            double next=(sign<0?1.72:.66)+sign*.5*(1-Math.cos(Math.PI*t/span));
            long at=START+i*10_000_000L;
            check(c.accept(v,from,at,height,next/height,next/height,false,false,0),"real change rejected");
            height=next;from=at;
        }
        check(Math.abs(height-(sign<0?.72:1.66))<1e-8,"trajectory");
    }
    public static void main(String[] args){
        discontinuity(1);discontinuity(-1);opposed();crouch(1);crouch(-1);
        System.out.println("PASS rapid height continuity");
    }
}
