package fr.arpet.core;

/** Head and eyes have independent targets. Choice times are measured in
 * active seconds and never consume the navigation random generator. */
public final class Attention {
    public enum Focus { FIXED, USER, TRAIL, SURVEY, DISCOVERY, REST }
    private Focus focus=Focus.FIXED;
    private double until=-1, nextVisit, lastVisit=-20, aim, gazeX, gazeY, observer=1;
    private boolean wasVisiting;
    private Vec2 feature;
    private int sequence;

    public Focus focus(){return focus;}
    public float observer(){return (float)observer;}
    public float gazeX(){return (float)gazeX;}
    public float gazeY(){return (float)gazeY;}
    public Vec2 feature(){return feature;}
    void reset(double age){
        until=-1;nextVisit=age+1;lastVisit=age-20;wasVisiting=false;sequence=0;
        feature=null;observer=1;gazeX=gazeY=0;focus=Focus.FIXED;
    }
    void interrupt(){until=-1;feature=null;}

    /** Optional body direction. Travel owns the heading while in motion. */
    Vec2 advance(double age,double dt,Vec2 p,double heading,Vec2 owner,boolean free,
                 boolean travelling,boolean resting,boolean visiting,boolean invited,
                 Vec2 interest){
        boolean greeting=visiting&&!wasVisiting&&age-lastVisit>6;
        wasVisiting=visiting;
        if(!free){
            focus=Focus.FIXED;feature=null;
        }else if(travelling){
            focus=Focus.TRAIL;feature=null;until=-1;
        }else if(invited || greeting || (focus==Focus.USER&&age<until)){
            if(greeting||invited){lastVisit=age;nextVisit=age+8.5;until=age+1.35;}
            focus=Focus.USER;feature=owner;
        }else if(resting){
            focus=Focus.REST;feature=null;until=-1;
        }else if(age>=until || focus==Focus.FIXED){
            double pick=noise(++sequence);
            if(interest!=null&&interest.distance(p)>.16&&pick>.18){
                focus=Focus.DISCOVERY;feature=interest;until=age+1.6+pick;
            }else if(age>=nextVisit && age-lastVisit>6 && pick>.58){
                focus=Focus.USER;feature=owner;until=age+1.05;lastVisit=age;nextVisit=age+7.5;
            }else{
                focus=Focus.SURVEY;feature=null;
                // Hold a direction in the world while the observer moves.
                aim=heading+(pick>.5?1:-1)*(.68+1.15*noise(sequence+9));
                until=age+1.5+1.7*noise(sequence+12);
            }
        }
        Vec2 direction=switch(focus){
            case USER -> owner.minus(p);
            case DISCOVERY -> feature.minus(p);
            case SURVEY -> Vec2.polar(aim,1);
            default -> null;
        };
        double attention=(focus==Focus.USER||focus==Focus.FIXED)?1:0;
        observer+=(attention-observer)*(1-Math.exp(-dt/.16));
        double lead=direction==null?0:Math.sin(Math.atan2(direction.x(),direction.z())-heading);
        double eyes=resting?0:1;
        double x=.17*lead*(1-attention)+.045*noiseShift(age)+.014*Math.sin(age*3.1);
        double y=(focus==Focus.TRAIL?-.08:focus==Focus.DISCOVERY?.105:0)+.025*Math.sin(age*1.73+.8);
        gazeX+=(eyes*x-gazeX)*(1-Math.exp(-dt/.064));
        gazeY+=(eyes*y-gazeY)*(1-Math.exp(-dt/.11));
        return direction;
    }
    private static double noiseShift(double age){
        double t=age*.82+.13*Math.cos(age*1.38);
        int n=(int)Math.floor(t);
        double s=Math.min(1,Math.max(0,(t-n)*12));
        return 2*(noise(n-1)+(noise(n)-noise(n-1))*s*s*(3-2*s))-1;
    }
    private static double noise(int value){
        double x=Math.sin(47.13*value+2.7)*471.3;
        return x-Math.floor(x);
    }
}
