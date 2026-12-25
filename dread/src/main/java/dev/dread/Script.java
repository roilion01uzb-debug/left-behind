package dev.dread;

import dev.dread.api.Command;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * How one command gets written: when each line starts, how fast the letters come, whether he wipes it away and writes
 * something else, and when it runs. The server and every client work it out from the same seed, so they always agree
 * without another packet. Whatever he does before it, the line that runs has stood there, finished, for at least a second.
 */
public final class Script {
    /** The least time a finished command stands there before it runs. */
    public static final int READ_TICKS = 22;
    private static final int RAISE = 9;
    private static final int WIPE = 9;

    /**
     * One line in the air.
     *
     * @param start  first letter
     * @param typed  last letter
     * @param wiped  when he wipes it away, or -1 if it is the one that stays
     */
    public record Line(Command command, String text, int start, int typed, int wiped) {
        /** How many letters are there at this moment. */
        public int letters(float t) {
            if (t < start) return 0;
            if (t >= typed || typed == start) return text.length();
            return Math.min(text.length(), (int) ((t - start) / (typed - start) * text.length()) + 1);
        }

        /** When this letter was written. */
        public float when(int letter) {
            return start + (typed - start) * (letter / (float) Math.max(1, text.length()));
        }
    }

    public final Command command;
    public final List<Line> lines = new ArrayList<>();
    /** When it runs, in ticks from the start, or -1 if he thinks better of it. */
    public final int runs;
    /** When the block closes and his hand is down again. */
    public final int length;

    /**
     * @param feints how likely he is to write something else first (0 to 1)
     * @param mercy  how likely he is to wipe it and do nothing at all (0 to 1)
     */
    public Script(Command command, String playerName, long seed, float feints, float mercy) {
        this.command = command;
        RandomSource r = RandomSource.create(seed);
        r.nextInt();
        int t = RAISE;
        // Quick and sure, or slow enough to be cruel.
        float pace = 0.75F + r.nextFloat() * 0.75F;
        if (r.nextFloat() < feints) {
            Command other = r.nextFloat() < 0.3F ? Command.KILL : Command.his(r.nextInt(Command.values().length - 1));
            if (other == command) other = Command.his(command.ordinal() + 1);
            String text = other.text(playerName);
            // Sometimes he stops halfway through, sometimes he lets you read all of it.
            int until = r.nextBoolean() ? text.length() : Math.min(text.length(), Math.max(6, text.length() * 2 / 3));
            text = text.substring(0, until);
            int typed = t + Math.round(text.length() * pace);
            int wiped = typed + 8 + r.nextInt(14);
            lines.add(new Line(other, text, t, typed, wiped));
            t = wiped + WIPE;
        }
        String text = command.text(playerName);
        int typed = t + Math.round(text.length() * pace);
        int hold = READ_TICKS + r.nextInt(16);
        if (r.nextFloat() < mercy) {
            lines.add(new Line(command, text, t, typed, typed + hold));
            this.runs = -1;
            this.length = typed + hold + WIPE + 6;
        } else {
            lines.add(new Line(command, text, t, typed, -1));
            this.runs = typed + hold;
            this.length = this.runs + 16;
        }
    }

    /** The line that is in the air at this moment, or null. */
    public Line line(float t) {
        Line now = null;
        for (Line l : lines) if (t >= l.start && (l.wiped < 0 || t < l.wiped + WIPE)) now = l;
        return now;
    }
}
