package dev.dread.client;

/** How far the view is knocked off, in degrees, this frame: a tremble under the stare, a jolt with each strike. */
public final class DreadShake {
    private DreadShake() {}

    public static float[] offset(float partial) {
        float amount = Math.max(Stare.tremble(partial), Bolts.kick() * 1.4F) * DreadConfig.shake;
        if (Frames.active()) amount += 0.3F * DreadConfig.shake;
        if (amount < 0.01F) return new float[] {0.0F, 0.0F};
        double t = System.nanoTime() / 1.0E9;
        // Several unrelated sines: a rough, unpredictable shake instead of a wobble.
        float yaw = (float) (Math.sin(t * 37.0) * 0.6 + Math.sin(t * 61.3 + 1.7) * 0.4) * amount;
        float pitch = (float) (Math.sin(t * 43.1 + 0.4) * 0.6 + Math.sin(t * 71.9 + 2.9) * 0.4) * amount;
        return new float[] {yaw, pitch};
    }
}
