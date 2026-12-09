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
    private Vec2 previousOwner;
    private Vec2 ownerDirection=new Vec2(0,0);
    private double motionMemory;
    private Vec2 retreatDirection=new Vec2(0,1);
    private State state = State.IDLE;
    private double heading, age, phase, remaining;
    private boolean deepRest, visible, moving, retreating, ownerLeaving, ownerApproaching;

    public PetController(Random random) { this.random = Objects.requireNonNull(random); }
    public void reset() {
        position = destination = previousOwner = null;
        retreatDirection=new Vec2(0,1);ownerDirection=new Vec2(0,0);motionMemory=0;
        state = State.IDLE; heading = age = phase = remaining = 0;
        deepRest = visible = moving = retreating = ownerLeaving = ownerApproaching = false;
    }
    public void suspend() { visible = false; moving = false; }
    public boolean hasPosition() { return position != null; }
    public Vec2 position() { return position; }

    /** Optional explicit initial placement, used by experimental camera backends.
     *  Never changes an existing companion or bypasses the approved spawn range.
     */
    public boolean spawnAt(Vec2 owner, Vec2 point, Ground ground) {
        if (position != null || owner == null || point == null || ground == null) return false;
        double d=point.distance(owner);
        if(d<PetTuning.PREFERRED_MIN || d>PetTuning.PREFERRED_MAX || !ground.supports(point)) return false;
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
            if(state!=State.CATCH_UP){state=State.CATCH_UP;destination=null;phase=0;deepRest=false;}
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
            move(dt,owner,ground,true);
        } else if (state == State.WANDER) {
            if (destination == null || destination.distance(owner) > PetTuning.PREFERRED_MAX
                    || destination.distance(owner)<PetTuning.PERSONAL_SPACE
                    || !PersonalSpace.allows(position,destination,owner)
                    || !ground.supports(destination)) idle();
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
                    if (destination == null) idle();
                    else { state = State.WANDER; phase = 0; }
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
        state = State.IDLE; destination = null; phase = 0; deepRest = false; retreating=false; remaining = 2.6 + random.nextDouble()*2.6;
    }
    private Vec2 choose(Vec2 owner, Ground ground, double min, double max) {
        for (int i=0; i<32; i++) {
            double r = Math.sqrt(min*min + random.nextDouble()*(max*max-min*min));
            Vec2 p = owner.plus(Vec2.polar(random.nextDouble()*Math.PI*2,r));
            if (ground.supports(p)) return p;
        }
        return null;
    }
    private Vec2 chooseNearby(Vec2 owner,Ground ground){
        for(int i=0;i<36;i++){
            Vec2 candidate=position.plus(Vec2.polar(random.nextDouble()*Math.PI*2,.24+random.nextDouble()*(PetTuning.WANDER_MAX_DISTANCE-.24)));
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
        Vec2 diff = destination.minus(position);
        double length = diff.length();
        if (length < .001) return;
        double speed = fast ? PetTuning.FAST_SPEED : PetTuning.NORMAL_SPEED;
        if(fast&&!retreating&&!ownerLeaving&&position.distance(owner)>=PetTuning.PERSONAL_SPACE&&position.distance(owner)<PetTuning.RELEASE_AT+.22)
            speed=Math.min(speed,.80);
        Vec2 next = position.plus(diff.times(Math.min(1, speed*dt/length)));
        // A moving owner may temporarily put us outside; never make that distance worse.
        double before = position.distance(owner), after = next.distance(owner);
        if (after > PetTuning.RADIUS && after >= before) return;
        if (!PersonalSpace.allows(position,next,owner)) { if(!fast)idle(); return; }
        if (!ground.supportsSegment(position,next)) {
            if (!fast) idle();
            return;
        }
        heading = Math.atan2(diff.x(), diff.z());
        position = next; moving = true;
        phase = (phase + dt/(fast ? PetTuning.FAST_PERIOD : PetTuning.NORMAL_PERIOD)) % 1;
    }
    public Snapshot snapshot() {
        return new Snapshot(position,state,heading,age,phase,moving,deepRest,visible && position != null);
    }
}
