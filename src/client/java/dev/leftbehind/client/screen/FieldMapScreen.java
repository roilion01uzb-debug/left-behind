package dev.leftbehind.client.screen;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.dream.DreamPlaces;
import dev.leftbehind.dream.DreamWorld;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Beast Boy's field map. The paper is his drawing: the four quarters, the walls, the trees, and red crosses
 * everywhere he saw the man. On top of it: every place found so far, and where you are, if you're in there.
 */
public class FieldMapScreen extends Screen {
    private static final Identifier PAPER = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/field_map.png");
    private final List<String> found;

    public FieldMapScreen(List<String> found) {
        super(Component.literal("Beast Boy's Field Map"));
        this.found = found;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int size = Math.min(256, Math.min(width - 30, height - 50));
        int x0 = (width - size) / 2;
        int y0 = (height - size) / 2 + 4;
        graphics.blit(RenderPipelines.GUI_TEXTURED, PAPER, x0, y0, 0, 0, size, size, 256, 256, 256, 256);
        graphics.centeredText(font, title.copy().withStyle(ChatFormatting.GOLD), width / 2, y0 - 14, 0xFFFFFFFF);
        String hover = null;
        int shown = 0;
        for (DreamPlaces.Place p : DreamPlaces.ALL) {
            if (!found.contains(p.id())) continue;
            shown++;
            int px = x0 + toMap(p.x(), size);
            int py = y0 + toMap(p.z(), size);
            int r = p.kind() == DreamPlaces.Kind.MAJOR ? 3 : 2;
            graphics.fill(px - r, py - r, px + r + 1, py + r + 1, 0xFF2B1D10);
            graphics.fill(px - r + 1, py - r + 1, px + r, py + r, p.kind() == DreamPlaces.Kind.MAJOR ? 0xFFE0B04A : 0xFFB89A6A);
            if (Math.abs(mouseX - px) <= r + 2 && Math.abs(mouseY - py) <= r + 2) hover = p.title();
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.level != null && DreamWorld.is(client.level)) {
            int px = x0 + toMap(Mth.floor(client.player.getX()), size);
            int py = y0 + toMap(Mth.floor(client.player.getZ()), size);
            // You: a little arrow, the way you're facing.
            float yaw = client.player.getYRot();
            double dx = -Math.sin(Math.toRadians(yaw));
            double dz = Math.cos(Math.toRadians(yaw));
            for (int i = 0; i <= 4; i++) {
                int ax = px + (int) Math.round(dx * i);
                int ay = py + (int) Math.round(dz * i);
                graphics.fill(ax - 1, ay - 1, ax + 1, ay + 1, 0xFF1E5AA8);
            }
            graphics.fill(px - 2, py - 2, px + 2, py + 2, 0xFF2E7AD8);
        }
        String foot = shown == 0 ? "Nothing found yet. He left the rest blank for you." : shown + " places marked. The red crosses are his.";
        graphics.centeredText(font, foot, width / 2, y0 + size + 6, 0xFFBBBBBB);
        if (hover != null) graphics.setTooltipForNextFrame(Component.literal(hover), mouseX, mouseY);
    }

    /** World x or z (-256 to 255) to a pixel on the paper. */
    private static int toMap(int v, int size) {
        return Mth.clamp((int) ((v + DreamWorld.HALF) / (double) (DreamWorld.HALF * 2) * size), 0, size - 1);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
