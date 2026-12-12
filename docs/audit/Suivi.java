package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Mesures synthétiques du 12 décembre 2026. Aucune capture réelle. */
public final class Suivi {

  private static final long MS = 1_000_000L;
  private static final int W = 128,
    H = 192;
  private static final double BASE = 1.10;
  private static final Vec2 ZERO = new Vec2(0, 0);
  private static final LiteGeometry.Crop CROP = new LiteGeometry.Crop(1, 1, .62, .82, 90);
  private static final Ground FREE = p -> true;

  private static float[] tilt(double radians) {
    float s = (float) Math.sin(radians),
      c = (float) Math.cos(radians);
    return new float[] { 1, 0, 0, 0, s, -c, 0, c, s };
  }

  private static GroundFlow.Frame f(byte[] image, float[] view, long time) {
    return new GroundFlow.Frame(W, H, image, view, CROP, BASE, time, ZERO);
  }

  private static final byte[] TEXTURE = new byte[512 * 512];

  static {
    new Random(720).nextBytes(TEXTURE);
  }

  private static double tile(double x, double z) {
    double u = x * 46 + 256,
      v = z * 46 + 256;
    int ix = (int) Math.floor(u),
      iy = (int) Math.floor(v);
    if (ix < 0 || iy < 0 || ix >= 511 || iy >= 511) return 127;
    double a = u - ix,
      b = v - iy;
    return (
      (1 - b) * ((1 - a) * (TEXTURE[iy * 512 + ix] & 255) + a * (TEXTURE[iy * 512 + ix + 1] & 255)) +
      b * ((1 - a) * (TEXTURE[(iy + 1) * 512 + ix] & 255) + a * (TEXTURE[(iy + 1) * 512 + ix + 1] & 255))
    );
  }

  /** Sol synthétique de WorldAnchorTest, échantillonné par les rayons de la caméra. */
  private static byte[] scene(float[] v, Vec2 t, double scale) {
    byte[] image = new byte[W * H];
    var empty = f(image, v, 0);
    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
      Vec2 point = GroundFlow.ground(empty, x, y);
      image[y * W + x] = (byte) (point == null
          ? 90
          : Math.round(tile(t.x() + scale * point.x(), t.z() + scale * point.z())));
    }
    return image;
  }

  private static float[] yawView(double deg) {
    double a = Math.toRadians(deg);
    float c = (float) Math.cos(a),
      s = (float) Math.sin(a),
      q = (float) Math.sqrt(.5);
    float[] r = { c, -s * q, s * q, s, c * q, -c * q, 0, q, q },
      v = new float[16];
    LiteGeometry.view(r, 0, ZERO, BASE, v);
    return v;
  }

  private static GroundFlow.Frame snap(double deg, long ms) {
    double rad = Math.toRadians(deg);
    float[] v = yawView(deg);
    return f(scene(v, new Vec2(BASE * Math.sin(rad), BASE * (Math.cos(rad) - 1)), 1), v, ms * MS);
  }

  private static void loop(int stepDeg, int n, int intervalMs, double contrast) {
    AnchorTrack t = new AnchorTrack();
    AnchoredPose p = new AnchoredPose();
    int matched = 0,
      streak = 0,
      miss = 0,
      renew = 0,
      maxMiss = 0;
    double worst = 0,
      finalError = -1;
    for (int i = 0; i <= n; i++) {
      int deg = i * stepDeg;
      var frame = snap(deg, 1000L + (long) intervalMs * i);
      if (contrast != 1) {
        byte[] grey = frame.grey();
        for (int j = 0; j < grey.length; j++) grey[j] = (byte) Math.round(
          128 + contrast * ((grey[j] & 255) - 128)
        );
      }
      var obs = t.observe(frame);
      if (p.accept(obs, frame, ZERO, BASE, frame.time())) {
        if (obs.renew()) {
          long id = t.renew(frame);
          if (id >= 0) {
            p.addReference(id, p.observationPose());
            p.retainReferences(t.ids());
            renew++;
          }
        }
        matched++;
        double angle = Math.toRadians(deg);
        var actual = new Vec2(BASE * Math.sin(angle), BASE * (Math.cos(angle) - 1));
        var error = actual.distance(p.observationPose().horizontal());
        worst = Math.max(worst, error);
        if (i == n) finalError = error;
        streak = 0;
      } else {
        miss++;
        maxMiss = Math.max(maxMiss, ++streak);
      }
    }
    System.out.printf(
      "%d ms contrast %.2f | loop %d deg/frame over %d deg, matches %d, missed %d, max miss streak %d, renewed %d, worst H %.3f m at matched frames, final error %.3f m (-1 if no fit)%n",
      intervalMs,
      contrast,
      stepDeg,
      n * stepDeg,
      matched,
      miss,
      maxMiss,
      renew,
      worst,
      finalError
    );
  }

  private static VisualWorker.Measurement waitFor(VisualWorker w) {
    for (int i = 0; i < 1000; i++) {
      var m = w.poll();
      if (m != null) return m;
      try {
        Thread.sleep(2);
      } catch (InterruptedException e) {
        break;
      }
    }
    throw new IllegalStateException();
  }

  private static void repriseEtObstacle() {
    double k = 1.20;
    double B = .15;
    double nowFoot = 1 - B;
    double ratio = 4.0 / 3;
    double height=BASE*k;
    var obstacle = ObstacleInference.calibrated(
      new Vec2(B,0),new Vec2(ratio/height,0),new Vec2(nowFoot*ratio/height,0),height,height,0
    );
    System.out.println(
      "k=1.20, actual world x=1.0, estimated x=" +
        (obstacle.relativeFootprint().x() + B) +
        " estimated h=" +
        obstacle.heightMetres()
    );
    var om = new ObstacleMemory();
    om.observe(new Vec2(B, 0), java.util.List.of(obstacle), 1000 * MS);
    om.observe(new Vec2(B, 0), java.util.List.of(obstacle), 1200 * MS);
    System.out.println(
      "obstacles count=" +
        om.confirmed() +
        " canOccupy(0.35,0)=" +
        om.canOccupy(new Vec2(.35, 0)) +
        " actual distance=0.65"
    );
    VisualWorker w = new VisualWorker();
    w.start();
    try {
      w.offer(snap(0, 1000));
      w.breakPair();
      if(w.poll()!=null)throw new AssertionError("Une image interrompue a été livrée");
      AnchoredPose freshPose = new AnchoredPose();
      for (int i = 1; i <= 3; i++) {
        var frame = snap(0, 1000 + i * 150);
        w.offer(frame);
        var result = waitFor(w);
        boolean couldPlace = w.accept(result, freshPose, ZERO, BASE, frame.time());
        System.out.printf("fit %b, accepted %b%n", result.anchor().fit() != null, couldPlace);
      }
    } finally {
      w.stop();
    }
  }

  private static void impulsions() {
    StepPulseDetector det = new StepPulseDetector();
    var odo = new StepOdometer();
    var fusion = new LivePoseFusion();
    fusion.reset(BASE);
    var walking = new WalkingCentre();
    var fixed = new LiteWorld(new Random(5));
    var free = new LiteWorld(new Random(5));
    var spawn = new Vec2(0, -1.30);
    fixed.setMovementEnabled(false);
    fixed.placeFixed(spawn, ZERO, FREE);
    free.step(0, ZERO, spawn, true);
    for (int i = 0; i < 80; i++) {
      long now = i * 20 * MS;
      long[] events = det.accept(now, (i == 25 || i == 50) ? 11.81 : 9.81);
      if (events.length > 0) System.out.println(
        "at " + i * 20 + " ms, pulses " + java.util.Arrays.toString(events)
      );
      for (long e : events) odo.accept(e, now, StepOdometer.heading(tilt(Math.PI / 4)));
      Vec2 raw = odo.position(now);
      var camera = fusion.update(raw,now);
      Vec2 owner = walking.update(camera.horizontal(),odo.steps(),now);
      var fixedState = fixed.step(.020, owner, null, true);
      var freeState = free.step(.020, owner, null, true);
      if (i >= 50 && i <= 62) System.out.printf(
        "t=%d brut=%.3f caméra=%.3f centre=%.3f fixed=%.3f visible=%b free=%.3f visible=%b%n",
        i * 20,
        raw.z(),
        camera.horizontal().z(),
        owner.z(),
        fixedState.position().z(),
        fixedState.visible(),
        freeState.position().z(),
        freeState.visible()
      );
    }
  }

  private static void detour() {
    Vec2 zero = ZERO;
    Ground flat = FREE;
    for (double dt : new double[] { 1d / 15, 1d / 20, 1d / 30, 1d / 60, 1d / 90, 1d / 120 }) {
      Vec2 spawn = new Vec2(0, -1.3),
        owner = new Vec2(0, 1.30),
        barrier = new Vec2(0, -.60);
      PetController p = new PetController(new Random(9));
      p.setMovementEnabled(false);
      p.placeFixed(spawn, owner, flat);
      p.setMovementEnabled(true);
      ObstacleMemory mem = new ObstacleMemory();
      mem.observe(zero, List.of(new ObstacleInference.Observation(barrier, .40)), 1L);
      mem.observe(owner, List.of(new ObstacleInference.Observation(barrier.minus(owner), .40)), 200000001L);
      double maxX = 0;
      int blocked = 0;
      for (int i = 1; i <= Math.floor(8 / dt); i++) {
        var s = p.tick(dt, owner, mem);
        maxX = Math.max(maxX, Math.abs(s.position().x()));
        if (p.blocked()) blocked++;
      }
      var start = p.position();
      var side = start.plus(Vec2.polar(Math.toRadians(85), .18));
      System.out.printf(
        "dt=%.4f blocked %d frames, max|x| = %.4f, final=%s; dist = %.4fm, alternative segment 85°:free=%s,owner distance delta %.6f%n",
        dt,
        blocked,
        maxX,
        start,
        start.distance(owner),
        mem.supportsSegment(start, side),
        side.distance(owner) - start.distance(owner)
      );
    }
  }

  // Le téléphone avance puis recule, ou monte puis descend. L'orientation reste exacte.
  private static void allerRetour(double dz, double dy) {
    AnchorTrack t = new AnchorTrack();
    AnchoredPose p = new AnchoredPose();
    float[] view = yawView(0);
    int matched = 0,
      streak = 0,
      worst = 0;
    double maxError = 0;
    int n = (int) Math.round((dz > 0 ? .60 : .30) / Math.max(dz, dy));
    for (int i = 0; i <= 2 * n; i++) {
      int k = Math.min(i, 2 * n - i);
      Vec2 actual = new Vec2(0, -k * dz);
      double h = BASE + k * dy;
      var frame = f(scene(view, actual, h / BASE), view, (1000 + 150L * i) * MS);
      var obs = t.observe(frame);
      if (!p.accept(obs, frame, ZERO, BASE, frame.time())) {
        worst = Math.max(worst, ++streak);
        continue;
      }
      if (obs.renew()) {
        p.addReference(t.renew(frame), p.observationPose());
        p.retainReferences(t.ids());
      }
      matched++;
      streak = 0;
      var pose = p.observationPose();
      maxError = Math.max(maxError, Math.hypot(actual.distance(pose.horizontal()), h - pose.height()));
    }
    System.out.printf(
      "aller-retour dz=%.2f dy=%.2f, %d/%d, perte max %d, erreur max si résolu %.4f m%n",
      dz,
      dy,
      matched,
      2 * n + 1,
      worst,
      maxError
    );
  }

  public static void main(String[] args) {
    Locale.setDefault(Locale.ROOT);
    allerRetour(.05, 0);
    allerRetour(.10, 0);
    allerRetour(.15, 0);
    allerRetour(0, .05);
    var o = new StepOdometer();
    o.accept(1000 * MS, 1000 * MS, StepOdometer.heading(tilt(Math.PI / 4)));
    Vec2 guess = o.position(1220 * MS);
    System.out.println(
      "Odomètre brut seul (avant fusion) " +
        guess +
        " for one step. Errors: backward=" +
        guess.distance(new Vec2(0, .70)) +
        ", sideways=" +
        guess.distance(new Vec2(.70, 0))
    );
    var live = new LivePoseFusion();
    live.reset(1.10);
    live.update(ZERO, 1000 * MS);
    boolean accepted = live.observe(
      new AnchoredPose.Pose(new Vec2(.60, 0), 1.10),
      ZERO,
      1000 * MS,
      2500 * MS,
      8
    );
    var pose = live.update(ZERO, 2500 * MS);
    System.out.println(
      "accepted stale=" +
        accepted +
        " delta at 1500 ms=" +
        pose.horizontal().length() +
        " still fresh 2700 ms after capture=" +
        live.fresh(3700 * MS)
    );
    AnchorTrack t = new AnchorTrack();
    var a = snap(0, 1000);
    var b = snap(45, 1150);
    var c = snap(90, 1300);
    var d = snap(135, 1450);
    t.observe(a);
    long bid = t.renew(b);
    t.renew(c);
    t.renew(d);
    boolean direct =
      LocalGroundAnchor.estimate(LocalGroundAnchor.reference(b), snap(45, 1600), ZERO, 1) != null;
    int got = 0,
      total = 20;
    for (int i = 0; i < total; i++) if (t.observe(snap(45, 1600 + 150 * i)).fit() != null) got++;
    System.out.printf(
      "retained ids %s, target %d, direct %b, matches via tracker %d/%d%n",
      t.ids(),
      bid,
      direct,
      got,
      total
    );
    loop(4, 90, 150, 1);
    loop(6, 60, 150, 1);
    loop(9, 40, 150, 1);
    // Même vitesse angulaire, une vue sur deux puis une sur trois.
    loop(8, 45, 300, 1);
    loop(12, 30, 450, 1);
    loop(4, 90, 150, .30);
    loop(4, 90, 150, .12);
    repriseEtObstacle();
    impulsions();
    detour();
  }
}
