package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/** Orbite et retour sans pas détecté. Texture et appui attendus calculés
 * indépendamment de GroundFlow. Capture, IMU et horloges synthétiques. */
public final class OrbitSlipTest {
    private static final long MS = 1_000_000L;
    private static final int RENDER_MS = 32, IMAGE_MS = 96, ANALYSE_MS = 160;
    private static final int W = 128, H = 192, SCREEN_W = 1080, SCREEN_H = 2400;
    private static final double BASE = 1.50, R = 1.45;
    private static final double TAN_Y = .70, TAN_X = TAN_Y * SCREEN_W / SCREEN_H;
    private static final Vec2 ZERO = new Vec2(0, 0), PET = new Vec2(0, -R);
    private static final LiteGeometry.Crop CROP = LiteGeometry.crop(
            new LiteGeometry.Optics(1280, 720, 90, .70, .70 * 9 / 16), SCREEN_W, SCREEN_H, 0);
    private static final float[] PROJECTION = new float[16];
    private static final byte[] GRAIN = new byte[512 * 512];
    static {
        new Random(1029).nextBytes(GRAIN);
        LiteGeometry.projection(CROP, PROJECTION, .04f, 30f);
    }

    /** Échantillonnage bilinéaire d'une texture finie, sans répétition. */
    private static double grain(double x, double z, double frequency) {
        double u = 256 + frequency * x, v = 256 + frequency * (z + R);
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        if (i < 0 || j < 0 || i > 510 || j > 510) return 0;
        int k = j * 512 + i;
        double a = u - i, b = v - j;
        return ((1 - b) * ((1 - a) * GRAIN[k] + a * GRAIN[k + 1])
                + b * ((1 - a) * GRAIN[k + 512] + a * GRAIN[k + 513])) / 128;
    }

    private record Camera(Vec2 pos, double h, double pitch, double yaw) {
        float[] view() {
            float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
            float u = (float) Math.cos(pitch), q = (float) Math.sin(pitch);
            float[] r = { c, -s * q, s * u, s, c * q, -c * u, 0, u, q }, v = new float[16];
            LiteGeometry.view(r, 0, pos, h, v);
            return v;
        }

        // Vérité terrain, en pixels sur le portrait simulé, axe vertical vers le haut.
        Point contact() {
            Vec2 d = PET.minus(pos);
            double right = d.x() * Math.cos(yaw) - d.z() * Math.sin(yaw);
            double forward = -d.x() * Math.sin(yaw) - d.z() * Math.cos(yaw);
            double up = forward * Math.sin(pitch) - h * Math.cos(pitch);
            double depth = forward * Math.cos(pitch) + h * Math.sin(pitch);
            return new Point(right / depth * SCREEN_W / (2 * TAN_X),
                    up / depth * SCREEN_H / (2 * TAN_Y));
        }
    }

    private record Point(double x, double y) {
        double distance(Point p) { return Math.hypot(x - p.x, y - p.y); }
    }

    private static byte[] image(Camera camera, int i, boolean noise) {
        double[] raw = new double[W * H];
        double c = Math.cos(camera.yaw), s = Math.sin(camera.yaw);
        double u = Math.cos(camera.pitch), q = Math.sin(camera.pitch);
        for (int y = 0; y < H; y++) {
            double ny = (2 * (y + .5) / H - 1) * TAN_Y;
            double t = camera.h / (q - u * ny);
            for (int x = 0; x < W; x++) {
                double nx = (2 * (x + .5) / W - 1) * TAN_X;
                double wx = camera.pos.x() + t * (c * nx - s * (u + q * ny));
                double wz = camera.pos.z() - t * (s * nx + c * (u + q * ny));
                // Marbrures larges, veinage irrégulier et quelques taches sombres.
                double stain = Math.max(0, grain(wx, wz, 12) - .61);
                raw[y * W + x] = 92 + (noise ? 12 : 21) * grain(wx, wz, 5)
                        + (noise ? 14 : 35) * grain(wx, wz, 36) - 48 * stain;
            }
        }
        byte[] grey = new byte[W * H];
        Random sensor = new Random(9103L + i);
        double gain = 1 + .055 * Math.sin(.47 * i), bias = 2 * Math.sin(.29 * i);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int k = y * W + x;
            double blurred = raw[k];
            if (x > 0 && x < W - 1 && y > 0 && y < H - 1)
                blurred = .48 * raw[k] + .13 * (raw[k - 1] + raw[k + 1] + raw[k - W] + raw[k + W]);
            double luma = gain * blurred + bias + (noise ? 5 : 3.6) * (sensor.nextDouble() - .5);
            grey[k] = (byte) Math.round(Math.max(0, Math.min(255, luma)));
        }
        return grey;
    }

    private static GroundFlow.Frame frame(byte[] grey, float[] view, long time) {
        return new GroundFlow.Frame(W, H, grey, view, CROP, BASE, time, ZERO);
    }

    private static Point projected(float[] view, Vec2 pet) {
        double x = view[0] * pet.x() + view[8] * pet.z() + view[12];
        double y = view[1] * pet.x() + view[9] * pet.z() + view[13];
        double z = view[2] * pet.x() + view[10] * pet.z() + view[14];
        double w = PROJECTION[11] * z;
        if (!(w > 0)) throw new AssertionError("Appui projeté derrière la caméra");
        return new Point(PROJECTION[0] * x / w * SCREEN_W / 2, PROJECTION[5] * y / w * SCREEN_H / 2);
    }

    private static void poll(TrackingLoop tracking, long now) throws InterruptedException {
        long deadline = System.nanoTime() + 5000 * MS;
        while (tracking.poll(now) == null) {
            if (System.nanoTime() > deadline) throw new AssertionError("Analyse visuelle bloquée");
            Thread.sleep(1);
        }
    }

    /** 640 ms au départ, 3,2 s par quart de tour, 800 ms de pause, retour, 800 ms sur place.
     * Le téléphone vise un peu au-dessus de l'appui, avec variations de rayon et de cadrage. */
    private static Camera scene(double t, int degrees, boolean noise) {
        double duration = degrees / 90. * 3.20;
        double travel = Math.max(0, Math.min(duration, Math.min(t - .64, 1.44 + 2 * duration - t)));
        double ramp = .48;
        double distance = travel < ramp ? .5 * travel * travel / ramp : travel > duration - ramp ?
            duration - ramp - .5 * (duration - travel) * (duration - travel) / ramp : travel - .5 * ramp;
        double angle = Math.toRadians(degrees) * distance / (duration - ramp);
        double walking = Math.min(1, Math.min(travel, duration - travel) / ramp);
        walking = walking * walking * (3 - 2 * walking);
        if (noise && t > 1.28 && t < 3.20) {
            // Courte inversion du sens de marche pendant l'aller, autour de 45°.
            double q = (t - 1.28) / 1.92;
            angle += Math.toRadians(15) * Math.sin(2 * Math.PI * q) * Math.pow(Math.sin(Math.PI * q), 2);
        }
        double u = 2 * Math.PI * 1.65 * t;
        double radius = R + walking * (.035 * Math.sin(u) + .045 * Math.sin(.31 * u));
        double height = BASE + walking * .023 * Math.sin(u + .6);
        Vec2 p = new Vec2(radius * Math.sin(angle), radius * Math.cos(angle) - R);
        double yaw = angle + Math.toRadians(walking * (2 * Math.sin(.3 * u) + .7 * Math.sin(u)));
        double pitch = Math.atan2(height - .18, radius) + Math.toRadians(walking * 2 * Math.sin(.37 * u));
        return new Camera(p, height, pitch, yaw);
    }

    private enum Run { INITIAL, LOCAL, BLANK, NOISY, INERTIAL, WALK }

    private static void accelerometer(TrackingLoop loop, int ms, int degrees, boolean noise, Run run, Random rng) {
        // Accélération à 100 Hz dans les axes du monde, sans information de position ou de pas.
        long time = (3000L + ms) * MS;
        double s = ms * .001;
        Camera a = scene(s - .005, degrees, noise), b = scene(s, degrees, noise), c = scene(s + .005, degrees, noise);
        double up = (c.h - 2 * b.h + a.h) / .000025;
        loop.vertical.sample(time, 9.80665 + up);
        if (run == Run.INERTIAL || run == Run.WALK) {
            Vec2 acc = c.pos.minus(b.pos.times(2)).plus(a.pos).times(1 / .000025);
            double x = acc.x() + .04 + .22 * (rng.nextDouble() - .5);
            double z = acc.z() - .05 + .22 * (rng.nextDouble() - .5);
            loop.fusion.motion.sample(time, x, z);
        }
    }

    private record Result(double p95, double peak, double pivot, double back) {
        boolean within(int p95Px, int peakPx, int pivotPx, int backPx) {
            return p95 < p95Px && peak < peakPx && pivot < pivotPx && back < backPx;
        }
    }

    private static Result replay(int degrees, Run run, boolean verbose) throws InterruptedException {
        return replay(degrees,run,verbose,false);
    }

    private static Result replay(int degrees, Run run, boolean verbose, boolean quick) throws InterruptedException {
        var align=new DirectFloor();
        DirectFloor.Delta last=null;
        long lastRapid=0;
        boolean noise = run == Run.NOISY || run == Run.INERTIAL;
        TrackingLoop loop = new TrackingLoop();
        loop.reset(BASE);
        LiteWorld world = new LiteWorld(new Random(5));
        world.setMovementEnabled(false);
        if (!world.placeFixed(PET, ZERO, p -> true)) throw new AssertionError("Placement refusé");
        double heading = world.snapshot().heading();
        int accepted = 0, relative = 0, analyses = 0, longest = 0, miss = 0, returns = 0;
        int legMs = degrees / 90 * 3200;
        int pivot = (640 + legMs + 800) / RENDER_MS, end = (640 + 2 * legMs + 1600) / RENDER_MS;
        double[] drift = new double[end + 1];
        double maxHeight = 0, maxXZ = 0, maxFix = 0, maxFixPx = 0;
        Random imu = new Random(71), acceleration = new Random(416);
        Camera offered = null, measured = null;
        loop.worker.start();
        try {
            if (run != Run.INITIAL) {
                // La vue protégée obtenue à la verticale ne couvre pas l'orbite oblique.
                var vertical = new Camera(ZERO, BASE, Math.PI / 2, 0);
                loop.offer(frame(image(vertical, -1, noise), vertical.view(), 1000 * MS), loop.fusion.at(ZERO));
                poll(loop, 1160 * MS);
                if (loop.referenceId < 0) throw new AssertionError("Origine initiale absente");
                loop.restart("reprise simulée");
            }
            int sensor = 0;
            for (int i = 0; i <= end; i++) {
                int ms = i * RENDER_MS, phase = ms % ANALYSE_MS;
                long stamp = (3000L + ms) * MS, now = stamp + IMAGE_MS * MS;
                Camera actual = scene(ms * .001, degrees, noise);
                double pitch = actual.pitch + Math.toRadians((noise ? .8 : .4) * (imu.nextDouble() - .5));
                double yaw = actual.yaw + Math.toRadians((noise ? .9 : .5) * (imu.nextDouble() - .5)
                    + (noise ? .9 * Math.sin(ms * .00076) : 0));
                for (; sensor <= ms + IMAGE_MS; sensor += 10)
                    accelerometer(loop, sensor, degrees, noise, run, acceleration);

                // Une image analysée sur cinq. Sa solution arrive 160 ms après sa capture.
                if(quick){
                    if(lastRapid>0)loop.rapid.add(lastRapid,last);
                    int seed=phase==0?ms/ANALYSE_MS:10000+i;
                    byte[] light=run==Run.BLANK&&ms==1760?new byte[W*H]:image(actual,seed,noise);
                    last=align.track(frame(light,new Camera(ZERO,BASE,pitch,yaw).view(),stamp));
                    lastRapid=stamp;
                }
                boolean response = phase + IMAGE_MS == ANALYSE_MS;
                if (response) {
                    poll(loop, now);
                    analyses++;
                    if (loop.accepted) {
                        accepted++;
                        miss = 0;
                        if (loop.relative) relative++;
                        if (loop.revisited) returns++;
                        // Évaluer la mesure à son propre instant, avant extrapolation et lissage.
                        var fixed = new Camera(loop.fusion.target(), loop.fusion.targetHeight(),
                            measured.pitch, measured.yaw);
                        maxFix = Math.max(maxFix, fixed.pos.distance(offered.pos));
                        maxFixPx = Math.max(maxFixPx, projected(fixed.view(), PET).distance(offered.contact()));
                    } else if (analyses > 1) longest = Math.max(longest, ++miss);
                }
                var camera = loop.fusion.updateImage(ZERO, stamp, now,quick?loop.rapid.estimate(stamp,true):null);
                if (phase == 0 && i < end) {
                    offered = actual;
                    measured = new Camera(ZERO, BASE, pitch, yaw);
                    // Une seule image sans texture en pleine marche dans la variante BLANK.
                    byte[] grey = run == Run.BLANK && ms == 1760 ? new byte[W * H]
                        : image(actual, ms / ANALYSE_MS, noise);
                    loop.offer(frame(grey, measured.view(), stamp), camera);
                }
                var pet = world.step(i == 0 ? 0 : RENDER_MS * .001, loop.owner(camera, 0, now),
                    null, true, loop.obstacles);
                if (!PET.equals(pet.position()) || pet.heading() != heading || !pet.visible())
                    throw new AssertionError("Ancre ou cap Fixe altéré");
                Point expected = actual.contact();
                if (projected(actual.view(), PET).distance(expected) > .001)
                    throw new AssertionError("Projection de la pose exacte incohérente");
                var rendered = new Camera(camera.horizontal(), camera.height(), pitch, yaw);
                drift[i] = projected(rendered.view(), pet.position()).distance(expected);
                maxHeight = Math.max(maxHeight, Math.abs(camera.height() - actual.h));
                maxXZ = Math.max(maxXZ, camera.horizontal().distance(actual.pos));
                if (verbose && response) System.out.printf(Locale.ROOT,
                    "%.2f s cap %.1f° h %.3f/%.3f m sol %.2f cm mesure %.2f cm appui %.1f px %s%n",
                    ms * .001, Math.toDegrees(actual.yaw), camera.height(), actual.h,
                    100 * camera.horizontal().distance(actual.pos),
                    loop.accepted ? 100 * loop.fusion.target().distance(offered.pos) : Double.NaN, drift[i], loop.cause());
            }
        } finally {
            loop.worker.stop();
        }
        double mid = drift[pivot], back = drift[end];
        Arrays.sort(drift);
        double p95 = drift[(int) Math.ceil(.95 * drift.length) - 1], peak = drift[end];
        String label = switch (run) {
            case INITIAL -> "initiale";
            case LOCAL -> "locale";
            case BLANK -> "locale avec une image unie";
            case NOISY -> "locale bruitée et inversion";
            case WALK -> "locale avec accélération XZ";
            case INERTIAL -> "locale bruitée, inversion et accélération XZ";
        };
        System.out.printf(Locale.ROOT,
            "Orbite %d° %s | %d/%d solutions (locales %d, vues retrouvées %d, série de pertes %d) | " +
            "erreurs max mesure %.1f cm/%.1f px, sol %.1f cm, hauteur %.1f cm | " +
            "appui p95 %.0f px, max %.0f px, pause %.0f px, retour %.0f px%n",
            degrees, (quick?"rapide ":"")+label, accepted, analyses, relative, returns, longest, 100 * maxFix, maxFixPx,
            100 * maxXZ, 100 * maxHeight, p95, peak, mid, back);
        return new Result(p95, peak, mid, back);
    }

    public static void main(String[] args) throws InterruptedException {
        boolean verbose = args.length > 0 && args[0].equals("--detail");
        boolean measurements = args.length > 0 && args[0].equals("--mesures");
        if (args.length > 1 || args.length == 1 && !verbose && !measurements)
            throw new IllegalArgumentException("Options possibles --detail ou --mesures");
        // Tolérances propres à ces scènes, en pixels sur 1080 × 2400.
        // Le retour seul peut masquer la dérive accumulée lors de la marche.
        boolean ok = replay(90, Run.INITIAL, verbose).within(65, 105, 25, 20);
        ok &= replay(90, Run.LOCAL, verbose).within(65, 105, 25, 20);
        ok &= replay(180, Run.LOCAL, verbose).within(65, 120, 30, 30);
        ok &= replay(90, Run.BLANK, verbose).within(80, 145, 35, 30);
        // La recherche de vues anciennes est facultative si le budget de calcul est dépassé.
        ok &= replay(90, Run.NOISY, verbose).within(140, 220, 60, 85);
        ok &= replay(90, Run.INERTIAL, verbose).within(125, 205, 60, 85);
        ok &= replay(90, Run.WALK, verbose).within(65, 105, 25, 20);
        ok &= replay(180, Run.WALK, verbose).within(65, 120, 30, 30);
        ok &= replay(360, Run.WALK, verbose).within(80, 140, 50, 50);
        ok &= replay(90,Run.LOCAL,verbose,true).within(27,45,20,20);
        ok &= replay(90,Run.BLANK,verbose,true).within(30,72,25,24);
        ok &= replay(90,Run.INERTIAL,verbose,true).within(54,85,40,44);
        ok &= replay(360,Run.WALK,verbose,true).within(32,60,30,30);
        if (!ok && !measurements) throw new AssertionError("Glisse de l'appui pendant l'orbite");
    }
}
