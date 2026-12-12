package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Image-time optical pose, plus bounded pedestrian fallback. A visual fix is
 * absolute in the current world, never a second copy of the last stride. */
final class LivePoseFusion {
    private static final Vec2 ZERO=new Vec2(0,0);
    static final long MAX_LATENCY=350_000_000L;
    private static final long FRESH_NS=470_000_000L;
    record Pose(Vec2 horizontal,double height){}
    private Vec2 position=ZERO, target=ZERO, rawLast=ZERO, visual, velocity=ZERO;
    private Vec2 strideDirection, rawAtFix;
    private AnchoredPose.Pose tentative;
    private long tentativeAt;
    private double predictionWeight;
    private long directionTime=-1;
    private double height=1.25, targetHeight=1.25, verticalVelocity;
    private long lastUpdate=-1,lastCapture=-1;
    private int inliers;
    private long smoothingUntil=-1;
    private double bridgedHeight=Double.NaN;
    // Keep optical freshness, walking direction, references and XZ unchanged.
    // The value is absolute in the current scene and superseded by a visual fix.
    void bridgeHeight(double h){
        if(Double.isFinite(h)&&h>=.4&&h<=2.4)bridgedHeight=h;
    }
    void reset(double h){
        position=target=rawLast=ZERO;
        lastUpdate=-1;
        calibrate(h);
    }
    void loseVision(){
        bridgedHeight=Double.NaN;
        target=position;targetHeight=height;lastCapture=-1;inliers=0;
        velocity=ZERO;verticalVelocity=0;visual=rawAtFix=null;tentative=null;predictionWeight=0;
        strideDirection=null;directionTime=-1;smoothingUntil=-1;
    }
    /** Do not apply a queued pre-pause motion to the first frame of a new stream. */
    void restartStream(){loseVision();lastUpdate=-1;}
    void calibrate(double h){loseVision();height=targetHeight=h;}
    boolean observe(AnchoredPose.Pose fix,Vec2 rawAtCapture,long capture,long now,int points){
        return observe(fix,rawAtCapture,capture,now,points,0);
    }
    boolean observe(AnchoredPose.Pose fix,Vec2 rawAtCapture,long capture,long now,int points,double residual){
        return observe(fix,rawAtCapture,capture,now,points,residual,false);
    }
    boolean observe(AnchoredPose.Pose fix,Vec2 rawAtCapture,long capture,long now,int points,double residual,
                    boolean heightSupported){
        if(fix==null||fix.horizontal()==null||rawAtCapture==null||capture<=lastCapture||capture>now||
            now-capture>MAX_LATENCY||points<8||!Double.isFinite(fix.height())||
            fix.height()<.40||fix.height()>2.40)return false;
        // A sparse or noisy floor fit may belong to a moving foreground object.
        // Confirm large corrections on another image before adopting the reference.
        boolean weak=points<=10||residual>.015;
        Vec2 expected=visual!=null&&capture-lastCapture<=FRESH_NS?visual:position;
        if(weak&&(fix.horizontal().distance(expected)>.045||!heightSupported&&Math.abs(fix.height()-height)>.035)){
            double elapsed=(capture-tentativeAt)*1e-9;
            boolean coherent=tentative!=null&&elapsed>0&&elapsed<=.55&&
                tentative.horizontal().distance(fix.horizontal())<=.035+1.3*elapsed&&
                Math.abs(tentative.height()-fix.height())<=.025+.75*elapsed;
            if(!coherent){tentative=fix;tentativeAt=capture;return false;}
        }
        tentative=null;
        long gap=capture-lastCapture;
        Vec2 delta=visual==null?ZERO:fix.horizontal().minus(visual);
        double dt=gap*1e-9;
        if(visual!=null&&gap<=FRESH_NS&&gap>0){
            // A single dubious match must not turn a stationary image into a stride.
            if(delta.length()>.13+3.0*dt||Math.abs(fix.height()-targetHeight)>.08+1.6*dt)return false;
            Vec2 speed=delta.times(1/dt);
            velocity=delta.length()<.006?ZERO:limit(speed,1.9);
            verticalVelocity=Math.max(-.85,Math.min(.85,(fix.height()-targetHeight)/dt));
            if(delta.length()>.025){
                // Direction comes from displacement in world coordinates, not yaw.
                Vec2 dir=delta.unit();
                if(strideDirection!=null&&capture-directionTime<500_000_000L&&
                    dir.x()*strideDirection.x()+dir.z()*strideDirection.z()>.35)
                    dir=dir.times(.65).plus(strideDirection.times(.35)).unit();
                strideDirection=dir;directionTime=capture;
            }else if(delta.length()<.006){
                strideDirection=null;directionTime=-1;
            }
        }else{
            velocity=ZERO;verticalVelocity=0;strideDirection=null;directionTime=-1;
        }
        // Weak evidence can measure translation but must not extrapolate it.
        predictionWeight=weak?0:Math.min(1,(points-10)/4.);
        rawAtFix=rawAtCapture;
        visual=target=fix.horizontal();targetHeight=fix.height();bridgedHeight=Double.NaN;
        inliers=points;lastCapture=capture;
        return true;
    }
    /** A loop closure has already passed independent image consistency checks.
     * It corrects accumulated error rather than providing a walking velocity. */
    boolean observeRevisit(AnchoredPose.Pose fix,Vec2 rawAtCapture,long capture,long now,int points,double residual){
        if(fix==null||fix.horizontal()==null||rawAtCapture==null||points<12||
            !Double.isFinite(residual)||residual<0||residual>.015||capture<=lastCapture||capture>now||
            now-capture>MAX_LATENCY||!Double.isFinite(fix.height())||fix.height()<.40||fix.height()>2.40||
            Math.abs(height-fix.height())>.35||fix.horizontal().distance(position)>.70)return false;
        smoothingUntil=now+400_000_000L;
        rawAtFix=rawAtCapture;tentative=null;
        visual=target=fix.horizontal();targetHeight=fix.height();bridgedHeight=Double.NaN;
        strideDirection=null;directionTime=-1;
        velocity=ZERO;verticalVelocity=predictionWeight=0;
        inliers=points;lastCapture=capture;
        return true;
    }
    private static Vec2 limit(Vec2 d,double radius){
        double n=d.length();
        return n>radius?d.times(radius/n):d;
    }
    Pose update(Vec2 raw,long now){return update(raw,now,now);}
    Pose update(Vec2 raw,long frame,long now){
        if(now<=lastUpdate)return at(raw);
        double dt=lastUpdate<0?0:Math.min(.06,(now-lastUpdate)*1e-9);
        Vec2 stride=lastUpdate<0?ZERO:raw.minus(rawLast);
        rawLast=raw;
        lastUpdate=now;
        boolean trusted=fresh(now);
        boolean expiring=!trusted&&rawAtFix!=null;
        Vec2 desired;
        double y;
        if(trusted){
            // Only project a short, observed motion to the time of the displayed
            // image. Foot pulses covered by an optical fix have already been spent.
            double lead=predictionWeight*Math.min(.14,Math.max(0,(frame-lastCapture)*1e-9));
            desired=target.plus(velocity.times(lead));
            y=targetHeight+verticalVelocity*lead;
        }else{
            if(rawAtFix!=null){
                // Resume only the portion of a stride after the last solved frame.
                // The short visual prediction may already have covered part of it.
                stride=raw.minus(rawAtFix);
                rawAtFix=null;
                target=position;targetHeight=height;
            }
            // Without vision yaw alone cannot identify backing up or strafing.
            // Transport the last reliable direction briefly, then use a reduced
            // stride. Limit both the queued displacement and the final velocity.
            if(stride.length()>1e-8){
                boolean recent=strideDirection!=null&&now-directionTime<1_100_000_000L;
                Vec2 change=recent?strideDirection.times(stride.length()*.85):stride.times(.58);
                if(expiring){
                    Vec2 covered=position.minus(visual);
                    Vec2 dir=change.unit();
                    double paid=Math.max(0,dir.x()*covered.x()+dir.z()*covered.z());
                    change=dir.times(Math.max(0,change.length()-paid));
                }
                target=position.plus(limit(target.plus(change).minus(position),.30));
            }
            desired=target;y=targetHeight;
        }
        boolean closing=trusted&&now<smoothingUntil;
        double a=1-Math.exp(-dt*(closing?10:trusted?28:17));
        position=position.plus(limit(desired.minus(position).times(a),dt*(closing?1.35:trusted?2.45:1.75)));
        if(Double.isFinite(bridgedHeight))y=bridgedHeight;
        double dh=(y-height)*a;
        height=Math.max(.4,Math.min(2.4,height+Math.copySign(Math.min(Math.abs(dh),dt*1.1),dh)));
        return at(raw);
    }
    Pose at(Vec2 raw){return new Pose(position,height);}
    boolean fresh(long now){return lastCapture>=0&&now>=lastCapture&&now-lastCapture<=FRESH_NS;}
    Vec2 target(){return target;}
    Vec2 velocity(){return velocity;}
    double targetHeight(){return targetHeight;}
    double predictionWeight(){return predictionWeight;}
    boolean tentative(){return tentative!=null;}
    int inliers(){return inliers;}
    long ageMillis(long now){return lastCapture<0?-1:(now-lastCapture)/1_000_000L;}
}
