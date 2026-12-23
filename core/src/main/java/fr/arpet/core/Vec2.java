package fr.arpet.core;

/** Horizontal local coordinates in metres (x,z). */
public record Vec2(double x, double z) {
    public Vec2 {
        if (!Double.isFinite(x) || !Double.isFinite(z)) throw new IllegalArgumentException("Invalid coordinate");
    }
    public Vec2 plus(Vec2 v) { return new Vec2(x + v.x, z + v.z); }
    public Vec2 minus(Vec2 v) { return new Vec2(x - v.x, z - v.z); }
    public Vec2 times(double v) { return new Vec2(x * v, z * v); }
    public double length() { return Math.hypot(x, z); }
    public double distance(Vec2 v) { return minus(v).length(); }
    public Vec2 unit() { double n = length(); return n < 1e-9 ? new Vec2(0,0) : times(1/n); }
    public static Vec2 polar(double angle, double radius) {
        return new Vec2(Math.sin(angle)*radius, Math.cos(angle)*radius);
    }
}
