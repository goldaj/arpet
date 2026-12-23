package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import fr.arpet.app.lite.SceneEdges.Segment;
import fr.arpet.app.lite.SceneTracks.Line;

/** Scène métrique synthétique, sans hauteur de sol imposée aux arêtes. */
public final class SceneTracksTest {
    private static final int W = 128, H = 192;
    private static final long STEP = 160_000_000L;
    private static final double[] VERTICAL = {-.27, .25, -2.25, -.27, 1.55, -2.25};
    private static final double[] HORIZONTAL = {-.43, .50, -2.36, .47, .50, -2.36};
    private static final double[] DIAGONAL = {.17, .54, -1.85, -.18, 1.20, -2.12};

    private record View(double x, double h, double z, double pitch, double yaw, int step) {
        AnchoredPose.Pose pose() {
            return new AnchoredPose.Pose(new Vec2(x,z), h);
        }

        GroundFlow.Frame frame() {
            float s = (float)Math.sin(yaw), c = (float)Math.cos(yaw);
            float q = (float)Math.sin(pitch), u = (float)Math.cos(pitch);
            float[] rotation = {c,-s*q,s*u, s,c*q,-c*u, 0,u,q}, view = new float[16];
            Vec2 zero = new Vec2(0,0);
            LiteGeometry.view(rotation, 0, zero, 1.5, view);
            var crop = new LiteGeometry.Crop(1,1,.315,.70,90);
            return new GroundFlow.Frame(W, H, new byte[W*H], view, crop, 1.5, (step+1)*STEP, zero);
        }

        Segment image(double[] xyz) {
            double[] p = new double[4];
            for (int i = 0; i < 2; i++) {
                double dx = xyz[3*i]-x, dy = xyz[3*i+1]-h, dz = xyz[3*i+2]-z;
                double right = dx*Math.cos(yaw) - dz*Math.sin(yaw);
                double front = -dx*Math.sin(yaw) - dz*Math.cos(yaw);
                double up = front*Math.sin(pitch) + dy*Math.cos(pitch);
                double depth = front*Math.cos(pitch) - dy*Math.sin(pitch);
                p[2*i] = (W-1)*.5 + W*right/(.63*depth);
                p[2*i+1] = (H-1)*.5 + H*up/(1.4*depth);
            }
            return step%2 == 0 ? new Segment(p[0],p[1],p[2],p[3],.8) : new Segment(p[2],p[3],p[0],p[1],.8);
        }

        Line observe(SceneTracks tracks, Segment s) {
            return tracks.update(frame(), pose(), List.of(s)).get(0);
        }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
    private static Segment shift(Segment s, double dx, double dy) {
        return new Segment(s.x0()+dx,s.y0()+dy,s.x1()+dx,s.y1()+dy,s.strength());
    }
    private static double distance(double[] a, int i, double[] b, int j) {
        return Math.hypot(Math.hypot(a[i]-b[j], a[i+1]-b[j+1]), a[i+2]-b[j+2]);
    }
    private static double endpointError(double[] a, double[] b) {
        return Math.min(Math.max(distance(a,0,b,0),distance(a,3,b,3)),
            Math.max(distance(a,0,b,3),distance(a,3,b,0)));
    }

    private static void metric() {
        var tracks = new SceneTracks();
        double[][] scene = {VERTICAL, HORIZONTAL, DIAGONAL};
        int[] ids = new int[scene.length];
        for (int i = 0; i < 5; i++) {
            var v = new View(-.21 + .11*i, 1.20 + .11*i, .05 - .03*i, .30+.02*i, -.10+.05*i, i);
            var segments = new ArrayList<Segment>();
            for (int j = 0; j < scene.length; j++) segments.add(v.image(scene[(j+i)%3]));
            List<Line> lines = tracks.update(v.frame(), v.pose(), segments);
            check(lines.size() == 3, "Nombre de mesures");
            for (int j = 0; j < 3; j++) {
                int k = (j+i)%3;
                Line line = lines.get(j);
                if (i == 0) ids[k] = line.id();
                check(line.index() == j && line.id() == ids[k] && line.views() == i+1, "Identité après permutation");
                if (i < 2) check(line.xyz() == null, "Validation prématurée");
                else {
                    check(line.xyz() != null && line.residualPx() < .001, "Reprojection " + i + " " + k);
                    check(line.parallaxDeg() > 3 && endpointError(line.xyz(), scene[k]) < .001, "Étendue métrique");
                }
            }
        }
    }

    private static View front(int i, double x) {
        return new View(x, 1.35, 0, 0, 0, i);
    }
    private static void degeneracies() {
        var rotation = new SceneTracks();
        var small = new SceneTracks();
        var parallel = new SceneTracks();
        var same = new SceneTracks();
        var twoPlanes = new SceneTracks();
        var wrong = new SceneTracks();
        for (int i = 0; i < 6; i++) {
            var r = new View(0,1.35,0,.03*i,-.12+.05*i,i);
            check(r.observe(rotation,r.image(VERTICAL)).xyz() == null, "Rotation pure");
            var a = front(i, .004*i);
            check(a.observe(small,a.image(VERTICAL)).xyz() == null, "Base trop petite");
            var b = front(i, -.25 + .10*i);
            check(b.observe(parallel,b.image(HORIZONTAL)).xyz() == null, "Translation dans le plan de la droite");
            check(b.observe(wrong,front(i,-b.x).image(VERTICAL)).xyz() == null, "Profondeur négative");
            var c = front(i, i%2 == 0 ? -.14 : .14);
            check(c.observe(same,c.image(VERTICAL)).xyz() == null, "Deux centres seulement");
            var d = new View(c.x, 1.15+.08*i, 0, .1, 0, i);
            check(d.observe(twoPlanes,d.image(VERTICAL)).xyz() == null, "Deux plans seulement");
        }
    }

    private static void unreliable() {
        var tracks = new SceneTracks();
        var a = front(0,-.12);
        var b = front(1,0);
        var c = front(2,.12);
        a.observe(tracks,a.image(VERTICAL));
        b.observe(tracks,b.image(VERTICAL));
        check(c.observe(tracks,shift(c.image(VERTICAL),8,0)).xyz() == null, "Troisième vue incohérente");
        tracks.clear();
        a.observe(tracks,a.image(VERTICAL));
        b.observe(tracks,b.image(VERTICAL));
        var s = c.image(VERTICAL);
        for (Line l : tracks.update(c.frame(), c.pose(), List.of(s, shift(s,.5,0))))
            check(l.xyz() == null && l.views() == 1, "Association ambiguë");
        tracks.clear();
        a.observe(tracks,a.image(VERTICAL));
        b.observe(tracks,b.image(VERTICAL));
        check(c.observe(tracks,shift(s,0,85)).xyz() == null, "Segments colinéaires disjoints");
        tracks.clear();
        a.observe(tracks,a.image(VERTICAL));
        b.observe(tracks,b.image(VERTICAL));
        var pause = front(10,.12);
        check(pause.observe(tracks,s).views() == 1, "Ancienne piste réutilisée");
        check(pause.observe(tracks,s).views() == 1, "Horodatage répété");
        tracks.clear();
        check(c.observe(tracks,s).views() == 1, "Piste conservée après effacement");
    }

    private static void partial() {
        var tracks = new SceneTracks();
        // La même droite arrive avec des extrémités variables. Seule la section
        // présente dans toutes les images est géométriquement justifiée.
        for (int i = 0; i < 4; i++) {
            var v = front(i, -.21 + .12*i);
            double[] clipped = VERTICAL.clone();
            clipped[1] += .10*i;
            clipped[4] -= .05*(3-i);
            Line l = v.observe(tracks, v.image(clipped));
            if (i == 3) {
                double[] common = VERTICAL.clone();
                common[1] += .30;
                common[4] -= .15;
                check(l.xyz() != null && endpointError(l.xyz(),common) < .001, "Partie commune invisible");
            }
        }
    }

    private static void emptyAndInvalid() {
        var tracks = new SceneTracks();
        var a = front(0,-.12);
        var b = front(1,0);
        var c = front(2,.12);
        var invalid = new Segment(3,3,7,3,.8);
        var bad = new Segment(0,0,Double.NaN,3,.7);
        var lines = tracks.update(a.frame(), a.pose(), List.of(invalid, a.image(VERTICAL), bad));
        check(lines.get(0).xyz() == null && lines.get(2).xyz() == null, "Segment invalide");
        check(b.observe(tracks,b.image(VERTICAL)).id() == lines.get(1).id(), "Piste mélangée");
        check(c.observe(tracks,c.image(VERTICAL)).xyz() != null, "Piste valide perdue");
        check(tracks.update(c.frame(), null, List.of(c.image(VERTICAL))).isEmpty(), "Pose absente");
        var repeated = java.util.Collections.nCopies(100, a.image(VERTICAL));
        check(tracks.update(a.frame(), a.pose(), repeated).size() == 36, "Trop de segments");
        check(tracks.update(b.frame(), b.pose(), List.of()).isEmpty(), "Image vide");
        check(c.observe(tracks,c.image(VERTICAL)).views() == 1, "Piste après perte");
    }

    private static void slowMotion() {
        var tracks = new SceneTracks();
        var expired = new SceneTracks();
        var stopped = new SceneTracks();
        for (int i = 0; i < 24; i++) {
            // 1,5 cm par image. Même à vitesse constante, aucune fenêtre
            // de six vues consécutives n'atteint les 9,5 cm nécessaires.
            var v = front(i, -.18 + .015*i);
            var line = v.observe(tracks, v.image(VERTICAL));
            check(line.views() == Math.min(i+1, 12), "Historique non borné");
            if (i < 7) check(line.xyz() == null, "Base trop courte");
            if (i >= 10) check(line.xyz() != null && endpointError(line.xyz(),VERTICAL) < .001,
                "Perte d'une arête à faible vitesse");
            // À 480 ms entre deux acquisitions, une ancienne image peut
            // rester dans les douze dernières tout en dépassant deux secondes.
            var a = front(i*3, -.18 + .015*i);
            var old = a.observe(expired, a.image(VERTICAL));
            check(old.views() <= 5 && old.xyz() == null, "Observation périmée");
            var b = front(i, -.18 + .015*Math.min(10,i));
            var pause = b.observe(stopped,b.image(VERTICAL));
            if (i == 10) check(pause.xyz() != null, "Absence de profondeur en marche");
            if (i >= 21) check(pause.xyz() == null, "Ancienne profondeur sur des plans répétés");
        }
    }

    private static void detector() {
        var tracks = new SceneTracks();
        int hits = 0;
        double worst = 0;
        var noise = new java.util.Random(37);
        for (int i = 0; i < 10; i++) {
            var v = front(i, -.27 + .06*i);
            var frame = v.frame();
            double border = v.image(VERTICAL).x0();
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int shade = x < border ? 54 : 175;
                frame.grey()[y*W+x] = (byte)(shade + noise.nextInt(7)-3);
            }
            var edges = SceneEdges.detect(frame);
            for (Line line : tracks.update(frame, v.pose(), edges)) {
                check(line.views() <= 12, "Historique non borné");
                if (line.xyz() == null) continue;
                hits++;
                double[] p = line.xyz();
                worst = Math.max(worst,Math.max(Math.abs(p[2]+2.25),Math.abs(p[5]+2.25)));
                check(Math.abs(p[0]+.27) < .04 && Math.abs(p[3]+.27) < .04, "Paroi décalée");
            }
        }
        check(hits >= 5 && worst < .15, "Détection et triangulation d'une marche de contraste");
        System.out.printf(Locale.ROOT,"Droites Lite, %d reconstructions sur 10 vues, écart maximal en Z %.1f cm%n",
            hits, 100*worst);
    }

    // Une sixième vue ne participe pas à la carte qui sert à vérifier sa pose.
    private static void combined() {
        var tracks = new SceneTracks();
        double[][] edges = {
            {-.44,.3,-2.25, -.44,1.5,-2.25}, {.44,.3,-2.25, .44,1.5,-2.25},
            {-.44,.3,-2.25, .44,.3,-2.25}, {-.44,1.5,-2.25, .44,1.5,-2.25},
            DIAGONAL, {-.30,1.0,-2.80, .30,1.0,-2.80}
        };
        List<Line> lines = List.of();
        for (int i = 0; i <= 5; i++) {
            var v = new View(-.21 + .085*i, 1.20 + .08*i, .05 - .03*i, .30+.02*i, -.10+.04*i, i);
            var segments = new ArrayList<Segment>();
            for (double[] e : edges) segments.add(v.image(e));
            if (i < 5) {
                lines = tracks.update(v.frame(), v.pose(), segments);
                if (i == 4) for (Line l : lines) check(l.xyz() != null, "Arête perdue avant la reprise");
            } else {
                var provisional = new LivePoseFusion.Pose(v.pose().horizontal().plus(new Vec2(.034,.035)), v.h);
                var estimate = SceneSupport.solve(v.frame(), provisional, segments, lines);
                check(estimate != null && estimate.position().distance(v.pose().horizontal()) < .001, "Aide sur une vue indépendante");
                var ambiguous = new ArrayList<>(segments);
                for (Segment s : segments) ambiguous.add(shift(s, .3, -.3));
                check(SceneSupport.solve(v.frame(), provisional, ambiguous, lines) == null, "Contours en double");
                segments.set(0, shift(segments.get(0), 4, 0));
                check(SceneSupport.solve(v.frame(), provisional, segments, lines) == null, "Une arête contredit les autres");
            }
        }
    }

    private static void parallelSupports() {
        // Quatre traverses horizontales ne contraignent pas le déplacement
        // suivant X. Le bon résidu dans un seul axe ne suffit pas.
        var v = front(0,0);
        var provisional = new LivePoseFusion.Pose(new Vec2(.04,.04), v.h);
        var map = new ArrayList<Line>();
        var segments = new ArrayList<Segment>();
        for (int i = 0; i < 4; i++) {
            double y = .25 + .35*i;
            double[] edge = {-.42,y,-2.25, .42,y,-2.25};
            map.add(new Line(i, i+1, 5, 6, .2, edge));
            segments.add(v.image(edge));
        }
        check(SceneSupport.solve(v.frame(), provisional, segments, map) == null, "Translation indéterminée");
    }

    public static void main(String[] args) {
        metric();
        degeneracies();
        unreliable();
        partial();
        emptyAndInvalid();
        slowMotion();
        detector();
        combined();
        parallelSupports();
    }
}
