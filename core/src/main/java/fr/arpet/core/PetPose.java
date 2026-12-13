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
        // A shorter inhale, longer release, and an occasional sigh. Blend
        // breathing waves rather than scaling the clock when rest changes.
        double awake=2.24*age+.41*Math.sin(.63*age)+.14*Math.sin(.27*age);
        double sleep=1.46*age+.28*Math.sin(.39*age);
        double relaxed=smooth(rest/.38);
        double sigh=smooth((Math.sin(.317*age+1.3*Math.sin(.12*age))-.89)/.11);
        double breathing=(.016+.004*Math.sin(age*.82))*(1-relaxed)*breath(awake)
                +.022*relaxed*breath(sleep)+.012*sigh;
        // Keep the planted volume stable. The chest inflates a little more than the sides.
        double stretch = .08 * wave * (apex / PetTuning.FAST_HEIGHT);
        double sy = 1 - rest + breathing + stretch - .08 * landing;
        double sx = (1 + .30*breathing + .004*Math.cos(awake-.30)) / Math.sqrt(sy);
        double open = blink(age) * (1 - smooth((rest - .21) / .17)) * (1-.13*sigh);
        return new PetPose(apex * wave, sx, sy, open);
    }

    private static double breath(double a){return Math.sin(a)+.21*Math.sin(2*a+.94);}

    // Independent of the walk. No blink at each placement or screen change.
    private static double blink(double age) {
        double cycle=Math.floor(age/4.7);
        double t=age-4.7*cycle-2.03-1.42*Math.sin(2.43*cycle);
        double length=1+.17*Math.sin(1.37*cycle);
        double open=lid(t/length);
        if(Math.cos(2.18*cycle)<-.62)open*=.23+.77*lid((t-.34)/.79);
        return open;
    }

    private static double lid(double t){
        if(t<0)return 1;
        if(t<.067)return 1-smooth(t/.067);
        return smooth((t-.103)/.123);
    }

    /** Subtle asymmetric squint. A fully closed eye always stays closed. */
    public double eyelid(double age,int side){
        double pulse=smooth((Math.sin(.94*age+.6*Math.sin(.47*age))-.72)/.28);
        return eyeOpen*(1-pulse*(.094+.053*side*Math.sin(age*1.52)));
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
}
