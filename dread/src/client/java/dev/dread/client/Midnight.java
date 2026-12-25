package dev.dread.client;

import java.util.HashMap;
import java.util.Map;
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
    private static Map<Holder<WorldClock>, ClockNetworkState> real = new HashMap<>();
    private static int left;
    private static float turned;
    private static boolean applying;

    private Midnight() {}

    public static void begin(int ticks) {
        left = Math.max(left, ticks);
    }

    public static boolean active() {
        return left > 0 || turned > 0.0F;
    }

    public static void reset() {
        left = 0;
        turned = 0.0F;
        real = new HashMap<>();
    }

    /** What the server just said the time is (see ClockMixin); what this player gets to see instead. */
    public static Map<Holder<WorldClock>, ClockNetworkState> see(Map<Holder<WorldClock>, ClockNetworkState> said) {
        if (applying) return said;
        real.putAll(said);
        return active() ? turn() : said;
    }

    private static Map<Holder<WorldClock>, ClockNetworkState> turn() {
        float k = turned * turned * (3.0F - 2.0F * turned);
        Map<Holder<WorldClock>, ClockNetworkState> out = new HashMap<>();
        real.forEach((clock, s) -> {
            long day = Math.floorMod(s.totalTicks(), 24000L);
            long away = Math.floorMod(NIGHT - day, 24000L);
            if (away > 12000L) away -= 24000L;
            out.put(clock, new ClockNetworkState(s.totalTicks() + Mth.floor(away * k), s.partialTick(), s.rate()));
        });
        return out;
    }

    public static void tick(Minecraft mc) {
        if (!active() || mc.level == null) return;
        if (left > 0) left--;
        turned = Mth.clamp(turned + (left > 0 ? 1.0F / 30.0F : -1.0F / 60.0F), 0.0F, 1.0F);
        // The server only says the time once a second; in between it runs on here.
        real.replaceAll((clock, s) -> new ClockNetworkState(s.totalTicks() + (s.rate() > 0.0F ? Math.max(1, Math.round(s.rate())) : 0), s.partialTick(), s.rate()));
        if (real.isEmpty()) return;
        applying = true;
        try {
            mc.level.clockManager().handleUpdates(mc.level.getGameTime(), turn());
        } finally {
            applying = false;
        }
    }
}
