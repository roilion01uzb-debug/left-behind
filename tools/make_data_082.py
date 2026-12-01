"""0.8.2 data: chest loot and lore books for every place, creature drops, recipes, the Quiet Lake disc, region music,
the sounds list and the English names. Adds to the existing sounds.json and en_us.json instead of rewriting them.
Run from the repository root: python3 tools/make_data_082.py
"""
import json
import os

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
DATA = os.path.join(ROOT, "data", "leftbehind")
ASSETS = os.path.join(ROOT, "assets", "leftbehind")


def write(obj, *path):
    out = os.path.join(*path)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def item(name, weight=1, count=None, extra=None):
    e = {"type": "minecraft:item", "name": name if ":" in name else "minecraft:" + name, "weight": weight}
    fns = []
    if count:
        lo, hi = count if isinstance(count, tuple) else (count, count)
        fns.append({"function": "minecraft:set_count", "count": lo if lo == hi else {"type": "minecraft:uniform", "min": lo, "max": hi}})
    if extra:
        fns += extra
    if fns:
        e["functions"] = fns
    return e


def book(title, author, pages):
    return {"type": "minecraft:item", "name": "minecraft:written_book", "functions": [
        {"function": "minecraft:set_written_book_pages", "pages": pages, "mode": "replace_all"},
        {"function": "minecraft:set_book_cover", "title": title, "author": author, "generation": 3}]}


def pool(entries, rolls=1, chance=None):
    p = {"rolls": rolls if isinstance(rolls, int) else {"type": "minecraft:uniform", "min": rolls[0], "max": rolls[1]}, "entries": entries}
    if chance is not None:
        p["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
    return p


def chest(name, *pools):
    write({"type": "minecraft:chest", "pools": list(pools)}, DATA, "loot_table", "chests", name + ".json")


FOOD = [item("bread", 10, (1, 3)), item("apple", 8, (1, 3)), item("baked_potato", 6, (1, 2)), item("cookie", 4, (2, 5))]

BOOKS = {
    "rana": book("The Garden", "Rana", [
        "Roses on the left, because the morning gets there first. The rest wherever they want to be.\n\nTell them what you did today. They like that.",
        "Steve built a wall around it so the Mossbacks wouldn't eat everything. They eat everything anyway. I don't mind.",
        "Black Steve says flowers don't hear you. Then why does he whisper when he walks past them?",
    ]),
    "cellar": book("Things Somebody Forgot", "Rana", [
        "I keep the things the others forget. Somebody has to.\n\nA blue button (Beast Boy). A bootlace (Steve). The first plank of the bridge (Black Steve, he says it was crooked).",
        "His spare gear. He thinks he lost it. I'm keeping it until he says sorry about the roses.\n\nHe won't. I'll give it back anyway.",
        "If you're reading this and I'm not here, take what you need. Leave the button.",
    ]),
    "lookout": book("Birds", "Beast Boy", [
        "Day 1. Built a lookout. For birds.\n\nThere are no birds here. I checked.",
        "It stands where the trees start. It's tall. It doesn't come closer when I look at it.\n\nIt comes closer when I don't.",
        "Drew it again. I keep drawing the eyes in last, and every time I get there it's already looking at me.\n\nDon't tell Steve. He has enough.",
    ]),
    "camp": book("Day 3", "?", [
        "Day 3. We found him in a house with four beds. He asked if we'd still be here when he woke up.\n\nWe said yes.",
        "Day 6. He talks about people we never see. Rana. The bridge. He sets four places at the table.",
        "Day 9. We're leaving tonight, while he sleeps. He'll understand.\n\nWe'll come back for our things.",
    ]),
    "mine": book("What We Dug Up", "Black Steve", [
        "We dug until we hit something that wasn't stone. It was warm.\n\nBeast Boy put his ear on it and said it had a heartbeat. He was joking. Then he wasn't.",
        "We filled it back in. Rana made us promise not to talk about it.\n\nI locked the room. I kept the gear.",
    ]),
    "foundation": book("Before the Seed", "?", [
        "Before anyone chose a seed, there was a world anyway.\n\nIt was small. It was the same every time. Somebody loved it.",
        "This was here before.\nIt will be here after.\n\nKeep the door shut.",
    ]),
    "bridge": book("Ledger", "Black Steve", [
        "Island to island: 412 planks. Cut: 260.\n\nIsland 3 went into the void on Tuesday. Starting again from island 2.",
        "Steve says I don't have to finish it. He doesn't get it. If it's all joined up, nothing else can fall off.",
        "Planks needed: more.\nDays left: ?",
    ]),
    "workshop": book("For Steve", "Black Steve", [
        "If you're reading this you found my lock, and you had a gear for it. Rana, probably. She keeps everything.",
        "The disc in the box is blank on purpose. Don't put anything on it that you'd want to forget.\n\nPut on it the thing you most want to keep.",
    ]),
    "hall": book("Measurements", "The Cartographer", [
        "Every week I walk to the four towers and count. 512 paces, corner to corner, for a year.\n\nThen 511.",
        "Week 41: 506. I measured twice. I didn't tell the others.\n\nThe maps on the wall are the same land. Look at the edges.",
        "When the next map is done there will be a fifth one on the wall. I've left a hook for it.\n\nI don't want to draw it.",
    ]),
}


def chests():
    chest("ranas_garden", pool([BOOKS["rana"]]), pool([item("leftbehind:old_rose", 1, (2, 5))]),
          pool([item("wheat_seeds", 8, (2, 6)), item("bone_meal", 6, (2, 5)), item("sweet_berries", 5, (2, 6)), item("leftbehind:woven_bandage", 3, (1, 2))], (2, 3)))
    chest("garden_cellar", pool([BOOKS["cellar"]]), pool([item("leftbehind:old_gear")]),
          pool([item("leftbehind:blank_music_disc")], 1, 0.35),
          pool([item("candle", 4, (1, 3)), item("string", 6, (2, 5)), item("leftbehind:woven_bandage", 6, (1, 2)), item("leftbehind:surveyors_chalk", 2), item("leftbehind:old_rose", 4, (1, 3))], (2, 4)))
    chest("forgotten_farm", pool([item("bread", 10, (2, 4)), item("wheat", 10, (3, 8)), item("wheat_seeds", 8, (3, 8)), item("beetroot_seeds", 4, (2, 5)),
                                  item("carrot", 5, (1, 4)), item("iron_hoe", 2), item("leftbehind:woven_bandage", 5, (1, 3))], (3, 5)),
          pool([item("leftbehind:old_gear")], 1, 0.25))
    chest("quiet_lake", pool([item("leftbehind:blank_music_disc")]),
          pool([item("cod", 8, (1, 3)), item("salmon", 6, (1, 2)), item("fishing_rod", 3), item("lily_pad", 4, (1, 3)), item("bread", 6, (1, 2))], (1, 3)))
    chest("lookout", pool([BOOKS["lookout"]]), pool([item("leftbehind:surveyors_chalk")]),
          pool([item("spyglass", 2), item("arrow", 8, (4, 12)), item("bow", 3), item("feather", 6, (2, 5)), item("leftbehind:woven_bandage", 5, (1, 2))] + FOOD, (2, 4)))
    chest("wayfarers_shelter", pool([item("leftbehind:woven_bandage", 1, (2, 4))]), pool([item("leftbehind:amber_lantern")], 1, 0.5),
          pool([item("leftbehind:surveyors_chalk", 3), item("torch", 6, (3, 8)), item("string", 4, (2, 4))] + FOOD, (2, 4)))
    chest("silent_camp", pool([BOOKS["camp"]]),
          pool([item("compass", 3), item("map", 3), item("string", 6, (2, 6)), item("leather", 5, (1, 3)), item("iron_ingot", 3, (1, 3)),
                item("white_wool", 4, (1, 3)), item("torch", 5, (2, 6))] + FOOD, (3, 5)))
    chest("bramblefox_den", pool([item("sweet_berries", 8, (1, 4)), item("apple", 6, (1, 2)), item("bread", 5), item("rabbit_hide", 4), item("feather", 4, (1, 3)),
                                  item("leftbehind:old_rose", 2), item("gold_nugget", 3, (1, 4)), item("leftbehind:woven_bandage", 2)], (1, 3)))
    chest("abandoned_mine", pool([item("coal", 10, (3, 9)), item("raw_iron", 8, (2, 5)), item("torch", 8, (4, 10)), item("iron_pickaxe", 2), item("rail", 5, (2, 6)),
                                  item("bread", 4, (1, 2)), item("dark_oak_planks", 4, (2, 6))], (3, 5)),
          pool([item("leftbehind:old_gear")], 1, 0.5))
    chest("abandoned_mine_vault", pool([BOOKS["mine"]]), pool([item("diamond", 3, (1, 3)), item("gold_ingot", 5, (2, 5)), item("emerald", 3, (1, 2)),
                                                            item("redstone", 4, (4, 10)), item("amethyst_shard", 4, (2, 5))], (2, 4)))
    chest("sealed_foundation", pool([BOOKS["foundation"]]), pool([item("leftbehind:old_rose", 1, (1, 2))]),
          pool([item("brick", 6, (2, 6)), item("clay_ball", 5, (2, 6)), item("wheat_seeds", 4, (1, 3)), item("diamond", 2), item("golden_apple", 1)], (1, 3)))
    chest("unfinished_bridge", pool([BOOKS["bridge"]]),
          pool([item("spruce_planks", 10, (8, 20)), item("iron_chain", 5, (2, 6)), item("iron_axe", 2), item("scaffolding", 5, (3, 8)), item("spruce_fence", 4, (2, 6))] + FOOD, (3, 5)))
    chest("unfinished_bridge_end", pool([item("iron_axe", 4), item("iron_shovel", 3), item("spruce_planks", 6, (3, 9)), item("scaffolding", 3, (1, 4))], (2, 3)))
    chest("buried_workshop", pool([item("leftbehind:old_gear", 1, (1, 2))]),
          pool([item("copper_ingot", 8, (2, 6)), item("iron_nugget", 8, (4, 12)), item("redstone", 6, (3, 8)), item("piston", 3), item("lever", 4, (1, 2)),
                item("clock", 2), item("compass", 2)], (3, 5)))
    chest("buried_workshop_parts", pool([item("iron_nugget", 6, (3, 9)), item("copper_nugget", 6, (3, 9)), item("string", 4, (2, 4)), item("iron_chain", 3, (1, 3))], (2, 3)))
    chest("buried_workshop_vault", pool([BOOKS["workshop"]]), pool([item("leftbehind:blank_music_disc")]),
          pool([item("diamond", 2), item("iron_ingot", 6, (2, 5)), item("ender_pearl", 2), item("leftbehind:old_gear", 3)], (1, 2)))
    chest("hall_of_maps", pool([BOOKS["hall"]]), pool([item("leftbehind:surveyors_chalk")]),
          pool([item("paper", 10, (3, 9)), item("map", 6), item("compass", 3), item("ink_sac", 4, (1, 3)), item("candle", 4, (1, 3)), item("spyglass", 1)], (2, 4)))
    # What a Stoneback turns up when it digs: mostly the small things Rana lost.
    write({"type": "minecraft:gift", "pools": [pool([
        item("leftbehind:old_rose", 6), item("flint", 8), item("bone", 6), item("gold_nugget", 5, (1, 3)), item("wheat_seeds", 8, (1, 3)),
        item("clay_ball", 6, (1, 2)), item("leftbehind:old_gear", 1), item("string", 4), item("brick", 3)])]},
          DATA, "loot_table", "gameplay", "stoneback_dig.json")


def entities():
    def drops(name, *pools):
        write({"type": "minecraft:entity", "pools": list(pools)}, DATA, "loot_table", "entities", name + ".json")

    def looting(e, lo, hi):
        e.setdefault("functions", []).append({"function": "minecraft:enchanted_count_increase", "enchantment": "minecraft:looting",
                                              "count": {"type": "minecraft:uniform", "min": lo, "max": hi}})
        return e

    drops("mossback", pool([looting(item("leather", 1, (0, 2)), 0, 1)]), pool([item("moss_carpet", 1, (1, 2))]))
    drops("stoneback", pool([item("moss_block", 1, (1, 2))]), pool([item("leftbehind:old_rose")], 1, 0.4))
    drops("amberwing", pool([item("honeycomb")], 1, 0.6))
    drops("bramblefox", pool([looting(item("sweet_berries", 1, (0, 2)), 0, 1)]), pool([item("rabbit_hide")], 1, 0.4))
    # The stones that guard doors keep the one thing that opens them.
    drops("cairn", pool([item("leftbehind:old_gear")]), pool([item("mossy_cobblestone", 1, (2, 5))]), pool([item("cobblestone", 1, (2, 6))]))
    drops("burrower", pool([looting(item("flint", 1, (0, 2)), 0, 1)]), pool([item("bone", 1, (1, 2))]))
    drops("thornboar", pool([looting(item("porkchop", 1, (1, 3)), 0, 1)]), pool([looting(item("leather", 1, (0, 2)), 0, 1)]))
    drops("hollow_owl", pool([looting(item("feather", 1, (1, 3)), 0, 1)]), pool([item("phantom_membrane")], 1, 0.15))


def recipes():
    def shapeless(name, ingredients, result, count=1, category="misc"):
        write({"type": "minecraft:crafting_shapeless", "category": category, "ingredients": ingredients,
               "result": {"id": result, "count": count}}, DATA, "recipe", name + ".json")

    shapeless("amber_lantern", ["minecraft:lantern", "minecraft:honeycomb"], "leftbehind:amber_lantern")
    shapeless("woven_bandage", ["minecraft:string", "minecraft:string", "minecraft:wheat"], "leftbehind:woven_bandage", 2)
    shapeless("surveyors_chalk", ["minecraft:bone_meal", "minecraft:bone_meal", "minecraft:clay_ball"], "leftbehind:surveyors_chalk")


def disc():
    write({"comparator_output": 6, "description": {"translate": "jukebox_song.leftbehind.quiet_lake"},
           "length_in_seconds": 96.0, "sound_event": "leftbehind:music_disc.quiet_lake"}, DATA, "jukebox_song", "quiet_lake.json")


MUSIC = {"paradise": "music.world", "woods": "music.woods", "hell": "music.hell", "floating_remains": "music.bridge"}


def biomes():
    for biome, music in MUSIC.items():
        path = os.path.join(DATA, "worldgen", "biome", biome + ".json")
        with open(path) as f:
            b = json.load(f)
        a = b["attributes"]
        a["minecraft:audio/background_music"] = {"default": {"sound": "leftbehind:" + music, "min_delay": 2400, "max_delay": 6000,
                                                             "replace_current_music": False}}
        # The dream's own animals live here now (see DreamLife); nothing from the waking world wanders in.
        a["minecraft:gameplay/natural_mob_spawns"] = {"argument": {"spawn_costs": {}, "spawns_by_category": {}}, "modifier": "overlay"}
        write(b, path)


SOUNDS = {
    # event: (files, subtitle, stream)
    "entity.mossback.ambient": (["entity/mossback/ambient_1", "entity/mossback/ambient_2", "entity/mossback/ambient_3"], "Mossback lows", False),
    "entity.mossback.hurt": (["entity/mossback/hurt_1", "entity/mossback/hurt_2"], "Mossback hurts", False),
    "entity.mossback.death": (["entity/mossback/death"], "Mossback dies", False),
    "entity.stoneback.ambient": (["entity/stoneback/ambient_1", "entity/stoneback/ambient_2"], "Stoneback grumbles", False),
    "entity.stoneback.hurt": (["entity/stoneback/hurt_1", "entity/stoneback/hurt_2"], "Stoneback hurts", False),
    "entity.stoneback.death": (["entity/stoneback/death"], "Stoneback dies", False),
    "entity.stoneback.hide": (["entity/stoneback/hide"], "Stoneback hides", False),
    "entity.stoneback.dig": (["entity/stoneback/dig_1", "entity/stoneback/dig_2", "entity/stoneback/dig_3"], "Stoneback digs", False),
    "entity.amberwing.flutter": (["entity/amberwing/flutter_1", "entity/amberwing/flutter_2", "entity/amberwing/flutter_3"], "Amberwing flutters", False),
    "entity.amberwing.hurt": (["entity/amberwing/hurt"], "Amberwing hurts", False),
    "entity.bramblefox.ambient": (["entity/bramblefox/ambient_1", "entity/bramblefox/ambient_2", "entity/bramblefox/ambient_3"], "Bramblefox chitters", False),
    "entity.bramblefox.hurt": (["entity/bramblefox/hurt_1", "entity/bramblefox/hurt_2"], "Bramblefox yelps", False),
    "entity.bramblefox.death": (["entity/bramblefox/death"], "Bramblefox dies", False),
    "entity.cairn.ambient": (["entity/cairn/ambient_1", "entity/cairn/ambient_2"], "Stones shift", False),
    "entity.cairn.wake": (["entity/cairn/wake"], "Cairn wakes", False),
    "entity.cairn.windup": (["entity/cairn/windup"], "Cairn raises its fists", False),
    "entity.cairn.slam": (["entity/cairn/slam_1", "entity/cairn/slam_2"], "Cairn slams", False),
    "entity.cairn.step": (["entity/cairn/step_1", "entity/cairn/step_2", "entity/cairn/step_3"], "Heavy footsteps", False),
    "entity.cairn.hurt": (["entity/cairn/hurt_1", "entity/cairn/hurt_2"], "Cairn cracks", False),
    "entity.cairn.death": (["entity/cairn/death"], "Cairn crumbles", False),
    "entity.burrower.ambient": (["entity/burrower/ambient_1", "entity/burrower/ambient_2", "entity/burrower/ambient_3"], "Burrower clicks", False),
    "entity.burrower.dig": (["entity/burrower/dig_1", "entity/burrower/dig_2", "entity/burrower/dig_3"], "Something digs underground", False),
    "entity.burrower.emerge": (["entity/burrower/emerge"], "Burrower bursts out", False),
    "entity.burrower.hurt": (["entity/burrower/hurt_1", "entity/burrower/hurt_2"], "Burrower hisses", False),
    "entity.burrower.death": (["entity/burrower/death"], "Burrower dies", False),
    "entity.thornboar.ambient": (["entity/thornboar/ambient_1", "entity/thornboar/ambient_2", "entity/thornboar/ambient_3"], "Thornboar grunts", False),
    "entity.thornboar.snort": (["entity/thornboar/snort_1", "entity/thornboar/snort_2"], "Thornboar snorts", False),
    "entity.thornboar.charge": (["entity/thornboar/charge"], "Thornboar charges", False),
    "entity.thornboar.hurt": (["entity/thornboar/hurt_1", "entity/thornboar/hurt_2"], "Thornboar squeals", False),
    "entity.thornboar.death": (["entity/thornboar/death"], "Thornboar dies", False),
    "entity.hollow_owl.hoot": (["entity/hollow_owl/hoot_1", "entity/hollow_owl/hoot_2"], "Hollow Owl hoots", False),
    "entity.hollow_owl.screech": (["entity/hollow_owl/screech"], "Hollow Owl screeches", False),
    "entity.hollow_owl.hurt": (["entity/hollow_owl/hurt"], "Hollow Owl hurts", False),
    "entity.hollow_owl.death": (["entity/hollow_owl/death"], "Hollow Owl dies", False),
    "dream.birds": (["dream/birds_1", "dream/birds_2", "dream/birds_3"], "Birds sing", False),
    "dream.crickets": (["dream/crickets_1", "dream/crickets_2"], "Crickets chirp", False),
    "dream.leaves": (["dream/leaves_1", "dream/leaves_2"], "Leaves rustle", False),
    "dream.embers": (["dream/embers_1", "dream/embers_2"], "Embers crackle", False),
    "dream.void_wind": (["dream/void_wind_1", "dream/void_wind_2"], "Wind over nothing", False),
    "dream.steve_breathing": (["dream/steve_breathing_1", "dream/steve_breathing_2"], "Steve breathes", False),
    "item.chalk": (["item/chalk_1", "item/chalk_2"], "Chalk scrapes", False),
    "item.gear_fit": (["item/gear_fit"], "A gear catches", False),
    "item.bandage": (["item/bandage"], "Bandage wraps", False),
    "item.disc_listens": (["item/disc_listens"], "The disc listens", False),
    "music_disc.quiet_lake": (["records/quiet_lake"], None, True),
    "music.world": (["music/world"], None, True),
    "music.garden": (["music/garden"], None, True),
    "music.woods": (["music/woods"], None, True),
    "music.bridge": (["music/bridge"], None, True),
    "music.hell": (["music/hell"], None, True),
}

LANG = {
    "entity.leftbehind.mossback": "Mossback",
    "entity.leftbehind.stoneback": "Stoneback",
    "entity.leftbehind.amberwing": "Amberwing",
    "entity.leftbehind.bramblefox": "Bramblefox",
    "entity.leftbehind.cairn": "Cairn",
    "entity.leftbehind.burrower": "Burrower",
    "entity.leftbehind.thornboar": "Thornboar",
    "entity.leftbehind.hollow_owl": "Hollow Owl",
    "block.leftbehind.amber_lantern": "Amber Lantern",
    "block.leftbehind.chalk_mark": "Chalk Mark",
    "block.leftbehind.seized_lock": "Seized Lock",
    "block.leftbehind.old_map": "Old Map",
    "item.leftbehind.old_gear": "Old Gear",
    "item.leftbehind.woven_bandage": "Woven Bandage",
    "item.leftbehind.surveyors_chalk": "Surveyor's Chalk",
    "item.leftbehind.blank_music_disc": "Blank Music Disc",
    "item.leftbehind.memory_disc_quiet_lake": "Music Disc",
    "jukebox_song.leftbehind.quiet_lake": "Steve - The Quiet Lake",
}


def sounds_and_lang():
    path = os.path.join(ASSETS, "sounds.json")
    with open(path) as f:
        sounds = json.load(f)
    lang_path = os.path.join(ASSETS, "lang", "en_us.json")
    with open(lang_path) as f:
        lang = json.load(f)
    for event, (files, subtitle, stream) in SOUNDS.items():
        entry = {"sounds": [{"name": "leftbehind:" + f, "stream": True} if stream else "leftbehind:" + f for f in files]}
        if subtitle:
            key = "subtitles.leftbehind." + event
            entry["subtitle"] = key
            lang[key] = subtitle
        sounds[event] = entry
    lang.update(LANG)
    write(sounds, path)
    write(lang, lang_path)


if __name__ == "__main__":
    chests()
    entities()
    recipes()
    disc()
    biomes()
    sounds_and_lang()
