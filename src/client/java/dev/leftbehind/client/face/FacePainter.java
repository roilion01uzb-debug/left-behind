package dev.leftbehind.client.face;

import com.mojang.blaze3d.platform.NativeImage;
import dev.leftbehind.client.face.FaceFrame.Brow;
import dev.leftbehind.client.face.FaceFrame.Mouth;

/**
 * Paints Steve's face from the skin the game uses, one whole skin pixel at a time and never anything finer: smaller
 * detail than the rest of his head looked wrong on him. Eyes shut or look aside, the mouth opens while he talks, and a
 * mood is a shade on a pixel or two. The rest of what he feels is in how he stands (see {@link BodyLanguage}).
 *
 * <p>On the 8 by 8 face: eyes on row 4 (white at x 1 and 6, pupils at 2 and 5), nose on row 5, mouth on row 6, beard below.
 */
public final class FacePainter {
    /** The face as the skin has it, doubled. */
    private final int[] base = new int[256];
    private final int lid, crease, white, iris, mouthDark, lip, beard;

    /** face: the 8 by 8 front of the head from the skin, ARGB, row by row. */
    public FacePainter(int[] face) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) base[y * 16 + x] = face[(y / 2) * 8 + x / 2];
        }
        int skin = face[4 * 8 + 3];
        white = face[4 * 8 + 1];
        iris = face[4 * 8 + 2];
        mouthDark = face[6 * 8 + 5];
        lip = face[6 * 8 + 3];
        beard = face[6 * 8 + 1];
        lid = mix(skin, mouthDark, 0.28F);
        crease = mix(skin, mix(face[0], mouthDark, 0.5F), 0.62F);
    }

    public void paint(FaceFrame f, NativeImage out) {
        int[] px = pixels(f);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) out.setPixel(x, y, px[y * 16 + x]);
        }
    }

    /** The face for this frame, 16 by 16 ARGB (every skin pixel doubled). */
    public int[] pixels(FaceFrame f) {
        int[] p = new int[64];
        for (int i = 0; i < 64; i++) p[i] = base[(i / 8) * 2 * 16 + (i % 8) * 2];
        // Eyes: shut is a lid, otherwise the pupil sits on one side of the eye or the other.
        boolean shut = f.eyes() <= 1;
        for (int side = 0; side < 2; side++) {
            int white = side == 0 ? 1 : 6, inner = side == 0 ? 2 : 5;
            if (shut) {
                p[4 * 8 + white] = lid;
                p[4 * 8 + inner] = lid;
            } else {
                boolean outer = side == 0 ? f.lookX() <= -2 : f.lookX() >= 2;
                p[4 * 8 + white] = outer ? this.iris : this.white;
                p[4 * 8 + inner] = outer ? this.white : this.iris;
            }
            // Brow: a shade on the pixel over the eye, nothing more.
            Brow b = side == 0 ? f.browL() : f.browR();
            switch (b) {
                case ANGRY -> p[3 * 8 + inner] = mix(p[3 * 8 + inner], crease, 0.7F);
                case SAD -> p[3 * 8 + white] = mix(p[3 * 8 + white], crease, 0.55F);
                case LOW -> {
                    p[3 * 8 + white] = mix(p[3 * 8 + white], crease, 0.4F);
                    p[3 * 8 + inner] = mix(p[3 * 8 + inner], crease, 0.4F);
                }
                default -> { }
            }
        }
        Mouth m = f.mouth();
        int open = f.open();
        if (open > 0) {
            p[6 * 8 + 3] = mouthDark;
            p[6 * 8 + 4] = mouthDark;
            if (open >= 2) {
                p[7 * 8 + 3] = lip;
                p[7 * 8 + 4] = lip;
            }
            if (open >= 3) {
                p[6 * 8 + 2] = mix(beard, mouthDark, 0.6F);
                p[6 * 8 + 5] = mix(beard, mouthDark, 0.6F);
            }
        } else if (m == Mouth.GRIMACE || m == Mouth.TIGHT) {
            p[6 * 8 + 3] = mouthDark;
            p[6 * 8 + 4] = mouthDark;
        }
        if (m == Mouth.SMILE || m == Mouth.GRIN) {
            p[5 * 8 + 2] = mix(p[5 * 8 + 2], crease, 0.55F);
            p[5 * 8 + 5] = mix(p[5 * 8 + 5], crease, 0.55F);
        } else if (m == Mouth.SMIRK) {
            p[5 * 8 + 5] = mix(p[5 * 8 + 5], crease, 0.55F);
        } else if (m == Mouth.FROWN) {
            p[7 * 8 + 1] = mix(p[7 * 8 + 1], mouthDark, 0.5F);
            p[7 * 8 + 6] = mix(p[7 * 8 + 6], mouthDark, 0.5F);
        }
        int[] px = new int[256];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px[y * 16 + x] = p[(y / 2) * 8 + x / 2] | 0xFF000000;
        return px;
    }

    static int mix(int a, int b, float t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }
}
