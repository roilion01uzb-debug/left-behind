package dev.leftbehind.client.face;

import com.mojang.blaze3d.platform.NativeImage;
import dev.leftbehind.client.face.FaceFrame.Brow;
import dev.leftbehind.client.face.FaceFrame.Line;
import java.util.Arrays;

/**
 * Paints Steve's face into a copy of the skin the game uses, one whole skin pixel at a time and never anything finer:
 * smaller detail than the rest of his head looked wrong on him. His eyes shut or look aside, his mouth takes the shape
 * of what he says, and a mood is a shade on a pixel or two. The rest of what he feels is in how he stands (see
 * {@link BodyLanguage}). At rest the copy is exactly the skin.
 *
 * <p>On the 8 by 8 face: eyes on row 4 (white at x 1 and 6, pupils at 2 and 5), nose on row 5, lips on row 6 at x 3
 * and 4, beard around and below them.
 */
public final class FacePainter {
    /** The whole skin, ARGB, row by row. */
    private final int[] skin;
    private final int size;
    /** Real pixels to a skin pixel: 1, or more in a high resolution pack. */
    private final int scale;
    private final int lid, crease, white, iris, dark, lip, beard, inside;

    public FacePainter(NativeImage image) {
        if (image.getWidth() != image.getHeight() || image.getWidth() % 64 != 0) {
            throw new IllegalArgumentException("not a player skin: " + image.getWidth() + "x" + image.getHeight());
        }
        size = image.getWidth();
        scale = size / 64;
        skin = image.getPixels();
        int cheek = cell(3, 4);
        white = cell(1, 4);
        iris = cell(2, 4);
        dark = cell(5, 6);
        lip = cell(3, 6);
        beard = cell(1, 6);
        lid = mix(cheek, dark, 0.5F);
        crease = mix(cheek, mix(cell(0, 0), dark, 0.5F), 0.62F);
        inside = mix(dark, 0xFF000000, 0.6F);
    }

    public int size() {
        return size;
    }

    /** The colour in the middle of one of the 64 pixels of the face. */
    private int cell(int x, int y) {
        return skin[((8 + y) * scale + scale / 2) * size + (8 + x) * scale + scale / 2];
    }

    /** Everything that isn't the face: once for each new texture. */
    public void whole(NativeImage out) {
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) out.setPixel(x, y, skin[y * size + x]);
    }

    public void paint(FaceFrame f, NativeImage out) {
        int[] cells = cells(f);
        for (int cy = 0; cy < 8; cy++) {
            for (int cx = 0; cx < 8; cx++) {
                int c = cells[cy * 8 + cx];
                for (int y = (8 + cy) * scale; y < (9 + cy) * scale; y++) {
                    for (int x = (8 + cx) * scale; x < (9 + cx) * scale; x++) out.setPixel(x, y, c == 0 ? skin[y * size + x] : c);
                }
            }
        }
    }

    /** What this frame changes: a colour for each of the 64 pixels of the face, or 0 to leave the skin alone. */
    public int[] cells(FaceFrame f) {
        int[] p = new int[64];
        Arrays.fill(p, 0);
        for (int side = 0; side < 2; side++) {
            int outer = side == 0 ? 1 : 6, inner = side == 0 ? 2 : 5;
            if (f.shut()) {
                p[4 * 8 + outer] = lid;
                p[4 * 8 + inner] = lid;
            } else if (side == 0 ? f.look() < 0 : f.look() > 0) {
                p[4 * 8 + outer] = iris;
                p[4 * 8 + inner] = white;
            }
            if (f.low() && !f.shut()) {
                p[4 * 8 + outer] = mix(f.look() == (side == 0 ? -1 : 1) ? iris : cell(outer, 4), lid, 0.42F);
                p[4 * 8 + inner] = mix(f.look() == (side == 0 ? -1 : 1) ? white : cell(inner, 4), lid, 0.42F);
            }
            Brow b = side == 0 ? f.browL() : f.browR();
            switch (b) {
                case ANGRY -> shade(p, inner, 3, 0.7F);
                case SAD -> shade(p, outer, 3, 0.55F);
                case LOW -> {
                    shade(p, outer, 3, 0.4F);
                    shade(p, inner, 3, 0.4F);
                }
                default -> { }
            }
        }
        switch (f.line()) {
            case SMILE -> {
                shade(p, 2, 5, 0.55F);
                shade(p, 5, 5, 0.55F);
            }
            case SMIRK -> shade(p, 5, 5, 0.55F);
            case FROWN -> {
                p[7 * 8 + 1] = mix(cell(1, 7), dark, 0.5F);
                p[7 * 8 + 6] = mix(cell(6, 7), dark, 0.5F);
            }
            case TIGHT -> p[6 * 8 + 3] = p[6 * 8 + 4] = mix(lip, dark, 0.6F);
            default -> { }
        }
        // Each step opens further than the one before: open is the lower lip a pixel down with the dark of his mouth above
        // it, small is half way there, wide is the corners too. Round is a small dark hole with the corners drawn in.
        switch (f.lips()) {
            case SMALL -> {
                for (int x = 3; x <= 4; x++) {
                    p[6 * 8 + x] = mix(lip, inside, 0.6F);
                    p[7 * 8 + x] = mix(cell(x, 7), lip, 0.5F);
                }
            }
            case OPEN -> {
                p[6 * 8 + 3] = p[6 * 8 + 4] = inside;
                p[7 * 8 + 3] = p[7 * 8 + 4] = lip;
            }
            case WIDE -> {
                for (int x = 2; x <= 5; x++) p[6 * 8 + x] = inside;
                p[7 * 8 + 3] = p[7 * 8 + 4] = lip;
            }
            case ROUND -> {
                p[6 * 8 + 3] = p[6 * 8 + 4] = inside;
                p[6 * 8 + 2] = mix(cell(2, 6), beard, 0.6F);
                p[6 * 8 + 5] = mix(cell(5, 6), beard, 0.6F);
            }
            default -> { }
        }
        return p;
    }

    private void shade(int[] p, int x, int y, float t) {
        p[y * 8 + x] = mix(cell(x, y), crease, t);
    }

    static int mix(int a, int b, float t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }
}
