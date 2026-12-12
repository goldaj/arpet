package fr.arpet.core;

/** A hop has its own clock. A route change may stop horizontal travel immediately
 * while the body finishes descending. No idle, obstacle or mode switch resets it.
 */
final class PetMotion {
    private double phase, period, apex, rest, landing;

    void reset() {
        phase = period = apex = rest = landing = 0;
    }

    double phase() { return phase; }

    PetPose pose(double age) {
        return PetPose.sample(age, phase, apex, rest, landing);
    }

    void advance(double dt, PetController.State state, boolean deep, boolean moving, double travelTime) {
        if (dt <= 0) return;
        double restTarget = state == PetController.State.REST ? (deep ? .39 : .21) : 0;
        // A faster release keeps a catch-up responsive, even out of deep rest.
        double tau = moving ? .13 : .25;
        rest += (restTarget - rest) * (1 - Math.exp(-dt / tau));
        landing *= Math.exp(-dt / .095);

        if (apex == 0 && moving) {
            boolean fast = state == PetController.State.CATCH_UP;
            double nominal = fast ? PetTuning.FAST_PERIOD : PetTuning.NORMAL_PERIOD;
            // Divide a short known journey into complete strides. A short stride
            // also has a lower apex, bounding the landing speed for small targets.
            double hops = Math.max(1, Math.ceil(travelTime / nominal - 1e-6));
            period = Math.max(.26, Math.min(nominal, travelTime / hops));
            apex = (fast ? PetTuning.FAST_HEIGHT : PetTuning.NORMAL_HEIGHT) * Math.pow(period / nominal, 1.5);
        }
        if (apex == 0) return;
        if (!moving && phase < .5) {
            // Same height on the descending branch of the parabola.
            phase = 1 - phase;
        }
        phase += dt / period;
        double load = Math.min(1, Math.max(0, (phase - .82) / .18));
        landing = Math.max(landing, load * load * (3 - 2 * load) * .95 * apex / PetTuning.FAST_HEIGHT);
        if (phase >= 1 - 1e-8) {
            phase = apex = 0;
        }
    }
}
