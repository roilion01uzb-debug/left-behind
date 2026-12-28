package dev.crumble;

import net.minecraft.world.phys.Vec3;

/**
 * How something tall falls over: slowly at first, then faster and faster, as a real one does. Server and client work it out
 * from the same numbers, so what you see hits the ground in the tick in which its wood drops.
 *
 * @param foot the edge it turns over, @param dir which way (flat, length 1), @param length how tall, @param end where it is stopped, radians,
 * @param gap how far it first drops, onto what is left of the trunk or the ground: foot is down there already
 */
public record Topple(Vec3 foot, Vec3 dir, float length, float end, float gap) {
    /** How high above its foot it still is after t ticks. */
    public double above(double t) {
        return Math.max(0.0, gap - 0.022 * t * t);
    }


    /** Its angle at the end of every tick, the last one being {@link #end}. */
    public float[] curve() {
        float[] all = new float[200];
        float angle = 0.03F, speed = 0.0F, pull = 0.06F / Math.clamp(length, 4.0F, 14.0F);
        int n = 0;
        while (angle < end && n < 199) {
            all[n++] = angle;
            speed += pull * (float) Math.sin(Math.min(angle, 1.5F));
            angle += speed;
        }
        all[n++] = end;
        return java.util.Arrays.copyOf(all, n);
    }

    /** Where a point of it is when it leans this far. */
    public Vec3 at(Vec3 p, double angle) {
        Vec3 r = p.subtract(foot).add(0, -gap, 0);
        double along = r.x * dir.x + r.z * dir.z, c = Math.cos(angle), s = Math.sin(angle);
        double a = along * c + r.y * s;
        return new Vec3(p.x + dir.x * (a - along), foot.y + r.y * c - along * s, p.z + dir.z * (a - along));
    }
}
