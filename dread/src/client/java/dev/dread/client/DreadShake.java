package dev.dread.client;

/** How far the view is knocked off, in degrees, this frame: a tremble under the stare, a jolt with each strike. */
public final class DreadShake {
    private static float jolt;

    private DreadShake() {}

    /** One knock that dies away. */
    public static void jolt(float amount) {
        jolt = Math.max(jolt, amount);
    }

    public static void tick() {
        jolt = jolt < 0.02F ? 0.0F : jolt * 0.78F;
    }

    public static float[] offset(float partial) {
        float amount = Math.max(Math.max(Stare.tremble(partial), Bolts.kick() * 1.4F), jolt * 1.6F) * DreadConfig.shake;
        amount += Frames.impact() > 0.0F ? 0.8F * DreadConfig.shake : 0.0F;
        if (amount < 0.01F) return new float[] {0.0F, 0.0F};
        double t = System.nanoTime() / 1.0E9;
        // Several unrelated sines: a rough, unpredictable shake instead of a wobble.
        float yaw = (float) (Math.sin(t * 37.0) * 0.6 + Math.sin(t * 61.3 + 1.7) * 0.4) * amount;
        float pitch = (float) (Math.sin(t * 43.1 + 0.4) * 0.6 + Math.sin(t * 71.9 + 2.9) * 0.4) * amount;
        return new float[] {yaw, pitch};
    }
}
