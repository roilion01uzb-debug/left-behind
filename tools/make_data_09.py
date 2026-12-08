"""0.9 data: the advancements for the end of the story, their names, Alex's name, and the last six music cues.
Adds to the existing sounds.json and en_us.json instead of rewriting them.
Run from the repository root: python3 tools/make_data_09.py
"""
import json
import os

RES = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "leftbehind")
ADV = os.path.join(RES, "data", "leftbehind", "advancement", "story")

# id, parent, icon, frame, hidden, title, description
ADVANCEMENTS = [
    ("last_house", "crossing", "minecraft:oak_door", "task", False,
     "The Last House", "Find your own house in the World That Left Behind"),
    ("false_home", "last_house", "minecraft:clock", "task", False,
     "It Looked Exactly Like Home", "Wake up from the false awakening"),
    ("middle", "act_4", "minecraft:crying_obsidian", "goal", False,
     "Where the Walls Cross", "Reach the middle, where he is waiting"),
    ("ending_tomorrow", "middle", "minecraft:sunflower", "challenge", False,
     "Tomorrow", "Reach the True Ending"),
    ("ending_before_the_seed", "middle", "minecraft:wheat_seeds", "challenge", True,
     "Before the Seed", "Ask the question he can't answer"),
    ("ending_dream", "middle", "minecraft:white_bed", "goal", False,
     "It's All a Dream", "Begin again, like always"),
    ("ending_one_with_him", "middle", "minecraft:echo_shard", "goal", False,
     "One With Him", "Carry some of what he carries"),
    ("ending_left_behind", "middle", "minecraft:oak_door", "goal", False,
     "Left Behind", "Walk away"),
    ("ending_nothing_left", "middle", "minecraft:barrier", "goal", True,
     "Nothing Left", "Help him end it"),
]

MUSIC = ["four", "stay", "next", "tomorrow", "left", "nothing"]


def main():
    os.makedirs(ADV, exist_ok=True)
    lang_path = os.path.join(ASSETS, "lang", "en_us.json")
    with open(lang_path) as f:
        lang = json.load(f)
    for aid, parent, icon, frame, hidden, title, desc in ADVANCEMENTS:
        adv = {
            "parent": "leftbehind:story/" + parent,
            "display": {
                "icon": {"id": icon},
                "title": {"translate": "advancements.leftbehind." + aid + ".title"},
                "description": {"translate": "advancements.leftbehind." + aid + ".description"},
                "frame": frame,
                "show_toast": True,
                "announce_to_chat": False,
                "hidden": hidden,
            },
            "criteria": {"done": {"trigger": "minecraft:impossible"}},
        }
        with open(os.path.join(ADV, aid + ".json"), "w") as f:
            json.dump(adv, f, indent=2)
            f.write("\n")
        lang["advancements.leftbehind." + aid + ".title"] = title
        lang["advancements.leftbehind." + aid + ".description"] = desc
    lang["entity.leftbehind.alex"] = "Alex"
    with open(lang_path, "w") as f:
        json.dump(lang, f, indent=2, ensure_ascii=False)
        f.write("\n")

    path = os.path.join(ASSETS, "sounds.json")
    with open(path) as f:
        sounds = json.load(f)
    for m in MUSIC:
        sounds["music." + m] = {"sounds": [{"name": "leftbehind:music/" + m, "stream": True}]}
    with open(path, "w") as f:
        json.dump(sounds, f, indent=2, ensure_ascii=False)
        f.write("\n")


if __name__ == "__main__":
    main()
