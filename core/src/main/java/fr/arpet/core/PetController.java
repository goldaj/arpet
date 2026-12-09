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
    private State state = State.IDLE;
    private double heading, age, phase, remaining;
    private boolean deepRest, visible, moving;

    public PetController(Random random) { this.random = Objects.requireNonNull(random); }
    public void reset() {
        position = destination = null;
        state = State.IDLE; heading = age = phase = remaining = 0;
        deepRest = visible = moving = false;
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
        visible=true;
        return true;
    }

    /** Re-express state in a new anchor coordinate frame, without changing its world position. */
    public void rebase(UnaryOperator<Vec2> transform) {
        if (position == null) return;
        Vec2 forward = transform.apply(position.plus(Vec2.polar(heading,1)));
        position = transform.apply(position);
        Vec2 direction = forward.minus(position);
        if (direction.length() > 1e-6) heading = Math.atan2(direction.x(), direction.z());
        if (destination != null) destination = transform.apply(destination);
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
        visible = true;
        age += dt;
        double distance = position.distance(owner);
        if (distance >= PetTuning.CATCH_AT && state != State.CATCH_UP) {
            state = State.CATCH_UP; destination = null; phase = 0; deepRest = false;
        } else if (state == State.CATCH_UP && distance <= PetTuning.RELEASE_AT) idle();
        moving = false;
        if (state == State.CATCH_UP) {
            Vec2 direction = position.minus(owner).unit();
            destination = owner.plus(direction.times(PetTuning.RELEASE_AT - .04));
            move(dt, owner, ground, true);
        } else if (state == State.WANDER) {
            if (destination == null || destination.distance(owner) > PetTuning.RADIUS
                    || !ground.supports(destination)) idle();
            else if (position.distance(destination) < .035) idle();
            else move(dt, owner, ground, false);
        } else {
            remaining -= dt;
            if (remaining <= 0) {
                if (state == State.REST) idle();
                else if (random.nextDouble() < .28) {
                    state = State.REST; deepRest = random.nextBoolean(); remaining = 2 + random.nextDouble()*4;
                } else {
                    destination = choose(owner, ground, PetTuning.PREFERRED_MIN, PetTuning.PREFERRED_MAX);
                    if (destination == null) idle();
                    else { state = State.WANDER; phase = 0; }
                }
            }
        }
        if (!moving) phase = 0;
        return snapshot();
    }
    private void idle() {
        state = State.IDLE; destination = null; phase = 0; deepRest = false; remaining = 1 + random.nextDouble()*2;
    }
    private Vec2 choose(Vec2 owner, Ground ground, double min, double max) {
        for (int i=0; i<32; i++) {
            double r = Math.sqrt(min*min + random.nextDouble()*(max*max-min*min));
            Vec2 p = owner.plus(Vec2.polar(random.nextDouble()*Math.PI*2,r));
            if (ground.supports(p)) return p;
        }
        return null;
    }
    private void move(double dt, Vec2 owner, Ground ground, boolean fast) {
        if (destination == null || dt <= 0) return;
        Vec2 diff = destination.minus(position);
        double length = diff.length();
        if (length < .001) return;
        double speed = fast ? PetTuning.FAST_SPEED : PetTuning.NORMAL_SPEED;
        Vec2 next = position.plus(diff.times(Math.min(1, speed*dt/length)));
        // A moving owner may temporarily put us outside; never make that distance worse.
        double before = position.distance(owner), after = next.distance(owner);
        if (after > PetTuning.RADIUS && after >= before) return;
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
