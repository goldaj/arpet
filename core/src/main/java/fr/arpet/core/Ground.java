package fr.arpet.core;

@FunctionalInterface
public interface Ground {
    /** Optional local map. A margin exit certifies the whole outward segment,
     * including other obstacles. Normal occupancy checks remain strict. */
    interface Navigation extends Ground {
        enum Shelter { UNDER_TABLE, BY_SEAT }
        record Refuge(Vec2 at, Shelter kind) {}
        default Refuge refuge(Vec2 from,java.util.function.Predicate<Vec2> reachable){return null;}
        default boolean present(Refuge spot){return false;}
        Vec2 marginExit(Vec2 from, java.util.function.Predicate<Vec2> reachable);
        void exitStep(Vec2 position);
        default boolean walking(){return false;}
        default boolean passing(){return false;}
        Vec2 followTarget(Vec2 from, Vec2 owner, double radius, boolean clearing,
                          java.util.function.Predicate<Vec2> reachable);
        /** A landmark to investigate from a distance, never an instruction to walk into it. */
        default Vec2 interest(Vec2 from, Vec2 previous) { return null; }
        /** Metres beyond the normal exclusion margin along the whole proposed step. */
        default double room(Vec2 from, Vec2 to) { return Double.POSITIVE_INFINITY; }
        /** Prefer a place with positive evidence of support over unknown floor. */
        default double familiarity(Vec2 at) { return 0; }
        /** Recent exposure breaks ties among valid destinations only. */
        default double coverage(Vec2 at) { return 0; }
        /** Tie-break admissible paths only. Never grants passage. */
        default double preference(Vec2 from, Vec2 to) { return 0; }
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
