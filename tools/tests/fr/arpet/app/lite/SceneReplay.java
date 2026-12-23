package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringTokenizer;

/** Entrée privée produite par tools/check-scene.py. Aucun identifiant, instant
 * absolu, segment ou point de la scène en sortie. Le sol mesuré est figé. */
public final class SceneReplay {
    private static final class Counts {
        int proposals, gaps, reused, visible, four, depth, threeViews;
        final int[] classes = new int[4];

        void add(int[] views, int[] types, boolean measured, int matches) {
            if (matches > 0) {
                proposals++;
                if (!measured) gaps++;
            }
            if (!measured) return;
            int n = 0;
            for (int i = 0; i < views.length; i++) {
                if (views[i] > 1) reused++;
                if (views[i] >= 3) threeViews++;
                if (types[i] != 0) n++;
                classes[types[i]]++;
            }
            if (n > 0) visible++;
            if (n >= 4) four++;
            depth += n;
        }

        void report(String label) {
            System.out.printf("%s · %d reprises de piste, %d observations sur 3 vues ou plus, " +
                "%d arêtes 3D (%d verticales, %d horizontales, %d obliques), " +
                "%d poses avec au moins une arête, %d avec au moins quatre, " +
                "%d aides proposées dont %d sans solution sol%n", label, reused, threeViews, depth,
                classes[1], classes[2], classes[3], visible, four, proposals, gaps);
        }
    }

    private final Counts recorded = new Counts(), replayed = new Counts();
    private final SceneTracks tracks = new SceneTracks();
    private final RoomMap room = new RoomMap(new ObstacleMemory());
    private List<SceneTracks.Line> map = List.of();
    private long last = -1;
    private int frames, solved, segments, measuredSegments, used;
    private int expired, sparse, rejected, tentative, bridge;
    private int differentDepth, differentClass, differentMatches, better, worse;
    private int added, peak;
    private double before, after;
    private StringTokenizer row;

    private int integer() { return Integer.parseInt(row.nextToken()); }
    private double number() { return Double.parseDouble(row.nextToken()); }
    private Vec2 point() { return new Vec2(number(), number()); }

    private void reset(boolean newWorld) {
        tracks.clear();
        if (newWorld) room.clear();
        map = List.of();
        last = -1;
    }

    // Mêmes seuils par rapport à la gravité que dans SceneOverlay (Android).
    private static int type(double[] xyz) {
        if (xyz == null) return 0;
        double x = xyz[3]-xyz[0], y = xyz[4]-xyz[1], z = xyz[5]-xyz[2];
        double up = Math.abs(y)/Math.sqrt(x*x+y*y+z*z);
        return up >= .966 ? 1 : up <= .259 ? 2 : 3;
    }

    private void observe(String line) {
        row = new StringTokenizer(line);
        boolean include = integer() != 0;
        if (integer() != 0) reset(true);
        boolean chainReset = integer() != 0, measured = integer() != 0;
        boolean pending = integer() != 0, bridging = integer() != 0;
        long time = Long.parseLong(row.nextToken());
        long latency = Long.parseLong(row.nextToken());
        int w = integer(), h = integer();
        var crop = new LiteGeometry.Crop(1,1,number(),number(),0);
        var prior = new LivePoseFusion.Pose(point(), number());
        var target = new AnchoredPose.Pose(point(), number());
        float[] view = new float[16];
        for (int i = 0; i < view.length; i++) view[i] = (float)number();
        var frame = new GroundFlow.Frame(w, h, null, view, crop, target.height(), time, null);
        int n = integer();
        var edges = new ArrayList<SceneEdges.Segment>(n);
        for (int i = 0; i < n; i++)
            edges.add(new SceneEdges.Segment(number(), number(), number(), number(), number()));
        int[] views = new int[n], types = new int[n];
        for (int i = 0; i < n; i++) views[i] = integer();
        for (int i = 0; i < n; i++) types[i] = integer();
        int expected = integer(), applied = integer();

        // Comme SceneWorker, tester l'aide AVANT d'ajouter la nouvelle observation.
        long gap = time-last;
        boolean fresh = last >= 0 && gap > 0 && gap <= 310_000_000L;
        var hint = fresh ? SceneSupport.solve(frame, prior, edges, map) : null;
        int matches = hint == null ? 0 : hint.matches();
        if (include) {
            frames++;
            segments += n;
            used += applied;
            recorded.add(views, types, measured, expected);
            if (matches != expected) differentMatches++;
            if (!measured) {
                if (!fresh) expired++;
                else if (hint == null) {
                    int available = 0;
                    for (var entry : map) if (entry.xyz() != null) available++;
                    if (available < 4) sparse++;
                    else rejected++;
                } else {
                    if (pending) tentative++;
                    if (bridging) bridge++;
                }
            } else {
                solved++;
                measuredSegments += n;
                if (hint != null) {
                    double a = prior.horizontal().distance(target.horizontal());
                    double b = hint.position().distance(target.horizontal());
                    before += a;
                    after += b;
                    if (b < a) better++;
                    else worse++;
                }
            }
        }

        // Une analyse tardive interrompt les pistes sans changer de repère.
        if (chainReset) reset(measured);
        room.expire(time);
        if (measured) {
            map = tracks.update(frame, target, edges);
            last = time;
            if (!chainReset && latency <= 450_000_000L) {
                int previous = room.added();
                room.observe(time, target, map);
                if (include) added += room.added() - previous;
            }
            for (var entry : map) {
                int i = entry.index(), kind = type(entry.xyz());
                if (include && types[i] != kind) differentClass++;
                if (include && (types[i] == 0) != (kind == 0)) differentDepth++;
                types[i] = kind;
                views[i] = entry.views();
            }
        }
        if (include) {
            peak = Math.max(peak, room.confirmed());
            replayed.add(views, types, measured, matches);
        }
    }

    private void report() {
        System.out.printf("%d analyses, %d segments, %d poses sol mesurées couvrant %d segments, " +
            "%d aides appliquées dans le journal%n", frames, segments, solved, measuredSegments, used);
        recorded.report("Journal");
        replayed.report("Rejeu");
        System.out.printf("Écarts · %d changements de classe dont %d passages 2D ↔ 3D, " +
            "%d changements du nombre de correspondances pour l'aide%n",
            differentClass, differentDepth, differentMatches);
        System.out.printf("Rejeu sans solution sol · %d analyses dont %d sans carte récente, " +
            "%d avec moins de quatre arêtes, %d sans accord, %d propositions " +
            "(%d pendant une tentative, %d avec relais vertical)%n",
            frames-solved, expired, sparse, rejected, replayed.gaps, tentative, bridge);
        int count = better + worse;
        if (count > 0) System.out.printf(Locale.ROOT,
            "Aides comparables au sol mesuré · écart horizontal moyen %.2f → %.2f cm sur %d poses, " +
            "%d améliorations et %d sans gain%n", 100*before/count, 100*after/count, count, better, worse);
        System.out.printf("Carte simulée · %d confirmations cumulées, maximum simultané de %d obstacles estimés%n",
            added, peak);
        System.out.println("Sol enregistré et segments fixes. Aucune réapplication dans la fusion ni mesure de la dérive réelle.");
    }

    public static void main(String[] args) throws IOException {
        var replay = new SceneReplay();
        try (var in = new BufferedReader(new InputStreamReader(System.in))) {
            for (String line; (line = in.readLine()) != null;) replay.observe(line);
        }
        replay.report();
    }
}
