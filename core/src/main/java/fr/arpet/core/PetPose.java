package fr.arpet.core;

/** Visual pose only. All positions used by navigation stay on the floor plane. */
public record PetPose(double elevation, double horizontalScale, double verticalScale, double eyeOpen) {
    public static PetPose from(PetController.Snapshot s) {
        return s.pose();
    }

    /** Synthetic preview, using exactly the same sampling function as live movement. */
    static PetPose preview(PetController.State state, double age, double phase, boolean moving, boolean deep) {
        double height = state == PetController.State.CATCH_UP ? PetTuning.FAST_HEIGHT : PetTuning.NORMAL_HEIGHT;
        double rest = state == PetController.State.REST ? (deep ? .39 : .21) : 0;
        return sample(age, phase, moving ? height : 0, rest, 0);
    }

    static PetPose sample(double age, double phase, double apex, double rest, double landing) {
        double wave = 4 * phase * (1 - phase);
        double breathing = .014 * Math.sin(2.16 * age + .38 * Math.sin(.61 * age))
                         + .003 * Math.sin(4.32 * age + .5);
        // Keep the planted volume stable. The chest inflates a little more than the sides.
        double stretch = .08 * wave * (apex / PetTuning.FAST_HEIGHT);
        double sy = 1 - rest + breathing + stretch - .08 * landing;
        double sx = (1 + .009 * Math.sin(2.16 * age + .38 * Math.sin(.61 * age) - .2)) / Math.sqrt(sy);
        double open = blink(age) * (1 - smooth((rest - .21) / .17));
        return new PetPose(apex * wave, sx, sy, open);
    }

    // Deterministic independent clock, so a blink never changes the random walk.
    private static double blink(double age) {
        double t = age % 19.2;
        if (t >= 14.8) t -= 14.8;
        else if (t >= 11.6) t -= 11.6;
        else if (t >= 6.7) t -= 6.7;
        else if (t >= 4.0) t -= 4.0;
        if (t < .070) return 1 - smooth(t / .070);
        if (t < .090) return 0;
        return smooth((t - .090) / .110);
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
}
