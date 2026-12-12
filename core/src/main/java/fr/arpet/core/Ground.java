package fr.arpet.core;

@FunctionalInterface
public interface Ground {
    /** Optional local map. A margin exit certifies the whole outward segment,
     * including other obstacles. Normal occupancy checks remain strict. */
    interface Navigation extends Ground {
        Vec2 marginExit(Vec2 from, java.util.function.Predicate<Vec2> reachable);
        void exitStep(Vec2 position);
        Vec2 followTarget(Vec2 from, Vec2 owner, java.util.function.Predicate<Vec2> reachable);
    }

    /** Ground tracking/support, independently of any obstacle estimate. */
    boolean supports(Vec2 point);

    /** Clearance for the entire companion footprint, if the backend knows obstacles.
     *  Backends without obstacle information retain their original ground-only behavior.
     */
    default boolean canOccupy(Vec2 point){return supports(point);}

    /** Sample the entire proposed path, including the endpoints. */
    default boolean supportsSegment(Vec2 from, Vec2 to) {
        int n = Math.max(1, (int)Math.ceil(from.distance(to) / .05));
        for (int i=0; i<=n; i++) {
            if (!canOccupy(from.plus(to.minus(from).times((double)i/n)))) return false;
        }
        return true;
    }
}
