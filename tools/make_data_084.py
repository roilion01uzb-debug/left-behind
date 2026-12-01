"""0.8.4 data: the "After the Crossing" music. Adds to the existing sounds.json instead of rewriting it.
Run from the repository root: python3 tools/make_data_084.py
"""
import json
import os

ASSETS = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "leftbehind")


def main():
    path = os.path.join(ASSETS, "sounds.json")
    with open(path) as f:
        sounds = json.load(f)
    sounds["music.after"] = {"sounds": [{"name": "leftbehind:music/after", "stream": True}]}
    with open(path, "w") as f:
        json.dump(sounds, f, indent=2, ensure_ascii=False)
        f.write("\n")


if __name__ == "__main__":
    main()
