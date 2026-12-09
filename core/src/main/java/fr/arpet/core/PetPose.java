package fr.arpet.core;

/** Visual pose only; gameplay stays on the floor plane. Nominal diameter is unchanged. */
public record PetPose(double elevation, double horizontalScale, double verticalScale, double eyeOpen) {
    public static PetPose from(PetController.Snapshot s) {
        double breathing = .018 * Math.sin(s.age()*2.2);
        double sx = 1 + breathing, sy = 1 + breathing, h = 0;
        if (s.moving()) {
            double wave = Math.sin(Math.PI * s.phase());
            h = wave * (s.state()==PetController.State.CATCH_UP ? PetTuning.FAST_HEIGHT : PetTuning.NORMAL_HEIGHT);
            sy = .88 + .21*wave; sx = 1.0 / Math.sqrt(sy);
        } else if (s.state()==PetController.State.REST) {
            sy = (s.deepRest() ? .61 : .79) + breathing; sx = 1.0/Math.sqrt(sy);
        }
        double blink = s.age() % 3.7;
        double eye = blink < .16 ? .08 + .92*Math.abs(blink-.08)/.08 : 1;
        if (s.state()==PetController.State.REST && s.deepRest()) eye = .15;
        return new PetPose(h,sx,sy,eye);
    }
}
