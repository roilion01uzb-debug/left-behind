package dev.leftbehind.client.screen;

import dev.leftbehind.LeftBehind;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The Torn Canvas, close up: four strips, each either the painting or the bare back of the canvas where it tore.
 * Left to right: Steve, Rana, Black Steve, Beast Boy.
 */
public class CanvasScreen extends Screen {
    private static final Identifier WHOLE = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/torn_canvas_whole.png");
    private static final Identifier TORN = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/torn_canvas_torn.png");
    private static final String[] NAMES = {"Steve", "Rana", "Black Steve", "Beast Boy"};
    private final int mask;

    public CanvasScreen(int mask) {
        super(Component.literal("The Torn Canvas"));
        this.mask = mask;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int size = Math.min(256, Math.min(width - 40, height - 70)) / 64 * 64;
        int x0 = (width - size) / 2;
        int y0 = (height - size) / 2 - 6;
        int strip = size / 4;
        graphics.fill(x0 - 6, y0 - 6, x0 + size + 6, y0 + size + 6, 0xFF3A2A1C);
        graphics.fill(x0 - 4, y0 - 4, x0 + size + 4, y0 + size + 4, 0xFF6B4E33);
        for (int i = 0; i < 4; i++) {
            boolean whole = (mask & (1 << i)) != 0;
            graphics.blit(RenderPipelines.GUI_TEXTURED, whole ? WHOLE : TORN, x0 + i * strip, y0, i * 16, 0, strip, size, 16, 64, 64, 64);
        }
        graphics.centeredText(font, title.copy().withStyle(ChatFormatting.GOLD), width / 2, y0 - 20, 0xFFFFFFFF);
        int restored = Integer.bitCount(mask);
        String line = restored == 4 ? "All four of them." : restored + " of 4 strips are whole.";
        graphics.centeredText(font, line, width / 2, y0 + size + 12, 0xFFBBBBBB);
        if (mouseY >= y0 && mouseY < y0 + size && mouseX >= x0 && mouseX < x0 + size) {
            int i = (mouseX - x0) / strip;
            boolean whole = (mask & (1 << i)) != 0;
            graphics.centeredText(font, whole ? NAMES[i] : NAMES[i] + " (torn)", width / 2, y0 + size + 24, whole ? 0xFFE8D9B0 : 0xFF8A8A8A);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
