package dev.crumble.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Breaks a box into pieces that fit together exactly. Each piece is everything that is nearer to its own seed than to any
 * other, which is much how a real solid cracks: small pieces near where it was hit, large ones further away.
 */
final class Fracture {
    /** One flat side. outside: the side of the block it was, or null for a break. */
    record Side(Vector3f[] corners, Vector3f normal, @Nullable Direction outside) {}

    private Fracture() {}

    static List<Side> box(AABB b) {
        List<Side> sides = new ArrayList<>(6);
        Vector3f mid = new Vector3f((float) (b.minX + b.maxX) / 2, (float) (b.minY + b.maxY) / 2, (float) (b.minZ + b.maxZ) / 2);
        Vector3f half = new Vector3f((float) b.getXsize() / 2, (float) b.getYsize() / 2, (float) b.getZsize() / 2);
        for (Direction d : Direction.values()) {
            Vector3f n = new Vector3f(d.getStepX(), d.getStepY(), d.getStepZ());
            Vector3f u = Math.abs(n.y) > 0.5F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), v = new Vector3f(n).cross(u);
            Vector3f[] c = new Vector3f[4];
            for (int i = 0; i < 4; i++) c[i] = new Vector3f(n).add(new Vector3f(u).mul(i == 0 || i == 3 ? -1 : 1)).add(new Vector3f(v).mul(i < 2 ? -1 : 1)).mul(half).add(mid);
            sides.add(new Side(c, n, d));
        }
        return sides;
    }

    /**
     * @param grain how much shorter it is across than along: below 1 the pieces are long in the direction of axis
     * @param hit where it was struck, or null
     */
    static List<List<Side>> shatter(AABB box, int count, float grain, Direction.Axis axis, @Nullable Vector3f hit, RandomSource r) {
        Vector3f metric = new Vector3f(axis == Direction.Axis.X ? grain : 1, axis == Direction.Axis.Y ? grain : 1, axis == Direction.Axis.Z ? grain : 1);
        metric.mul(metric);
        List<Vector3f> seeds = new ArrayList<>(count);
        for (int tries = 0; seeds.size() < count && tries < count * 8; tries++) {
            Vector3f s = new Vector3f((float) (box.minX + r.nextFloat() * box.getXsize()), (float) (box.minY + r.nextFloat() * box.getYsize()), (float) (box.minZ + r.nextFloat() * box.getZsize()));
            if (hit != null && r.nextInt(5) < 2) s.lerp(hit, 0.35F + r.nextFloat() * 0.45F);
            boolean close = false;
            for (Vector3f o : seeds) close |= o.distanceSquared(s) < 0.004F;
            if (!close) seeds.add(s);
        }
        List<List<Side>> pieces = new ArrayList<>();
        for (Vector3f s : seeds) {
            List<Side> sides = box(box);
            for (Vector3f o : seeds) {
                if (o == s) continue;
                Vector3f n = new Vector3f(o).sub(s).mul(metric);
                float at = 0.5F * (new Vector3f(o).mul(metric).dot(o) - new Vector3f(s).mul(metric).dot(s)), len = n.length();
                sides = cut(sides, n.div(len), at / len);
                if (sides.size() < 4) break;
            }
            if (sides.size() >= 4) pieces.add(sides);
        }
        return pieces;
    }

    /** A small splinter of any shape round this point. */
    static List<Side> chip(Vector3f at, float size, float grain, Direction.Axis axis, RandomSource r) {
        float w = size * 0.5F, l = w / Math.max(grain, 0.3F);
        List<Side> sides = box(new AABB(at.x - (axis == Direction.Axis.X ? l : w), at.y - (axis == Direction.Axis.Y ? l : w), at.z - (axis == Direction.Axis.Z ? l : w),
                at.x + (axis == Direction.Axis.X ? l : w), at.y + (axis == Direction.Axis.Y ? l : w), at.z + (axis == Direction.Axis.Z ? l : w)));
        for (int i = 0; i < 5; i++) {
            Vector3f n = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian());
            if (n.lengthSquared() < 0.01F) continue;
            n.normalize();
            sides = cut(sides, n, n.dot(at) + w * (0.45F + r.nextFloat() * 0.5F));
        }
        List<Side> inner = new ArrayList<>(sides.size());
        for (Side s : sides) inner.add(new Side(s.corners, s.normal, null));
        return inner;
    }

    /** Takes away everything beyond the plane, and closes the cut. */
    private static List<Side> cut(List<Side> sides, Vector3f n, float at) {
        boolean any = false;
        for (Side s : sides) for (Vector3f c : s.corners) any |= c.dot(n) > at + 1.0E-6F;
        if (!any) return sides;
        List<Side> left = new ArrayList<>();
        List<Vector3f> edge = new ArrayList<>();
        for (Side s : sides) {
            List<Vector3f> keep = new ArrayList<>();
            for (int i = 0; i < s.corners.length; i++) {
                Vector3f a = s.corners[i], b = s.corners[(i + 1) % s.corners.length];
                float da = a.dot(n) - at, db = b.dot(n) - at;
                if (da <= 0) keep.add(a);
                if (da < 0 != db < 0 && Math.abs(da - db) > 1.0E-6F) {
                    Vector3f m = new Vector3f(a).lerp(b, da / (da - db));
                    keep.add(m);
                    edge.add(m);
                }
            }
            if (keep.size() >= 3) left.add(new Side(keep.toArray(new Vector3f[0]), s.normal, s.outside));
        }
        if (edge.size() < 3) return left;
        Vector3f middle = new Vector3f();
        for (Vector3f v : edge) middle.add(v);
        middle.div(edge.size());
        Vector3f u = new Vector3f(edge.get(0)).sub(middle);
        if (u.lengthSquared() < 1.0E-10F) return left;
        u.normalize();
        Vector3f v = new Vector3f(n).cross(u);
        edge.sort((a, b) -> Float.compare(turn(a, middle, u, v), turn(b, middle, u, v)));
        List<Vector3f> once = new ArrayList<>();
        for (Vector3f p : edge) if (once.isEmpty() || once.getLast().distanceSquared(p) > 1.0E-8F) once.add(p);
        if (once.size() > 3 && once.getLast().distanceSquared(once.getFirst()) < 1.0E-8F) once.removeLast();
        if (once.size() >= 3) left.add(new Side(once.toArray(new Vector3f[0]), new Vector3f(n), null));
        return left;
    }

    private static float turn(Vector3f p, Vector3f middle, Vector3f u, Vector3f v) {
        float x = p.x - middle.x, y = p.y - middle.y, z = p.z - middle.z;
        return (float) Math.atan2(x * v.x + y * v.y + z * v.z, x * u.x + y * u.y + z * u.z);
    }
}
