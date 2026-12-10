package fr.arpet.core;

import java.util.Objects;
import java.util.Random;
import java.util.function.UnaryOperator;

public final class PetController {
    public enum State { IDLE, WANDER, CATCH_UP, REST }
    public record Snapshot(Vec2 position, State state, double heading, double age,
                           double phase, boolean moving, boolean deepRest, boolean visible) {}
    private final Random random;
    private Vec2 position, destination;
    private Vec2 previousOwner,detour;
    private double blockedRetry;
    private boolean movementEnabled=true,blocked;
    private Vec2 ownerDirection=new Vec2(0,0);
    private double motionMemory;
    private Vec2 retreatDirection=new Vec2(0,1);
    private State state = State.IDLE;
    private double heading, age, phase, remaining;
    private boolean deepRest, visible, moving, retreating, ownerLeaving, ownerApproaching;

    public PetController(Random random) { this.random = Objects.requireNonNull(random); }
    public void reset() {
        position = destination = previousOwner = detour = null;
        blockedRetry=0;blocked=false;
        retreatDirection=new Vec2(0,1);ownerDirection=new Vec2(0,0);motionMemory=0;
        state = State.IDLE; heading = age = phase = remaining = 0;
        deepRest = visible = moving = retreating = ownerLeaving = ownerApproaching = false;
    }
    public void suspend() { visible = false; moving = false; }
    /** Diagnostic lock, never relocates the companion or disables breathing/blinking.
     *  Retained over a scene reset until explicitly toggled by the caller.
     */
    public void setMovementEnabled(boolean enabled){
        if(movementEnabled==enabled)return;
        movementEnabled=enabled;detour=null;blockedRetry=0;blocked=false;
        previousOwner=null;motionMemory=0;ownerDirection=new Vec2(0,0);
        moving=false;idle();
    }
    /** Explicit diagnostic teleport; only in fixed mode, not a gameplay path.
     * No autonomous radius restriction on a deliberate placement. */
    public boolean placeFixed(Vec2 point,Vec2 owner,Ground ground){
        if(movementEnabled||point==null||owner==null||ground==null||!ground.canOccupy(point))return false;
        position=point;previousOwner=owner;ownerDirection=new Vec2(0,0);motionMemory=0;
        Vec2 d=point.minus(owner);if(d.length()>.05)retreatDirection=d.unit();
        moving=false;idle();visible=true;return true;
    }
    public boolean movementEnabled(){return movementEnabled;}
    public boolean blocked(){return blocked;}
    public boolean hasPosition() { return position != null; }
    public Vec2 position() { return position; }

    /** Optional explicit initial placement, used by experimental camera backends.
     *  Never changes an existing companion or bypasses the approved spawn range.
     */
    public boolean spawnAt(Vec2 owner, Vec2 point, Ground ground) {
        if (position != null || owner == null || point == null || ground == null) return false;
        double d=point.distance(owner);
        if(d<PetTuning.PREFERRED_MIN || d>PetTuning.PREFERRED_MAX || !ground.canOccupy(point)) return false;
        position=point;
        idle();
        previousOwner=owner;
        retreatDirection=point.minus(owner).unit();
        visible=true;
        return true;
    }

    /** Re-express state in a new anchor coordinate frame, without changing its world position. */
    public void rebase(UnaryOperator<Vec2> transform) {
        if (position == null) return;
        Vec2 forward = transform.apply(position.plus(Vec2.polar(heading,1)));
        Vec2 retreat=transform.apply(position.plus(retreatDirection));
        Vec2 motion=transform.apply(position.plus(ownerDirection));
        position = transform.apply(position);
        Vec2 direction = forward.minus(position);
        if (direction.length() > 1e-6) heading = Math.atan2(direction.x(), direction.z());
        if (destination != null) destination = transform.apply(destination);
        if(detour!=null)detour=transform.apply(detour);
        if(previousOwner!=null)previousOwner=transform.apply(previousOwner);
        retreatDirection=retreat.minus(position).unit();
        ownerDirection=motion.minus(position).unit();
    }

    /** A null owner or ground means no reliable local reference. No state time advances. */
    public Snapshot tick(double deltaSeconds, Vec2 owner, Ground ground) {
        if (owner == null || ground == null || !Double.isFinite(deltaSeconds) || deltaSeconds < 0) {
            suspend(); return snapshot();
        }
        double dt = Math.min(deltaSeconds, PetTuning.MAX_STEP_SECONDS);
        if (position == null) {
            position = choose(owner, ground, PetTuning.PREFERRED_MIN, PetTuning.PREFERRED_MAX);
            if (position == null) { suspend(); return snapshot(); }
            idle();
        }
        if (!ground.supports(position)) { suspend(); return snapshot(); }
        age += dt;
        // Fixed mode is an explicit test override: owner motion cannot move the pet.
        // Ground tracking and camera projection still operate normally.
        if(!movementEnabled){
            previousOwner=owner;moving=false;phase=0;state=State.IDLE;
            visible=true;return snapshot();
        }
        blockedRetry=Math.max(0,blockedRetry-dt);
        if(!ground.canOccupy(position)){
            // New obstacle evidence may overlap the existing anchor. Hold it rather than
            // teleport through an obstacle, and retry once the estimate is cleared.
            moving=false;phase=0;blocked=true;visible=PersonalSpace.visible(position,owner);
            return snapshot();
        }
        double distance = position.distance(owner);
        Vec2 outward=position.minus(owner);
        if(outward.length()>.05)retreatDirection=outward.unit();
        Vec2 delta=previousOwner==null?new Vec2(0,0):owner.minus(previousOwner);
        previousOwner=owner;
        // Hold the measured direction briefly between step events instead of alternating
        // sprint/stop on every gap in the step detector.
        if(delta.length()>.008){ownerDirection=delta.unit();motionMemory=.55;}
        else motionMemory=Math.max(0,motionMemory-dt);
        double radial=ownerDirection.x()*retreatDirection.x()+ownerDirection.z()*retreatDirection.z();
        ownerLeaving=motionMemory>0&&radial<-.20;
        ownerApproaching=motionMemory>0&&radial>.35;
        if(distance<PetTuning.PERSONAL_SPACE||(ownerApproaching&&distance<PetTuning.ANTICIPATE_RETREAT))retreating=true;
        if(retreating&&distance>=PetTuning.RELEASE_AT&&(!ownerApproaching||distance>=PetTuning.RELEASE_AT+.12))idle();
        if (distance >= PetTuning.CATCH_AT || (ownerLeaving&&distance>=PetTuning.ANTICIPATE_FOLLOW) || retreating) {
            if(state!=State.CATCH_UP){state=State.CATCH_UP;destination=null;detour=null;blockedRetry=0;phase=0;deepRest=false;}
        } else if (state == State.CATCH_UP && distance >= PetTuning.PERSONAL_SPACE && distance <= PetTuning.RELEASE_AT && (!ownerLeaving||distance<=PetTuning.RELEASE_AT-.12)) idle();
        moving = false;
        if (state == State.CATCH_UP) {
            // If the owner overtakes us, retreat radially instead of walking through them.
            double goal=retreating?PetTuning.RELEASE_AT+.22:PetTuning.RELEASE_AT-.025;
            Vec2 route=retreatDirection;
            if(retreating&&ownerApproaching&&distance>=PetTuning.PERSONAL_SPACE){
                // When directly in front of a walking owner, move toward a side.
                // Keep the side consistent with the existing position; at exact alignment choose right.
                Vec2 side=new Vec2(-ownerDirection.z(),ownerDirection.x());
                if(side.x()*route.x()+side.z()*route.z()<0)side=side.times(-1);
                Vec2 candidate=route.plus(side.times(.85)).unit();
                Vec2 target=owner.plus(candidate.times(goal));
                if(PersonalSpace.allows(position,target,owner)&&ground.supportsSegment(position,target))route=candidate;
            }
            destination=owner.plus(route.times(goal));
            if(blockedRetry<=0)move(dt,owner,ground,true);
        } else if (state == State.WANDER) {
            if (destination == null || destination.distance(owner) > PetTuning.PREFERRED_MAX
                    || destination.distance(owner)<PetTuning.PERSONAL_SPACE
                    || !PersonalSpace.allows(position,destination,owner)
                    || !ground.canOccupy(destination)) {idle();blocked=true;}
            else if (position.distance(destination) < .035) idle();
            else move(dt, owner, ground, false);
        } else {
            remaining -= dt;
            if (remaining <= 0) {
                if (state == State.REST) idle();
                else if (random.nextDouble() < .28) {
                    state = State.REST; deepRest = random.nextBoolean(); remaining = 3 + random.nextDouble()*5;
                } else {
                    destination = chooseNearby(owner,ground);
                    if (destination == null) {idle();blocked=true;remaining=3+random.nextDouble()*4;}
                    else { state = State.WANDER; phase = 0; blocked=false; }
                }
            }
        }
        if (!moving) phase = 0;
        // Never hide the pet just because it fell behind. Keep catching up visibly.
        // Only unavoidable proximity overlap (or invalid tracking/ground) can suppress drawing.
        visible=PersonalSpace.visible(position,owner);
        return snapshot();
    }
    private void idle() {
        state = State.IDLE; destination = null; phase = 0; deepRest = false; retreating=false; detour=null; blockedRetry=0; blocked=false; remaining = 2.6 + random.nextDouble()*2.6;
    }
    private Vec2 choose(Vec2 owner, Ground ground, double min, double max) {
        for (int i=0; i<32; i++) {
            double r = Math.sqrt(min*min + random.nextDouble()*(max*max-min*min));
            Vec2 p = owner.plus(Vec2.polar(random.nextDouble()*Math.PI*2,r));
            if (ground.canOccupy(p)) return p;
        }
        return null;
    }
    private Vec2 chooseNearby(Vec2 owner,Ground ground){
        for(int i=0;i<36;i++){
            Vec2 candidate=position.plus(Vec2.polar(random.nextDouble()*Math.PI*2,.16+random.nextDouble()*(PetTuning.WANDER_MAX_DISTANCE-.16)));
            double d=candidate.distance(owner);
            if(d>=PetTuning.PREFERRED_MIN&&d<=PetTuning.PREFERRED_MAX
                &&(position.distance(owner)>PetTuning.PREFERRED_MAX||d>=position.distance(owner)-.16)
                &&PersonalSpace.allows(position,candidate,owner)
                &&ground.supportsSegment(position,candidate))return candidate;
        }
        return null;
    }
    private void move(double dt, Vec2 owner, Ground ground, boolean fast) {
        if (destination == null || dt <= 0) return;
        Vec2 goal=destination;
        double speed = fast ? PetTuning.FAST_SPEED : PetTuning.NORMAL_SPEED;
        if(fast&&!retreating&&!ownerLeaving&&position.distance(owner)>=PetTuning.PERSONAL_SPACE&&position.distance(owner)<PetTuning.RELEASE_AT+.22)
            speed=Math.min(speed,.80);
        // Keep a selected detour for several frames to avoid left/right oscillation.
        if(detour!=null && (!fast||position.distance(detour)<.055||!validRoute(detour,owner,ground)))detour=null;
        Vec2 target=detour==null?goal:detour;
        Vec2 next=advance(target,speed*dt);
        if(next==null){moving=false;blocked=false;detour=null;return;}
        if(!validRoute(next,owner,ground)){
            detour=null;
            if(fast){
                detour=findDetour(goal,owner,ground);
                if(detour!=null)next=advance(detour,speed*dt);
                if(detour==null||next==null||!validRoute(next,owner,ground)){
                    // A blocked catch-up is still a catch-up, not a hop in place.
                    blocked=true;blockedRetry=1.1;return;
                }
            }else{idle();blocked=true;return;}
        }
        Vec2 diff=next.minus(position);
        if(diff.length()<.001){moving=false;blocked=false;return;}
        heading=Math.atan2(diff.x(),diff.z());
        position=next;moving=true;blocked=false;
        phase=(phase+dt/(fast?PetTuning.FAST_PERIOD:PetTuning.NORMAL_PERIOD))%1;
    }
    private Vec2 advance(Vec2 target,double distance){
        Vec2 diff=target.minus(position);double n=diff.length();
        return n<.001?null:position.plus(diff.times(Math.min(1,distance/n)));
    }
    private boolean validRoute(Vec2 next,Vec2 owner,Ground ground){
        double before=position.distance(owner),after=next.distance(owner);
        if(after>PetTuning.RADIUS&&after>=before-1e-8)return false;
        return PersonalSpace.allows(position,next,owner)&&ground.supportsSegment(position,next);
    }
    private Vec2 findDetour(Vec2 goal,Vec2 owner,Ground ground){
        Vec2 dir=goal.minus(position).unit();
        if(dir.length()<.001)return null;
        double angle=Math.atan2(dir.x(),dir.z());
        Vec2 best=null;double score=Double.POSITIVE_INFINITY;
        // Short local bypass, not a global map/pathfinder. Prefer progress and keep
        // the complete footprint on walkable ground. If none fits, wait calmly.
        for(double length:new double[]{.55,.32,.18}){
            for(double offset:new double[]{35,-35,65,-65,90,-90}){
                Vec2 p=position.plus(Vec2.polar(angle+Math.toRadians(offset),length));
                if(!validRoute(p,owner,ground))continue;
                double cost=p.distance(goal)+.25*Math.abs(offset)/90;
                if(cost<score){score=cost;best=p;}
            }
        }
        return best;
    }
    public Snapshot snapshot() {
        return new Snapshot(position,state,heading,age,phase,moving,deepRest,visible && position != null);
    }
}
