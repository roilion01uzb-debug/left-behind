package dev.leftbehind.today;

import dev.leftbehind.talk.Words;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;

/**
 * The other mods in this game, as Steve sees them: the ones somebody chose to install, not the libraries they need. What a mod
 * brought is counted from the game's own lists, so he knows what each one adds without ever having heard of it.
 */
public final class Mods {
    private Mods() {}

    /** One mod: how it's called, and how many blocks, items and creatures it brought. */
    public record Mod(String id, String name, String about, int blocks, int items, int creatures) {
        /** It put something in the world that you can see, hold or meet. */
        public boolean adds() {
            return items + blocks + creatures > 0;
        }
    }

    /** Ours: he doesn't talk about the mods he's made of. */
    private static final Set<String> OURS = Set.of("leftbehind", "dread", "leftbehind-claude", "leftbehind-test");
    private static final Set<String> GAME = Set.of("minecraft", "java", "fabricloader", "mixinextras", "fabric", "fabric-api");
    private static List<Mod> list;
    private static final Map<String, String> NAMES = new HashMap<>();

    /** The mods somebody chose, the ones that add most first. */
    public static List<Mod> list() {
        if (list != null) return list;
        Map<String, int[]> counts = new HashMap<>();
        for (Identifier id : BuiltInRegistries.BLOCK.keySet()) counts.computeIfAbsent(id.getNamespace(), k -> new int[3])[0]++;
        for (Identifier id : BuiltInRegistries.ITEM.keySet()) counts.computeIfAbsent(id.getNamespace(), k -> new int[3])[1]++;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            // Arrows, boats and thrown things aren't creatures.
            if (net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)) counts.computeIfAbsent(id.getNamespace(), k -> new int[3])[2]++;
        }
        List<Mod> out = new ArrayList<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            ModMetadata meta = mod.getMetadata();
            NAMES.putIfAbsent(meta.getId(), meta.getName());
            int[] n = counts.getOrDefault(meta.getId(), new int[3]);
            if (OURS.contains(meta.getId()) || GAME.contains(meta.getId()) || meta.getType().equals("builtin")) continue;
            // Carried inside another mod, or a library: nobody chose it, unless it puts something in the world itself.
            if (n[0] + n[1] + n[2] == 0 && (mod.getContainingMod().isPresent() || library(meta))) continue;
            if (meta.getId().startsWith("fabric-")) continue;
            out.add(new Mod(meta.getId(), clean(meta.getName()), meta.getDescription() == null ? "" : meta.getDescription(), n[0], n[1], n[2]));
        }
        out.sort(Comparator.comparingInt((Mod m) -> -(m.blocks + m.items + m.creatures * 10)).thenComparing(Mod::name));
        list = List.copyOf(out);
        return list;
    }

    private static boolean library(ModMetadata meta) {
        CustomValue menu = meta.getCustomValue("modmenu");
        if (menu != null && menu.getType() == CustomValue.CvType.OBJECT) {
            CustomValue badges = menu.getAsObject().get("badges");
            if (badges != null && badges.getType() == CustomValue.CvType.ARRAY) {
                for (CustomValue badge : badges.getAsArray()) {
                    if (badge.getType() == CustomValue.CvType.STRING && badge.getAsString().equals("library")) return true;
                }
            }
        }
        String all = (meta.getId() + " " + meta.getName()).toLowerCase(Locale.ROOT);
        return all.matches(".*(\\b|_|-)(lib|library|api|core)(\\b|_|-).*") || all.matches("\\S*(lib|api)\\s.*")
                || Set.of("cloth-config", "yet_another_config_lib_v3", "midnightlib", "balm", "geckolib", "architectury", "collective", "creativecore",
                "forgeconfigapiport", "puzzleslib", "moonlight", "supermartijn642corelib", "terrablender", "glitchcore", "cristellib", "modmenu", "shogi", "kirin").contains(meta.getId());
    }

    private static final Set<String> NOT_IN_NAMES = Set.of("mod", "fabric", "forge", "neoforge", "refabricated", "port", "edition", "reforged", "for", "the", "and", "of",
            "a", "an", "in", "on", "to", "with", "more", "better", "new", "my", "mc", "minecraft", "craft", "vanilla");

    /** "Farmer's Delight [Refabricated]" is "Farmer's Delight" when he says it. */
    static String clean(String name) {
        String s = name.replaceAll("[\\[(].*?[\\])]", " ").replaceAll("(?i)\\b(for|on) (fabric|quilt|neoforge|forge)\\b", " ").replaceAll("(?i)\\s+(fabric|refabricated)\\b", " ")
                .replaceAll("\\s[-|:].*$", " ").replaceAll("[^\\p{L}\\p{N}' &+.!-]", " ").replaceAll("\\s+", " ").strip();
        return s.isEmpty() ? name : s;
    }

    /** What the mod behind a name in front of the colon is called: "farmersdelight" is Farmer's Delight. */
    public static String name(String namespace) {
        for (Mod m : list()) if (m.id.equals(namespace)) return m.name;
        String known = NAMES.get(namespace);
        if (known != null) return clean(known);
        // Some mods use another name inside than outside.
        String plain = namespace.replaceAll("[_-]", "");
        for (Mod m : list()) {
            String id = m.id.replaceAll("[_-]", "");
            if (id.equals(plain) || plain.length() > 4 && (id.startsWith(plain) || plain.startsWith(id) && id.length() > 4)) return m.name;
        }
        StringBuilder out = new StringBuilder();
        for (String w : namespace.split("[_-]")) {
            if (w.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }

    public static @Nullable Mod byId(String id) {
        for (Mod m : list()) if (m.id.equals(id)) return m;
        return null;
    }

    /** The mod somebody names in a sentence: "do you like farmers delight", "what does falling tree do". */
    public static @Nullable Mod named(String text) {
        String said = " " + squeeze(text) + " ";
        String joined = said.replace(" ", "");
        Mod best = null;
        int length = 0;
        for (Mod m : list()) {
            for (String way : new String[]{squeeze(m.name), squeeze(m.id.replaceAll("[_-]", " "))}) {
                if (way.isBlank()) continue;
                boolean single = way.indexOf(' ') < 0;
                boolean hit = said.contains(" " + way + " ") && !(single && (NOT_IN_NAMES.contains(way) || common(way)));
                // "fallingtree" and "falling tree" are the same thing.
                if (!hit && way.replace(" ", "").length() >= 8) hit = joined.contains(way.replace(" ", ""));
                if (hit && way.length() > length) {
                    best = m;
                    length = way.length();
                }
            }
        }
        return best;
    }

    /** A word people use all day, that also happens to be a mod's name: only the mod when you say it is one. */
    static boolean common(String word) {
        return Set.of("breathe", "presence", "waystones", "naturalist", "iris", "sodium", "lithium").contains(word) ? false : word.length() < 5 || Words.common(word);
    }

    private static String squeeze(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[''’]", "").replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    /** What he says about a mod: his own words for the ones he knows, else by what kind of mod it is, else by what it added. */
    public static List<String> say(Mod mod) {
        TodayBook book = TodayBook.get();
        List<String> known = book.mod(mod.id);
        if (!known.isEmpty()) return known;
        TodayBook.Kind kind = kind(mod);
        if (kind != null) return kind.say();
        return mod.adds() ? book.pool("mod_item") : book.pool("mod_quiet");
    }

    public static TodayBook.@Nullable Kind kind(Mod mod) {
        List<TodayBook.Kind> kinds = TodayBook.get().kinds;
        for (TodayBook.Kind k : kinds) if (k.match().matcher(mod.name + " " + mod.id.replaceAll("[_-]", " ")).find()) return k;
        for (TodayBook.Kind k : kinds) if (k.match().matcher(mod.about).find()) return k;
        return null;
    }
}
