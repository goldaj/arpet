package fr.arpet.core;

@FunctionalInterface
public interface Ground {
    boolean supports(Vec2 point);

    /** Sample the short proposed path. This is not obstacle detection. */
    default boolean supportsSegment(Vec2 from, Vec2 to) {
        int n = Math.max(1, (int)Math.ceil(from.distance(to) / .05));
        for (int i=0; i<=n; i++) {
            if (!supports(from.plus(to.minus(from).times((double)i/n)))) return false;
        }
        return true;
    }
}
