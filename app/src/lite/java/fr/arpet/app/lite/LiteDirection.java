package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Direction du centre visible de la boule, en pixels d'écran, Y vers le bas.
 * La présence de repères du sol ne détermine pas si le centre est dans le champ. */
final class LiteDirection {
    private LiteDirection() {}
    record Bearing(float dx, float dy, boolean behind) {}
    record Spot(float x, float y) {}

    static Bearing bearing(float[] view, float[] projection, int width, int height,
                           Vec2 pet, double centreY, Bearing previous) {
        if (pet == null || width <= 0 || height <= 0) return null;
        double x = pet.x(), z = pet.z();
        double right = view[0]*x + view[4]*centreY + view[8]*z + view[12];
        double up = view[1]*x + view[5]*centreY + view[9]*z + view[13];
        double depth = -(view[2]*x + view[6]*centreY + view[10]*z + view[14]);
        double sx = right*projection[0], sy = -up*projection[5];
        if (!Double.isFinite(sx+sy+depth)) return null;
        if (depth > 0 && Math.abs(sx) <= depth && Math.abs(sy) <= depth) return null;
        // Ne pas diviser par la profondeur. Derrière le téléphone, son signe
        // inverserait la direction. Au point diamétralement opposé, les deux
        // sens de rotation sont possibles. Conserver celui déjà amorcé.
        if (depth < 0 && Math.hypot(right, up) < -.025*depth)
            return previous != null && previous.behind ? previous : new Bearing(1, 0, true);
        double dx = sx*width, dy = sy*height;
        double norm = Math.hypot(dx, dy);
        if (norm < 1e-8) return null;
        return new Bearing((float)(dx/norm), (float)(dy/norm), depth <= 0);
    }

    /** Intersection avec le bord de la partie libre de l'aperçu. Le cadran
     * de la carte peut occuper l'un des côtés selon le sens de lecture. */
    static Spot place(Bearing b, float width, float top, float bottom, float inset,
                      float mapX, float mapY, float mapRadius) {
        if (b == null || width <= 2*inset || bottom-top <= 2*inset) return null;
        float cx = width*.5f, cy = (top+bottom)*.5f;
        float halfW = cx-inset, halfH = (bottom-top)*.5f-inset;
        float scale = Math.max(Math.abs(b.dx)/halfW, Math.abs(b.dy)/halfH);
        if (!(scale > 0)) return null;
        float x = cx+b.dx/scale, y = cy+b.dy/scale;
        if (mapRadius > 0) {
            float r = mapRadius+inset, deltaY = Math.abs(y-mapY);
            // Rejoindre la tangente un peu avant le cadran, au lieu de sauter
            // brusquement de l'autre côté du disque au premier chevauchement.
            float side = mapX < cx ? 1 : -1;
            float offset = deltaY <= r ? (float)Math.sqrt(r*r-deltaY*deltaY) : r-deltaY;
            if ((x-mapX)*side < offset) {
                x = mapX+side*offset;
                if (x < inset || x > width-inset) return null;
            }
        }
        return new Spot(x, y);
    }
}
