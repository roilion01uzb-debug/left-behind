package dev.leftbehind.client.fx;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.dream.Endings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * What the screen does at the end: the white that the world fades into and out of, the dark as the world comes
 * apart, the nothing afterwards, and the credits. Drawn under titles and chat, so both still show over it.
 */
public final class EndScreens {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "end_screens");

    private static int whiteTicks;
    private static int whiteTotal;
    private static boolean voidOn;
    private static float voidAlpha;
    private static int creditsKind = -1;
    private static int creditsAge;
    private static int age;

    /** One line of the credits: text, scale, colour, and how much room it takes. */
    private record Row(String text, float scale, int color, int height) {}

    private static final int CREDITS_TICKS = 20 * 42;

    private EndScreens() {}

    public static void white(int ticks) {
        whiteTicks = Math.max(1, ticks);
        whiteTotal = whiteTicks;
    }

    public static void setVoid(boolean on) {
        voidOn = on;
        if (!on) {
            voidAlpha = 0.0F;
            Unmaking.reset();
        }
    }

    public static void credits(int kind) {
        creditsKind = kind;
        creditsAge = 0;
    }

    /** For the game test. */
    public static boolean showing() {
        return whiteTicks > 0 || voidOn || creditsKind >= 0 || Unmaking.active();
    }

    public static boolean creditsOn() {
        return creditsKind >= 0;
    }

    public static boolean voidOn() {
        return voidOn;
    }

    public static void reset() {
        whiteTicks = 0;
        voidOn = false;
        voidAlpha = 0.0F;
        creditsKind = -1;
        Unmaking.reset();
    }

    public static void tick(Minecraft client) {
        if (client.level == null) {
            reset();
            return;
        }
        Unmaking.tick(client);
        if (client.isPaused()) return;
        age++;
        if (whiteTicks > 0) whiteTicks--;
        voidAlpha = Mth.clamp(voidAlpha + (voidOn ? 0.02F : -0.05F), 0.0F, 1.0F);
        if (creditsKind >= 0 && ++creditsAge > CREDITS_TICKS) creditsKind = -1;
    }

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        float partial = delta.getGameTimeDeltaPartialTick(true);
        float unmade = Unmaking.progress();
        if (unmade > 0.0F) {
            // The light goes out of everything as it comes apart.
            graphics.fill(0, 0, w, h, ARGB.color(Mth.clamp(unmade * unmade * 0.7F, 0.0F, 0.7F), 0x000000));
        }
        if (voidAlpha > 0.0F) {
            graphics.fill(0, 0, w, h, ARGB.color(voidAlpha, 0x000000));
            Font font = Minecraft.getInstance().font;
            float breathe = 0.35F + 0.15F * (float) Math.sin((age + partial) * 0.04F);
            graphics.centeredText(font, "Nothing is left.", w / 2, h / 2 - 4, ARGB.color(voidAlpha * breathe, 0xB0B0B0));
        }
        if (whiteTicks > 0 && whiteTotal > 0) {
            // In fast, hold, and let the world back in slowly.
            float t = 1.0F - (whiteTicks - partial) / whiteTotal;
            float alpha = t < 0.15F ? t / 0.15F : t > 0.55F ? (1.0F - t) / 0.45F : 1.0F;
            graphics.fill(0, 0, w, h, ARGB.color(Mth.clamp(alpha, 0.0F, 1.0F), 0xF4F1EA));
        }
        if (creditsKind >= 0) extractCredits(graphics, w, h, partial);
    }

    private static void extractCredits(GuiGraphicsExtractor graphics, int w, int h, float partial) {
        Endings.Kind[] kinds = Endings.Kind.values();
        if (creditsKind >= kinds.length) return;
        Endings.Kind kind = kinds[creditsKind];
        float t = creditsAge + partial;
        float fade = Mth.clamp(Math.min(t / 40.0F, (CREDITS_TICKS - t) / 40.0F), 0.0F, 1.0F);
        graphics.fill(0, 0, w, h, ARGB.color(0.72F * fade, 0x000000));
        List<Row> rows = rows(kind);
        int height = 0;
        for (Row r : rows) height += r.height();
        // Rises from below the screen until the last line has gone off the top.
        float travel = h + height;
        float y = h - travel * Mth.clamp((t - 20.0F) / (CREDITS_TICKS - 60.0F), 0.0F, 1.0F);
        Font font = Minecraft.getInstance().font;
        for (Row r : rows) {
            if (!r.text().isEmpty() && y > -20 && y < h + 20) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(w / 2.0F, y);
                graphics.pose().scale(r.scale(), r.scale());
                graphics.centeredText(font, r.text(), 0, 0, ARGB.color(fade, r.color()));
                graphics.pose().popMatrix();
            }
            y += r.height();
        }
    }

    private static List<Row> rows(Endings.Kind kind) {
        List<Row> rows = new ArrayList<>();
        int pale = 0xD8D4CC;
        int dim = 0x8A867E;
        rows.add(new Row("LEFT BEHIND", 3.0F, 0xFFFFFF, 40));
        rows.add(new Row(kind.title, 1.6F, kind == Endings.Kind.NOTHING_LEFT ? 0xC03030 : 0xF2C46B, 22));
        rows.add(new Row(kind.subtitle, 1.0F, dim, 60));
        rows.add(new Row("Steve", 1.3F, 0x7FD3FF, 24));
        rows.add(new Row("the one who came back every time", 1.0F, dim, 40));
        rows.add(new Row("Rana", 1.3F, 0xE58FB0, 24));
        rows.add(new Row("who planted roses so nobody would get lost", 1.0F, dim, 40));
        rows.add(new Row("Black Steve", 1.3F, 0x9AA0A8, 24));
        rows.add(new Row("who held the bridge", 1.0F, dim, 40));
        rows.add(new Row("Beast Boy", 1.3F, 0x8FD07A, 24));
        rows.add(new Row("who kept drawing", 1.0F, dim, 40));
        rows.add(new Row("The Cartographer", 1.3F, 0xC9A86A, 24));
        rows.add(new Row("who wrote it all down", 1.0F, dim, 40));
        if (kind == Endings.Kind.TRUE || kind == Endings.Kind.SECRET) {
            rows.add(new Row("Alex", 1.3F, 0xF2A65A, 24));
            rows.add(new Row("who walked up from the hill one morning", 1.0F, dim, 40));
        }
        rows.add(new Row("???", 1.3F, 0xFFFFFF, 24));
        rows.add(new Row(switch (kind) {
            case NOTHING_LEFT -> "who got what he wanted";
            case LEFT_BEHIND, ONE_WITH_HIM -> "who is still there";
            default -> "who remembered all of it";
        }, 1.0F, dim, 60));
        rows.add(new Row("and you", 1.3F, pale, 24));
        rows.add(new Row(switch (kind) {
            case TRUE, SECRET -> "who stayed until morning";
            case ONE_WITH_HIM -> "who carries some of it now";
            case LEFT_BEHIND -> "who walked away";
            case NOTHING_LEFT -> "who helped";
            case DREAM -> "who will meet him again";
        }, 1.0F, dim, 80));
        if (kind == Endings.Kind.SECRET) {
            rows.add(new Row("What was here before the seed?", 1.2F, 0xB79CFF, 70));
        }
        rows.add(new Row(switch (kind) {
            case TRUE, SECRET -> "Tomorrow is already here.";
            case ONE_WITH_HIM -> "It's quieter with two.";
            case LEFT_BEHIND -> "He'll wait. Somebody should.";
            case NOTHING_LEFT -> "There was no next time.";
            case DREAM -> "Good morning.";
        }, 1.2F, pale, 50));
        rows.add(new Row("Thank you for playing.", 1.0F, dim, 20));
        return rows;
    }
}
