package fr.arpet.app.lite;

/** Reconstruction locale de droites fixes. Les coordonnées image sont celles de
 * GroundFlow, origine en bas à gauche. Aucun pixel n'est conservé par les pistes. */
final class SceneTriangulation {
    private SceneTriangulation() {}

    private record V(double x, double y, double z) {
        V plus(V v) { return new V(x + v.x, y + v.y, z + v.z); }
        V minus(V v) { return new V(x - v.x, y - v.y, z - v.z); }
        V times(double a) { return new V(a*x, a*y, a*z); }
        double dot(V v) { return x*v.x + y*v.y + z*v.z; }
        V cross(V v) { return new V(y*v.z - z*v.y, z*v.x - x*v.z, x*v.y - y*v.x); }
        double norm() { return Math.sqrt(dot(this)); }
        V unit() { return times(1 / norm()); }
    }

    record Camera(long time, V centre, V right, V up, V forward, double cx, double cy, double fx, double fy) {
        static Camera from(GroundFlow.Frame frame, AnchoredPose.Pose pose) {
            if (frame == null || pose == null || pose.horizontal() == null || !Double.isFinite(pose.height())
                    || !GroundFlow.validCrop(frame.crop()) || frame.width() <= 0 || frame.height() <= 0)
                return null;
            float[] v = frame.view();
            if (v == null || v.length < 11) return null;
            V x = new V(v[0], v[4], v[8]), y = new V(v[1], v[5], v[9]), z = new V(v[2], v[6], v[10]);
            if (!(Math.abs(x.dot(y.cross(z)) - 1) < .02)) return null;
            // La translation de la matrice source est celle du prélèvement.
            // Seule la pose résolue de cette image donne son centre dans la scène.
            V c = new V(pose.horizontal().x(), pose.height(), pose.horizontal().z());
            return new Camera(frame.time(), c, x, y, z.times(-1), (frame.width()-1)*.5, (frame.height()-1)*.5,
                frame.width() / (2 * frame.crop().tanX()), frame.height() / (2 * frame.crop().tanY()));
        }

        V ray(double px, double py) {
            double x = (px - cx) / fx, y = (py - cy) / fy;
            return new V(forward.x + right.x*x + up.x*y, forward.y + right.y*x + up.y*y,
                forward.z + right.z*x + up.z*y);
        }
    }

    record Observation(Camera camera, SceneEdges.Segment segment, V a, V b, V normal, double length) {
        static Observation from(Camera camera, SceneEdges.Segment segment) {
            if (segment == null || !(segment.strength() > 0 && segment.strength() <= 1)) return null;
            double length = Math.hypot(segment.x1()-segment.x0(), segment.y1()-segment.y0());
            if (!Double.isFinite(length) || length < 10) return null;
            V a = camera.ray(segment.x0(), segment.y0()), b = camera.ray(segment.x1(), segment.y1());
            V n = a.cross(b);
            if (!(n.norm() > 1e-5)) return null;
            return new Observation(camera, segment, a, b, n.unit(), length);
        }

        /** Reprojection du segment précédent dans l'image courante. Une seule
         * profondeur approximative est utilisée pour la recherche de voisins.
         * Elle ne fournit jamais une ligne 3D. */
        double cost(Observation old, Fit previous, Motion motion) {
            if (Math.abs(normal.dot(old.normal)) < .90) return Double.POSITIVE_INFINITY;
            double separation = normal.dot(motion.translation);
            double inv = Math.abs(separation) < .014 ? .55
                : .5 * (normal.dot(old.a) + normal.dot(old.b)) / separation;
            inv = Math.max(.125, Math.min(2.5, inv));
            double za = camera.forward.dot(old.a) - motion.dz*inv;
            double zb = camera.forward.dot(old.b) - motion.dz*inv;
            if (za <= .1 || zb <= .1) return Double.POSITIVE_INFINITY;
            double ax = camera.cx + camera.fx*(camera.right.dot(old.a) - motion.dx*inv)/za - segment.x0();
            double ay = camera.cy + camera.fy*(camera.up.dot(old.a) - motion.dy*inv)/za - segment.y0();
            double bx = camera.cx + camera.fx*(camera.right.dot(old.b) - motion.dx*inv)/zb - segment.x0();
            double by = camera.cy + camera.fy*(camera.up.dot(old.b) - motion.dy*inv)/zb - segment.y0();
            double ux = (segment.x1()-segment.x0())/length, uy = (segment.y1()-segment.y0())/length;
            double offset = .5 * Math.abs((ay+by)*ux - (ax+bx)*uy);
            double spread = Math.abs((by-ay)*ux - (bx-ax)*uy);
            double lo = ax*ux + ay*uy, hi = bx*ux + by*uy;
            double span = Math.abs(hi-lo);
            double overlap = Math.min(length, Math.max(lo, hi)) - Math.max(0, Math.min(lo, hi));
            if (offset > 3.5 || spread > 1.5 + .13*span || Math.min(length,span) < .33*Math.max(length,span)
                    || overlap < .50*Math.min(length, span)) return Double.POSITIVE_INFINITY;
            double cost = offset + .40*spread + .06*Math.abs(lo+hi-length) + .04*Math.abs(length-span)
                + 1.5*Math.abs(segment.strength()-old.segment.strength());
            if (previous != null) {
                double predicted = previous.line.error(this);
                if (predicted > 4) return Double.POSITIVE_INFINITY;
                cost += predicted;
            }
            return cost;
        }
    }

    // Une seule translation par paire d'images, hors de la boucle des associations.
    record Motion(V translation, double dx, double dy, double dz) {
        static Motion between(Camera old, Camera now) {
            V d = now.centre.minus(old.centre);
            return new Motion(d, now.right.dot(d), now.up.dot(d), now.forward.dot(d));
        }
    }

    private record Axis(V origin, V unit) {
        // Distance RMS des deux extrémités mesurées à la droite projetée.
        double error(Observation sample) {
            Camera c = sample.camera;
            V n = unit.cross(origin.minus(c.centre));
            double dx = n.dot(c.right) / c.fx, dy = n.dot(c.up) / c.fy;
            double a = n.dot(sample.a), b = n.dot(sample.b);
            double scale = dx*dx + dy*dy;
            return scale > 1e-14 ? Math.sqrt(.5*(a*a + b*b)/scale) : Double.POSITIVE_INFINITY;
        }

        // Abscisse sur la droite du point le plus proche du rayon. Le segment
        // observé n'a pas nécessairement les mêmes extrémités d'une vue à l'autre.
        double coordinate(V centre, V ray) {
            V m = centre.minus(origin);
            double k = ray.dot(unit), l = ray.dot(ray), denom = l - k*k;
            if (denom < .035*l) return Double.NaN;
            double depth = (k*unit.dot(m) - ray.dot(m)) / denom;
            if (depth < .25 || depth > 8) return Double.NaN;
            return (l*unit.dot(m) - k*ray.dot(m)) / denom;
        }
    }

    record Fit(Axis line, double parallaxDeg, double residualPx, double[] xyz) {}

    /** Les deux plans les mieux séparés donnent une droite candidate.
     * Une autre caméra doit la confirmer avant l'ajustement à toutes les vues. */
    static Fit solve(Observation[] views, int count) {
        if (count < 3) return null;
        Observation first = null, second = null;
        double best = 0;
        // À faible vitesse, les six dernières observations peuvent toutes
        // provenir du même côté de la pièce avec une base trop courte. Élargir
        // seulement en l'absence de paire utilisable, jamais pour contourner
        // une incohérence à la reprojection. Chaque paire est examinée au plus une fois.
        int start = Math.max(0, count-6);
        for (int j = count-2; j >= 0; j--) {
            if (j < start) {
                if (first != null) break;
                start = 0;
            }
            for (int i = j+1; i < count; i++) {
                Observation a = views[i], b = views[j];
                double cos = a.normal.dot(b.normal);
                double sin = Math.sqrt(Math.max(0, 1-cos*cos));
                if (sin < .0524 || sin <= best || sin*Math.min(a.length,b.length) < 2.2) continue;
                V baseline = b.camera.centre.minus(a.camera.centre);
                if (baseline.norm() < .095 || Math.min(Math.abs(a.normal.dot(baseline)),
                        Math.abs(b.normal.dot(baseline))) < .068) continue;
                best = sin;
                first = a;
                second = b;
            }
        }
        if (first == null) return null;
        V anchor = first.camera.centre;
        V x = first.normal, z = x.cross(second.normal).unit(), y = z.cross(x);
        double h = second.normal.dot(second.camera.centre.minus(anchor)) / best;
        Axis seed = new Axis(anchor.plus(y.times(h)), z);
        boolean confirmed = false;
        // Dans la base (x,y,z), ajuster séparément l'origine (u,v,0) et la
        // direction (du,dv,1). Même matrice normale 2×2 pour les deux systèmes.
        double xx = 0, xy = 0, yy = 0, xp = 0, yp = 0, xd = 0, yd = 0;
        for (int i = start; i < count; i++) {
            Observation view = views[i];
            V rel = view.camera.centre.minus(anchor);
            // Un troisième centre déplacé le long de la droite peut encore
            // appartenir à l'un des deux plans initiaux. Il n'ajoute alors
            // aucune information indépendante sur la profondeur.
            if (!confirmed && Math.abs(first.normal.dot(rel)) >= .02
                    && Math.abs(second.normal.dot(view.camera.centre.minus(second.camera.centre))) >= .02
                    && seed.error(view) <= 2.2) confirmed = true;
            double a = view.normal.dot(x), b = view.normal.dot(y);
            double p = view.normal.dot(rel), d = -view.normal.dot(z);
            xx += a*a; xy += a*b; yy += b*b;
            xp += a*p; yp += b*p; xd += a*d; yd += b*d;
        }
        double det = xx*yy - xy*xy;
        if (!confirmed || det < 1e-6) return null;
        V origin = anchor.plus(x.times((yy*xp-xy*yp)/det)).plus(y.times((xx*yp-xy*xp)/det));
        V direction = z.plus(x.times((yy*xd-xy*yd)/det)).plus(y.times((xx*yd-xy*xd)/det)).unit();
        Axis line = new Axis(origin, direction);
        double low = Double.NEGATIVE_INFINITY, high = Double.POSITIVE_INFINITY;
        double shortest = Double.POSITIVE_INFINITY, sum = 0;
        for (int i = start; i < count; i++) {
            Observation view = views[i];
            double error = line.error(view);
            if (!(error <= 2.5)) return null;
            sum += error*error;
            double a = line.coordinate(view.camera.centre, view.a);
            double b = line.coordinate(view.camera.centre, view.b);
            if (!Double.isFinite(a+b)) return null;
            low = Math.max(low, Math.min(a,b));
            high = Math.min(high, Math.max(a,b));
            shortest = Math.min(shortest, Math.abs(b-a));
        }
        double rms = Math.sqrt(sum/(count-start));
        if (rms > 1.6 || high-low < Math.max(.075, .40*shortest)) return null;
        V a = origin.plus(direction.times(low)), b = origin.plus(direction.times(high));
        return new Fit(line, Math.toDegrees(Math.asin(Math.min(1, best))), rms,
            new double[]{a.x, a.y, a.z, b.x, b.y, b.z});
    }
}
