package dev.dread.client;

import dev.dread.DreadMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/**
 * config/dread.properties. Read once at start; written back with every key so players can see what exists.
 */
public final class DreadConfig {
    /** Flashes become slow fades and nothing strobes. For players who are sensitive to flashing light. */
    public static boolean reduceFlashing = false;
    /** The stare turns your view toward him. */
    public static boolean cameraPull = true;
    /** How hard the screen shakes, 0 (never) to 2. */
    public static float shake = 1.0F;
    /** The picture itself changes: seeing double, impact frames, colours draining (a post effect). Off leaves only the overlays. */
    public static boolean distortion = true;
    /** Loudness of Dread's own sounds, 0 to 2. */
    public static float volume = 1.0F;

    private DreadConfig() {}

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("dread.properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException e) {
                DreadMod.LOG.warn("Could not read {}", file, e);
            }
        }
        reduceFlashing = Boolean.parseBoolean(p.getProperty("reduceFlashing", String.valueOf(reduceFlashing)));
        cameraPull = Boolean.parseBoolean(p.getProperty("cameraPull", String.valueOf(cameraPull)));
        distortion = Boolean.parseBoolean(p.getProperty("distortion", String.valueOf(distortion)));
        shake = clamp(parse(p.getProperty("shake"), shake), 0.0F, 2.0F);
        volume = clamp(parse(p.getProperty("volume"), volume), 0.0F, 2.0F);
        if (System.getenv("DREAD_REDUCE_FLASHING") != null) reduceFlashing = true;
        Properties out = new Properties();
        out.setProperty("reduceFlashing", String.valueOf(reduceFlashing));
        out.setProperty("cameraPull", String.valueOf(cameraPull));
        out.setProperty("distortion", String.valueOf(distortion));
        out.setProperty("shake", String.valueOf(shake));
        out.setProperty("volume", String.valueOf(volume));
        try (Writer w = Files.newBufferedWriter(file)) {
            out.store(w, "Dread settings. reduceFlashing=true turns every flash into a slow fade. shake and volume go from 0 to 2.");
        } catch (IOException e) {
            DreadMod.LOG.warn("Could not write {}", file, e);
        }
    }

    private static float parse(String s, float fallback) {
        if (s == null) return fallback;
        try {
            return Float.parseFloat(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
