package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Image-time optical pose, plus bounded pedestrian fallback. A visual fix is
 * absolute in the current world, never a second copy of the last stride. */
final class LivePoseFusion {
    private static final Vec2 ZERO=new Vec2(0,0);
    static final long MAX_LATENCY=350_000_000L;
    private static final long FRESH_NS=470_000_000L;
    record Pose(Vec2 horizontal,double height){}
    final HorizontalMotion motion=new HorizontalMotion();
    HorizontalMotion.Prediction projection;
    private long paidThrough=-1,lastFrame=-1;
    private long directOrigin=-1,lastDirect=-1;
    private Vec2 paidRaw;
    boolean continued,edgeConfirmed;
    private Vec2 position=ZERO, target=ZERO, rawLast=ZERO, visual, velocity=ZERO;
    private Vec2 strideDirection, rawAtFix;
    private AnchoredPose.Pose tentative;
    private long tentativeAt;
    private double predictionWeight;
    private double fallbackTravel;
    private boolean fallbackLimited;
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
        fallbackTravel=0;fallbackLimited=false;
        directOrigin=lastDirect=-1;
        motion.reset();projection=null;lastFrame=-1;paidRaw=null;paidThrough=-1;continued=edgeConfirmed=false;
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
        return observe(fix,rawAtCapture,capture,now,points,residual,heightSupported,null);
    }
    boolean observe(AnchoredPose.Pose fix,Vec2 rawAtCapture,long capture,long now,int points,double residual,
                    boolean heightSupported,SceneSupport.Estimate hint){
        edgeConfirmed=false;
        if(fix==null||fix.horizontal()==null||rawAtCapture==null||capture<=lastCapture||capture>now||
            now-capture>MAX_LATENCY||points<8||!Double.isFinite(fix.height())||
            fix.height()<.40||fix.height()>2.40)return false;
        // A sparse or noisy floor fit may belong to a moving foreground object.
        // Confirm large corrections on another image before adopting the reference.
        boolean weak=points<=10||residual>.015;
        boolean edges=false;
        Vec2 expected=visual!=null&&capture-lastCapture<=FRESH_NS?visual:position;
        continued=false;
        if(weak&&(fix.horizontal().distance(expected)>.045||!heightSupported&&Math.abs(fix.height()-height)>.035)){
            double elapsed=(capture-tentativeAt)*1e-9;
            boolean coherent=tentative!=null&&elapsed>0&&elapsed<=.55&&
                tentative.horizontal().distance(fix.horizontal())<=.035+1.3*elapsed&&
                Math.abs(tentative.height()-fix.height())<=.025+.75*elapsed;
            // A large displacement consistent with two prior measurements
            // can be an ongoing strafe. An isolated weak jump still waits.
            var prediction=motion.project(capture);
            continued=prediction!=null&&motion.confidence()>=.95&&capture-lastCapture<=250_000_000L
                &&residual<=.021&&Math.abs(fix.height()-targetHeight)<.045
                &&prediction.displacement().length()>.026
                &&fix.horizontal().distance(expected.plus(prediction.displacement()))<.019+.30*prediction.displacement().length();
            edges=!coherent&&!continued&&visual!=null&&
                SceneSupport.confirms(hint,fix,visual,targetHeight,capture-lastCapture,points,residual);
            if(!coherent&&!continued&&!edges){tentative=fix;tentativeAt=capture;return false;}
        }
        tentative=null;
        long gap=capture-lastCapture;
        Vec2 delta=visual==null?ZERO:fix.horizontal().minus(visual);
        double dt=gap*1e-9;
        if(visual!=null&&gap<=FRESH_NS&&gap>0){
            // A single dubious match must not turn a stationary image into a stride.
            if(delta.length()>.13+3.0*dt||Math.abs(fix.height()-targetHeight)>.08+1.6*dt)return false;
            motion.observe(lastCapture,capture,delta,weak);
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
            motion.reset();
            velocity=ZERO;verticalVelocity=0;strideDirection=null;directionTime=-1;
        }
        // Vertical extrapolation remains independent of the floor motion.
        predictionWeight=weak?0:Math.min(1,(points-10)/4.);
        rawAtFix=paidRaw!=null&&capture<paidThrough?paidRaw:rawAtCapture;
        edgeConfirmed=edges;
        visual=target=fix.horizontal();targetHeight=fix.height();bridgedHeight=Double.NaN;
        inliers=points;lastCapture=capture;
        return true;
    }
    /** Correct the same exposure once. This change of metric scale is
     * independent of velocity. It never counts as a fresh visual fix. */
    void floor(AnchoredPose.Pose corrected,long time,boolean accepted){
        if(accepted&&time==lastCapture){
            visual=target=corrected.horizontal();
            targetHeight=corrected.height();bridgedHeight=Double.NaN;
        }else if(!accepted&&time>lastCapture)bridgeHeight(corrected.height());
    }
    double height(){return height;}

    // Called after floor() changed the accepted pose at the same instant.
    // The correction carries no velocity and cannot pay a future stride.
    void settle(long now){
        double seconds=.28+Math.max(target.distance(position)/1.35,Math.abs(height-targetHeight));
        smoothingUntil=now+(long)(Math.min(1.75,seconds)*1e9);
        motion.reset();continued=false;tentative=null;
        strideDirection=null;directionTime=-1;projection=null;
        velocity=ZERO;verticalVelocity=predictionWeight=0;
    }

    /** A loop closure has already passed independent image consistency checks.
     * It corrects accumulated error rather than providing a walking velocity. */
    boolean observeRevisit(AnchoredPose.Pose fix,Vec2 rawAtCapture,long capture,long now,int points,double residual){
        if(points<12||!Double.isFinite(residual)||residual<0||residual>.015)return false;
        return relocate(fix,rawAtCapture,capture,now,points);
    }
    boolean relocate(AnchoredPose.Pose fix,Vec2 rawAtCapture,long capture,long now,int points){
        if(fix==null||fix.horizontal()==null||rawAtCapture==null||points<8||capture<=lastCapture||capture>now||
            now-capture>MAX_LATENCY||!Double.isFinite(fix.height())||fix.height()<.40||fix.height()>2.40||
            Math.abs(height-fix.height())>.35||fix.horizontal().distance(position)>.70)return false;
        smoothingUntil=now+400_000_000L;
        motion.reset();continued=false;
        rawAtFix=paidRaw!=null&&capture<paidThrough?paidRaw:rawAtCapture;tentative=null;
        visual=target=fix.horizontal();targetHeight=fix.height();bridgedHeight=Double.NaN;
        strideDirection=null;directionTime=-1;
        velocity=ZERO;verticalVelocity=predictionWeight=0;
        inliers=points;lastCapture=capture;
        return true;
    }
    /** Measure both halves of a strafe before composing them. The second
     * displacement must originate on the immediately preceding rejected
     * image. A saved key or absolute observation already spans this gap. */
    Vec2 confirmedBase(long middle,long end,Vec2 second){
        if(tentative==null||tentativeAt!=middle||visual==null||lastCapture<0)return null;
        double a=(middle-lastCapture)*1e-9,b=(end-middle)*1e-9;
        if(a<.045||b<.045||a>.275||b>.275||Math.abs(tentative.height()-targetHeight)>.08)return null;
        Vec2 first=tentative.horizontal().minus(visual);
        double n=first.length(),m=second.length();
        if(n<.02||m<.02||n>.035+1.6*a||m>.035+1.6*b
                ||first.x()*second.x()+first.z()*second.z()<.68*n*m
                ||first.times(b/a).distance(second)>.042+.28*b)return null;
        return tentative.horizontal();
    }
    /** Provisional origin of a pair after a dropout. Never save it as a
     * visual reference or advertise it as a measurement. */
    Vec2 estimatedBase(long at,Vec2 rendered){
        var p=motion.project(at);
        if(visual==null||p==null||at-lastCapture>310_000_000L||motion.confidence()<.7)return rendered;
        Vec2 estimate=visual.plus(p.displacement());
        return estimate.distance(rendered)<.24?estimate:rendered;
    }
    private static Vec2 limit(Vec2 d,double radius){
        double n=d.length();
        return n>radius?d.times(radius/n):d;
    }
    Pose update(Vec2 raw,long now){return update(raw,now,now);}
    /** A supported device has no unspent hand, visual or stride motion.
     * Keep the local origin, render orientation and all sensor samples. */
    Pose supported(Vec2 raw,long frame,long now){
        if(frame<=lastFrame||now<=lastUpdate)return at(raw);
        if(visual!=null||lastCapture>=0||tentative!=null||lastDirect>=0)loseVision();
        lastFrame=frame;lastUpdate=now;
        velocity=ZERO;verticalVelocity=0;bridgedHeight=Double.NaN;
        rawLast=raw;target=position;targetHeight=height;
        return at(raw);
    }
    /** Hold both axes on repeated GL draws of the same camera texture. */
    Pose updateImage(Vec2 raw,long frame,long now){return updateImage(raw,frame,now,null);}
    Pose updateImage(Vec2 raw,long frame,long now,RapidTrack.Estimate direct){
        if(frame<=lastFrame||now<=lastUpdate)return at(raw);
        lastFrame=frame;
        return update(raw,frame,now,direct);
    }
    Pose update(Vec2 raw,long frame,long now){return update(raw,frame,now,null);}
    private Pose update(Vec2 raw,long frame,long now,RapidTrack.Estimate direct){
        if(now<=lastUpdate)return at(raw);
        double dt=lastUpdate<0?0:Math.min(.06,(now-lastUpdate)*1e-9);
        Vec2 stride=lastUpdate<0?ZERO:raw.minus(rawLast);
        rawLast=raw;
        lastUpdate=now;
        // The image on screen may be ~100 ms older than the GL callback.
        // Do not pay a stride in front of an image still covered by vision.
        long imageAge=frame-lastCapture;
        boolean trusted=direct!=null||fresh(now)||lastCapture>=0&&imageAge>=0&&imageAge<=FRESH_NS
            &&frame<=now&&now-frame<=200_000_000L;
        projection=null;
        boolean expiring=!trusted&&rawAtFix!=null;
        Vec2 desired;
        double y;
        boolean coupled=Math.abs(verticalVelocity)>.075&&Math.abs(verticalVelocity)>.55*velocity.length();
        boolean hold=direct==null&&lastDirect>lastCapture&&directOrigin>=lastCapture;
        if(direct!=null){
            directOrigin=direct.origin();lastDirect=frame;
            bridgedHeight=Double.NaN;
            // The visual chain spans the complete interval. Consume any stride
            // inside it once, without feeding an extrapolation into the anchor.
            desired=direct.pose().horizontal();y=direct.pose().height();
            paidThrough=frame;paidRaw=raw;rawAtFix=raw;
        }else if(trusted&&hold){
            // The last full solution predates the end of the chain. After
            // a visual outage it must not drag the lens back to that solution.
            desired=position;y=height;
        }else if(trusted){
            // Only project a short, observed motion to the time of the displayed
            // image. Foot pulses covered by an optical fix have already been spent.
            double lead=predictionWeight*Math.min(.14,Math.max(0,(frame-lastCapture)*1e-9));
            // A crouch projects both axes onto the same contact. Keep its
            // horizontal and vertical advances on a common time horizon.
            if(!coupled)projection=motion.project(frame);
            desired=coupled?target.plus(velocity.times(lead)):
                projection==null?target:target.plus(projection.displacement());
            y=targetHeight+verticalVelocity*lead;
        }else{
            if(rawAtFix!=null){
                // Resume only the portion of a stride after the last solved frame.
                // The short visual prediction may already have covered part of it.
                stride=frame<paidThrough?ZERO:raw.minus(rawAtFix);
                rawAtFix=null;
                target=position;targetHeight=height;
            }
            // Without vision yaw alone cannot identify backing up or strafing.
            // Transport the last reliable direction briefly, then use a reduced
            // stride. Limit both the queued displacement and the final velocity.
            if(stride.length()>1e-8){
                paidThrough=frame;paidRaw=raw;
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
        double a=1-Math.exp(-dt*(closing?10:direct!=null?95:trusted?28:17));
        double horizontal=trusted&&!closing&&projection!=null?1-Math.exp(-dt*57):a;
        Vec2 advance=limit(desired.minus(position).times(horizontal),dt*(closing?1.35:trusted?2.45:1.75));
        if(trusted||expiring)fallbackTravel=0;
        fallbackLimited=false;
        if(!trusted&&visual!=null&&lastCapture>=0){
            // A stride arrives in several increments. Bounding the pending
            // target alone cannot bound the distance already shown on screen.
            // A delayed visual measurement may still contradict this direction.
            double elapsed=Math.max(0,(imageAge-FRESH_NS)*1e-9);
            double speed=.50+1.25*Math.min(1,Math.max(0,elapsed-.50)/.50);
            double allowed=dt*speed;
            if(elapsed<=.50)allowed=Math.min(allowed,Math.max(0,.50*elapsed-fallbackTravel));
            fallbackLimited=advance.length()>allowed;
            advance=limit(advance,allowed);
            fallbackTravel+=advance.length();
        }
        position=position.plus(advance);
        if(direct==null&&Double.isFinite(bridgedHeight))y=bridgedHeight;
        double dh=(y-height)*a;
        height=Math.max(.4,Math.min(2.4,height+Math.copySign(Math.min(Math.abs(dh),dt*(direct==null?1.1:1.75)),dh)));
        return at(raw);
    }
    Pose at(Vec2 raw){return new Pose(position,height);}
    boolean fresh(long now){return lastCapture>=0&&now>=lastCapture&&now-lastCapture<=FRESH_NS;}
    Vec2 target(){return target;}
    Vec2 velocity(){return velocity;}
    double targetHeight(){return targetHeight;}
    double predictionWeight(){return predictionWeight;}
    double fallbackTravelM(){return fallbackTravel;}
    boolean fallbackLimited(){return fallbackLimited;}
    boolean tentative(){return tentative!=null;}
    int inliers(){return inliers;}
    long ageMillis(long now){return lastCapture<0?-1:(now-lastCapture)/1_000_000L;}
}
