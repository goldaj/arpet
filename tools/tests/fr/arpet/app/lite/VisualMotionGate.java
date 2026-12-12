package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Reject apparent translations at rest unless successive visual observations agree.
 * No absolute guarantee of stationarity: slow real movement can be filtered too.
 */
final class VisualMotionGate {
    record Decision(Vec2 translation,boolean held){}
    private static final Vec2 ZERO=new Vec2(0,0);
    private Vec2 last=ZERO;
    private int streak;
    private long lastTime=-1;
    void reset(){last=ZERO;streak=0;lastTime=-1;}
    Decision check(GroundFlow.Frame old,GroundFlow.Frame next,Vec2 estimated,Vec2 stepDelta,boolean unconfirmed){
        // Near-identical textured camera pixels are evidence against an apparent translation,
        // even if the accelerometer was disturbed by a small hand movement.
        if(sameImage(old,next)){reset();return new Decision(ZERO,true);}
        if(!unconfirmed){reset();return new Decision(estimated,false);}
        if(estimated.length()<.035){
            reset();return new Decision(ZERO,true);
        }
        double a=last.length(),b=estimated.length();
        boolean coherent=streak>0&&next.time()>lastTime&&next.time()-lastTime<=500_000_000L
            &&a>0&&b/a>=.45&&b/a<=2.2
            &&(last.x()*estimated.x()+last.z()*estimated.z())/(a*b)>.8;
        streak=coherent?streak+1:1;
        last=estimated;lastTime=next.time();
        // A confirmed step already supplies independent motion evidence.
        if(stepDelta.length()>.04||streak>=3)return new Decision(estimated,false);
        return new Decision(ZERO,true);
    }
    static boolean sameImage(GroundFlow.Frame a,GroundFlow.Frame b){
        if(a.width()!=b.width()||a.height()!=b.height())return false;
        int n=0;double sum=0;
        for(int y=2;y<a.height()-2;y+=4)for(int x=2;x<a.width()-2;x+=4){
            sum+=b.at(x,y)-a.at(x,y);n++;
        }
        if(n<50)return false;
        double brightness=sum/n,error=0;int close=0;
        for(int y=2;y<a.height()-2;y+=4)for(int x=2;x<a.width()-2;x+=4){
            double e=Math.abs((b.at(x,y)-a.at(x,y))-brightness);
            error+=e;if(e<=12)close++;
        }
        return Math.abs(brightness)<35&&error/n<=4.5&&close>=n*.92;
    }
}
