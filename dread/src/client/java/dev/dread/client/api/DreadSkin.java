package dev.dread.client.api;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;

/**
 * A skin as a ghost wears it, made out of the real one as it is loaded, so it follows whatever resource pack is on. The eyes
 * are gone from the face (the light in there isn't painted on), and the one for shader packs has its dark parts lifted: there
 * a ghost is made of light, and hair that gives none would leave him without a head.
 */
public final class DreadSkin {
    private static final Map<Identifier, Identifier> MADE = new HashMap<>();

    private DreadSkin() {}

    /** @param shines for something that is drawn as light only */
    public static Identifier ghost(Identifier skin, boolean shines) {
        Identifier id = Identifier.fromNamespaceAndPath("dread", (shines ? "ghost_lit/" : "ghost/") + skin.getNamespace() + "/" + skin.getPath());
        return MADE.computeIfAbsent(id, i -> {
            Minecraft.getInstance().getTextureManager().registerAndLoad(i, new Skin(skin, shines));
            return i;
        });
    }

    private static final class Skin extends SimpleTexture {
        private final boolean shines;

        Skin(Identifier skin, boolean shines) {
            super(skin);
            this.shines = shines;
        }

        @Override
        public TextureContents loadContents(ResourceManager resources) throws IOException {
            TextureContents from = super.loadContents(resources);
            NativeImage image = from.image();
            int k = Math.max(1, image.getWidth() / 64);
            // What is under each eye goes up over it. The eyes are two pixels long, in the fifth row of the face.
            for (int x = 9 * k; x < 15 * k; x++) {
                if (x >= 11 * k && x < 13 * k) continue;
                for (int y = 12 * k; y < 13 * k; y++) image.setPixel(x, y, image.getPixel(x, y + k));
            }
            if (shines) {
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int c = image.getPixel(x, y);
                        if (ARGB.alpha(c) == 0) continue;
                        float r = ARGB.red(c) / 255.0F, g = ARGB.green(c) / 255.0F, b = ARGB.blue(c) / 255.0F;
                        float luma = 0.299F * r + 0.587F * g + 0.114F * b, want = 0.36F + 0.62F * luma, much = Math.min(6.0F, want / Math.max(0.02F, luma));
                        float grey = 0.35F + 0.35F * (1.0F - luma);
                        image.setPixel(x, y, ARGB.color(ARGB.alpha(c), part(r * much, want, grey), part(g * much, want, grey), part(b * much, want, grey)));
                    }
                }
            }
            return from;
        }

        private static int part(float colour, float grey, float much) {
            return Math.round(255.0F * Math.clamp(colour + (grey - colour) * much, 0.0F, 1.0F));
        }
    }
}
