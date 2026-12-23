package fr.arpet.app.lite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.Fit;
import fr.arpet.app.lite.SceneTriangulation.Motion;
import fr.arpet.app.lite.SceneTriangulation.Observation;

/** Pistes de segments de la session courante. Une association ambiguë ou une
 * rupture du flux repart d'une mesure 2D, sans prolonger une ancienne droite. */
final class SceneTracks {
    record Line(int index, int id, int views, double parallaxDeg, double residualPx, double[] xyz) {}

    private static final int LIMIT = 36, HISTORY = 12;
    private static final long MAX_GAP = 500_000_000L;
    private static final long MAX_AGE = 2_000_000_000L;
    private static final class Track {
        final int id;
        final Observation[] views = new Observation[HISTORY];
        int count;
        Fit fit;
        Track(int id) { this.id = id; }

        Line append(int index, Observation view) {
            int expired = count == HISTORY ? 1 : 0;
            while (expired < count && view.camera().time()-views[expired].camera().time() > MAX_AGE)
                expired++;
            if (expired != 0) {
                System.arraycopy(views, expired, views, 0, count - expired);
                java.util.Arrays.fill(views, count - expired, count, null);
                count -= expired;
            }
            views[count++] = view;
            fit = SceneTriangulation.solve(views, count);
            return fit == null ? new Line(index, id, count, Double.NaN, Double.NaN, null)
                : new Line(index, id, count, fit.parallaxDeg(), fit.residualPx(), fit.xyz());
        }
    }

    private static final class Choice {
        int index = -1;
        double best = Double.POSITIVE_INFINITY, runnerUp = Double.POSITIVE_INFINITY;
        void consider(int other, double cost) {
            if (cost < best) {
                runnerUp = best;
                best = cost;
                index = other;
            } else if (cost < runnerUp) runnerUp = cost;
        }
        int unique() {
            return runnerUp > best * 1.20 + 1.15 ? index : -1;
        }
    }

    private List<Track> tracks = Collections.emptyList();
    private Camera previous;
    private long lastTime = -1;
    private int nextId = 1;

    void clear() {
        tracks = Collections.emptyList();
        previous = null;
        lastTime = -1;
    }

    List<Line> update(GroundFlow.Frame frame, AnchoredPose.Pose pose, List<SceneEdges.Segment> segments) {
        Camera camera = Camera.from(frame, pose);
        if (camera == null || segments == null || segments.isEmpty()) {
            clear();
            return Collections.emptyList();
        }
        if (frame.time() <= lastTime || frame.time() - lastTime > MAX_GAP) clear();
        lastTime = frame.time();
        Motion motion = previous == null ? null : Motion.between(previous, camera);
        previous = camera;
        int n = Math.min(segments.size(), LIMIT);
        Observation[] observations = new Observation[n];
        Choice[] backward = new Choice[n], forward = new Choice[tracks.size()];
        for (int j = 0; j < tracks.size(); j++) forward[j] = new Choice();
        // Au plus 36 × 36 comparaisons. Les deux sens doivent désigner
        // le même voisin avec une marge sur la deuxième association possible.
        for (int i = 0; i < n; i++) {
            Observation view = Observation.from(camera, segments.get(i));
            observations[i] = view;
            backward[i] = new Choice();
            if (view == null) continue;
            for (int j = 0; j < tracks.size(); j++) {
                Track track = tracks.get(j);
                double cost = view.cost(track.views[track.count-1], track.fit, motion);
                backward[i].consider(j, cost);
                forward[j].consider(i, cost);
            }
        }
        List<Track> next = new ArrayList<>(n);
        List<Line> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            if (observations[i] == null) {
                lines.add(new Line(i, nextId++, 1, Double.NaN, Double.NaN, null));
                continue;
            }
            int j = backward[i].unique();
            Track track = j >= 0 && forward[j].unique() == i ? tracks.get(j) : new Track(nextId++);
            lines.add(track.append(i, observations[i]));
            next.add(track);
        }
        tracks = next;
        return lines;
    }
}
