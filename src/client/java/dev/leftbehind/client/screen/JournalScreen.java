package dev.leftbehind.client.screen;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.JournalPayload;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * The journal as a book: the chapters down the left page, and on the right whatever you opened, a page at a time.
 * It opens on "Now": the one thing to do next, where Steve is, and how close Herobrine is and why. Chapters with nothing
 * in them yet aren't listed at all.
 * Entries found since you last looked carry a red mark. Everything is written in ink on old paper, so the colours
 * the server uses on a dark background are swapped for inks that read on parchment.
 */
public class JournalScreen extends Screen {
    private static final Identifier BOOK = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/journal.png");
    private static final int TEX_W = 512;
    private static final int TEX_H = 320;
    /** The writing areas on the texture: left page, right page (x0, y0, x1, y1). */
    private static final int[] LEFT = {30, 26, 240, 296};
    private static final int[] RIGHT = {270, 26, 484, 296};

    static final int INK = 0xFF2B1D10;
    private static final int FADED = 0xFF7D6B55;
    private static final int MARK = 0xFF9A1E1E;

    /** The chapters on the left: the pages written fresh each time, then each section of what you have found. */
    static final int NOW = -5;
    static final int HAPPENED = -4;
    static final int RULES = -3;
    static final int STEVE = -2;
    static final int CROSSINGS = -1;

    private final JournalPayload data;
    private final Set<String> fresh = new HashSet<>();
    private int chapter = NOW;
    private @Nullable String entry;
    private int page;
    private int pages = 1;
    /** Where the book is on screen, and how much smaller than the texture it is drawn. */
    private int bx;
    private int by;
    private float scale = 1f;
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x0, int y0, int x1, int y1, Runnable action) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    /** One line on a page, maybe something to click. */
    private record Line(FormattedCharSequence text, int color, @Nullable Runnable action, boolean bar) {
        Line(FormattedCharSequence text, int color, @Nullable Runnable action) {
            this(text, color, action, false);
        }
    }

    public JournalScreen(JournalPayload data) {
        super(Component.literal("Journal"));
        this.data = data;
        for (int i = data.seen(); i < data.ids().size(); i++) fresh.add(data.ids().get(i));
        if (!data.focus().isEmpty() && Journal.entry(data.focus()) != null) {
            Journal.Entry e = Journal.entry(data.focus());
            chapter = e.section().ordinal();
            entry = e.id();
        }
    }

    // ---- what the tests look at ---------------------------------------------------------

    public int freshCount() {
        return fresh.size();
    }

    public @Nullable String openEntry() {
        return entry;
    }

    public int chapter() {
        return chapter;
    }

    /** Opens a chapter (NOW, HAPPENED, ... or a section's ordinal). */
    public void showChapter(int which) {
        chapter = which;
        entry = null;
        page = 0;
        turn();
    }

    public void showEntry(String id) {
        Journal.Entry e = Journal.entry(id);
        if (e == null || !data.ids().contains(id)) return;
        chapter = e.section().ordinal();
        entry = id;
        page = 0;
        // Read now: no longer new.
        fresh.remove(id);
        turn();
    }

    // ---- drawing ----------------------------------------------------------------------------

    @Override
    protected void init() {
        int w = Math.min(width - 16, 520);
        int h = Math.round(w * TEX_H / (float) TEX_W);
        if (h > height - 16) {
            h = height - 16;
            w = Math.round(h * TEX_W / (float) TEX_H);
        }
        scale = w / (float) TEX_W;
        bx = (width - w) / 2;
        by = (height - h) / 2;
    }

    private int sx(int texX) {
        return bx + Math.round(texX * scale);
    }

    private int sy(int texY) {
        return by + Math.round(texY * scale);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        hits.clear();
        int w = Math.round(TEX_W * scale);
        int h = Math.round(TEX_H * scale);
        graphics.blit(RenderPipelines.GUI_TEXTURED, BOOK, bx, by, 0f, 0f, w, h, TEX_W, TEX_H, TEX_W, TEX_H);
        drawIndex(graphics, mouseX, mouseY);
        drawPage(graphics, mouseX, mouseY);
    }

    private void drawIndex(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x0 = sx(LEFT[0]);
        int x1 = sx(LEFT[2]);
        int y = sy(LEFT[1]);
        Component head = Component.literal("Journal").withStyle(ChatFormatting.BOLD);
        graphics.text(font, head, (x0 + x1 - font.width(head)) / 2, y, INK, false);
        y += 11;
        graphics.fill(x0 + 10, y, x1 - 10, y + 1, 0x662B1D10);
        y += 6;
        y = indexLine(graphics, mouseX, mouseY, x0, x1, y, NOW, "Now", "", INK, 0);
        if (!data.happened().isEmpty()) y = indexLine(graphics, mouseX, mouseY, x0, x1, y, HAPPENED, "What happened", "", INK, 0);
        if (!data.rules().isEmpty()) y = indexLine(graphics, mouseX, mouseY, x0, x1, y, RULES, "What to do when...", "", INK, 0);
        if (!data.steve().isEmpty()) y = indexLine(graphics, mouseX, mouseY, x0, x1, y, STEVE, "Steve", "", INK, 0);
        if (!data.crossings().isEmpty()) y = indexLine(graphics, mouseX, mouseY, x0, x1, y, CROSSINGS, "The crossings", "", INK, 0);
        if (!data.ids().isEmpty()) {
            y += 6;
            graphics.text(font, Component.literal("Found so far").withStyle(ChatFormatting.ITALIC), x0, y, FADED, false);
            y += 13;
        }
        for (Journal.Section section : Journal.Section.values()) {
            int have = 0;
            int fresh = 0;
            for (String id : data.ids()) {
                Journal.Entry e = Journal.entry(id);
                if (e != null && e.section() == section) {
                    have++;
                    if (this.fresh.contains(id)) fresh++;
                }
            }
            if (have > 0) y = indexLine(graphics, mouseX, mouseY, x0, x1, y, section.ordinal(), section.title, "" + have, ink(section.color), fresh);
        }
        String hint = fresh.isEmpty() ? "Nothing new." : fresh.size() == 1 ? "1 new page, marked in red." : fresh.size() + " new pages, marked in red.";
        List<FormattedCharSequence> lines = font.split(Component.literal(hint), x1 - x0);
        int bottom = sy(LEFT[3]) - 9 - (lines.size() - 1) * 10;
        for (FormattedCharSequence line : lines) {
            graphics.text(font, line, x0, bottom, FADED, false);
            bottom += 10;
        }
    }

    private int indexLine(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int x0, int x1, int y, int which, String label,
                          String count, int color, int fresh) {
        boolean selected = chapter == which;
        boolean hover = mouseX >= x0 && mouseX < x1 && mouseY >= y - 1 && mouseY < y + 10;
        if (selected) graphics.fill(x0 - 3, y - 2, x1, y + 10, 0x302B1D10);
        else if (hover) graphics.fill(x0 - 3, y - 2, x1, y + 10, 0x1A2B1D10);
        // On the right: how many found, and how many of those are new. The name gets what room is left.
        int right = x1 - 2;
        if (fresh > 0) {
            String mark = "+" + fresh;
            right -= font.width(mark);
            graphics.text(font, mark, right, y, MARK, false);
            right -= 4;
        }
        if (!count.isEmpty()) {
            right -= font.width(count);
            graphics.text(font, count, right, y, FADED, false);
            right -= 6;
        }
        String prefix = selected ? "› " : "  ";
        String text = label;
        int room = right - x0 - font.width(prefix);
        if (font.width(text) > room) text = font.plainSubstrByWidth(text, Math.max(0, room - font.width("..."))) + "...";
        graphics.text(font, prefix + text, x0, y, color, false);
        hits.add(new Hit(x0 - 3, y - 2, x1, y + 10, () -> showChapter(which)));
        return y + 13;
    }

    private void drawPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x0 = sx(RIGHT[0]);
        int x1 = sx(RIGHT[2]);
        int top = sy(RIGHT[1]);
        int bottom = sy(RIGHT[3]) - 12;
        int width = x1 - x0;
        // The heading.
        Component heading = heading();
        List<FormattedCharSequence> head = font.split(heading, width);
        int y = top;
        for (FormattedCharSequence line : head) {
            graphics.text(font, line, x0, y, INK, false);
            y += 10;
        }
        graphics.fill(x0, y + 1, x1, y + 2, 0x662B1D10);
        y += 7;
        // The lines, a page at a time.
        List<Line> lines = body(width);
        int perPage = Math.max(1, (bottom - y) / 10);
        pages = Math.max(1, (lines.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        int from = page * perPage;
        for (int i = from; i < Math.min(lines.size(), from + perPage); i++) {
            Line line = lines.get(i);
            boolean hover = line.action() != null && mouseX >= x0 && mouseX < x1 && mouseY >= y - 1 && mouseY < y + 9;
            if (hover) graphics.fill(x0 - 2, y - 1, x1, y + 9, 0x1A2B1D10);
            if (line.bar()) bar(graphics, x0, x1, y);
            graphics.text(font, line.text(), x0, y, line.color(), false);
            if (line.action() != null) hits.add(new Hit(x0 - 2, y - 1, x1, y + 9, line.action()));
            y += 10;
        }
        // Underneath: back, and page turns.
        int foot = sy(RIGHT[3]) - 9;
        if (entry != null) {
            link(graphics, mouseX, mouseY, "‹ Back", x0, foot, () -> {
                entry = null;
                page = 0;
                turn();
            });
        }
        if (pages > 1) {
            String count = (page + 1) + " / " + pages;
            int cx = (x0 + x1) / 2;
            graphics.text(font, count, cx - font.width(count) / 2, foot, FADED, false);
            if (page > 0) link(graphics, mouseX, mouseY, "‹", cx - font.width(count) / 2 - 14, foot, () -> {
                page--;
                turn();
            });
            if (page < pages - 1) link(graphics, mouseX, mouseY, "›", cx + font.width(count) / 2 + 8, foot, () -> {
                page++;
                turn();
            });
        }
    }

    /** How much he has noticed you, drawn in ink: a scratched box, filled as far as it goes, with a tick at each step. */
    private void bar(GuiGraphicsExtractor graphics, int x0, int x1, int y) {
        int right = x1 - 4;
        int w = right - x0;
        graphics.fill(x0, y, right, y + 7, 0x662B1D10);
        graphics.fill(x0 + 1, y + 1, right - 1, y + 6, 0xFFD9C7A2);
        int n = Math.max(0, Math.min(100, data.notice()));
        int fill = Math.round((w - 2) * n / 100f);
        graphics.fill(x0 + 1, y + 1, x0 + 1 + fill, y + 6, n >= 70 ? MARK : n >= 45 ? 0xFF87500A : 0xFF5E4E3C);
        for (int step : new int[]{20, 45, 70}) graphics.fill(x0 + w * step / 100, y, x0 + w * step / 100 + 1, y + 7, 0x882B1D10);
    }

    private void link(GuiGraphicsExtractor graphics, int mouseX, int mouseY, String text, int x, int y, Runnable action) {
        int w = font.width(text);
        boolean hover = mouseX >= x - 3 && mouseX < x + w + 3 && mouseY >= y - 2 && mouseY < y + 10;
        graphics.text(font, text, x, y, hover ? MARK : INK, false);
        hits.add(new Hit(x - 3, y - 2, x + w + 3, y + 10, action));
    }

    private Component heading() {
        if (entry != null) {
            Journal.Entry e = Journal.entry(entry);
            if (e != null) return Component.literal(e.title()).withStyle(ChatFormatting.BOLD);
        }
        return Component.literal(switch (chapter) {
            case NOW -> "Now";
            case HAPPENED -> "What happened";
            case RULES -> "What to do when...";
            case STEVE -> "Steve";
            case CROSSINGS -> "The crossings";
            default -> Journal.Section.values()[chapter].title;
        }).withStyle(ChatFormatting.BOLD);
    }

    /** Everything on the right-hand page, wrapped to its width. */
    private List<Line> body(int width) {
        List<Line> out = new ArrayList<>();
        if (entry != null) {
            Journal.Entry e = Journal.entry(entry);
            if (e == null) return out;
            wrap(out, Component.literal(e.section().title).withStyle(ChatFormatting.ITALIC), ink(e.section().color), width, null);
            out.add(new Line(FormattedCharSequence.EMPTY, INK, null));
            String[] paragraphs = e.text().split("\n\n");
            for (int i = 0; i < paragraphs.length; i++) {
                wrap(out, Component.literal(paragraphs[i]), INK, width, null);
                if (i < paragraphs.length - 1) out.add(new Line(FormattedCharSequence.EMPTY, INK, null));
            }
            return out;
        }
        if (chapter < 0) {
            List<Component> lines = switch (chapter) {
                case HAPPENED -> data.happened();
                case RULES -> data.rules();
                case STEVE -> data.steve();
                case CROSSINGS -> data.crossings();
                default -> data.now();
            };
            for (Component line : lines) {
                wrap(out, inked(line), INK, width, null);
                // The rules are one sentence each: air between them.
                if (chapter == RULES) out.add(new Line(FormattedCharSequence.EMPTY, INK, null));
            }
            if (chapter == NOW) {
                out.add(new Line(FormattedCharSequence.EMPTY, INK, null));
                wrap(out, Component.literal("Herobrine").withStyle(ChatFormatting.BOLD), MARK, width, null);
                out.add(new Line(FormattedCharSequence.EMPTY, INK, null, true));
                for (Component line : data.him()) wrap(out, inked(line), INK, width, null);
            }
            return out;
        }
        Journal.Section section = Journal.Section.values()[chapter];
        for (String id : data.ids()) {
            Journal.Entry e = Journal.entry(id);
            if (e == null || e.section() != section) continue;
            boolean isNew = fresh.contains(id);
            MutableComponent title = Component.literal(isNew ? "• " : "  ").withStyle(s -> s.withColor(MARK & 0xFFFFFF))
                    .append(Component.literal(e.title()).withStyle(s -> s.withColor(ink(section.color) & 0xFFFFFF)));
            wrap(out, title, INK, width, () -> showEntry(id));
        }
        if (!out.isEmpty()) {
            out.add(new Line(FormattedCharSequence.EMPTY, INK, null));
            wrap(out, Component.literal("Click a title to read it.").withStyle(ChatFormatting.ITALIC), FADED, width, null);
        }
        return out;
    }

    private void wrap(List<Line> out, Component text, int color, int width, @Nullable Runnable action) {
        if (text.getString().isBlank()) {
            out.add(new Line(FormattedCharSequence.EMPTY, color, null));
            return;
        }
        for (FormattedCharSequence line : font.split(text, width)) out.add(new Line(line, color, action));
    }

    // ---- ink ----------------------------------------------------------------------------------

    /** The server's colours are for a dark screen. On paper, each becomes an ink of the same family. */
    static int ink(int rgb) {
        return 0xFF000000 | switch (rgb & 0xFFFFFF) {
            case 0xFFFFFF, 0x000000 -> 0x2B1D10;
            case 0xAAAAAA -> 0x5E4E3C;
            case 0x555555 -> 0x8C7B66;
            case 0xFFAA00 -> 0x87500A;
            case 0xFFFF55 -> 0x6E5C00;
            case 0x55FFFF, 0x00AAAA -> 0x1C5866;
            case 0x55FF55 -> 0x2C6624;
            case 0x00AA00 -> 0x2B5420;
            case 0xFF5555 -> 0x8E2020;
            case 0xAA0000 -> 0x6E1414;
            case 0xFF55FF -> 0x6A2A6E;
            case 0xAA00AA -> 0x55205A;
            case 0x5555FF -> 0x2A3A8A;
            case 0x0000AA -> 0x1A2A6A;
            default -> {
                // Something else: halfway to ink.
                int r = ((rgb >> 16 & 0xFF) + 0x2B) / 3;
                int g = ((rgb >> 8 & 0xFF) + 0x1D) / 3;
                int b = ((rgb & 0xFF) + 0x10) / 3;
                yield r << 16 | g << 8 | b;
            }
        };
    }

    static int ink(ChatFormatting format) {
        TextColor c = Component.empty().withStyle(format).getStyle().getColor();
        return c == null ? INK : ink(c.getValue());
    }

    /** A copy of a line with every colour turned into its ink. */
    static Component inked(Component line) {
        MutableComponent out = Component.empty();
        line.visit((style, text) -> {
            TextColor color = style.getColor();
            int ink = color == null ? INK : ink(color.getValue());
            out.append(Component.literal(text).withStyle(style.withColor(ink & 0xFFFFFF)));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    // ---- input ----------------------------------------------------------------------------------

    private void turn() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.PAGE.value(), 0.9f + (float) Math.random() * 0.2f, 0.6f));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (Hit hit : List.copyOf(hits)) {
                if (hit.contains(event.x(), event.y())) {
                    hit.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY < 0 && page < pages - 1) {
            page++;
            turn();
            return true;
        }
        if (scrollY > 0 && page > 0) {
            page--;
            turn();
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if ((key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_PAGEDOWN) && page < pages - 1) {
            page++;
            turn();
            return true;
        }
        if ((key == InputConstants.KEY_LEFT || key == InputConstants.KEY_PAGEUP) && page > 0) {
            page--;
            turn();
            return true;
        }
        if (key == InputConstants.KEY_BACKSPACE && entry != null) {
            entry = null;
            page = 0;
            turn();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
