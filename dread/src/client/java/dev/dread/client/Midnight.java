package dev.dread.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.ClientClockManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;

/**
 * /time set midnight, for one pair of eyes. The world's clock keeps its own time; this player's sky races to midnight in
 * a second and a half, stays there, and lets go again. Mobs, beds and everybody else never notice.
 */
public final class Midnight {
    private static final long NIGHT = 18000L;
    /** What the clocks say for everybody else, while this player sees something different. The server hardly ever mentions them: once when you join, and when somebody changes them. */
    private static final Map<Holder<WorldClock>, ClockNetworkState> REAL = new HashMap<>();
    /** The game time {@link #REAL} was right at. */
    private static long at;
    private static int left;
    private static float turned;
    private static boolean applying;

    private Midnight() {}

    public static void begin(int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!active()) {
            // Nobody has touched the sky since: what it says now is the truth.
            REAL.replaceAll((clock, s) -> {
                ClientClockManager.ClientClockInstance now = mc.level.clockManager().getInstance(clock);
                return new ClockNetworkState(now.totalTicks(), now.partialTick(), now.rate());
            });
            at = mc.level.getGameTime();
        }
        left = Math.max(left, ticks);
    }

    public static boolean active() {
        return left > 0 || turned > 0.0F;
    }

    /** At once: the sky is what it is for everybody. */
    public static void reset() {
        boolean was = active();
        left = 0;
        turned = 0.0F;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) REAL.clear();
        else if (was) show(mc);
    }

    /** What the server just said the time is (see ClockMixin); what this player gets to see instead. */
    public static Map<Holder<WorldClock>, ClockNetworkState> see(long gameTime, Map<Holder<WorldClock>, ClockNetworkState> said) {
        if (applying) return said;
        if (active()) run(gameTime);
        else at = gameTime;
        REAL.putAll(said);
        return active() ? turn() : said;
    }

    /** The real clocks go on. */
    private static void run(long gameTime) {
        long gone = Math.max(0, gameTime - at);
        at = gameTime;
        if (gone > 0) REAL.replaceAll((clock, s) -> {
            double partial = s.partialTick() + (double) gone * s.rate();
            long full = (long) Math.floor(partial);
            return new ClockNetworkState(s.totalTicks() + full, (float) (partial - full), s.rate());
        });
    }

    private static Map<Holder<WorldClock>, ClockNetworkState> turn() {
        float k = turned * turned * (3.0F - 2.0F * turned);
        Map<Holder<WorldClock>, ClockNetworkState> out = new HashMap<>();
        REAL.forEach((clock, s) -> {
            long day = Math.floorMod(s.totalTicks(), 24000L);
            long away = Math.floorMod(NIGHT - day, 24000L);
            if (away > 12000L) away -= 24000L;
            out.put(clock, new ClockNetworkState(s.totalTicks() + Mth.floor(away * k), s.partialTick(), s.rate()));
        });
        return out;
    }

    private static void show(Minecraft mc) {
        if (REAL.isEmpty()) return;
        run(mc.level.getGameTime());
        applying = true;
        try {
            mc.level.clockManager().handleUpdates(mc.level.getGameTime(), turn());
        } finally {
            applying = false;
        }
    }

    public static void tick(Minecraft mc) {
        if (!active() || mc.level == null) return;
        if (left > 0) left--;
        turned = Mth.clamp(turned + (left > 0 ? 1.0F / 30.0F : -1.0F / 60.0F), 0.0F, 1.0F);
        show(mc);
    }
}
