package fr.arpet.app.render;

import fr.arpet.core.*;
import java.util.Locale;
import java.util.Random;

/** Mesures de géométrie et du moteur, sans Android ni rendu GPU. */
public class Presence {

  static Vec2 zero = new Vec2(0, 0);
  static Ground flat = p -> true;

  static PetController start() {
    PetController p = new PetController(new Random(412));
    p.spawnAt(zero, new Vec2(0, 1.30), flat);
    return p;
  }

  static final PetArt.Body LITE=PetArt.body(FurGeometry.generate(FurQuality.LOW));
  static double centre(PetPose pose){
    return LITE.centre(.24f*(float)pose.verticalScale(),(float)pose.elevation());
  }

  public static void main(String[] args) {
    Locale.setDefault(Locale.US);
    for (FurQuality q : FurQuality.values()) {
      float[] a = FurGeometry.generate(q);
      double[] lo = { 1, 1, 1 },
        hi = { -1, -1, -1 };
      for (int i = 0; i < a.length; i += 7) for (int j = 0; j < 3; j++) {
        lo[j] = Math.min(lo[j], a[i + j]);
        hi[j] = Math.max(hi[j], a[i + j]);
      }
      PetArt.Body body=PetArt.body(a);
      float sole=body.sole(0);
      System.out.printf(
        "%s ymin=%g coat gap=%.3fmm xyz dims=%.3f,%.3f,%.3fcm %d bytes%n",
        q,
        lo[1],
        1000*(body.centre(.24f,0)+.24*body.sy()*Math.max(sole,lo[1])),
        24 * body.sx() * (hi[0] - lo[0]),
        24 * body.sy() * (hi[1] - Math.max(sole,lo[1])),
        24 * body.sz() * (hi[2] - lo[2]),
        a.length * 4
      );
    }
    int fps = 60;
    {
      PetController p = start();
      double maxDrop = 0,
        maxYJump = 0,
        maxYaw = 0;
      int stops = 0,
        stopsDropped = 0;
      var s = p.snapshot();
      var pose = PetPose.from(s);
      for (int i = 0; i < 600 * fps; i++) {
        var before = s;
        var old = pose;
        s = p.tick(1d / fps, zero, flat);
        pose = PetPose.from(s);
        double drop = old.elevation() - pose.elevation();
        double cyjump = Math.abs(
          centre(old) - centre(pose)
        );
        double yaw = Math.toDegrees(Math.acos(Math.cos(s.heading() - before.heading())));
        if (before.moving() && !s.moving()) {
          stops++;
          if (drop > .05) stopsDropped++;
        }
        if (drop > maxDrop) {
          System.out.printf(
            "new max drop %.3fcm at %.3fs %s->%s%n",
            drop * 100,
            (i + 1d) / fps,
            before.state(),
            s.state()
          );
          maxDrop = drop;
        }
        if (cyjump > maxYJump) {
          System.out.printf(
            "new max center jump %.3fcm at %.3fs %s->%s%n",
            cyjump * 100,
            (i + 1d) / fps,
            before.state(),
            s.state()
          );
          maxYJump = cyjump;
        }
        maxYaw = Math.max(maxYaw, yaw);
      }
      System.out.printf(
        "10min 60Hz static owner, wander stops %d, drops>5cm %d maxDrop=%.3fcm maxCYJump=%.3fcm maxYaw=%.3f°%n",
        stops,
        stopsDropped,
        maxDrop * 100,
        maxYJump * 100,
        maxYaw
      );
    }
    for (int f : new int[] { 15, 30, 60, 90, 120 }) {
      PetController p = start();
      double maxD = 0,
        minD = 100,
        far = 0;
      int hops = 0;
      var s = p.snapshot();
      double first = 0,
        firstd = 0;
      for (int i = 0; i < 20 * f; i++) {
        var o = new Vec2(0, (-.4 * (i + 1)) / f);
        var old = s;
        s = p.tick(1d / f, o, flat);
        double d = s.position().distance(o);
        if (first == 0 && s.state() == PetController.State.CATCH_UP) {
          first = (i + 1d) / f;
          firstd = d + old.position().distance(s.position());
        }
        if (!old.moving() && s.moving()) hops++;
        maxD = Math.max(d, maxD);
        minD = Math.min(d, minD);
        if (d > 2) far += 1d / f;
      }
      System.out.printf(
        "owner moving away 0.4m/s 20s at %dHz first catch time %.3fs distance %.3fm, d=[%.3f,%.3f] starts=%d far=%.2fs%n",
        f,
        first,
        firstd,
        minD,
        maxD,
        hops,
        far
      );
    }
    {
      PetController p = start();
      Vec2 owner = new Vec2(0, 1.3);
      int hidden = 0;
      for (int i = 0; i < 60; i++) {
        var s = p.tick(1d / 60, owner, flat);
        if (!s.visible()) hidden++;
        if (s.visible()) {
          System.out.printf(
            "overlap, hidden frames %d, when visible dt=%.3fs distance moved=%.3fm%n",
            hidden,
            (i + 1d) / 60,
            s.position().distance(owner)
          );
          break;
        }
      }
    }
    {
      PetController p = start();
      Vec2 owner = new Vec2(0, -.8);
      var s = p.snapshot();
      double dx = 0;
      for (int i = 0; i < 60; i++) {
        var old = s;
        s = p.tick(1d / 60, owner, flat);
        dx += old.position().distance(s.position());
        if (!s.moving()) {
          System.out.printf(
            "catch-up: at %.3fs moved=%.3fm drop=%.3fcm state=%s%n",
            (i + 1d) / 60,
            dx,
            100 * (PetPose.from(old).elevation()-PetPose.from(s).elevation()),
            s.state()
          );
          break;
        }
      }
    }
    {
      PetController p = start();
      Vec2 owner = new Vec2(0, -2.8);
      var s = p.snapshot();
      for (int i = 0; i < 22; i++) s = p.tick(1d / 60, owner, flat);
      var old = s;
      s = p.tick(
        1d / 60,
        owner,
        new Ground() {
          public boolean supports(Vec2 q) {
            return true;
          }

          public boolean canOccupy(Vec2 q) {
            return false;
          }
        }
      );
      System.out.printf(
        "obstacle: dx=%.3fm drop=%.3fcm state=%s visible=%s blocked=%s%n",
        s.position().distance(old.position()),
        100 * (PetPose.from(old).elevation()-PetPose.from(s).elevation()),
        s.state(),
        s.visible(),
        p.blocked()
      );
    }
    {
      PetController p = new PetController(new Random(412));
      p.spawnAt(zero, new Vec2(0, -1.35), flat);
      for (double dt : new double[] { .10, .10, .10, 0, .10 }) {
        var s = p.tick(dt, new Vec2(0, 2), flat);
        System.out.println(s + " pose=" + PetPose.from(s));
      }
    }
  }
}
