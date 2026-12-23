package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Bounded, confidence-gated visual correction of the step odometer.
 * Only consecutive camera observations are compared. No absolute relocalisation or loop closure.
 */
final class VisualOdometry {
    private static final Vec2 ZERO=new Vec2(0,0);
    private GroundFlow.Frame previous;
    private Vec2 target=ZERO,applied=ZERO;
    private long lastRender=-1;
    private int inliers,matched;
    private double residual=Double.NaN;
    private boolean reliable,stillGuard;
    private final VisualMotionGate gate=new VisualMotionGate();
    void reset(){previous=null;target=applied=ZERO;lastRender=-1;inliers=matched=0;residual=Double.NaN;reliable=false;stillGuard=false;gate.reset();}
    void lose(){previous=null;reliable=false;stillGuard=false;inliers=matched=0;residual=Double.NaN;gate.reset();target=applied;}
    void observe(GroundFlow.Frame next){
        if(previous==null){previous=next;return;}
        GroundFlow.Result result=GroundFlow.estimate(previous,next);
        GroundFlow.Frame old=previous;previous=next;accept(old,next,result);
    }
    void accept(GroundFlow.Frame old,GroundFlow.Frame next,GroundFlow.Result result){accept(old,next,result,false);}
    void accept(GroundFlow.Frame old,GroundFlow.Frame next,GroundFlow.Result result,boolean unconfirmed){
        Vec2 stepDelta=next.steps().minus(old.steps());
        matched=result.matches();inliers=result.inliers();residual=result.residual();
        reliable=result.reliable();stillGuard=false;
        if(!reliable){
            gate.reset();
            if(unconfirmed)target=applied;
            return;
        }
        VisualMotionGate.Decision decision=gate.check(old,next,result.delta(),stepDelta,unconfirmed);
        stillGuard=decision.held();
        if(stillGuard&&stepDelta.length()<.015){
            // Stop accumulating residual floor-flow error at rest. Preserve the already
            // applied world offset; do not jump back to raw step coordinates.
            target=applied;return;
        }
        correct(decision.translation(),stepDelta);
    }
    void correct(Vec2 visualDelta,Vec2 stepDelta){
        // High-confidence floor tracks replace most of the displacement disagreement.
        // An isolated bad frame cannot produce a large correction.
        Vec2 error=visualDelta.minus(stepDelta);
        if(error.length()>.65)error=error.unit().times(.65);
        Vec2 pending=target.plus(error.times(.82)).minus(applied);
        if(pending.length()>.35)pending=pending.unit().times(.35);
        target=applied.plus(pending);
    }
    Vec2 owner(Vec2 raw,long now){
        double dt=lastRender<0?0:Math.max(0,Math.min(.12,(now-lastRender)/1e9));
        lastRender=now;
        Vec2 diff=target.minus(applied);
        double distance=diff.length();
        if(distance>1e-8){
            double step=Math.min(distance,Math.min(.50*dt,distance*(1-Math.exp(-dt*7))));
            applied=applied.plus(diff.times(step/distance));
        }
        return raw.plus(applied);
    }
    /** Approximate camera location at an observed frame in the current corrected world. */
    Vec2 frameOwner(Vec2 raw){return raw.plus(applied);}
    boolean stillGuard(){return stillGuard;}
    double offsetLength(){return applied.length();}
    boolean reliable(){return reliable;}
    int inliers(){return inliers;}
    int matched(){return matched;}
    double residual(){return residual;}
}
