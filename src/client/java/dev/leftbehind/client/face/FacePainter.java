package dev.leftbehind.client.face;

import com.mojang.blaze3d.platform.NativeImage;
import dev.leftbehind.client.face.FaceFrame.Brow;
import dev.leftbehind.client.face.FaceFrame.Mouth;

/**
 * Paints Steve's face at twice the skin's detail (16 by 16 for the 8 by 8 face), from the skin itself: the colours
 * of his skin, eyes, beard and mouth are read from the texture the game uses, so a resource pack's Steve keeps its
 * colours. At rest the result is exactly the skin's face, pixel for pixel.
 *
 * <p>Places on the 16 by 16 face (from the vanilla layout): eyes on rows 8 and 9, the white of the eye on your left at
 * x 2-3 with its pupil at 4-5, the pupil on your right at 10-11 and its white at 12-13. Nose on rows 10 and 11,
 * x 6-9. Mouth on rows 12 and 13, x 4-11; beard below.
 */
public final class FacePainter {
    /** The face as the skin has it, doubled. */
    private final int[] base = new int[256];
    private final int skin, skinDark, lid, crease, white, iris, mouthDark, lip, beard, beardDark, teeth;

    /** face: the 8 by 8 front of the head from the skin, ARGB, row by row. */
    public FacePainter(int[] face) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) base[y * 16 + x] = face[(y / 2) * 8 + x / 2];
        }
        skin = face[4 * 8 + 3];
        skinDark = face[3 * 8 + 0];
        white = face[4 * 8 + 1];
        iris = face[4 * 8 + 2];
        mouthDark = face[6 * 8 + 5];
        lip = face[6 * 8 + 3];
        beard = face[6 * 8 + 1];
        beardDark = face[7 * 8 + 1];
        lid = mix(skin, mouthDark, 0.28F);
        crease = mix(skin, mix(face[0], mouthDark, 0.5F), 0.62F);
        teeth = mix(0xFFE9E1D2, white, 0.25F);
    }

    public void paint(FaceFrame f, NativeImage out) {
        int[] px = pixels(f);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) out.setPixel(x, y, px[y * 16 + x]);
        }
    }

    /** The face for this frame, 16 by 16 ARGB. */
    public int[] pixels(FaceFrame f) {
        int[] px = base.clone();
        eyes(px, f);
        brow(px, f.browL(), false);
        brow(px, f.browR(), true);
        mouth(px, f.mouth(), f.open());
        return px;
    }

    // ---- eyes ---------------------------------------------------------------------------

    private void eyes(int[] px, FaceFrame f) {
        if (f.eyes() == 3 && f.lookX() == 0 && f.lookY() == 0 && f.pupil() == 2 && !f.squint()) return;
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 2 : 10;
            // Clear the eye back to skin first.
            for (int y = 7; y <= 9; y++) for (int x = x0; x < x0 + 4; x++) set(px, x, y, y == 7 ? at(px, x, 6) : skin);
            int top, bottom = 9;
            switch (f.eyes()) {
                case 0 -> {
                    // Shut: a line of eyelid.
                    for (int x = x0; x < x0 + 4; x++) set(px, x, 9, lid);
                    continue;
                }
                case 1 -> top = 9;
                case 2 -> top = 9;
                case 4 -> top = 7;
                default -> top = 8;
            }
            if (f.squint() && top < 9 && f.eyes() < 4) top = 9;
            // Looking down: the upper lid comes down with the eye.
            if (f.lookY() < 0 && top == 8) top = 9;
            for (int y = top; y <= bottom; y++) for (int x = x0; x < x0 + 4; x++) set(px, x, y, white);
            if (top > 8 || f.eyes() == 2) for (int x = x0; x < x0 + 4; x++) set(px, x, 8, lid);
            // The pupil: on the inside of each eye, as on the skin, moved by where he looks.
            int start = side == 0 ? Math.clamp(4 + f.lookX(), 2, 4) : Math.clamp(10 + f.lookX(), 10, 12);
            if (f.pupil() == 1) {
                int x = start + (side == 0 ? 0 : 1);
                int y = top == 7 ? 8 : bottom;
                set(px, x, y, iris);
            } else if (f.eyes() == 1) {
                // A slit: only the pupil shows.
                for (int x = x0; x < x0 + 4; x++) set(px, x, 9, x >= start && x < start + 2 ? iris : lid);
            } else {
                int py0 = top, py1 = bottom;
                if (top == 7) {
                    // Wide: the pupil sits in the middle of the white, or up if he looks up.
                    py0 = f.lookY() > 0 ? 7 : 8;
                    py1 = py0 + 1;
                }
                for (int y = py0; y <= py1; y++) for (int x = start; x < start + 2; x++) set(px, x, y, iris);
            }
        }
    }

    // ---- brows (creases above the eyes: Steve has none until he needs them) --------------

    private void brow(int[] px, Brow b, boolean right) {
        if (b == Brow.NONE) return;
        int x0 = right ? 10 : 2;
        // inner = towards the middle of the face
        for (int i = 0; i < 4; i++) {
            int x = right ? x0 + i : x0 + 3 - i;
            int fromInner = i;
            int y = switch (b) {
                case UP -> 5;
                case LOW -> 7;
                case ANGRY -> fromInner < 2 ? 7 : 6;
                case SAD -> fromInner < 2 ? 5 : 6;
                default -> 6;
            };
            // Over a wide-open eye there's no room on row 7.
            set(px, x, y, crease);
        }
    }

    // ---- mouth --------------------------------------------------------------------------

    private void mouth(int[] px, Mouth m, int open) {
        if (m == Mouth.NEUTRAL && open == 0) return;
        // Clear the mouth and the top of the beard under it, so the shape reads against the beard.
        for (int y = 12; y <= 14; y++) for (int x = 4; x <= 11; x++) set(px, x, y, (x + y) % 3 == 0 ? beardDark : beard);
        boolean up = m == Mouth.SMILE || m == Mouth.GRIN || m == Mouth.WRONG_SMILE;
        if (open > 0) {
            talking(px, m, open);
            return;
        }
        switch (m) {
            case SMILE -> {
                corner(px, 4, 11, 11);
                row(px, 12, 5, 10, mouthDark);
                row(px, 12, 6, 9, lip);
                row(px, 13, 5, 10, mouthDark);
            }
            case GRIN -> {
                corner(px, 4, 11, 11);
                row(px, 12, 5, 10, teeth);
                row(px, 13, 5, 10, mouthDark);
            }
            case WRONG_SMILE -> {
                // Too wide, too thin, too high at the ends.
                set(px, 3, 11, mouthDark);
                set(px, 12, 11, mouthDark);
                set(px, 4, 12, mouthDark);
                set(px, 11, 12, mouthDark);
                row(px, 13, 5, 10, mouthDark);
            }
            case FROWN -> {
                row(px, 12, 6, 9, lip);
                row(px, 13, 5, 10, mouthDark);
                set(px, 4, 14, mouthDark);
                set(px, 11, 14, mouthDark);
            }
            case SMIRK -> {
                // One corner up (his left, your right).
                row(px, 12, 4, 7, mouthDark);
                row(px, 12, 5, 7, lip);
                row(px, 13, 4, 9, mouthDark);
                set(px, 10, 12, mouthDark);
                set(px, 11, 11, mouthDark);
            }
            case FLAT -> row(px, 12, 4, 11, mouthDark);
            case TIGHT -> {
                row(px, 12, 4, 11, mouthDark);
                row(px, 13, 5, 10, mouthDark);
                set(px, 4, 14, mouthDark);
                set(px, 11, 14, mouthDark);
            }
            case O -> {
                row(px, 12, 6, 9, lip);
                row(px, 13, 6, 9, mouthDark);
                row(px, 14, 6, 9, mouthDark);
                set(px, 5, 13, lip);
                set(px, 10, 13, lip);
            }
            case GRIMACE -> {
                row(px, 12, 4, 11, mouthDark);
                row(px, 13, 4, 11, teeth);
                row(px, 14, 4, 11, mouthDark);
            }
            case SIDEWAYS -> {
                row(px, 12, 7, 11, mouthDark);
                row(px, 13, 8, 10, lip);
                set(px, 12, 11, mouthDark);
            }
            case SNEER -> {
                row(px, 12, 4, 7, mouthDark);
                row(px, 13, 4, 8, mouthDark);
                set(px, 9, 12, teeth);
                set(px, 10, 12, teeth);
                set(px, 9, 11, mouthDark);
                set(px, 10, 11, mouthDark);
                set(px, 11, 12, mouthDark);
            }
            default -> {
                // NEUTRAL with up false: put the skin's own mouth back.
                for (int y = 12; y <= 13; y++) for (int x = 4; x <= 11; x++) set(px, x, y, base[y * 16 + x]);
            }
        }
        if (up && m != Mouth.WRONG_SMILE) {
            set(px, 4, 12, beard);
            set(px, 11, 12, beard);
        }
    }

    /** Open while talking: wider and lower the louder he is; the mood still shows at the corners. */
    private void talking(int[] px, Mouth m, int open) {
        boolean smile = m == Mouth.SMILE || m == Mouth.GRIN || m == Mouth.SMIRK;
        boolean teethShow = m == Mouth.GRIN || m == Mouth.GRIMACE || m == Mouth.TIGHT || m == Mouth.SNEER;
        boolean down = m == Mouth.FROWN;
        int left = open >= 2 ? 5 : 6, right = open >= 2 ? 10 : 9;
        if (m == Mouth.GRIMACE || m == Mouth.TIGHT) {
            left = 4;
            right = 11;
        }
        int lowest = Math.min(14, 12 + open);
        row(px, 12, left, right, teethShow || (smile && open >= 2) ? teeth : lip);
        for (int y = 13; y <= lowest; y++) {
            int l = y == lowest && open >= 2 ? left + 1 : left, r = y == lowest && open >= 2 ? right - 1 : right;
            row(px, y, l, r, mouthDark);
        }
        // The lower lip under the opening.
        row(px, lowest + 1, left + 1, right - 1, lip);
        if (smile) {
            set(px, left - 1, 11, mouthDark);
            set(px, right + 1, 11, mouthDark);
        } else if (down) {
            set(px, left - 1, 14, mouthDark);
            set(px, right + 1, 14, mouthDark);
        }
    }

    private void corner(int[] px, int x0, int x1, int y) {
        set(px, x0, y, mouthDark);
        set(px, x1, y, mouthDark);
    }

    private static void row(int[] px, int y, int x0, int x1, int c) {
        for (int x = x0; x <= x1; x++) set(px, x, y, c);
    }

    private static void set(int[] px, int x, int y, int c) {
        if (x >= 0 && x < 16 && y >= 0 && y < 16) px[y * 16 + x] = c | 0xFF000000;
    }

    private static int at(int[] px, int x, int y) {
        return px[y * 16 + x];
    }

    static int mix(int a, int b, float t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }
}
