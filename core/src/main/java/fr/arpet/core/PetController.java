package fr.arpet.core;

import java.util.Objects;
import java.util.Random;
import java.util.function.UnaryOperator;

public final class PetController {
    public enum State { IDLE, WANDER, CATCH_UP, REST }

    /** Heading is always in the local world, including when the companion is stationary.
     * moving refers to horizontal travel, not the final landing of a hop.
     */
    public record Snapshot(Vec2 position, State state, double heading, double age,
                           double phase, boolean moving, boolean deepRest, boolean visible,
                           boolean proximityHidden, PetPose pose) {
        /** Isolated simulation previews can still request a specific animation phase. */
        public Snapshot(Vec2 position, State state, double heading, double age,
                        double phase, boolean moving, boolean deepRest, boolean visible) {
            this(position, state, heading, age, phase, moving, deepRest, visible, false,
                    PetPose.preview(state, age, phase, moving, deepRest));
        }
    }

    private static final Vec2 ZERO = new Vec2(0, 0);
    private static final double LOOK_AHEAD = .65;
    private static final double[] BYPASS_LENGTHS = {.55, .32, .18};
    private static final double[] BYPASS_ANGLES = {35, 50, 60, 72, 80, 85, 88, 90};
    private final Random random;
    private final PetMotion motion = new PetMotion();
    private final Attention attention = new Attention();
    private RoamRange range = RoamRange.DEFAULT;
    private Vec2 discovery, lastDiscovery, previousStop;
    private double nextLook, lastSpeed, lastWalk;
    private int discoveries, diversions;
    private Ground.Navigation.Refuge refuge;
    private double nextRefuge;
    private int visits;
    private Vec2 position, destination, previousOwner, detour;
    private Vec2 ownerVelocity = ZERO, retreatDirection = new Vec2(0, 1);
    private double blockedRetry, motionMemory, travelTime;
    private int bypassSide;
    private boolean called;
    private boolean movementEnabled = true, blocked, proximityHidden, waitingOnMap;
    private State state = State.IDLE;
    private double heading, age, remaining;
    private boolean deepRest, visible, moving, retreating, ownerLeaving, ownerApproaching;

    public PetController(Random random) { this.random = Objects.requireNonNull(random); }

    public RoamRange range() { return range; }
    public Attention attention() { return attention; }
    public int discoveries() { return discoveries; }
    public int diversions() { return diversions; }
    public Ground.Navigation.Refuge refuge() { return refuge; }
    public int visits() { return visits; }
    public double speed() { return moving ? lastSpeed : 0; }
    public void range(RoamRange value) {
        if (range.equals(value)) return;
        range=Objects.requireNonNull(value);
        blockedRetry=0;
        detour=null;
        // The current position may be outside the new radius. Navigation
        // will bring it back only along a reachable path on subsequent ticks.
    }

    public void reset() {
        position = destination = previousOwner = detour = null;
        called = false;
        blockedRetry = motionMemory = travelTime = 0;
        blocked = proximityHidden = waitingOnMap = false;
        retreatDirection = new Vec2(0, 1);
        ownerVelocity = ZERO;
        bypassSide = 0;
        state = State.IDLE;
        heading = age = remaining = 0;
        deepRest = visible = moving = retreating = ownerLeaving = ownerApproaching = false;
        previousStop=lastDiscovery=discovery=null;
        lastWalk=nextLook=lastSpeed=0;
        discoveries=diversions=0;
        visits=0;refuge=null;nextRefuge=0;
        attention.reset(0);
        motion.reset();
    }

    public void suspend() {
        if (called) idle();
        visible = proximityHidden = false;
        previousOwner = null;
        ownerVelocity = ZERO;
        motionMemory = 0;
    }

    /** Fixe captures the current heading. Camera motion must never steer the body in this mode. */
    public void setMovementEnabled(boolean enabled) {
        if (movementEnabled == enabled) return;
        movementEnabled = enabled;
        attention.reset(age);
        nextLook=age;discovery=null;
        previousOwner = null;
        motionMemory = 0;
        ownerVelocity = ZERO;
        moving = false;
        if (!enabled && proximityHidden) {
            proximityHidden = false;
            visible = true;
        }
        idle();
    }

    /** The only deliberate teleport is a diagnostic placement in fixed mode. */
    public boolean placeFixed(Vec2 point, Vec2 owner, Ground ground) {
        if (movementEnabled || point == null || owner == null || ground == null || !ground.canOccupy(point)) return false;
        place(point, owner);
        return true;
    }

    private void place(Vec2 point, Vec2 owner) {
        attention.reset(age);
        lastWalk=age;
        position = point;
        previousOwner = owner;
        ownerVelocity = ZERO;
        motionMemory = 0;
        Vec2 d = point.minus(owner);
        if (d.length() > .001) {
            retreatDirection = d.unit();
            heading = Math.atan2(-d.x(), -d.z());
        }
        moving = proximityHidden = false;
        idle();
        visible = true;
    }

    public boolean movementEnabled() { return movementEnabled; }
    /** Return by walking towards an admissible point in the owner's view.
     * No ability to cross a wall, change a fixed anchor or move the owner. */
    public boolean call(Vec2 owner, Vec2 aim, Ground ground) {
        if (!movementEnabled || position == null || owner == null || aim == null || ground == null
                || !ground.canOccupy(position)) return false;
        Vec2 direction = aim.minus(owner);
        if (direction.length() < .05) direction = position.minus(owner);
        if (direction.length() < .05) return false;
        double angle = Math.atan2(direction.x(), direction.z());
        for (double offset : new double[]{0, .24, -.24, .45, -.45, .68, -.68}) {
            Vec2 point = owner.plus(Vec2.polar(angle + offset, 1.08));
            if (!validRoute(point, owner, ground)) continue;
            idle();
            if (point.distance(position) < .055 || position.distance(owner) < 1.08) return true;
            destination = point;
            state = State.WANDER;
            called = true;
            return true;
        }
        return false;
    }

    /** Interrupt the invitation before playing. Whenever the owner steps
     * through the position the usual personal-space logic retains priority. */
    public void attend() {
        if (movementEnabled && position != null) idle();
    }

    public boolean called() { return called; }
    public boolean blocked() { return blocked; }
    public Vec2 waypoint() { return detour == null ? destination : detour; }
    public boolean hasPosition() { return position != null; }
    public Vec2 position() { return position; }

    /** Initial placement never overrides an existing companion. */
    public boolean spawnAt(Vec2 owner, Vec2 point, Ground ground) {
        if (position != null || owner == null || point == null || ground == null) return false;
        double d = point.distance(owner);
        if (d < PetTuning.PREFERRED_MIN || d > range.initial() || !ground.canOccupy(point)) return false;
        place(point, owner);
        return true;
    }

    /** Explicit Libre placement. Validate before mutating any state so a
     * missing or obstructed ray never erases a live companion. */
    public boolean placeFree(Vec2 owner, Vec2 point, Ground ground) {
        if (!movementEnabled || owner == null || point == null || ground == null) return false;
        double d = point.distance(owner);
        if (!(d >= PetTuning.PREFERRED_MIN && d <= range.framed()) || !ground.canOccupy(point)) return false;
        reset();
        place(point, owner);
        return true;
    }

    /** Re-express state in a new anchor coordinate frame, without changing its world position. */
    public void rebase(UnaryOperator<Vec2> transform) {
        if (position == null) return;
        if(refuge!=null)refuge=new Ground.Navigation.Refuge(transform.apply(refuge.at()),refuge.kind());
        Vec2 forward = transform.apply(position.plus(Vec2.polar(heading, 1)));
        Vec2 retreat = transform.apply(position.plus(retreatDirection));
        Vec2 velocity = transform.apply(position.plus(ownerVelocity));
        position = transform.apply(position);
        Vec2 direction = forward.minus(position);
        if (direction.length() > 1e-6) heading = Math.atan2(direction.x(), direction.z());
        if (destination != null) destination = transform.apply(destination);
        if (detour != null) detour = transform.apply(detour);
        if (previousOwner != null) previousOwner = transform.apply(previousOwner);
        if (previousStop != null) previousStop = transform.apply(previousStop);
        if (lastDiscovery != null) lastDiscovery = transform.apply(lastDiscovery);
        discovery=null;nextLook=age;attention.interrupt();
        retreatDirection = retreat.minus(position).unit();
        ownerVelocity = velocity.minus(position);
    }

    /** A null owner or ground means no reliable local reference. No state time advances. */
    public Snapshot tick(double deltaSeconds, Vec2 owner, Ground ground) {
        return tick(deltaSeconds, owner, ground, false);
    }

    /** A close observer can approach a settled pet without triggering a
     * retreat. This is a pause, never permission to walk through the owner. */
    public Snapshot tick(double deltaSeconds, Vec2 owner, Ground ground, boolean visiting) {
        return tick(deltaSeconds,owner,ground,visiting,false);
    }

    public Snapshot tick(double deltaSeconds, Vec2 owner, Ground ground, boolean visiting, boolean invited) {
        if (owner == null || ground == null || !Double.isFinite(deltaSeconds) || deltaSeconds < 0) {
            suspend();
            return snapshot();
        }
        double dt = Math.min(deltaSeconds, PetTuning.MAX_STEP_SECONDS);
        if (position == null) {
            Vec2 point = choose(owner, ground, PetTuning.PREFERRED_MIN, range.initial());
            if (point == null) { suspend(); return snapshot(); }
            place(point, owner);
        }
        if (!ground.supports(position)) { suspend(); return snapshot(); }
        // A repeated camera timestamp cannot start or interrupt an animation.
        if (dt > 0) {
            age += dt;
            moving = false;
            if (movementEnabled) {
                updateOwner(dt, owner);
                double clearance = position.distance(owner);
                if (age>=nextLook) {
                    discovery=ground instanceof Ground.Navigation map?map.interest(position,lastDiscovery):null;
                    nextLook=age+1.6;
                }
                boolean walking=ground instanceof Ground.Navigation map && map.walking();
                if (((visiting&&!walking)||invited) && !called && clearance >= .58 && clearance < range.follow() && ground.canOccupy(position)) {
                    if (state == State.CATCH_UP || state == State.WANDER || blocked) idle();
                    remaining = Math.max(remaining, 1.4);
                } else navigate(dt, owner, ground);
            }
            boolean steering=moving || (state==State.WANDER&&!blocked);
            Vec2 look=attention.advance(age,dt,position,heading,owner,movementEnabled,steering,
                    state==State.REST,visiting,invited,discovery);
            if (movementEnabled && !moving && look!=null && look.length()>.05) {
                turnTowards(look,dt,attention.focus()==Attention.Focus.USER?2.45:1.55);
            }
            motion.advance(dt, state, deepRest, moving, travelTime);
        }
        proximityHidden = movementEnabled && !PersonalSpace.visible(position, owner);
        visible = !proximityHidden;
        return snapshot();
    }

    private void updateOwner(double dt, Vec2 owner) {
        Vec2 outward = position.minus(owner);
        if (outward.length() > .05) retreatDirection = outward.unit();
        Vec2 delta = previousOwner == null ? ZERO : owner.minus(previousOwner);
        previousOwner = owner;
        // A time-based low-pass estimates velocity without an FPS-dependent threshold.
        double blend = 1 - Math.exp(-dt / .13);
        Vec2 velocity = delta.times(1 / dt);
        if (velocity.length() > 4) velocity = velocity.unit().times(4);
        ownerVelocity = ownerVelocity.times(1 - blend).plus(velocity.times(blend));
        if (ownerVelocity.length() > .16) motionMemory = .23;
        else motionMemory = Math.max(0, motionMemory - dt);
        Vec2 direction = ownerVelocity.unit();
        double radial = direction.x() * retreatDirection.x() + direction.z() * retreatDirection.z();
        ownerLeaving = motionMemory > 0 && radial < -.20;
        ownerApproaching = motionMemory > 0 && radial > .35;
    }

    private void navigate(double dt, Vec2 owner, Ground ground) {
        blockedRetry = Math.max(0, blockedRetry - dt);
        if(refuge!=null&&(!(ground instanceof Ground.Navigation navigation)||!navigation.present(refuge))){
            // Withdraw an invitation on loss of evidence. A resting companion
            // is already on the ground, so no change of position is needed.
            if(state==State.WANDER)idle();
            refuge=null;
        }
        if (!ground.canOccupy(position)) {
            blocked = true;
            detour = null;
            if (ground instanceof Ground.Navigation map) {
                waitingOnMap = true;
                leaveMargin(dt, owner, map);
            }
            return;
        }
        if (waitingOnMap) {
            waitingOnMap = blocked = false;
            blockedRetry = 0;
        }
        double distance = position.distance(owner);
        // A confirmed run of steps can close the remaining gap before the
        // next bound. Check the walker's swept path, not just speed. A hand
        // reaching toward a stationary pet must not start this early exit.
        boolean crossing=ownerApproaching&&distance<Math.min(1.52,range.follow())
            &&ground instanceof Ground.Navigation m&&m.walking()
            &&PersonalSpace.segmentDistance(owner,owner.plus(ownerVelocity.times(.36)),position)<PetTuning.PERSONAL_SPACE;
        if (distance < PetTuning.PERSONAL_SPACE || (ownerApproaching && distance < PetTuning.ANTICIPATE_RETREAT)||crossing) {
            if (!retreating) { detour = null; blockedRetry = 0; bypassSide = 0; }
            retreating = true;
        }
        boolean passing=ground instanceof Ground.Navigation navigation && navigation.passing();
        if (retreating && !crossing && distance >= PetTuning.RELEASE_AT && (!ownerApproaching || distance >= PetTuning.RELEASE_AT + .12)) {
            if(passing)retreating=false;
            else idle();
        }
        if (distance >= range.follow() || (ownerLeaving && distance >= range.anticipate()) || retreating) {
            if (state != State.CATCH_UP) {
                called = false;
                refuge = null;
                state = State.CATCH_UP;
                destination = detour = null;
                blockedRetry = 0;
                bypassSide = 0;
                deepRest = false;
            }
        } else if (state == State.CATCH_UP && distance >= PetTuning.PERSONAL_SPACE
                && distance <= range.settle() && !ownerLeaving && !retreating
                && !passing) {
            idle();
        }
        if (state == State.CATCH_UP) {
            // When overtaken, retreat radially until outside the exclusion disk, then sidestep.
            double goal = retreating ? Math.min(PetTuning.RELEASE_AT + .22,range.follow()-.025) : range.settle() - .025;
            Vec2 route = retreatDirection;
            if (retreating && ownerApproaching && distance >= PetTuning.PERSONAL_SPACE) {
                Vec2 side = new Vec2(-ownerVelocity.z(), ownerVelocity.x()).unit();
                if (side.x() * route.x() + side.z() * route.z() < 0) side = side.times(-1);
                Vec2 candidate = route.plus(side.times(.85)).unit();
                Vec2 target = owner.plus(candidate.times(goal));
                if (PersonalSpace.allows(position, target, owner) && ground.supportsSegment(position, target)) route = candidate;
            }
            destination = owner.plus(route.times(goal));
            if (blockedRetry <= 0) {
                Vec2 side = distance>=PetTuning.PERSONAL_SPACE && detour == null && ground instanceof Ground.Navigation map
                    ? map.followTarget(position, owner, range.metres(),retreating,end -> validRoute(end, owner, ground)) : null;
                if (side != null) destination = side;
                move(dt, owner, ground, true, side != null);
            }
        } else if (state == State.WANDER) {
            if (destination == null || destination.distance(owner) > range.preferred()
                    || destination.distance(owner) < PetTuning.PERSONAL_SPACE
                    || !PersonalSpace.allows(position, destination, owner)
                    || !ground.canOccupy(destination)) {
                // A step can make the current wander target unsuitable even
                // when the local map reports an entirely clear passage.
                boolean obstruction = !(ground instanceof Ground.Navigation)
                    || destination != null && !ground.supportsSegment(position, destination);
                idle();
                blocked = obstruction;
            }
            else if (position.distance(destination) < .035) {
                if(refuge!=null&&refuge.at().distance(position)<.055){
                    settleInShelter();
                    return;
                }
                if (discovery!=null && position.distance(discovery)<.88) {
                    lastDiscovery=discovery;discoveries++;attention.interrupt();
                }
                idle();
            }
            else move(dt, owner, ground, false, false);
        } else {
            remaining -= dt;
            if (remaining <= 0) {
                if (state == State.REST) idle();
                else if (random.nextDouble() < .28 && age-lastWalk<10) {
                    state = State.REST;
                    deepRest = random.nextBoolean();
                    remaining = 3 + random.nextDouble() * 5;
                } else {
                    destination = chooseNearby(owner, ground);
                    if (destination == null) {
                        idle();
                        blocked = true;
                        remaining = 3 + random.nextDouble() * 4;
                    } else { state = State.WANDER; blocked = false;lastWalk=age; }
                }
            }
        }
    }

    /** A new observation must never push a resting pet. Wait for a normal
     * movement opportunity, then check an entire route to clear ground even
     * though only a short, walking-speed part of it can run on this tick. */
    private void leaveMargin(double dt, Vec2 owner, Ground.Navigation map) {
        if (blockedRetry > 0) return;
        double d = position.distance(owner);
        if ((state == State.IDLE || state == State.REST)
                && d >= PetTuning.PERSONAL_SPACE && d < range.follow()) {
            remaining -= dt;
            if (remaining > 0) return;
        }
        Vec2 target = map.marginExit(position, end ->
            withinRadius(end, owner) && PersonalSpace.allows(position, end, owner));
        if (target == null) {
            blockedRetry = .25;
            return;
        }
        Vec2 next = advance(target, PetTuning.NORMAL_SPEED * dt);
        if (next == null || !withinRadius(next, owner) || !PersonalSpace.allows(position, next, owner)) return;
        state = State.WANDER;
        deepRest = retreating = false;
        destination = target;
        commitStep(dt, target, next, PetTuning.NORMAL_SPEED, false);
        map.exitStep(position);
    }

    private void idle() {
        called = false;
        refuge = null;
        state = State.IDLE;
        destination = detour = null;
        deepRest = retreating = blocked = waitingOnMap = false;
        blockedRetry = bypassSide = 0;
        remaining = 2.6 + random.nextDouble() * 2.6;
        if(movementEnabled && age-lastWalk>8)remaining*=.54;
    }

    private Vec2 choose(Vec2 owner, Ground ground, double min, double max) {
        for (int i = 0; i < 32; i++) {
            double r = Math.sqrt(min * min + random.nextDouble() * (max * max - min * min));
            Vec2 p = owner.plus(Vec2.polar(random.nextDouble() * Math.PI * 2, r));
            if (ground.canOccupy(p)) return p;
        }
        return null;
    }

    private void settleInShelter(){
        visits++;
        state=State.REST;
        destination=detour=null;
        deepRest=refuge.kind()==Ground.Navigation.Shelter.UNDER_TABLE||random.nextBoolean();
        remaining=4.5+random.nextDouble()*4;
        nextRefuge=age+21+random.nextDouble()*17;
        lastWalk=age;
        attention.interrupt();
    }

    private Vec2 chooseNearby(Vec2 owner, Ground ground) {
        Ground.Navigation map=ground instanceof Ground.Navigation m?m:null;
        if(map!=null&&age>=nextRefuge){
            var spot=map.refuge(position,p->{
                double d=p.distance(owner),length=p.distance(position);
                return d>=PetTuning.PREFERRED_MIN&&d<=range.preferred()&&length>=.08
                    &&length<=Math.min(1.3,1.52*range.stride())&&validRoute(p,owner,ground);
            });
            if(spot!=null){
                previousStop=position;
                refuge=spot;
                nextRefuge=age+6;
                return spot.at();
            }
        }
        Vec2 pick=null;double best=Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 36; i++) {
            Vec2 candidate = position.plus(Vec2.polar(random.nextDouble() * Math.PI * 2,
                    .16 + random.nextDouble() * (range.stride() - .16)));
            double d = candidate.distance(owner);
            if (d >= PetTuning.PREFERRED_MIN && d <= range.preferred()
                    && (position.distance(owner) > range.preferred() || d >= position.distance(owner) - .16)
                    && PersonalSpace.allows(position, candidate, owner)
                    && ground.supportsSegment(position, candidate)) {
                if(map==null)return candidate;
                // Prefer clear passages, new views and the edge of a known object.
                // Never reward crossing an obstacle to get to its other side.
                double novelty=previousStop==null?0:Math.min(.8,candidate.distance(previousStop));
                double room=Math.min(.35,Math.max(0,map.room(position,candidate)));
                double score=.40*novelty+.8*room+.24*map.familiarity(candidate)-.006*i;
                score+=.39*map.coverage(candidate)+map.preference(position,candidate);
                score-=.85*Math.max(0,d-range.anticipate());
                if(discovery!=null&&(lastDiscovery==null||lastDiscovery.distance(discovery)>.40)){
                    score+=1.25*Math.max(0,1-Math.abs(.62-candidate.distance(discovery)));
                }
                if(score>best){pick=candidate;best=score;}
            }
            if(pick!=null&&i>=12)break;
        }
        previousStop=position;
        return pick;
    }

    private void turnTowards(Vec2 direction, double dt, double maxRate) {
        double angle = Math.atan2(direction.x(), direction.z()) - heading;
        double error = Math.atan2(Math.sin(angle), Math.cos(angle));
        double turn = error * (1 - Math.exp(-dt / .14));
        heading += Math.max(-maxRate * dt, Math.min(maxRate * dt, turn));
    }

    private void move(double dt, Vec2 owner, Ground ground, boolean fast, boolean guided) {
        double speed = fast ? PetTuning.FAST_SPEED : PetTuning.NORMAL_SPEED;
        if (fast && !guided && !retreating && !ownerLeaving && position.distance(owner) < range.settle() + .22) speed = .80;
        // Look a physical distance ahead, not one frame. Commit to the chosen side
        // until its waypoint is reached or new evidence makes the route invalid.
        if (detour != null && (position.distance(detour) < .001 || !validRoute(detour, owner, ground))) detour = null;
        if (detour == null) {
            Vec2 ahead = advance(destination, Math.max(LOOK_AHEAD, speed*.48));
            if (ahead == null) { blocked = false; return; }
            if (!validRoute(ahead, owner, ground)) {
                if (fast) detour = findDetour(destination, owner, ground);
                else if (ground instanceof Ground.Navigation) detour = around(destination,owner,ground);
                if(detour!=null)diversions++;
                if (detour == null) {
                    if (fast) blockedRetry = .45;
                    else idle();
                    blocked = true;
                    return;
                }
            } else bypassSide = 0;
        }
        Vec2 target = detour == null ? destination : detour;
        if(!fast && !called && ground instanceof Ground.Navigation){
            // Orient before setting off. Avoid making a sideways hop while
            // the turn is still catching up with a newly chosen waypoint.
            Vec2 toward=target.minus(position);
            if(toward.length()>.05 && Math.cos(Math.atan2(toward.x(),toward.z())-heading)<.65){
                turnTowards(toward,dt,4);
                return;
            }
        }
        if (ground instanceof Ground.Navigation map && !retreating) {
            Vec2 future=advance(target,Math.max(.35,speed*.45));
            double margin=future==null?0:map.room(position,future);
            if(margin<.25) speed*=.48+.52*Math.max(0,margin)/.25;
        }
        Vec2 next = advance(target, speed * dt);
        if (next == null || !validRoute(next, owner, ground)) {
            detour = null;
            blocked = true;
            return;
        }
        commitStep(dt, target, next, speed, fast);
    }

    private void commitStep(double dt, Vec2 target, Vec2 next, double speed, boolean fast) {
        Vec2 diff = next.minus(position);
        if (diff.length() < 1e-8) return;
        turnTowards(diff, dt, 4.8);
        travelTime = (position.distance(target) - (fast ? 0 : .035)) / speed;
        if (fast && (ownerLeaving || ownerApproaching)) travelTime = PetTuning.FAST_PERIOD;
        position = next;
        lastSpeed=Math.min(speed,diff.length()/dt);
        moving = true;
        blocked = false;
    }

    private Vec2 advance(Vec2 target, double distance) {
        Vec2 diff = target.minus(position);
        double n = diff.length();
        return n < .001 ? null : position.plus(diff.times(Math.min(1, distance / n)));
    }

    private boolean withinRadius(Vec2 next, Vec2 owner) {
        double before = position.distance(owner), after = next.distance(owner);
        return after <= range.metres() || after < before - 1e-8;
    }
    private boolean validRoute(Vec2 next, Vec2 owner, Ground ground) {
        return withinRadius(next, owner) && PersonalSpace.allows(position, next, owner)
            && ground.supportsSegment(position, next);
    }

    private Vec2 around(Vec2 goal,Vec2 owner,Ground ground){
        Vec2 delta=goal.minus(position);
        if(delta.length()<.10)return null;
        Vec2 side=new Vec2(-delta.z(),delta.x()).unit();
        Vec2 mid=position.plus(delta.times(.5));
        for(double margin:new double[]{.18,.32,.52,.70})for(int sign:new int[]{1,-1}){
            Vec2 waypoint=mid.plus(side.times(margin*sign));
            if(validRoute(waypoint,owner,ground)&&PersonalSpace.allows(waypoint,goal,owner)
                    &&ground.supportsSegment(waypoint,goal))return waypoint;
        }
        return null;
    }

    private Vec2 findDetour(Vec2 goal, Vec2 owner, Ground ground) {
        Vec2 dir = goal.minus(position);
        double angle = Math.atan2(dir.x(), dir.z());
        // A tangent must make net progress, even inside two metres. Otherwise a
        // closed wall can cause endless left/right hops as each waypoint expires.
        double before = position.distance(owner);
        for (double length : BYPASS_LENGTHS) {
            Vec2 best = null;
            double score = Double.POSITIVE_INFINITY;
            int side = 0;
            for (double offset : BYPASS_ANGLES) {
                for (int sign = 1; sign >= -1; sign -= 2) {
                    Vec2 p = position.plus(Vec2.polar(angle + Math.toRadians(sign * offset), length));
                    double progress = before - p.distance(owner);
                    if ((retreating ? -progress : progress) < .003) continue;
                    if (!validRoute(p, owner, ground)) continue;
                    // Reverse only if the other side actually opens the route.
                    // A tiny gain along a solid wall otherwise creates zigzags.
                    boolean reverse = bypassSide != 0 && sign != bypassSide;
                    if (reverse && !ground.supportsSegment(p, goal)) continue;
                    double penalty = reverse ? .30 : 0;
                    double cost = p.distance(goal) + .25 * offset / 90 + penalty;
                    if (ground instanceof Ground.Navigation nav) cost -= .4 * nav.preference(position,p);
                    if (cost < score) { score = cost; best = p; side = sign; }
                }
            }
            if (best != null) { bypassSide = side; return best; }
        }
        return null;
    }

    public Snapshot snapshot() {
        return new Snapshot(position, state, heading, age, motion.phase(), moving, deepRest,
                visible && position != null, proximityHidden, motion.pose(age));
    }
}
