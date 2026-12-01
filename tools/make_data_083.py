"""0.8.3 data: the witnesses' sounds and music, and the English names of the new items, blocks and the witness.
Adds to the existing sounds.json and en_us.json instead of rewriting them.
Run from the repository root: python3 tools/make_data_083.py
"""
import json
import os

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "leftbehind")


def write(obj, path):
    with open(path, "w") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def n(base, count):
    return [f"{base}_{i}" for i in range(1, count + 1)]


SOUNDS = {
    # event: (files, subtitle, stream)
    "witness.gift": (["witness/gift"], "Something is handed over", False),
    "witness.possession_take": (["witness/possession_take"], "Something takes hold", False),
    "witness.possession_freed": (["witness/possession_freed"], "A hold breaks", False),
    "witness.falter": (n("witness/falter", 2), "Witness staggers", False),
    "witness.seen": (["witness/seen"], "Hiss through teeth", False),
    "witness.caught": (["witness/caught"], "Something scrambles away", False),
    "witness.push": (n("witness/push", 2), "Shoved", False),
    "witness.hammer_windup": (["witness/hammer_windup"], "Hammer raised", False),
    "witness.hammer_block": (n("witness/hammer_block", 2), "Hammer clangs", False),
    "block.bridge_support.break": (n("block/bridge_support/break", 2), "Support splits", False),
    "block.bridge_support.mend": (["block/bridge_support/mend"], "Support hammered back", False),
    "block.bridge_support.creak": (n("block/bridge_support/creak", 3), "Bridge creaks", False),
    "block.bridge_support.collapse": (["block/bridge_support/collapse"], "Bridge collapses", False),
    "block.old_map.redrawn": (n("block/old_map/redrawn", 2), "Map redrawn", False),
    "block.torn_canvas.mend": (["block/torn_canvas/mend"], "Canvas mended", False),
    "block.torn_canvas.tear": (["block/torn_canvas/tear"], "Canvas tears, far away", False),
    "item.locket_open": (["item/locket_open"], "Locket opens", False),
    "music.possession": (["music/possession"], None, True),
    "music.rose": (["music/rose"], None, True),
}

LANG = {
    "entity.leftbehind.witness": "Witness",
    "item.leftbehind.keepsake_locket": "Keepsake Locket",
    "item.leftbehind.black_steves_hammer": "Black Steve's Hammer",
    "item.leftbehind.field_map": "Field Map",
    "item.leftbehind.canvas_strip": "Strip of Canvas",
    "block.leftbehind.torn_canvas": "Torn Canvas",
    "block.leftbehind.bridge_support": "Bridge Support",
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
    sounds_and_lang()
