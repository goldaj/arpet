package fr.arpet.core;

/** Distances in metres from the walker. A change only affects future decisions. */
public record RoamRange(double metres) {
    public static final double MIN = 1.5, MAX = 6, STEP = .25;
    public static final int LAST = (int)((MAX-MIN)/STEP);
    public static final RoamRange DEFAULT = new RoamRange(PetTuning.RADIUS);

    public RoamRange {
        if (!Double.isFinite(metres)) metres=PetTuning.RADIUS;
        metres=Math.max(MIN,Math.min(MAX,metres));
    }

    public static RoamRange at(int index) { return new RoamRange(MIN + STEP*index); }
    public int index() { return (int)Math.round((metres-MIN)/STEP); }
    public double follow() { return metres - Math.min(.25, .12 + .26*(metres-MIN)); }
    public double anticipate() { return Math.max(1.24, follow() - .30); }
    public double settle() { return Math.min(2.35, 1.25 + .32*(metres-2)); }
    public double preferred() { return follow() - .10; }
    public double initial() { return Math.min(PetTuning.PREFERRED_MAX,preferred()); }
    /** A wider user-selected ring can accommodate a shallower camera.
     * Leave room to stop before the follow threshold. */
    public double framed() { return Math.min(4.0,preferred()); }
    public double stride() { return Math.min(1.42,PetTuning.WANDER_MAX_DISTANCE+.22*Math.max(0,metres-2)); }
}
