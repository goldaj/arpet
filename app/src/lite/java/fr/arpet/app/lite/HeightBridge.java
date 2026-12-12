package fr.arpet.app.lite;

/**
 * Short, vertical-only prediction anchored to a measured camera pose.
 * Optical displacement gives the initial speed. IMU preintegration gives
 * the change in speed and the displacement since that same timestamp.
 * Recompute from the anchor on every query. Never integrate a prediction
 * into another prediction, advertise a visual fix or change the ground.
 */
final class HeightBridge {
    private static final long MS=1_000_000L;
    private static final long LIMIT=1000*MS;
    private static final double MAX_SPEED=1.65;
    record Estimate(long since,double height,double speed,double displacement,double gravity){}
    private final VerticalMotion imu;
    private long anchor=-1;
    private double height,speed;
    private int intervals;
    private boolean ready;
    private double lastMean;
    HeightBridge(VerticalMotion imu){this.imu=imu;}
    void reset(){anchor=-1;intervals=0;speed=lastMean=0;ready=false;}

    void observe(long time,double h){
        long span=time-anchor;
        var motion=span>0&&span<=360*MS?imu.integral(anchor,time):null;
        if(motion==null||span<45*MS){
            reset();
        }else{
            double dt=span*1e-9;
            double mean=(h-height)/dt;
            // Velocity at the endpoint, not the midpoint of the optical interval.
            double end=mean+motion.dv()-motion.distance()/dt;
            double predicted=speed+motion.dv();
            if(Math.abs(mean)>MAX_SPEED||Math.abs(end)>MAX_SPEED){
                reset();
            }else{
                boolean consistent=intervals>0&&Math.abs(predicted-end)<.46;
                if(Math.abs(mean)<.085&&Math.abs(lastMean)<.085&&Math.abs(motion.dv())<.12){
                    speed=0;
                    imu.calibrateAtRest(time);
                }else speed=consistent?.42*predicted+.58*end:end;
                // Refuse to carry a single bad optical jump into the next gap.
                ready=consistent;
                lastMean=mean;intervals++;
            }
        }
        anchor=time;height=h;
    }

    private boolean measuredMotion(){
        return Math.abs(speed)>=.24&&Math.abs(lastMean)>=.16&&speed*lastMean>0;
    }
    /** After a delayed analysis, allow only a rise already measured before
     * the interruption. A new acceleration alone cannot start this path. */
    boolean rising(){return ready&&speed>0&&measuredMotion();}
    Estimate estimate(long time){
        long age=time-anchor;
        if(!ready||age<45*MS||age>LIMIT)return null;
        var integral=imu.integral(anchor,time);
        if(integral==null)return null;
        double dy=speed*age*1e-9+integral.distance();
        double v=speed+integral.dv();
        if(Math.abs(v)>MAX_SPEED||Math.abs(dy)>.94||height+dy<.4||height+dy>2.4)return null;
        // A brief jolt with no net excursion is not a change of altitude.
        // Require motion already measured in two views, or a sustained
        // acceleration with the same sign on both halves of the blind interval.
        if(!measuredMotion()){
            if(age<190*MS||Math.abs(dy)<.055||Math.abs(integral.dv())<.26)return null;
            var half=imu.integral(anchor,anchor+age/2);
            if(half==null||Math.abs(half.dv())<.12||half.dv()*dy<=0||v*dy<=0)return null;
        }
        if(Math.abs(dy)<.012||v*dy<-.025)return null;
        return new Estimate(anchor,height+dy,v,dy,integral.gravity());
    }
}
