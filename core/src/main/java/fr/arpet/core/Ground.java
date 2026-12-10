package fr.arpet.core;

@FunctionalInterface
public interface Ground {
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
