package fr.arpet.app.lite;
import fr.arpet.core.Vec2;

/** Optional, scene-local physical reference for Fixe.
 * The point is assigned once, when an explicit placement succeeds.
 * Subsequent observations correct the displayed CAMERA around that point.
 * Never feed the correction into the walker, scene memory, network or IMU. */
final class PaperAnchor {
    private static final long MS=1_000_000L;
    private static final int CAP=18;
    private final long[] times=new long[CAP];
    private final LivePoseFusion.Pose[] poses=new LivePoseFusion.Pose[CAP];
    private int count,index;
    private long current;
    private double anchorConfidence,travelError;
    private long optical;
    private Vec2 opticalReference;
    private double opticalScale;
    private boolean predicted,naturalTracking;
    private LivePoseFusion.Pose bridge;
    private long bridgeAt;
    boolean bridging(){return bridge!=null&&predicted&&current>=bridgeAt&&current-bridgeAt<=180*MS;}
    int motionSamples(){return trajectory.depth();}
    double naturalWeight(){return anchorConfidence;}
    boolean projected(){return predicted;}
    double velocityError(){return travelError;}
    private final PaperTrajectory trajectory;
    PaperAnchor(HorizontalMotion horizontal,VerticalMotion vertical){
        trajectory=new PaperTrajectory(horizontal,vertical);
    }
    private long checked=-1,last=-1,trial=-1;
    private Vec2 target,candidate,reference;
    private double angle,scale=1,trialScale,trialAngle;
    private boolean enabled;
    private int matches;
    private PaperSurface.Detection first,second;
    String decision="off";
    double gap=Double.NaN;

    boolean enabled(){return enabled;}
    boolean locked(){return target!=null;}
    Vec2 target(){return target;}
    double scale(){return scale;}
    double angle(){return angle;}
    long latest(){return last;}
    int agreements(){return matches;}
    boolean recent(long time){return target!=null&&last>0&&time>=last&&time-last<=385*MS;}
    void active(boolean value){
        enabled=value;target=reference=null;scale=1;angle=0;
        interrupt();
    }
    void interrupt(){
        trajectory.clear();bridge=null;current=optical=0;opticalReference=null;travelError=anchorConfidence=0;predicted=false;
        last=checked=trial=-1;count=index=matches=0;candidate=null;
        java.util.Arrays.fill(poses,null);
        first=second=null;gap=Double.NaN;decision=enabled?"search":"off";
    }
    void remember(long time,LivePoseFusion.Pose camera,boolean natural,boolean supported){
        if(!enabled||time<=0||camera==null)return;
        if(count>0&&time<=times[(index+CAP-1)%CAP])return;
        current=time;naturalTracking=natural;
        if(supported)trajectory.clear();
        times[index]=time;poses[index]=camera;
        index=(index+1)%CAP;count=Math.min(count+1,CAP);
    }
    /** The optional camera worker sees exposures that GL can skip.
     * Always compare to the uncorrected pose of THAT exposure. */
    private LivePoseFusion.Pose at(long time){
        int newer=-1;
        for(int i=1;i<=count;i++){
            int k=(index+CAP-i)%CAP;
            if(times[k]==time)return poses[k];
            if(times[k]<time){
                if(newer<0||times[newer]-times[k]>138*MS)return null;
                double t=(time-times[k])/(double)(times[newer]-times[k]);
                var l=poses[k];var r=poses[newer];
                return new LivePoseFusion.Pose(l.horizontal().times(1-t).plus(r.horizontal().times(t)),
                    l.height()*(1-t)+r.height()*t);
            }
            newer=k;
        }
        return null;
    }
    private static double turn(double a,double b){return Math.IEEEremainder(a-b,Math.PI);}
    private boolean reject(String why){
        trial=-1;candidate=null;matches=0;decision=why;return false;
    }

    /** Returns true only for the first placement. The caller must commit it
     * to the world or disable the request if placement is not admissible. */
    boolean observe(PaperWorker.Result result,long time,boolean supported){
        gap=Double.NaN;
        if(!enabled||result==null||result.time()<=checked||result.time()>time||result.time()<=0)return false;
        bridge=null;
        long stamp=checked=result.time();
        if(time-stamp>225*MS)return reject("late");
        var d=result.found();
        if(d==null||stamp!=d.time())return reject(result.failed()?"failed":"missing");
        if(d.ray()==null||!Double.isFinite(d.x()+d.y()))return reject("invalid");
        if(target==null&&(Math.abs(d.x()-.5)>.20||Math.abs(d.y()-.5)>.17))return reject("centre");
        var local=at(stamp);
        if(local==null)return reject("unpaired");
        double ratio=d.height()/local.height();
        if(!Double.isFinite(ratio+d.angle()+d.ray().length())||ratio<.26||ratio>3.9||
            d.height()<.40||d.height()>2.4||d.at(d.height()).length()>3.8)return reject("distance");
        Vec2 seen=local.horizontal().plus(d.at(local.height()));
        boolean returning=target!=null&&(last<0||stamp-last>385*MS);
        var past=trajectory.project(stamp);
        if(target!=null){
            gap=past==null?reference.distance(seen)*scale:past.horizontal().distance(d.at(-past.height()));
            if(Math.abs(turn(d.angle(),angle))>.25)return reject("angle");
            if(supported&&last>0){
                trajectory.clear();
                if(gap>.055||Math.abs(ratio/scale-1)>.058)return reject("moved");
                if(!returning){last=stamp;decision="still";return false;}
            }
        }
        boolean large=target!=null&&(gap>.125||Math.abs(ratio/scale-1)>.115);
        if(target==null||returning||large){
            // Re-entry while circling can cross more than a page width
            // between analyses. Keep the initial placement stricter.
            double sec=Math.min(.18,(stamp-trial)*1e-9);
            double distance=target==null?.087:.052+1.55*sec;
            double change=target==null?.062:.04+1.08*sec;
            boolean agrees=trial>0&&stamp-trial<=405*MS&&candidate!=null&&
                candidate.distance(seen)*ratio<distance&&Math.abs(trialScale/ratio-1)<change&&
                Math.abs(turn(d.angle(),trialAngle))<.083;
            matches=agrees?matches+1:1;
            trial=stamp;candidate=seen;trialAngle=d.angle();trialScale=ratio;
            if(matches==1){first=d;second=null;}
            if(matches==2)second=d;
            if(matches<3){
                // During revalidation, a close match can damp the short
                // inertial bridge. Never start, move or refresh the lock.
                // Disagreeing estimates keep the normal three-view gate.
                if(returning&&!supported&&past!=null&&gap<.092&&Math.abs(turn(d.angle(),angle))<.09&&
                        Math.abs(past.height()-d.height())<.105){
                    double w=matches==1?.36:.85;
                    var residual=d.at(-d.height()).minus(past.horizontal());
                    if(residual.length()<.135){
                        bridgeAt=stamp;
                        bridge=new LivePoseFusion.Pose(residual.times(w),(d.height()-past.height())*w);
                    }
                }
                decision="pending";return false;
            }
            // The first two candidates are usable only AFTER confirmation.
            // Reuse them to measure speed immediately on a return.
            if(first!=null&&second!=null&&!supported){
                trajectory.clear();trajectory.observe(first);trajectory.observe(second);
            }
            first=second=null;
        }else{matches=0;candidate=null;trial=-1;}
        if(supported&&last>0){
            last=stamp;decision="recovered";return false;
        }
        // Compare independent estimates of the travel between exposures.
        if(optical>0&&stamp-optical<=210*MS){
            double rate=Math.hypot(opticalReference.distance(seen)*ratio, (opticalScale-ratio)*local.height());
            double dt=(stamp-optical)*1e-9;
            travelError+=Math.min(.8,dt/.15)*(Math.min(1.5,rate/dt)-travelError);
        }else travelError=.65;
        opticalReference=seen;opticalScale=ratio;optical=stamp;
        if(!supported)trajectory.observe(d);
        if(target==null){
            target=reference=seen;scale=ratio;angle=d.angle();
            last=stamp;matches=0;trial=-1;candidate=null;
            decision="placed";return true;
        }

        // Lock more tightly to the centre than to apparent size. Residuals
        // are in the natural tracking coordinates. A late observation
        // therefore retains any travel since its own timestamp.
        double dt=last<=0?.05:Math.min(.10,(stamp-last)*1e-9);
        double move=Math.min(1,dt/(gap<.004?.090:.026));
        if(gap>.055)move=Math.min(move,(.015+1.6*dt)/gap);
        reference=reference.plus(seen.minus(reference).times(move));
        double hRatio=ratio/scale-1;
        double gain=Math.min(1,dt/(Math.abs(hRatio)<.018?.19:.075));
        scale*=1+Math.copySign(Math.min(gain*Math.abs(hRatio),dt*.68),hRatio);
        last=stamp;decision=returning?"recovered":"tracking";
        return false;
    }
    void update(){
        if(target==null||count==0)return;
        var camera=poses[(index+CAP-1)%CAP];
        var prediction=trajectory.project(current);
        predicted=prediction!=null;anchorConfidence=0;
        if(prediction!=null){
            if(bridging())prediction=new LivePoseFusion.Pose(
                prediction.horizontal().plus(bridge.horizontal()),prediction.height()+bridge.height());
            // Let the natural tracker carry a gap only if the last
            // intervals agreed with the independent measurement.
            double w=!naturalTracking?0:Math.max(0,Math.min(1,(.48-travelError)/.21))*
                Math.min(1,Math.max(0,(current-optical-112*MS)/(190.*MS)));
            anchorConfidence=w;
            scale=prediction.height()/camera.height()*(1-w)+opticalScale*w;
            var delta=prediction.horizontal().times(1-w).plus(camera.horizontal().minus(opticalReference).times(w*opticalScale));
            reference=camera.horizontal().minus(delta.times(1/scale));
        }
    }
    LivePoseFusion.Pose display(LivePoseFusion.Pose camera){
        if(target==null)return camera;
        double height=Math.max(.4,Math.min(2.4,scale*camera.height()));
        var delta=camera.horizontal().minus(reference).times(height/camera.height());
        return new LivePoseFusion.Pose(target.plus(delta),height);
    }
}
