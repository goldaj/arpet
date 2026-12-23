package fr.arpet.core;

/** Product constants are separated from provisional animation/movement tuning. */
public final class PetTuning {
    private PetTuning() {}
    public static final double DIAMETER = .48;
    public static final double RADIUS = 2.0;
    public static final double PREFERRED_MIN = .90;
    public static final double PREFERRED_MAX = 1.65;
    public static final double CATCH_AT = 1.75;
    public static final double RELEASE_AT = 1.25;
    // Conservative centre-to-centre personal space. Includes the 48 cm avatar's radius.
    public static final double PERSONAL_SPACE = .90;
    // Hide only the unavoidable overlap of the pet and the owner's estimated footprint.
    // The wider navigation clearance still applies to every voluntary segment.
    public static final double OVERLAP_RADIUS = DIAMETER / 2 + .12;
    public static final double ANTICIPATE_RETREAT = 1.25;
    public static final double ANTICIPATE_FOLLOW = 1.45;
    public static final double WANDER_MAX_DISTANCE = .80;
    // Experimental defaults, not acceptance thresholds; tune on the Pixel.
    public static final double NORMAL_SPEED = .45;
    public static final double FAST_SPEED = 2.25;
    public static final double NORMAL_PERIOD = .95;
    public static final double FAST_PERIOD = .75;
    public static final double NORMAL_HEIGHT = .11;
    public static final double FAST_HEIGHT = .16;
    public static final double MAX_STEP_SECONDS = .10;
}
