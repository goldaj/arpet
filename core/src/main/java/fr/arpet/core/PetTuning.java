package fr.arpet.core;

/** Product constants are separated from provisional animation/movement tuning. */
public final class PetTuning {
    private PetTuning() {}
    public static final double DIAMETER = .48;
    public static final double RADIUS = 3.0;
    public static final double PREFERRED_MIN = .7;
    public static final double PREFERRED_MAX = 2.0;
    public static final double CATCH_AT = 2.5;
    public static final double RELEASE_AT = 1.5;
    // Experimental defaults, not acceptance thresholds; tune on the Pixel.
    public static final double NORMAL_SPEED = .72;
    public static final double FAST_SPEED = 2.6;
    public static final double NORMAL_PERIOD = .48;
    public static final double FAST_PERIOD = .32;
    public static final double NORMAL_HEIGHT = .09;
    public static final double FAST_HEIGHT = .14;
    public static final double MAX_STEP_SECONDS = .10;
}
