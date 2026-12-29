# Crumble

Fabric mod for Minecraft 26.3. Blocks break into pieces of themselves; trees fall; loose ground slides. Main: glass, trees, leaves (on). Everything else is behind "Other blocks" and "Loose ground" (off at first; Temur, 2026-12-29). Settings: `/crumble`, or Mod Menu. File: config/crumble.properties.

- `src/main`: the rules (server side). `Trees` (what counts as a tree, where it falls, its drops), `Loose` (sand, gravel, overhanging earth), `Topple` (the fall, worked out the same on both sides), `Config`.
- `src/client`: the look. `Fracture` cuts a block into pieces that fit together (Voronoi), `Skin` takes their pictures from the block's own model, `Pieces` moves and draws them, `Dust`, `FallingTrees`, `Material` (how each kind of block breaks: numbers to tune are there).
- A resource pack can add `assets/minecraft/textures/block/flakes/<block id>.png`: a 4 by 4 grid of whole leaves or petals. Without it the block's particle picture is used.
- Only a player's digging sets off the rules, never Steve's. Crouching breaks one block. Houses are safe: a tree needs 5 natural leaves and no built block at its trunk.
- Build: `./gradlew build` (JDK 25, needs libs/modmenu-21.0.3.jar from Modrinth to compile). Test: `CR_SCENES=stone,tree,... xvfb-run ./gradlew runClientGameTest` with `SDL_VIDEO_FORCE_EGL=1 LIBGL_ALWAYS_SOFTWARE=1`; `CR_FILM=1` one picture per tick; `CR_SHADER`, `CR_PACK`, `CRUMBLE_WITH` (jars) for shader and pack.
- Dust pictures come from Dread; sounds are mixed from CC0 recordings with Dread's tools (tools/make_sounds.py, credits in Dread's CREDITS.md).
