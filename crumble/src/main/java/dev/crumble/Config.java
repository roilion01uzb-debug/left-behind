package dev.crumble;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** config/crumble.properties: every part of the mod has its own switch. The rules are read where the world runs. */
public final class Config {
    // the main three (trees are below, with the rules)
    public static volatile boolean glass = true, leaves = true;
    /** Everything that is not glass, a tree or leaves. Off: the game's own particles. */
    public static volatile boolean others = false;
    // how it looks and sounds
    public static volatile boolean pieces = true, chips = true, dust = true, landingSounds = true;
    /** 0 less, 1 normal, 2 lots */
    public static volatile int amount = 1;
    // rules
    public static volatile boolean treesFall = true, looseGround = false;

    private Config() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("crumble.properties");
    }

    public static void load() {
        Properties p = new Properties();
        if (Files.exists(file())) {
            try (Reader r = Files.newBufferedReader(file())) {
                p.load(r);
            } catch (IOException | IllegalArgumentException e) {
                Crumble.LOG.warn("Could not read {}", file(), e);
            }
        }
        pieces = flag(p, "pieces", pieces);
        chips = flag(p, "chips", chips);
        dust = flag(p, "dust", dust);
        landingSounds = flag(p, "landingSounds", landingSounds);
        glass = flag(p, "glass", glass);
        leaves = flag(p, "leaves", leaves);
        treesFall = flag(p, "treesFall", treesFall);
        // A file from 0.1.0 has no "others" and says yes to loose ground, which nobody chose.
        if (p.containsKey("others")) looseGround = flag(p, "looseGround", looseGround);
        others = flag(p, "others", others);
        try {
            amount = Math.clamp(Integer.parseInt(p.getProperty("amount", "1").trim()), 0, 2);
        } catch (NumberFormatException e) {
            amount = 1;
        }
        save();
    }

    private static boolean flag(Properties p, String name, boolean otherwise) {
        return Boolean.parseBoolean(p.getProperty(name, String.valueOf(otherwise)).trim());
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("pieces", String.valueOf(pieces));
        p.setProperty("chips", String.valueOf(chips));
        p.setProperty("dust", String.valueOf(dust));
        p.setProperty("landingSounds", String.valueOf(landingSounds));
        p.setProperty("glass", String.valueOf(glass));
        p.setProperty("leaves", String.valueOf(leaves));
        p.setProperty("others", String.valueOf(others));
        p.setProperty("treesFall", String.valueOf(treesFall));
        p.setProperty("looseGround", String.valueOf(looseGround));
        p.setProperty("amount", String.valueOf(amount));
        try (Writer w = Files.newBufferedWriter(file())) {
            p.store(w, "Crumble. Change these in the game with /crumble. amount: 0 less, 1 normal, 2 lots");
        } catch (IOException e) {
            Crumble.LOG.warn("Could not write {}", file(), e);
        }
    }
}
