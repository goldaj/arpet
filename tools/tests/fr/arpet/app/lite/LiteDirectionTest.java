package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Caméra regardant vers -Z. Une image portrait de 400 × 800 pixels a ici
 * la même focale sur les deux axes et un champ horizontal plus étroit. */
public final class LiteDirectionTest {
    private static final float[] VIEW = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,-1,0,1};
    private static final LiteGeometry.Crop CROP = new LiteGeometry.Crop(1,1,.5,1,90);
    private static final float[] PROJECTION = new float[16];
    static {
        LiteGeometry.projection(CROP,PROJECTION,.04f,30);
    }

    private static LiteDirection.Bearing at(double x, double y, double z) {
        return LiteDirection.bearing(VIEW, PROJECTION, 400, 800, new Vec2(x,z), y, null);
    }
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
    private static void near(double a, double b) {
        if (!(Math.abs(a-b) < .001)) throw new AssertionError(a+" au lieu de "+b);
    }

    public static void main(String[] args) {
        check(at(0,.24,-1) == null && at(.5,2,-1) == null, "Indicateur dans le champ");
        check(at(0,.24,-.6).dy() > 0 && at(0,.55,-.6) == null, "Hauteur du bond ignorée");
        check(at(.6,1,-1).dx() > 0 && at(-.6,1,-1).dx() < 0, "Inversion gauche/droite");
        check(at(0,2.1,-1).dy() < 0 && at(0,-.1,-1).dy() > 0, "Inversion haut/bas");
        var diagonal = at(1,2,-1);
        near(diagonal.dx(), -diagonal.dy());
        near(Math.hypot(diagonal.dx(),diagonal.dy()), 1);
        var behind = at(-.4,.7,1);
        check(behind.behind() && behind.dx() < 0 && behind.dy() > 0, "Inversion derrière l'objectif");
        check(at(.6,1,0).dx() > 0 && at(.6,1,.01).dx() > 0, "Passage par la tangente");
        check(!at(.6,1,-.01).behind()
            && LiteGeometry.outside(VIEW,CROP,new Vec2(.6,-.01),1).equals("à droite"),
            "Le plan de coupe ne sépare pas l'avant de l'arrière");
        check(at(0,1,1).behind() && at(0,1,1).dx() > 0, "Demi-tour sans direction");
        check(LiteDirection.bearing(VIEW, PROJECTION, 400, 800, new Vec2(0,1), 1, behind) == behind,
            "Oscillation au demi-tour");
        check(LiteDirection.bearing(VIEW, PROJECTION, 400, 800, null, 1, null) == null,
            "Indicateur sans placement");
        // Rotation de 90° vers la droite. Le point anciennement à droite est centré.
        float[] turned = {0,0,-1,0, 0,1,0,0, 1,0,0,0, 0,-1,0,1};
        check(LiteDirection.bearing(turned, PROJECTION, 400, 800, new Vec2(1,0), 1, null) == null,
            "Orientation du téléphone ignorée");

        for (float mx : new float[]{76,324}) {
            LiteDirection.Spot previous = null;
            for (int angle = 0; angle <= 360; angle++) {
                double a = Math.toRadians(angle);
                var b = new LiteDirection.Bearing((float)Math.cos(a),(float)Math.sin(a),false);
                var s = LiteDirection.place(b,400,253,664,24,mx,400,66);
                check(s != null && s.x() >= 23.99 && s.x() <= 376.01
                    && s.y() >= 276.99 && s.y() <= 640.01, "Indicateur hors zone libre");
                check(Math.hypot(s.x()-mx, s.y()-400) >= 89.99, "Chevauchement du cadran");
                if (previous != null) check(Math.hypot(s.x()-previous.x(),s.y()-previous.y()) < 36,
                    "Saut brutal de l'indicateur au passage du cadran");
                previous = s;
            }
        }
        check(LiteDirection.place(diagonal,400,620,660,24,0,0,0) == null, "Commandes superposées");
    }
}
