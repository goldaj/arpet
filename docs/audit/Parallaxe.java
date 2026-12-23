package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Locale;
import java.util.Random;

/**
 * Rejeu synthétique du 12 décembre 2026. Aucune mesure sur téléphone.
 * La scène et sa projection de référence sont indépendantes du solveur.
 * Le bruit et le flou sont ajoutés avant l'entrée de TrackingLoop. La
 * lecture GL et les capteurs sont simulés. Le travail de VisualWorker, la
 * fusion, le monde en Fixe et les matrices de projection sont ceux de Lite.
 * L'option --mesures permet de comparer une ancienne base sans exiger
 * qu'elle franchisse les seuils de non-régression de la sonde.
 */
public final class Parallaxe {
  private static final long MS = 1_000_000L;
  private static final int W = 128, H = 192, SCREEN_W = 1080, SCREEN_H = 2400;
  private static final double BASE = 1.25, R = 1.30, PITCH = Math.atan2(BASE, R);
  private static final Vec2 ZERO = new Vec2(0, 0), PET = new Vec2(0, -R);
  private static final LiteGeometry.Crop CROP = LiteGeometry.crop(
      new LiteGeometry.Optics(1280, 720, 90, .70, .70 * 9 / 16), SCREEN_W, SCREEN_H, 0);
  private static final float[] PROJECTION = new float[16];
  private static final byte[] GRAIN = new byte[512 * 512];
  static {
    new Random(12122026).nextBytes(GRAIN);
    LiteGeometry.projection(CROP, PROJECTION, .04f, 30f);
  }

  // Les noms distinguent des amplitudes de grain, sans modéliser de reflet.
  private enum Sol {
    TEMOIN(26), SOMBRE(12), LISSE(7), MAT(6), SATINE(5), UNI(0);
    final double grain;
    Sol(double grain) { this.grain = grain; }
  }

  /** Échantillonnage bilinéaire d'une texture finie, sans répétition. */
  private static double grain(double x, double z, double frequency) {
    double u = 256 + frequency * x, v = 256 + frequency * (z + R);
    int i = (int) Math.floor(u), j = (int) Math.floor(v);
    if (i < 0 || j < 0 || i > 510 || j > 510) return 0;
    int k = j * 512 + i;
    double a = u - i, b = v - j;
    return ((1 - b) * ((1 - a) * GRAIN[k] + a * GRAIN[k+1])
        + b * ((1 - a) * GRAIN[k+512] + a * GRAIN[k+513])) / 128;
  }

  private record Camera(Vec2 pos, double h, double pitch, double yaw) {
    float[] view() {
      float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
      float u = (float) Math.cos(pitch), q = (float) Math.sin(pitch);
      float[] r = { c, -s*q, s*u, s, c*q, -c*u, 0, u, q }, v = new float[16];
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
      return new Point(right / depth * SCREEN_W / (2 * CROP.tanX()),
          up / depth * SCREEN_H / (2 * CROP.tanY()));
    }
  }

  private record Point(double x, double y) {
    double distance(Point p) { return Math.hypot(x - p.x, y - p.y); }
  }

  private static byte[] image(Sol sol, Camera camera, int i) {
    double[] raw = new double[W * H];
    double c = Math.cos(camera.yaw), s = Math.sin(camera.yaw);
    double u = Math.cos(camera.pitch), q = Math.sin(camera.pitch);
    for (int y = 0; y < H; y++) {
      double ny = (2 * (y + .5) / H - 1) * CROP.tanY();
      double t = camera.h / (q - u * ny);
      for (int x = 0; x < W; x++) {
        double nx = (2 * (x + .5) / W - 1) * CROP.tanX();
        double wx = camera.pos.x() + t * (c * nx - s * (u + q * ny));
        double wz = camera.pos.z() - t * (s * nx + c * (u + q * ny));
        // Marbrures larges, veinage irrégulier et quelques taches sombres.
        double stain = Math.max(0, grain(wx, wz, 12) - .61);
        raw[y*W+x] = sol == Sol.UNI ? 48
            : 48 + 9 * grain(wx, wz, 5) + sol.grain * grain(wx, wz, 40) - 48 * stain;
      }
    }
    byte[] grey = new byte[W * H];
    Random sensor = new Random(9103L + i);
    double gain = 1 + .055 * Math.sin(.47 * i), bias = 2 * Math.sin(.29 * i);
    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
      int k = y*W+x;
      double blurred = raw[k];
      if (x > 0 && x < W-1 && y > 0 && y < H-1)
        blurred = .48 * raw[k] + .13 * (raw[k-1] + raw[k+1] + raw[k-W] + raw[k+W]);
      double luma = gain * blurred + bias + 3.6 * (sensor.nextDouble() - .5);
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
    if (w <= 0) throw new AssertionError("Appui projeté derrière la caméra");
    return new Point(PROJECTION[0] * x / w * SCREEN_W / 2, PROJECTION[5] * y / w * SCREEN_H / 2);
  }

  // Temps virtuel fixe. La vitesse de la JVM n'influe pas sur l'âge de la mesure.
  private static void poll(TrackingLoop tracking, long now) throws InterruptedException {
    long deadline = System.nanoTime() + 5_000 * MS;
    while (!tracking.worker.canCapture()) {
      tracking.poll(now);
      if (System.nanoTime() > deadline) throw new AssertionError("Analyse bloquée");
      if (!tracking.worker.canCapture()) Thread.sleep(1);
    }
  }

  private static Camera scene(boolean orbit, double k) {
    double yaw = orbit ? Math.toRadians(3 * k) : 0;
    Vec2 p = orbit ? new Vec2(R * Math.sin(yaw), R * (Math.cos(yaw) - 1)) : new Vec2(0, -.05 * k);
    double swing = Math.sin(Math.PI * k / 2);
    return new Camera(p, BASE + .012 * swing, PITCH + Math.toRadians(.45 * swing), yaw);
  }

  /** 30 ms entre rendus, 150 ms entre analyses, 40 ms de transport.
   *  L'image est traitée au rendu suivant. Aucun pas n'est détecté.
   *  Deux arrêts de 450 ms au demi-tour puis à l'arrivée. */
  private static boolean replay(Sol sol, boolean orbit) throws InterruptedException {
    TrackingLoop tracking = new TrackingLoop();
    tracking.reset(BASE);
    LiteWorld world = new LiteWorld(new Random(5));
    world.setMovementEnabled(false);
    if (!world.placeFixed(PET, ZERO, p -> true)) throw new AssertionError("Placement initial refusé");
    int n = orbit ? 20 : 12, end = 2*n + 6;
    int poses = 0, corners = 0, misses = 0, longest = 0;
    double peak = 0, px = 0, gain = 0, mid = 0, back = 0;
    Random imu = new Random(71);
    tracking.worker.start();
    try {
      for (int tick = 0; tick <= end*5; tick++) {
        double i = tick / 5.0;
        double k = Math.max(0, Math.min(n, Math.min(i, 2*n+3-i)));
        Camera actual = scene(orbit, k);
        double pitch = actual.pitch + Math.toRadians(.4 * (imu.nextDouble() - .5));
        double yaw = actual.yaw + Math.toRadians(.4 * (imu.nextDouble() - .5));
        long time = (1000L + tick * 30L) * MS, now = time + 40 * MS;
        if (tick % 5 == 1) {
          poll(tracking, now);
          if (tick > 1) { // La toute première capture sert uniquement à acquérir l'origine.
            if (tracking.fusion.ageMillis(now) == 70) { poses++; misses = 0; }
            else longest = Math.max(longest, ++misses);
          }
        }
        var camera = tracking.fusion.update(ZERO, time, now);
        if (tick % 5 == 0 && tick < end*5) {
          var f = frame(image(sol, actual, tick / 5), new Camera(ZERO, BASE, pitch, yaw).view(), time);
          if (tick == 0) corners = LocalGroundAnchor.reference(f).features().size();
          tracking.offer(f, camera);
        }
        var owner = tracking.owner(camera, 0, now);
        var pet = world.step(.030, owner, null, true, tracking.obstacles);
        if (!PET.equals(pet.position()) || !pet.visible()) throw new AssertionError("Ancre Fixe perdue");
        var view = new Camera(camera.horizontal(), camera.height(), pitch, yaw).view();
        Point displayed = projected(view, pet.position());
        double error = actual.pos.distance(camera.horizontal());
        peak = Math.max(peak, error);
        px = Math.max(px, actual.contact().distance(displayed));
        if (tick == (n+3)*5) {
          Vec2 a = actual.pos, b = camera.horizontal();
          // Gain signé de la translation sur l'axe du trajet ou de la corde.
          // En orbite la visée reste centrée sur la marque réelle. Le gain
          // de translation doit rester proche de 100 % même dans ce cas.
          gain = (a.x()*b.x() + a.z()*b.z()) / (a.length()*a.length());
          mid = displayed.y;
        }
        back = error;
      }
    } finally {
      tracking.worker.stop();
    }
    double expected = scene(orbit, n).contact().y;
    System.out.printf(Locale.ROOT,
        "%-6s %-8s | %2d points initiaux | %2d/%d poses | série de pertes %2d | " +
        "gain %5.1f %% | appui vertical à mi-parcours %5.0f/%4d px | " +
        "écart max %.0f px, caméra %.1f cm, retour %.1f cm%n",
        sol, orbit ? "orbite" : "approche", corners, poses, end-1, longest, 100*gain, mid,
        Math.round(expected), px, 100*peak, 100*back);
    // Budgets de cette scène déterministe, sans engagement sur appareil.
    if (sol == Sol.UNI) return corners == 0 && poses == 0 && gain == 0;
    return poses >= .90 * (end-1) && longest <= 2 && Math.abs(1-gain) < .10
        && Math.abs(mid-expected) < 60 && px < 130 && peak < .13 && back < .04;
  }

  public static void main(String[] args) throws InterruptedException {
    boolean measurements = args.length == 1 && args[0].equals("--mesures");
    if (args.length > 0 && !measurements) throw new IllegalArgumentException("Option attendue --mesures");
    System.out.println("Lite synthétique sans pas, écran 1080×2400. Sol à 1,25 m sous la caméra, appui à 1,30 m.");
    System.out.println("Approche de 60 cm ou orbite de 60°, puis retour. L’appui est mesuré depuis le centre.");
    boolean passed = true;
    for (Sol sol : Sol.values()) {
      passed &= replay(sol, false);
      passed &= replay(sol, true);
    }
    if (!passed && !measurements) throw new AssertionError("Régression de la parallaxe Lite");
  }
}
