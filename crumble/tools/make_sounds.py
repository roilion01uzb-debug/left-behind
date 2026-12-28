#!/usr/bin/env python3
"""Crumble's own sounds: a tree giving way, and a tree coming down. Mixed from CC0 recordings with Dread's tools.
  DREAD_TOOLS=/path/left-behind/dread/tools python3 tools/make_sounds.py"""
import os, sys
sys.path.insert(0, os.environ.get('DREAD_TOOLS', '/home/user/left-behind/dread/tools'))
from make_sounds import *
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/client/resources/assets/crumble/sounds')
LEAVES = 411070
for i, (a, b) in enumerate(((BOUGH, TRUNK), (BOUGH2, BOUGH), (TRUNK, BOUGH2)), 1):
    # one crack where it was cut, then the fibres give way faster and faster
    x = mix(2.3, (clip(a, onset(a), 0.8, 0.72), 0.0, 0.75), *((clip((a, b)[k % 2], onset((a, b)[k % 2], .3 + .06 * k), 0.35, 0.9 + 0.09 * k), 0.45 + 1.35 * (1 - (1 - k / 8) ** 1.4), 0.25 + 0.05 * k) for k in range(8)),
            (shape(hp(clip(LEAVES, 0.3 * i, 1.7, 0.85), 250), [(0, 0), (1.9, 1)]), 0.35, 0.28))
    save(OUT, f'tree_creak_{i}', norm(fade(soft(x, 1.2), 0.002, 0.4), 0.8))
    # the weight of it on the ground, branches, and all its leaves
    x = mix(2.6, (lp(clip(DROPPED, onset(DROPPED), 0.8, 0.5), 900), 0.0, 1.0), (clip(b, onset(b), 0.7, 0.6), 0.02, 0.5), *((clip((a, b)[k % 2], onset((a, b)[k % 2]), 0.3, 1.1 + 0.12 * k), 0.10 + 0.11 * k, 0.26 - 0.03 * k) for k in range(5)),
            (fade(hp(clip(LEAVES, 0.2 * i, 2.0, 0.9), 180), 0.03, 1.4), 0.0, 0.75), (lp(clip(DROPPED, onset(DROPPED), 0.8, 0.7), 1200), 0.24, 0.4))
    save(OUT, f'tree_land_{i}', norm(fade(soft(x, 1.3), 0.001, 1.0), 0.9))
