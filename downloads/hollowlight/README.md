# Hollowlight Shaders v0.23

An original shader pack for **Iris on Fabric (Minecraft 26.3, Iris 1.11.x and 1.12.x)**, made for the *Left Behind*
horror mod. Since v0.10 it is tuned and tested on vanilla textures and other packs; the Left Behind Vintage
features below still work.
The look takes inspiration from Complementary Reimagined (soft, warm, clean light), but all code is written from scratch.

## Install
1. Install Fabric, Sodium and Iris for 26.3.
2. Put `Hollowlight-v0.23.zip` in `.minecraft/shaderpacks/` (don't unzip it) and pick it in Video Settings > Shader Packs.
3. (Recommended) Put `hollowlight-companion-0.5.1.jar` in `.minecraft/mods/` (remove older ones). It is only a helper
   for the shader: it makes the shadows cheaper (v0.23), tells the pack your potion effects, and has `/hollowlight bench` (what the pack costs on your PC)
   and `/hollowlight capture` (the pictures I need to find a fault). It plays no sounds; those are the separate
   **Breathe** mod's. The pack also works without either. Needs Fabric API.
4. Put **Left Behind Vintage** in your resource packs (optional, but the pack-specific features below need it).
5. In Shader Pack Settings, pick a preset at the top: Potato, Low, Medium, Iris Xe, Gaming laptop (RTX 3050 Ti, the default
   since v0.21), High, Ultra or Max.

Use a **release** version of Sodium. Sodium 0.9.3 betas drew whole chunks as flat squares with every shader pack (seen with this one, Photon and others); the 0.9.2 and 0.9.4 releases are fine. Since v0.13 every version is tested on Iris 1.12.3 + Sodium 0.9.4, the versions you play with.

## Made for Left Behind Vintage
| Pack feature | What the shaders do |
|---|---|
| Ore glow plates (Respackopts *Ore glow*) | Since v0.9 ores glow in every resource pack (see below), and Left Behind Vintage ores glow by the same rule. *Glow > Emissive ores > Left Behind plates* gives the old behavior: only the pack's glow plates glow, and their brightness follows the Respackopts setting (Off / Soft / Medium / Bright). |
| Glowing items (Respackopts *Glowing swords and armor*) | In your hand, exactly the parts the pack makes glow light up at night: gems on diamond, golden and netherite tools, weapons and armor; diamonds, emeralds and amethyst shards; whole glowing items like glowstone dust, blaze rods, the nether star, totems and lava buckets; and the flame of a held torch. Next to a torch the extra glow fades, and walking into light never makes a whole sword glow. Turning the pack's toggle off turns this off too. *Glow > Sword and armor glow*. |
| 3D crops (multi-part models) | Wind bends each plant from the ground up as one piece, so the 3D stalks never tear apart. |
| 64x textures, warm vintage palette | The tonemapper keeps each texture's hue and saturation in bright light, so sand stays sand-colored and grass doesn't turn lime at noon. *Camera > Vintage tone* (default 0.25, since the pack is warm already) adds a little warm fade. |
| Painted water, animated glow blocks | Water shows the pack's painted ripples. Glow lichen, shroomlight, sea pickles, glow berries and the spore blossom glow, and their glow pulses with the pack's animations. |
| Real 3D doors, trapdoors, ladders and rails | Lit and shadowed like any block; screen-space AO adds the contact shading these models turn off. Checked for shadow acne at low sun on Low, Medium, High and Max. |
| Clean glass and stained glass | Plain glass is lit like a solid block; stained and tinted glass tint the sunlight that passes through them. |
| Leaf rustle animation | Shader wind moves the leaf blocks on top of the pack's own 4-frame rustle. |

## Works with other mods and resource packs
Hollowlight is built for Left Behind Vintage, but it is made to look right with any mods and packs:
- **Broken model data can't spread.** Some mods and 3D item or animation packs send broken values (for example a model part squashed flat or scaled to zero). Every stage of the pack cleans those up, so they can't grow into black squares through the bloom. Such parts are still lit, as if they faced the camera.
- **Any water texture works.** The water's look comes from the shader, and a pack's water texture only adds ripple detail. See-through spots in a water texture no longer cut holes into every block of a lake.
- **See-through entities** (slimes, ghosts, your own player faded by Shoulder Surfing or similar mods) are drawn after the world is lit, so the world behind them looks right.
- Particles from any mod are lit as camera-facing sprites, so they never depend on normals the mod may not send.
- **HD and PBR packs (v0.9, checked with Pixlli).** Pixels a pack draws half see-through on plants and crops
  (soft edges of HD stems, crop leaves and flowers) are kept when you see them up close, at the game's own
  threshold for plants; before, everything under half opacity was cut, which can leave thin parts missing.
  Far away and edge-on the old rule still applies, so distant leaves keep their gaps and grass blades seen
  edge-on never turn into lines. Packs that ship labPBR glow maps (Pixlli, Pixlli Emissive Ores) get
  their lamps, fires and ore bits glowing exactly where the pack drew them; only light-giving blocks and ores
  read these maps, so a pack can never make an ordinary block glow. *Glow > Resource pack glow maps*.
- **Rain looks the same in every pack**: the shader draws the drops itself, so a pack's blue or chunky rain
  texture no longer decides the look. Snow still uses the pack's flakes.
- **Emissive ores work in every pack** (*Glow > Emissive ores*, default *Any pack*): each ore is found by its own
  color, not by the Left Behind plates.

## Moon and night
- **The moon's phase sets how bright the night is.** A full moon gives a cold blue night: the land is lit, trees and
  buildings cast moon shadows, the lake glints, and the moon has a soft halo. Each of the game's 8 phases is a step
  darker toward the new moon, which leaves only starlight: close to black and grey, darker than nights were before.
- The moon in the sky shows its phase (since v0.17 the pack draws its own moon; *Atmosphere > Sun and moon > Game* brings back the game's, or your resource pack's).
- Caves don't change with the moon.
- Options: *Lighting > Moonlight* (overall strength) and *Lighting > Moon phases change the light* (1 = as above,
  0.5 = half the difference, 0 = every night is a full-moon night). *Horror > Night darkness* still darkens all nights,
  and *Horror > Blood moon* turns the moonlight red.

## Light-giving blocks
Every block that gives off light glows, not only the ones on the pack's own list. The shader reads each block's
light level from the game, so it also works for blocks it has never heard of: lit furnaces, smokers and blast
furnaces (only while they burn), copper bulbs, enchanting tables, and lamps, machines and crystals from any mod. Only the bright or colorful pixels of such a block glow (the fire in a furnace, the face of
a lamp), not its stone or frame, and stronger lights glow more. Candles are left out, because their white wax would
light up. *Glow > Glow of other light blocks* sets the strength; 0 goes back to the built-in list.

## Sunsets, caves and water (v0.6)
- **No more grain or flicker at sunrise and sunset.** The soft edges of shadows, the ambient occlusion and the
  light shafts are each made from a noise pattern. Up to v0.5 that pattern changed every frame (it is meant to be
  blended over time by temporal anti-aliasing, which this pack doesn't have), so the picture crawled and flipped
  between right and wrong, most of all toward a low sun, where the light shafts are strongest. The patterns hold
  still now, and the light shafts are smoothed over small blocks of pixels without bleeding over edges.
- **The sun no longer shines through mountains.** It had two causes. The fog took its color from the sky,
  sun glow included, so far hills in front of the sun got a sun-shaped glow, and a pale line ran down from the
  sun. The fog now uses the sky without the sun and moon glow. And Iris only draws the chunks within the shadow
  distance into the shadow map, so a far mountain in front of a low sun never shaded the air before it, and the
  light shafts drew the sun's glow over the mountain. That glow now stays on the sky, so the ridge stays dark
  against it.
- **Caves are dark again where they should be.** Minecraft lets sky light creep up to 15 blocks around corners
  into a cave. v0.5 lit the rock with it as if it were open sky, so a cave glowed blue-white near an opening, and
  the glow spread as you dug it open. Now sky light that came round corners fades out fast (open ground looks the
  same), and sunlight or moonlight needs real sky light to reach a spot, whatever the shadow map says. While
  you are in water, where the game's sky light also drops with depth, the light stays as in v0.5.
- **Water in caves shows.** Away from the sky, water shows its own texture, lit by torches, so a dark pool reads
  as water instead of a hole. *Water > Water texture* sets how much (0 turns it off).
- **Looking up from under water**: see *Under water (v0.6.3)* below. Faint shafts of sunlight hang down from
  the surface, moved by the waves, and the waves throw a moving net of light (caustics) on things under water
  (since v0.6.1). *Light rays under water* and *Caustics* set them.
- **The sides of a water column** (a waterfall, the edge of a pool) are plain see-through from inside. In v0.6
  they showed stretched sky and a mirror image of your hand.
- **Not added on purpose: sun and moon reflections on ordinary blocks.** Some packs put a glint of the sun or
  moon on grass, stone and wood. Hollowlight only puts sun and moon glints on water and glass, and that stays so.

## Under water (v0.6.3)
Modelled on Vibrant Visuals, after your night screenshots from v0.6.2.
- **You see the world above through the whole surface.** Sky, clouds, stars, the shore and the trees show
  clearly through every part of the surface, bent and rippled by the waves, with the water texture drawn
  faintly on it. There is no round window any more, and no reflection or sheen on the underside (v0.13 brings a
  share of the reflection back where you look at the surface at a slant, mostly in caves; see below). (Real water
  only lets you see out through a circle overhead and mirrors the rest; that is what v0.6.1 and v0.6.2 drew,
  and it looked wrong in game.) The far part of the surface still fades into the water's haze, so you can tell
  how far it reaches. *Water > Surface from below* sets how much of the water texture shows (0 hides it).
- **Brighter, clearer, bluer water.** You see about twice as far as before, and the water is blue instead of
  murky teal. At night it is dark blue water lit by the moon, about as bright as the land at night, instead of
  near black (it was half as bright as the land before).
- **Deeper is still darker**, and water in a cave with no sky above it stays dark, so the caves keep their mood.
- **The land above the water keeps its normal light** when you see it from below. Before, everything got the
  dim under-water light while your head was in the water, the shore and trees above too.

## Cheaper shadows (v0.23)
A benchmark report from an RTX 3050 Ti laptop, in a rainy jungle with a detailed block pack, showed where the frames went: the
shadows took 5.4 ms of a 13.1 ms frame, against 1.9 ms in December. Chunky and the biome fog were not the reason. For shadows the
game draws the land a second time, seen from the sun, and it draws everything within the shadow distance, also what you can't see:
in a jungle like that one, about 5 million corners a frame, and 13 million while you look at the ground, because then every cave
under you is drawn too.
- **Caves without daylight are left out of the shadow map** (needs Hollowlight Companion 0.5.1). The sun can't get there, so no
  shadow you see comes from there. Not used while *Colored light* is on, because its light grid is filled in the same step.
- **Solid blocks take a shorter way** (in the pack itself): the shader no longer looks at their texture for holes they don't have.
- **What it saves,** in a sparse jungle at noon: 17 to 34% fewer corners toward the horizon (24% on average), 38% fewer while looking at the ground,
  nothing less while looking at the sky. On the test computer (no graphics card) the step that draws the shadow map took about a
  sixth less time. What it is on your card, `/hollowlight bench` tells.
- Shadows look as before, with one small thing better: the color of a block no longer leaks into the soft edge of its own shadow,
  where it was a thin dark line.

**Your resource pack matters more than the shader here.** The same jungle has 1.3 million corners a frame in the shadow map with plain
Minecraft models and 4.8 million with a block pack of 3D plants, leaves and ores (v0.22, looking ahead): a vine there has 42 faces
instead of 2, an ore about 140 instead of 6. Everything you see is drawn once for the picture and once for the shadows.

Also in v0.23: the sun no longer lies on water as a big white spot while it rains. And two defaults changed: *Atmosphere > Cloud
style* is 2D and *Atmosphere > Biome fog* is 0.75.

## Fog by biome (v0.22)
Every biome has a fog color of its own now. It lies over the far land and the low sky, and the clouds near the horizon take a
little of it. Blocks close to you stay clear.
- **Deserts** are sand yellow, **badlands** orange, **savannas** gold, **swamps** green, **jungles** and **dark forests** green in
  their own tones, **birch** and **dappled forests** pale gold, **taigas** cold blue green, **snow** icy white, **cherry groves**
  pink, the **pale garden** grey violet, **mushroom fields** mauve, warm seas turquoise. Plains and oceans keep almost the sky's own color.
- **Cave biomes** color their air: lush caves green, the deep dark teal, dripstone caves amber, sulfur caves yellow. They stay
  dark; rock stands out black in front of the colored distance. Ordinary caves are as before.
- **The Nether:** each of its five biomes has its color, far away and in the open distance.
- **It follows the light.** The color belongs to the biome, the brightness to the sky in that direction: the fog is dim at night,
  greyer in the rain and thinner around sunset, so the sunset still shows. On high mountains it thins out.
- **Crossing a border** blends over a few seconds.
- **Biomes from mods and data packs** work too. If such a biome has a fog color of its own, that color is used by day and in the
  night; if not, it gets the color of its kind (forest, desert, cold ...). Nether biomes from mods keep the game's color, and so
  does the End.
- *Atmosphere > Biome fog* sets the strength (0.75 since v0.23); 0 turns it off.
- If you also use a pack or mod that colors fog (Visual Effects+, Atmospherics), Hollowlight draws its own fog in its place.

**What it costs:** close to nothing. In the test renderer a frame in a swamp took 473 ms with this version and 470 ms with v0.21, and
the pass that draws the fog 21.5 ms against 21.2 (1280x720, middle of eight frames from two places, on a computer without a
graphics card). In the game, one run each of `/hollowlight bench quick` at 1920x1080, v0.22 was not slower either. How many
frames you get on your card only your own `/hollowlight bench` can tell.

The idea comes from the resource pack Visual Effects+ and the mod Atmospherics; colors and code are our own.

## Normals and shine, no parallax (v0.21)
Blocks have normals and shine now, and nothing else. The light still falls on the shape of every brick, board and stone, joints
are still a little darker, and smooth blocks still mirror. But the face of a block stays flat: nothing is pushed into it, so
nothing slides or looks bulky when you walk past.
- This is the default in every preset (Potato has no block materials at all), for resource packs with PBR maps and for plain
  Minecraft.
- If you want the depth of v0.20 back: *Materials > Block materials > With depth (parallax)*.
- Sculk, sculk veins and shriekers glow where the resource pack's glow map (`_s`, alpha) says so. Without such a map they stay
  as they were.
- A resource pack doesn't need height in its maps for this. What counts is the normal, the corner shading (blue) and `_s`.

## The laptop preset (v0.21)
**Gaming laptop (RTX 3050 Ti)** is the new default. It is made from a `/hollowlight bench` report of that card at 1920x1080 (124
FPS with v0.15.1), where shadows took 1.9 ms of a 7.2 ms frame, the 3D clouds 1.0, light shafts 0.3 and ambient occlusion 0.1.
So it saves on the shadows and keeps the rest of High's look:
- **Shadows reach 96 blocks instead of 128.** The game draws the land a second time for them, and this is a little over half as
  much land. The shadow map shrinks with it (2048 instead of 2560), so near you shadows are as sharp as on High.
- **Fewer samples where you can't see it:** 8 for soft shadows (12 on High), 6 for ambient occlusion (8), 8 for light shafts
  (10). In the test pictures each of these changed at most 0.3% of the pixels by more than 10 of 255.
- **The clouds are at their best quality** (Max; High has the step below), and water, bloom, mirroring and effects are as on High.

Measured in the game with `/hollowlight bench quick` at 1920x1080 with the Left Behind block pack (Part 4), on an open field: a
middle frame took 611 ms with v0.21 and 677 ms with v0.20 on High with the same clouds, 10% less, and it was faster in all six
directions. That was one run of each on a computer without a graphics card, so on yours the number will differ. Run
`/hollowlight bench` once and send me the report: then the preset can be set by what your card really does.

Game settings that go with it on such a laptop: render distance 10 to 12, simulation distance 6 to 8, and the laptop on its
charger, because most laptops slow the graphics card down a lot on battery. If you want still more frames, the first thing to
change is *Shadows > Shadow distance* 80, then *Atmosphere > Cloud quality* Medium.

## Hollowlight's own PBR (v0.20)
PBR means that a block has a shape and a material instead of only a flat picture. Hollowlight now has its own, and it works
in plain Minecraft, without any resource pack. *Materials (PBR)* in the menu. Since v0.21 the depth described here is off until
you choose *Block materials > With depth (parallax)*; the normals and the shine are always there.
- **Real joints.** The gaps between bricks and boards, the panels of a door, the shelves of a bookshelf and the mouth of a
  furnace go in: they have sides, a floor and a shadow, and the edge of every stone is a little rounded. Hollowlight knows
  148 of the game's own block textures and has a depth picture for each, drawn after its layout. So joints are clean,
  unbroken lines and nothing else moves.
- **It is part of the block, not a coating on it.** The faces of the stones stay where the game has them, and the joints are
  1/16 of a block deep at most. The shader follows them from pixel to pixel, so they stay sharp from every side, also when
  you look straight up a trunk.
- **Stone, soil, sand, grass and wood stay clean.** They get no bumps, no noise and never shine.
- **Smooth things mirror softly:** iron, gold, copper (less with every stage of rust), netherite, gems, quartz, polished
  stone, glazed terracotta, concrete, obsidian and ice, and the metal or gem in ores. They mirror the sky and the light
  around them, and what stands on them. They keep their own color. The sun and the moon make no glints on blocks; if you want
  them on metals and gems, turn on *Sun and moon glints*.
- **Resource packs with PBR maps work too** (labPBR 1.3: `_n` and `_s` files). For a block that has maps, the pack's maps are
  used instead of Hollowlight's. Their depth is gentler than in most shaders, so it does not smear at flat angles; *Depth*
  sets how much.
- **Any other pack or mod is safe.** A texture is recognized by its own pixels, not by the name of the block. A texture that
  a pack has redrawn is left as it is, so it can never get joints in the wrong place, and a mod's block that uses
  Minecraft's bricks gets the brick joints.
- *Materials > Block materials > Off* gives the flat blocks of v0.19 back. *Normals and shine* leaves out only the depth.

**Speed.** Measured in the game with `/hollowlight bench quick` at 1920x1080 on High, standing on a stone brick floor in front of
a house and a wall of blocks: a middle frame took 479 ms with v0.20 and 472 ms with v0.19.1, 2% more. Looking straight at the
ground it was 5% more, in the slowest of the six views 7%. The test computer has no graphics card, so only the difference
means something, and on a real one it will not be the same. *Materials > Block materials > Off* takes the cost away.

**Finer edges.** The edge smoothing (*Camera and post > FXAA*) is new too. It follows each edge to the end of its stair
instead of looking only at the four corners of a pixel. Next to a picture made from 16 times the pixels it is closer
in all seven views I compared, and where there is no edge it reads 5 pixels instead of 9 (more along edges).

For makers of packs: the surface of a block belongs at height 255. Joints should be at least 3 pixels wide in a 128 pixel
texture. Smoothness under about 0.35 never shines. The scripts are in `tools/pbr/`.

## The sky no longer flashes (v0.19.1)
With *Sunbeams between clouds* on, the sky could flicker like a storm while the sun moved or while you did, most of all with
the 2D sky and a cloud near the sun.
- **Why:** to know how much sunlight gets past the clouds, the beams looked at single points of the clouds close to the sun.
  A tiny step of the sun turned such a point from cloud into gap or back, and the whole sky uses those same points, so all of
  it became brighter or darker at once. The points were also counted across the screen, so turning your head changed them.
- **Now** the beams look at soft patches of cloud instead. With the 2D sky they no longer depend on where you look. With 3D
  clouds they fade out as the sun leaves the screen.
- **Measured** in the test renderer: the largest change of the sky in half a second fell from 3.9 to 0.2 (of 255) with the 2D
  sky, and from 2.0 to 0.1 with 3D clouds. The beams look the same, a little softer at the edges.

## A whole new 2D sky (v0.19)
*Atmosphere > Cloud style > 2D* (the default since v0.23). v0.18's painted clouds were hundreds of small, equal, flat white chips, and that is not
what a beautiful sky looks like. They are gone. In their place is a complete 2D sky: clouds, sky colors and horizon.
*3D* stays the default and is unchanged.
- **The clouds are real.** They come from photos of whole skies, taken apart into two things: how much cloud is in front of
  the blue, and how strongly each part of a cloud answers to light. The photo's own sun, blue and colors are taken out.
  So you get big heaped clouds with bright tops and grey bases, torn edges, and calm sky between them.
- **They are lit live** by the game's sun, moon and sky: white at noon, orange and peach at sunset, dark shapes against the
  glow after it, silver by moonlight. Moon phases and the blood moon count too.
- **Four different skies**, one for each day in turn. The clouds drift slowly. Around midnight they melt away and leave
  the stars alone for a while, then the next day's clouds form.
- **Rain has a storm sky of its own**, dark and torn, from a real one. It draws over the clouds as the rain comes in.
- **The sky colors are new for this style**: a deeper blue overhead that pales toward the horizon, and a warmer sunset.
- **What belongs to them matches**: a cloud in front of the sun dims the land, sunbeams come past its edges, and water
  mirrors them.
- *Cloud amount* works for it (more puts the clouds of a second sky behind the first) and so does *Cloud opacity*. *Cloud
  quality*, *Cloud height* and *High clouds* are only for the 3D style.
- It is a picture of a sky far away, so you can't fly up to these clouds or look down on them. For that, use 3D.

**Speed.** The 2D sky is the faster style. It reads its picture once for each pixel of sky, where the 3D clouds read theirs 27 to
38 times on High. On my test computer a middle frame took 411 ms with 2D and 509 ms with 3D, about a fifth less. That
computer has no graphics card, so I can't say how much you gain on yours: try both and look at your FPS, or run
`/hollowlight bench` once with each.

**Credits.** The sky photos are from [Poly Haven](https://polyhaven.com) and free for any use (CC0): Kloofendal 48d Partly
Cloudy, Rural Asphalt Road, Clarens Midday, Ingwe Beach Sunny and Overcast Soil, by Greg Zaal, Jarod Guest, Alexander Scholten, Dimitrios Savva, Dario Barresi, Jenelle van Heerden and Sergej Majboroda. The scripts that take
them apart are in `tools/sky/`.

## Painted cirrus (v0.18)
Thin cirrus floats far above the 3D clouds: ice that falls out of small tufts and is combed out by the wind into long bent
hairs. *Atmosphere > High clouds* turns it off. (v0.18 also had a Painted cloud style; v0.19's 2D sky replaces it.) The
cirrus painter is in `tools/clouds/`.

## No more rings and lines on open ground (v0.18)
Temur asked to check for bugs that keep coming back. Two were found and fixed, both of the "faint lines" kind:
- **Open ground in the sun shaded itself.** With the sun not straight overhead, all flat ground carried very faint rings,
  grids and lines, clearest on sand and snow, and was a little too dark. The shadow map is stretched to be
  fine near you, so further out one of its texels covers up to four times more ground along your view than across it,
  and the check "is something in front of this spot?" didn't allow for that. v0.17's wider shadow filter made it stronger.
  Every reading is now compared with the depth the ground itself has at that very spot. On a test beach with a
  low sun the sand was 4 to 5 levels of brightness (of 255) too dark in v0.17, about half a level in v0.16, and none now.
  The real shadows, thin ones like rails too, are still there.
- **The sky had a faint line right at the horizon**, where the sky color had a sharp bend. It is smooth now.
- Also looked at again and found clean: shades under trees and in a pit, the hand and what it holds, twilight, under
  water and the mirror under the surface, the far edge of the sea, clouds at the horizon and while you jump,
  flickering light, crawling noise, black pixels, and the clouds when Iris restarts its clock every hour.

## Sharper shadows, a new sun and moon, better colored light (v0.17)
From Temur's notes on v0.16.
- **The blurry lines in the shades are gone, and shadows are sharper.** Close-up shots of the game showed three
  things drawing them. Shadow edges carried the steps of the shadow map as a soft comb, stretched long by a low sun:
  the edge is now worked out over a width that hides a step, on a map about twice as fine around you, so it comes
  out clean and crisper than before. Wide, soft shadows (under trees) were made with a different random turn for
  every pixel, which left a fine hatching over them: they are now worked out for the whole picture first and averaged
  over each surface, with no pattern left. And the foot of every block was shaded twice, by the game's corner
  shading and by the pack's, which left a smudged dark line: now the darker of the two counts. Shade under trees is
  also less spread out, so you can tell the leaves in it. *High* now uses a 2560 shadow map (2048 before) and
  *Ultra* 4096; if that costs too much on your PC, set *Shadows > Shadow resolution* back to 2048.
- The 2D (Fast) cloud style was taken out in this version; v0.19 has a new 2D sky.
- **A new sun and moon** (*Atmosphere > Sun and moon*: Hollowlight or Game, *Sun size*, *Moon size*).
  - The **sun** is round, a little dimmer and redder toward its rim (as a ball of gas is), and pale gold high up.
    Low in the sky the air takes out its blue and green and presses it slightly flat, so it goes down orange.
  - The **moon** has the real moon's seas and bright ray craters in their real places, drawn from scratch. All eight
    phases are lit the way the real ones are: a waxing moon from the west, a waning one from the east, with
    crater shadows along the line between day and night and a faint, bluish glow (earthshine) on the dark side,
    strongest around new moon. It comes up warm and yellowish and turns ivory higher up. Stars no longer shine
    through it.
  - Thin cloud edges drifting past a bright moon glow around it with a rusty rim (a corona). Moon phases still set how
    bright the night is, and *Blood moon* still turns it red. *Game* brings back the game's own sun and moon, or your
    resource pack's.
- **Colored light, gone over:**
  - Weak lamps light the ground they stand on. A soul lantern or a redstone torch lit its own spot 3 to 5 times too
    faintly, because the pack took every lamp for a full-strength one some way off. Each now has a small, bright
    pool in its color. The same goes for a weak light in your hand.
  - Colors stay colors in the dark. The outer part of a soul lantern's pool used to turn grey as your eyes got used to
    the dark.
  - Where a torch and a colored lamp meet, each keeps its own pool with a narrower blend, not a wide brownish band.
  - Water next to a colored lamp takes that lamp's color (it glowed orange before).
  - **Lamps from other mods** give light in the color of their own texture, instead of all being torch colored.
    Flame colors and greys stay torch colored.

## Show me your game: /hollowlight capture (companion 0.4.0)
Type `/hollowlight capture` where something looks wrong (or right). It takes about a minute and a half:
- a picture of your view exactly as you see it,
- the same place at morning, noon, afternoon, sunset, dusk and night, toward the sun, the moon (full, crescent, new),
  the horizon and the ground. The camera turns by itself, and only your screen shows those times: the world's
  time, the weather and other players are not touched,
- your first view again with one part of the shader switched off at a time, which tells which part makes a fault.

Then everything is put back as it was, and the chat shows the zip file with the pictures and a short report (your
place, the lamps around you, your settings, graphics card and mod list). It is in `screenshots/`; send it in the chat.
Nothing is sent by itself. Esc stops it. `/hollowlight capture here` leaves the times of day out, `/hollowlight capture
tour` takes only those. Stand still somewhere safe while it runs.

## Clouds: sunbeams and high clouds (v0.16)
Part 5 of the second round. (Its Fast cloud style was taken out in v0.17.)
- **Sunbeams between clouds** (*Atmosphere > Sunbeams between clouds*, *Sunbeam strength*). Crepuscular rays are
  columns of sunlit air between the shadows of clouds; they run parallel, but like railway tracks they seem to fan
  out from the sun. The sky is drawn as if all the air were sunlit, so now, toward the sun, the air behind clouds
  is darkened and, where clouds stand around the sun, light comes through the gaps in beams (strongest when the
  sun hides behind a cloud). A first try followed the cloud shadows through the air in the world; at Minecraft's
  scale (clouds 200 blocks up, real ones kilometres) it was too faint to see, so it now works on the picture, the
  way the well-known post-process does (K. Mitchell, GPU Gems 3, ch. 13), reading only the clouds. A clear sky
  looks exactly as before. The light shafts near you also go dark in a cloud's shadow now. Needs *Light shafts*.
- **High clouds** (*Atmosphere > High clouds*, *High cloud amount*): thin streaky cirrus far above the other
  clouds, in patches (some skies have none). They brighten toward the sun, stay pink for a while after sunset and
  are only a faint veil at night. Almost free. Off by default since v0.17.
- *Effects resolution* now only sets the ambient occlusion: the bloom, light shafts and sunbeams always run at half
  resolution (at full they looked the same, measured in v0.14).

## Twilight, water and sounds (v0.15.2)
Fixes from Temur's notes on v0.15.1.
- **Twilight vision** (was "G'ira-shira", renamed). It was far too blurry to be true. In the half light around
  sunrise and sunset the eye sits between day and night vision ("mesopic"): what changes most is **colour**, not
  sharpness. Colours fade, reds go darker while blues and greens stay comparatively light (the Purkinje shift),
  so you tell things apart by how bright they are more than by their colour. Sharpness drops only a little at
  those light levels (about half of daylight acuity, a pixel or two at 1080p). So the blur is now 1 to 3 pixels
  instead of up to 10 plus a soft layer and a drift, near things stay sharp, and lamps, fire and the sunset sky
  keep their colour. *Eyes > Twilight vision* (0 = off). Your old setting doesn't carry over (new name), so it
  starts at the default 1.0.
- **Under water, your hand is no longer mirrored in the surface above.** The cheap mirror of the water's underside
  (v0.13) read the view in the mirrored direction, which is low on the screen where your hands are, so a held
  torch or apple showed up large in the surface. Now it skips your hand and reads the view just above it. The
  water's reflections seen from above skip your hand the same way.
- **Effects resolution** (*Post > Effects resolution*, new): *Full* makes the ambient occlusion (the soft shading
  in corners and under things), the bloom and the light shafts for every pixel, as before v0.14; *Half* is the
  faster v0.14/v0.15.1 way. Full is the default and is in the Gaming laptop, High, Ultra and Max presets; Potato, Low, Medium and
  Iris Xe use Half. The clouds stay at half resolution either way.

**Hollowlight Companion 0.3.2** (its sounds were taken out in 0.5.0; the Breathe mod has them now):
- **The rush of air while running now follows how fast you go.** It used to switch on in a step and then stay
  almost level, so a sprint, a sprint-jump and a Speed II sprint sounded the same, and it lagged behind you.
  Now its loudness follows the speed of the air past your head the way wind noise at the ear is measured to grow
  (about 45 to 60 dB per tenfold speed, from cyclist studies), its pitch climbs with speed, it answers within
  about a tenth of a second, and on the ground it swells and dips with each stride, in time with your footsteps
  (a runner brakes at each footfall). Walking is a faint whisper, a sprint a soft rush, a sprint-jump or a Speed
  potion clearly more, a long fall a roar. A tail wind no longer silences a sprint; a head wind makes it louder.
- **Coming up out of the water sounds like water, not fizz.** The old sound was a spray of little pitched
  "plinks" (a falling drop only plinks when it traps a bubble), which read as rain on a window or soda. Now it is
  water pouring off your head and shoulders back into the water, a broad low "shhh" that thins out over a second,
  heard muffled for a moment (water in your ears) and then clear, with a couple of soft drips at the end. It only
  plays after your head was really under (a second or more), louder the longer you were down, and not again within
  3 seconds, so bobbing at the surface while swimming doesn't repeat it. The gasp after nearly drowning is as before.
- **`/hollowlight bench` no longer gets capped at 30 FPS.** Minecraft lowers the frame rate after a minute without
  input ("Reduce FPS when: AFK"), which capped every run after the first few in your report. The bench turns that
  off while it runs and puts your setting back after.

## No more dotted surfaces (v0.15.1)
Temur's screenshot of a clay pit showed a fine grid of dark dots on the floor and walls, thickest near walls,
corners and the edges of steps, and the same "blurry, unwell" look as on the hand before.
- **The dots were the ambient occlusion** (the soft darkening in corners and under ledges). Each pixel turned its
  sample pattern its own way and the result was never smoothed, so wherever some samples hit a wall and some
  didn't, the pattern stayed on screen as dots. Shadows had nothing to do with it (checked in the game with
  shadows off and with ambient occlusion off).
- Now it is worked out once for every 2x2 pixels, in the half-resolution pass that already draws the clouds, and
  each pixel averages the 4x4 results around it that lie on its own surface. The corners darken exactly as before,
  smooth, and the darkening never spreads across an edge onto the next block or onto your hand.
- Cost: about the same as before (the expensive part runs on a quarter of the pixels; each pixel then reads 16
  small values). On my software GPU the difference stayed inside the measuring noise.
- The thin dark lines along block edges in that screenshot are Minecraft's own **block outline**, the box around
  the block under your crosshair. The game draws it the same way without shaders; it moves with your crosshair.

## Colored light (v0.15)
Part 2 of the second round. *Lighting > Colored light*: **Off** (default), **Fast** or **Accurate**.
- **Each light source lights in its own color.** Soul torches, soul lanterns, soul campfires and soul fire: cold
  blue. Redstone torches (and lit redstone ore): deep red. Copper torches and lanterns: green, like their flame.
  Sea lanterns, beacons and end rods: cool white. The three froglights: yellow, green and pink. Nether portals,
  amethyst, crying obsidian and respawn anchors: violet. Lava and magma: deep orange. Glow lichen and sea pickles:
  pale green. Sculk: teal. Torches, lanterns, glowstone, lamps and campfires keep the
  warm torch color (*Torch warmth*). Lights of other mods: by their texture (v0.17).
- **Colors mix like real light.** Where a blue and a red lamp both reach, the light blends by how near and how
  strong each one is: each lamp colors its own pool, and between them the colors run into each other. A dim
  redstone torch next to a bright sea lantern only tints its own corner.
- **Only the color changes** (and, since v0.17, how bright it is right next to a weak colored lamp). How far light
  reaches stays the game's own, so colored light can never shine into a spot the game keeps dark, and a cave lit only
  by torches looks exactly as before.
- **Accurate** finds the light block by block: walls stop the color, and it flows around corners and along
  tunnels. **Fast** works in cells of 2x2x2 blocks and ignores walls (a lamp behind a wall can tint the room in
  front a little): about 8 times less work.
- **What you hold lights in its color too** (a soul torch in your hand gives blue light), with Fast or Accurate.
- *Colored light range*: Low (64 blocks around you, default) or High (96; Accurate High is about 3 times the work
  of Low). Farther away the light keeps the torch color. *Colored light saturation*: how deep the colors are.
- Needs *Shadows* on: the shadow pass is what finds the light sources. With Colored light on, it also draws the
  chunks behind you within the range. When you place or break a lamp, its color settles in about 40 frames.
- Not in the Nether and the End yet (the pack has no shadow pass there).
- Cost, measured with `/hollowlight bench` in the test game (a software GPU, so only the ratio counts): Fast added
  about 10% to the frame time, Accurate about 14%. Run the bench on your own PC: it now has "Colored light Fast
  on" and "Colored light Accurate on" runs and tells you what each costs there.

## Smoother FPS (v0.14)
Part 1 of the second round, after Temur's note that the frame rate is sometimes unstable.
- **Bloom and light shafts at half resolution.** Both ran on every pixel. The bloom is made from blurred copies
  of the picture and the shafts were averaged over 4x4 pixels anyway, so neither needs full resolution: they now
  run together in one pass at a quarter of the pixels, and the shafts' march through the shadow map moved out of
  the water and fog pass. In the test renderer that pass went from about 35 to 15 ms and the water and fog pass
  from about 17 to 7 ms (relative CPU timings), with the same picture (average difference 0.01 of 255).
- **New preset: Iris Xe (laptop).** Close to High: shadow map 1536 px out to 96 blocks (the shadow pass draws
  the world a second time, so its reach matters most), 8 shadow taps, 6 SSAO samples, 8 shaft steps, 12 water
  reflection steps, and 3D clouds at quality 2, which look nearly the same as High and cost about 30% less.
- **A benchmark for your own PC** (needs Hollowlight Companion 0.3.0): stand somewhere typical, outside by day
  with clouds in view, and type `/hollowlight bench`. For about four minutes the camera turns to six fixed views
  (four directions at the horizon, the sky and the ground) and every frame is timed: first with your settings,
  then with 3D clouds, light shafts, shadows, SSAO and bloom switched off one at a time, with the Iris Xe preset,
  and with shaders off. It writes `hollowlight-benchmark-<date>.txt` in your game folder (click the link in chat):
  frame rate, 1% lows, stutters and Java memory pauses per run, what each part costs in milliseconds on your GPU,
  and which graphics chip Minecraft runs on. Your settings are put back afterwards (even if the game closes in
  the middle). `/hollowlight bench quick` measures only your settings (45 seconds). Press Esc to stop it. Since companion
  0.5.1 it also has a clock on every step of a frame, and measures your settings twice, at the start and at the end.
  On a laptop with two graphics chips (Intel plus NVIDIA or AMD), check the GPU line: if it says Intel, Windows
  is running Minecraft on the weaker chip (Settings > System > Display > Graphics: set `javaw.exe` to High
  performance).

## Enchantment outlines (v0.14)
After Temur asked for better enchantment outlines. v0.11's outline was only a soft violet haze around the item
(the glow mark blurred by the buffer's mip chain), which read as a blur, not an outline. Now an enchanted item,
book or piece of armor has a crisp glowing rim a pixel or two wide exactly on its silhouette, a soft halo fading
out from it, and a band of light that sweeps along the rim like the glint itself. In first and third person.
*Effects > Enchantment outlines* and *Enchantment glow* as before.

## Shallow water from below (v0.13)
Part 4 of the big update: one-block-deep water in a cave, where you couldn't see the surface or its edges while
swimming in it. Rebuilt in the test world (a cave pool with a one-block-deep shelf, swimming with your eyes just
under the surface): the water read as plain air. The surface overhead was a clear pane showing the cave above,
lit like everything else, and under water things only turned blue with distance, so a pool where nothing is more
than a few blocks away looked like a dry room. Three changes:
- **The surface shows where it is.** Real water mirrors the water below it once you look up at the surface at a
  slant (more than about 49 degrees from straight up). Now a share of that mirror is drawn there: the floor and
  walls of the pool show in the surface ahead of you, rippled by the waves, so you see a water ceiling over you.
  Straight above you it stays clear. It is strongest in a cave and weak out in the open, where looking up through
  the surface at the sky, the clouds and the shore stays as in v0.6.3. *Water > Surface from below* sets it.
- **The edges show.** Where the surface meets a wall, a rock or the shore, a thin bright line runs along the wall
  at the height of the water, as the water climbs the wall a little and catches the light. It only appears where
  the water really touches something, has the same width up close and farther away, and fades out far away
  instead of breaking into dashes. *Water > Edge line from below* (0 turns it off).
- **Water is blue from the first block.** Seen from above, shallow water has been blue right away since v0.8.3;
  now it is from inside too, so the rock around you looks like it is under water. Your own hand right in front of
  your eyes keeps its color.
Cost: a few texture reads on water-surface pixels, only while your head is under water; nothing otherwise.

## Clouds toward the horizon (v0.12)
Clouds overhead and clouds near the horizon now look like the same clouds. Before, far clouds came apart into
flat slices stacked on top of each other, with straight grey lines and upright streaks (Temur's screenshots of
2026-12-11, and the same in every version before). Two causes, both fixed:
- **Samples too far apart.** A ray toward the horizon crosses about a kilometre of the cloud layer, and the
  clouds there were sampled only every 20 to 40 blocks, about the size of a puff: each sample caught a slice.
  Far samples are now 3 times closer (6 to 16 blocks, by *Cloud quality*). Empty sky costs almost nothing, so
  the cloud pass is only about 20% slower (a few percent of the frame).
- **Flat bottoms.** Every clump had a flat grey base right out to its edge; seen nearly edge-on, the bases of
  clouds behind each other stacked into lines. Undersides now curl up toward a clump's edge, as real cumulus
  do, and far clouds sit in a little more haze, so they soften into the sky with distance.
Clouds overhead, the moonlit night clouds, clouds from inside and above the layer, rain and cloud shadows look
as before.

## Effects, with the companion mod (v0.11)
This is part 2 of the big update. It comes in two pieces: the shader pack, and a small client mod,
**Hollowlight Companion** (`hollowlight-companion-0.5.1.jar`, next to the pack). Iris doesn't tell shader packs
about your potion effects, so the mod does. The pack works without the mod; then you get everything below except
the status effects and the third person glow.

**Install the mod:** put `hollowlight-companion-0.5.1.jar` in `.minecraft/mods/` and remove older versions (needs Fabric API, which you
have). It runs only on your side and works on any server. It has no settings and no sounds. Until 0.4.0 it also
played sounds (wind, heartbeat, drowning, water, effects); since 0.5.0 all sounds are the **Breathe** mod's, and
`config/hollowlight_companion.properties` is no longer used, so you can delete it.

**Status effects on screen** (*Effects > Status effects*, needs the mod). Every potion, beacon and omen effect
shows, in first person and a little weaker in third person (*Screen effects in third person*, default 0.6):
- **Poison** creeps in from the edges in a sick green that throbs with each sting, and the view sways a little.
- **Wither** creeps in like black ink and drains the color.
- **Nausea** gives double vision: a second image slowly circles around the first, on top of the game's own wobble.
- **Strength** makes colors richer and throbs red at the edges; **regeneration** glows pink each time a heart comes
  back; **absorption** gold, **resistance** violet, **fire resistance** orange, **haste** gold, **speed** cyan.
- **Slowness** greys the view and weighs the edges down, soft and dim; **mining fatigue** dull and murky;
  **weakness** washed out and hazy; **hunger** queasy and dull.
- **Levitation** lifts pale light from below with ripples rising up the edges; **slow falling** soft light from
  above; **invisibility** a cool, ghostly shimmer.
- **Bad omen, trial omen and raid omen** darken the edges in a slow breath and take the color away.
- **Water breathing, conduit power and dolphin's grace** let you see much farther under water; **fire
  resistance** lets you see farther in lava.
- Also infested (grey specks crawling at the edges), oozing (slime at the edges), weaving (cobweb haze in the
  corners), wind charged (an airy swirl), luck (a few sparkles), bad luck, health boost, hero of the village, jump
  boost.
- When an effect takes hold, a wave of its color washes in from the edges. A burst of healing glows warm.
- Effects fade in and out over about a second, beacon effects are softer, and an effect fades in its last two
  seconds.

**Third person: your character glows** (*Effects > Effect glow in third person*, needs the mod). Its outline
glows in the colors of its effects, with slow wisps rising over it; wither and omens darken it in creeping patches.

**Drowning is alarming now** (*Effects > Drowning*, works without the mod). It starts when half your air is gone:
the view sways and blurs, the color drains, and a dark tunnel closes in. As the air runs out the tunnel tightens
with every heartbeat and its edge flushes blood red on each beat, black beyond.

**Coming out of water** (*Effects > Coming out of water*, replaces the water drops). A film of water runs off
your eyes: the view is wavy and blurred and clears from the top down in about a second and a half, the ragged
lower edge of the film a little thicker where the water gathers. First person only.

**Enchanted things glow** (*Effects > Enchanted outlines* and *Enchanted glow*). Enchanted tools, weapons, armor
and books glow softly at their outline (a violet glow just outside the edge and a fainter one inside), and the
glint shimmers more where the surface turns away from you. **This also fixes the glint itself:** in Minecraft
26.3 the game draws the glint inside the item's own pass, and Hollowlight didn't draw it there, so enchanted items
had no glint at all with this pack (v0.10 and before).

**Sprint blur** follows how fast you really go (with the mod): sprinting as before, more with speed, falling or
flying with an elytra.

**Debug view > Companion mod** draws a row of squares in the top left corner (the mod's values), for bug reports.

## Light, eyes, cloud shadows and lightning (v0.10)
This is part 1 of the big update you asked for: the light. Effects with sounds (through a small companion mod),
new clouds and the edges of shallow water come next, each as its own version. From this version on the pack is
tuned and tested on vanilla textures (and other packs), not on Left Behind Vintage. It was tested in the real
game this time: Iris 1.12.3 and Sodium 0.9.4 on Minecraft 26.3, in a test world with a forest, a cave with
torches and a pool, a sealed dark room, a plain, dusk, dawn, night and a thunderstorm.

**Eyes** (new menu *Eyes*)
- **Your eyes measure what you look at.** Before, the brightness was guessed from the light level where you
  stand. Now the shader measures the scene in front of you and the eyes follow within about half a second, so
  looking from a dark cave into a lit hall, or out of a window at noon, comes out right. The strength is about
  what v0.9 had (half a stop with horror mode, a stop without). *Eyes > Eye adaptation*.
- **Dark vision.** In a dark cave or on a moonless night you first see almost nothing. Stay in the dark and your
  eyes slowly adjust: after about 8 seconds you see shapes, after half a minute most of what is there. Like real
  night vision it has no color (dim things turn a cool grey), it is soft and a little grainy, and it is gone in a
  moment when a bright light comes into view, a torch in your hand too. Bright things (a lamp, the moon) keep
  their color and stay sharp. Horror mode's *Cave darkness* keeps it weaker. The Warden's darkness, blindness
  and night vision switch it off. *Eyes > Dark vision* (strength, 0 = off) and *Dark vision speed*.
- **Twilight vision** (called G'ira-shira until v0.15.1). In the half light just before sunrise and after
  sunset (the sun from about 15 degrees below the horizon to 6 above) colours fade toward what the eye's rods see
  and fine detail a few blocks away softens slightly; see *Twilight, water and sounds (v0.15.2)*. Only outdoors.
  *Eyes > Twilight vision*.

**Light from torches and lamps** (*Lighting > Realistic light falloff*, on by default). Light now falls off the
way real light does, by the square of the distance: bright right next to the torch, then a long faint reach
that fades out before the game's light ends. A face turned away from a torch (a light level or two lower) is
clearly darker than one facing it, so rooms and caves get more shape. Unlit places start darker than before
(less than half of v0.9's minimum light) and your dark vision brings them up as your eyes adjust. Off gives the
curve of v0.9.

**Cloud shadows follow the sun.** A cloud now shades the ground along the true line to the sun, so a cloud right
above you no longer shades you when the sun is off to the side. The shadows move with the sun (about a block a
second at midday, two with the sun at 35 degrees) and fade out as the sun gets low, gone at 15 degrees, before
they would race across the ground; a low sun's light is mostly scattered anyway.

**Lightning.**
- The bolt is bright: a white-hot core and a pale violet glow around it, with bloom.
- Its light comes in strokes like a real flash: bright, a near dark gap, bright again, a weaker stroke.
- The sky lights up most above the bolt, where it comes out of the cloud.
- In a thunderstorm a flash now and then flickers inside the clouds far off, with no bolt (sheet lightning).

**Debug view > Eyes** draws four grey squares in the top left corner (scene brightness, eye adjustment, dark
vision, a check), for bug reports about brightness.

## Effects, a switch for each ore, and the forest check (v0.9.1)
**Effects** (new menu *Effects*). What happens to you now shows on screen. The effects about your own body show
in first person only; night vision and lightning show in every view. Iris tells shader packs only some things about the player, so these are the effects a shader
can show: **hurt, low health, on fire, drowning, night vision, coming out of water, sprinting and lightning**
(blindness and the Warden's darkness were already handled). Poison, wither, speed, slowness, strength, nausea
and the other potions are not visible to any shader pack; the game's own overlays for them stay as they are.
- **Hurt:** the edges of the view flash dark red for a moment when you take damage, and the colors dip a little.
- **Low health:** below about 3 hearts the colors drain and the edges darken and throb with a heartbeat (two
  beats close together), faster the closer you are to death.
- **On fire:** the air shimmers with heat, most near the bottom of the view where the flames are, and the edges
  glow warm with a slight flicker.
- **Drowning:** when your air runs low your sight closes in from the edges and greys out.
- **Night vision:** the dark and the mid tones take on a cool, clear tint instead of only being lifted. Bright
  places keep their colors.
- **Water drops:** coming out of water leaves drops on your view. Each drop bends the picture behind it like a
  tiny lens (upside down and shrunk), with a soft darker lower edge and a speck of light on top. The small ones
  dry up one by one and the big ones run down over a few seconds. None while you are under water.
- **Sprint blur:** the edges of the view blur outward a little while you sprint; the middle stays sharp
  (default 0.5, subtle).
- **Lightning:** a strike lights up the sky and the land for a moment, in a cold blue-white that flickers. Open
  ground everywhere brightens, and whatever faces a nearby bolt is lit strongly from its side. With shaders the
  game's own lightning flash was lost before.
- Every effect has its own slider, 0 turns it off. When nothing is happening they cost nothing measurable (the
  test renderer's frame times for v0.9 and v0.9.1 are the same). All motion in them is smooth (a heartbeat, heat
  waves, running drops), never crawling grain.

**A switch for each ore** (*Glow > Ores*): iron, gold, copper, diamond, emerald, lapis, redstone, nether gold and
nether quartz. An ore that is off looks exactly as your resource pack drew it, in every *Emissive ores* mode and
also where a pack has its own glow map. All on (the default) is exactly v0.9.

**Your forest screenshots.** I checked them closely and the lighting is working: the trees cast their shadows,
but at noon the sun is straight overhead, so the shadows sit right under the trees and the scene looks flatter
than at other times of day. The white specks in the treetops are clouds seen through the gaps in the leaves,
and the small dotted bits inside the gaps are the leaf texture's own one-pixel holes. A noon forest renders
pixel for pixel the same in v0.9 and v0.8.3. If something there still looks wrong to you, tell me what and I'll
change it.

## Rain, cloud shadows, emissive ores and resource packs (v0.9)
**Rain.** You didn't like the color of the drops and how unrealistic the rain looked, and it cost too much.
- **The drops are drawn by the shader now**, not taken from the resource pack's rain texture (that texture is
  where the blue tint and the chunky, pixel-wide bars came from). Each drop is a thin streak about 1/170 of a
  block wide with a soft tail, of random length, and stays one smooth line at any distance instead of
  breaking into dashes. They fall at the game's own speed.
- **They have no color of their own.** A raindrop is a tiny clear lens, so a streak shows the light around it,
  a little brighter and paler than the air behind it: grey-white under a grey sky, warm next to a torch (or the
  one in your hand), almost invisible in the dark. Like real rain they show against dark trees, ground and
  storm clouds and nearly vanish against a bright sky; looking toward the sun or moon they light up a little.
- **The rain leans slightly with the wind** (east, the way the clouds drift) and the slant sways slowly in gusts.
- **The sky closes when it rains**: heavy rain no longer falls from blue gaps between sunlit cumulus, and the
  sky between clouds turns grey.
- **Cheaper:** the rain right around you is not drawn (it covered most of the screen, cost the most, and only
  showed as big blurry streaks overhead), and neither is rain more than 7 blocks out, where the streaks are
  thinner than a pixel and the rain haze in the air already shows it. Both edges fade, so nothing pops. The
  light for the drops is worked out once per corner of each rain column instead of per pixel, and almost every
  pixel of a rain column stops after one quick test. In the test renderer the rain costs **30 to 40% less**
  than in v0.8.3, looking ahead or up, and blends a third to a half fewer pixels.
- New options under *Weather*: *Rain density* (a light shower to a downpour), *Rain slant* (0 falls straight),
  *Rain gap around you* and *Rain distance* (5 on Potato and Low, 7 on Medium to Ultra, 10 on Max = all the
  rain the game makes). *Rain streaks* (opacity) is still there.

**Shadows that raced.** The fast-moving shadows were the cloud shadows. A Minecraft day is 72 times faster than a
real one, and the shadow of a cloud 150 blocks up was cast along the true slant of the sun, so it swept over the
ground with the sun: about 3 blocks a second in the morning, 25 near sunrise and sunset, while the clouds
themselves drift at under one. Now a cloud's shadow leans only a little away from the sun, so the sun moves it at
most a fifth of a block a second, and cloud shadows drift with the wind at the clouds' own speed. Shadows of
trees and buildings still follow the game's sun as before; at dawn and dusk they are long, so their tips move
quickly, but that is the game's own 20-minute day.

**Emissive ores.** Ores now glow in any resource pack, not only Left Behind Vintage (*Glow > Emissive ores*:
Off, Left Behind plates, Any pack = default).
- Each ore has its own ID, and its bits are found by the ore's own color: iron's pale peach, gold, copper (with
  its green patina), diamond's cyan (and its white glints), emerald, lapis, redstone, and nether gold and
  quartz in netherrack. The stone around them stays dark. Checked on the vanilla, Left Behind Vintage and Pixlli
  ores: the test catches 97 to 100% of Pixlli's glowing bits (by the Pixlli Emissive Ores maps) and lights under
  1% of the stone on average.
- If the pack has its own glow map for an ore (Pixlli Emissive Ores), that decides where it glows; how bright
  stays Hollowlight's balance.
- **Balanced like Complementary Reimagined:** about as bright as a dim lamp. In a dark cave the ores stand out
  from a distance and catch a little bloom; by day they look almost as the pack drew them. A touched (lit)
  redstone ore glows more. Coal and ancient debris don't glow.
- *Glow > Ore glow strength*: 0 (off) to 3; 1 is the balanced default.

**Resource packs.** See "Works with other mods and resource packs" above: soft-edged HD plant pixels are kept up
close, labPBR glow maps are read for lamps and ores, and the rain and the ore glow no longer depend on the pack.
I tested with Pixlli (128x, 3D leaves, labPBR) and its Emissive Ores add-on, and looked through Modern
Mizuno's. Mizuno's 16 Craft itself (the crops you mentioned) is only on CurseForge, which my sandbox can't reach,
so I couldn't test it directly; a screenshot of what looks wrong would let me fix it exactly.

## Water that looks like water (v0.8.3)
After your screenshot of the pit of water in the dripstone cave: the water looked like grey stone with a blue
cast and a reddish smear, not like water.
- **The cause:** the water is drawn clear, like real water: what lies under it was let through almost
  untouched, and only depth turned it blue. So a pool one or two blocks deep over stone showed the stone,
  grey and lit warm by your torch, with just a hint of blue. In vanilla the same pool is plainly blue. The
  red smear is the orange terracotta wall, seen through the water and mirrored in it; that part is right.
- **The fix:** whatever you see through water now takes on the biome's water color right from the surface
  (blue in most places, turquoise in warm oceans, murky green in swamps), and depth darkens it as before. The
  floor and the walls under the water still show through, so the water stays clear, but it reads as water.
  Shallow water at beaches and lake shores is a little bluer too; deep lakes and the sea look as before.
- **Torch in your hand, again:** the water's own glow (the color deep water has under a light) only knew
  placed lights, so a pool lit by the torch in your hand looked dark next to one lit by a placed torch. It
  counts the held light now, as the ground did since v0.8.2.
- New option *Water > Water color* (0 to 1.5): how blue shallow water is. 0 gives back the glass-clear water of
  v0.8.2. Costs nothing measurable.

## Torch in your hand (v0.8.2)
After your two rainy-night screenshots: a torch held in your hand lit the ground grey, a placed torch lit it
warm and colorful.
- **The cause:** since v0.8 the night's cold, grey grading goes pixel by pixel by what lights each spot, so that
  torch-lit rooms and caves stay warm. It read that from the game's light map, and the game's light map doesn't
  know about the light in your hand (only the shader adds it). So ground lit only by your held torch was graded
  as if moonlight lit it: drained to grey and tinted cold. The grading now counts the held light too, and the
  held torch keeps the same warm color as a placed one.
- **More accurate held light:** it now reaches as far as a placed torch (one light level per block, it faded a
  little faster before), it comes from the hand that holds it (left for the off hand, right for the main hand),
  and faces turned toward it get its full light while faces turned away get about a third, like a real lamp.
  Rain near you is lit by it as well, as it is near a placed torch.
- Lanterns, glowstone and anything else that gives light in your hand work the same way. Placed lights and
  nights without a held light look exactly as in v0.8.1. No extra cost worth measuring.

## Clouds, again (v0.8.1)
After your two badlands screenshots of v0.8 (broken lines across the clouds, cut-out shapes, not fluffy).
- **The lines are gone, for real this time.** Each row of pixels looked for the clouds on its own: it took long
  steps from where its ray entered the cloud layer, then searched back for the cloud's surface. Rays one row
  apart took different steps, so one row found a cloud and the next one missed it. That drew the broken
  horizontal lines and the ring patterns in your screenshots. v0.8 only made those steps shorter near clouds, which
  is why the lines were still there. Now every pixel samples the clouds at the same distances from your eye (on
  spheres around you), and the cloud between two samples is added up exactly, so neighbouring pixels always
  agree. There are no lines or rings at any distance, including while you jump, inside the clouds or above them.
- **No more cut-out look.** Each clump had straight upright sides (the outline of the cloud map drawn straight
  up) and a flat top. The sunlight inside was read at single points, so every side got a hard shadow edge, and
  the clouds looked like boxes lit from the side. Clumps are now domes that narrow toward the top, built from
  rounder billows, and their self-shadow is soft, so they look fluffy up close and far away.
- **More detail, more depth.** Small puffs shade each other on the sunlit side (the cauliflower look), the
  creases between them get less sky light, bellies are deeper and a little cooler by day, and the heads are
  taller (the cloud layer is 96 blocks thick, was 64). Far clouds over the horizon are sampled more finely.
  The amount of cloud is the same as in v0.8.
- **Night**: the moonlit clouds keep the look you liked (the deeper bellies are a daytime change only).
- **Cost**: the cloud pass is about 5% slower than in v0.8, which is a small share of the frame. Views over
  the horizon cost the same as before.

## Clouds, waterfalls, sunlight and night (v0.8)
After your screenshots from v0.7 (clouds, a ravine with lava and a waterfall, a bedroom at night).
- **New clouds.** Real heaped cumulus built from a 3D noise volume (Photon-style shapes, written from
  scratch): rounded billows on top, ragged wisps at the base, light that soaks through the thin parts and
  shadowed hollows between the heaps. The "blurry line" under the clouds was two things: the old flat bases, and
  far clouds that the ray march stepped over row by row, which left thin broken bands. The march now slows down
  wherever a cloud could be, and far clouds lose their fine detail smoothly instead of flickering. Moonlit
  clouds at night keep the look you liked.
- **Waterfalls.** Falling water reflected whatever stood in front of it on screen, which showed up as a smear
  of lava on a waterfall seen from afar and no reflection at all up close. Reflections on falling water ran
  back toward you, where nothing they can really hit is visible, so they are gone. Falling water is now churned
  white water instead: pale streaks that follow your resource pack's flowing water texture (so they move down
  with it), lit by the sun, the sky and nearby torches and lava, the same near and far. Still water seen
  through glass is not affected. *Water > White water on waterfalls*.
- **Sunlight and shade.** Sunlit stone came out almost white and diorite blew out. Sunlight on surfaces is now
  softer and a little warmer than the light the sky and clouds are drawn with, shade is deeper and bluer, and
  walls and overhangs catch a faint warm light thrown back by the sunlit ground. White stone keeps its texture
  in full sun (the tone curve's shoulder is a bit longer; dark and mid tones are as before). Torch light
  goes from golden near the flame to deep amber at the edge of its reach.
- **Night indoors and in caves.** The night's cold, grey grading was applied to the whole screen by how much
  sky you could see, so a torch-lit bedroom with windows (or a cave mouth at night) turned grey-pink. It now
  goes pixel by pixel by what lights each spot: moonlit things turn cold and grey as before, things lit by
  torches, lanterns, fire and lava keep their warm colors, indoors and out. Unlit darkness still drains to grey.
- **Cost**: about 2 to 3% more frame time than v0.7 on High in all, mostly the clouds.

## Clouds, rain, puddles and shadows (v0.7)
After your screenshots from v0.6.5 (savanna clouds, night rain, grass shadows).
- **Clouds without the blurry band under them.** The flat underside of each cloud was one smooth grey patch,
  and its soft edge slid about as your eyes went up and down (jumping), so it read as a blurry line under the
  cloud. Cloud bases are now lumpy like real heaps of cloud, they catch a little light bounced up from the
  ground, and they have more small detail up close. They look like things in the sky, not paint on it. Same
  cost as v0.6.5.
- **Much less fog in the rain.** In v0.6.5 rain added a grey fog that was brighter than the sky, so far trees
  turned into white ghosts, worst at dusk and at night. Rain now darkens the sky and the light instead (an
  overcast day), and the rain haze is thin: far trees stay dark shapes behind the rain.
- **Rain that looks like rain.** The drops are thin, see-through streaks, about twice as long as vanilla's,
  lit by the sky and by lamps and torches near them, instead of flat grey bars. *Weather > Rain opacity*.
- **Wet ground and puddles.** Under the open sky, rain darkens the ground and deepens its colors, and puddles
  form on the flat tops of blocks: dirt, paths, stone and wood get the most, grass and moss fewer. They mirror
  the sky, the clouds and the world around them (screen-space reflections on High and up, the sky on Low and
  Medium), and falling rain rings them with ripples. Nothing changes under a roof or in caves. When the rain stops, they dry slowly: the puddles shrink over the next few minutes
  and are gone after about ten. *Weather > Puddles*, *Puddle amount*, *Wet ground*, *Rain ripples*.
- **Mist after the rain.** When the rain stops, a low mist lies over the wet ground and lifts as it dries:
  thickest right after, half gone after about four minutes. Humid places (jungles, swamps) get more, dry ones
  less. *Weather > Mist after rain*.
- **Weather by biome.** Iris tells the pack what the biome you stand in does in a storm. Deserts, savannas and
  badlands get no rain, so no rain haze, wet ground or puddles there (the sky still clouds over, as in vanilla).
  Snowy biomes get snow: soft white flakes, no puddles. Humid biomes get heavier rain and more mist, and swamps
  always have a little mist. The change fades in over a few seconds as you cross into another biome.
  *Weather > Biome weather* (off: rain everywhere, as in v0.6.5).
- **Shadows.** Grass, flowers and leaves now cast their shadow from the full-detail texture with the game's own
  cut-out rule, so a shadow follows the shape of the plant you see much more closely. Before, the shadow used a blurry small copy of
  the texture and came out as a bigger, rounder blob. Shadow edges are sharper next to the thing that casts them
  and soften with distance, as real shadows do. Plants and leaves let light through, so they are lit from
  either side, and leaves in the shade of other leaves are no longer close to black.
- **Fixed: broken lines in water during rain.** Each rain streak wiped the "this is water" mark of the pixels
  behind it, so lakes lost their reflection along every streak. Rain keeps that mark now.
- **Cost**: the same as v0.6.5 in dry weather. In rain the puddles add one reflection, only on puddle pixels.

## Light flicker, clouds and cave air (v0.6.5)
After your screenshots from v0.6.4 (trial chamber, deep caves, clouds up close).
- **No more light flicker.** Every torch, lamp and lava lake in the world was pulsing together, in step, so it
  looked like the lighting was broken rather than like fire. Placed lights are now steady. *Horror > Torch
  flicker* is off by default, and when you turn it on it only gives the light in your hand a slow, gentle
  flicker.
- **Clouds without the grid.** Each pixel used to take its cloud samples at a slightly different spot (a fixed
  pattern), and without TAA that showed as a diagonal, blurry hatching over the clouds, worst up close and
  when you are level with them. Now each ray searches for the cloud with long steps, finds the exact edge, then
  gathers the light in short steps from that edge. Neighbouring pixels agree, so the outline is crisp and the
  hatching is gone. Up close a finer layer of small puffs is added. **Cost**: about 1% of the frame in my tests
  (the clouds are still traced at half resolution).
- **Caves: no more grey haze.** The ground mist counted every cave below sea level as "low ground" and filled
  it with grey, and the day haze tinted caves with sky color. Haze, mist and night fog are now weather: they
  fade out completely once you are underground.
- **Cave air, only where it makes sense.** Deep down (building up from y 40 to y -10: the deepslate layers, ancient
  cities, trial chambers, the lava lakes) the air is a little thick. It's thin: rock a few blocks away stays
  clear, and far tunnels fade softly into the dark instead of into grey. Near the surface there is almost
  none. **Light cuts through it**: lit spots stay clear, and the air around torches, lamps and especially lava
  glows warm with their light. Dark tunnels are the only places that sink into it. *Atmosphere > Cave air*
  sets it (0 turns it off).
- **Caves are a little brighter where there is no light.** Rock in a dark cave was close to black. It now
  stays faintly readable a few blocks away, without fog over it. *Lighting > Minimum light* still tunes it.
- **Fixed: a grey column of light in dark caves.** The light shafts could show deep underground, where the
  shadow map no longer contains the rock above you, as a grey vertical band in pitch darkness. Shafts are now
  off once there is little sky light where you stand.
- **Cost**: the cave air is a few sums per pixel; caves with little sky light skip the light shafts.

## Ocean horizon and far water (v0.6.4)
After your beach screenshots from v0.6.3.
- **No more dark or pale band where the sea meets the sky.** Minecraft draws its sky as a flat lid a little
  above your head. It never reaches the last two degrees above the horizon, or anything below it, and those
  pixels kept the game's plain fog color: pale by day, dark at night, with a hard, blurry line where the
  pack's sky began. That is the band over the sea in both screenshots. The pack now draws its own sky there,
  and the sun or moon setting through it is kept.
- **Far land melts into the sky.** The last stretch of your render distance used to fade into a flat fog
  color, so a far hill or spire stood in front of the clouds as a pale ghost. It now fades into the real sky
  behind it, clouds included, and its reflection in the water fades with it.
- **Far water is smooth and clean.** Far out, the waves are smaller than a pixel. Each pixel caught a random bit
  of a ripple and flashed the sun or a cloud, which gave the grainy, blurry sparkle on the sea. Ripples too
  small to see at that distance are now left out, and what they did is turned into a soft sheen: the sun's glint
  on far water is a wide, calm path, and clouds reflect as soft shapes. Near you the waves look as before. Lakes
  seen from far away are calmer too.
- **Cost**: almost none. A few sums per water pixel (far water is a little cheaper than before, since it skips
  the ripples it doesn't need), and the sky fill only runs on sky pixels near the horizon.

## Clouds (v0.6.2)
Real 3D clouds (*Atmosphere > Hollowlight clouds*, on in every preset except Potato) replace the vanilla block
clouds. v0.6's clouds were a flat painted sheet, which looked like smeared sheets from above.
- **Cumulus**: groups of rounded heads with flat bases, tallest in the middle of each group and low at the
  edges, puffy where the edges break up, with clear sky between groups. The layer starts at *Cloud height* (192,
  like vanilla) and is 96 blocks thick (64 up to v0.8).
- **Lit like clouds**: the side toward the sun is bright, the far side and the bellies are grey, folds between
  puffs are shaded, thin edges glow when you look toward the sun. Warm at sunrise and sunset (they keep the
  light a little after the ground loses it), moonlit and as bright as the moon is full at night, blood red under
  a blood moon, grey and closing up in rain. Thick clouds hide the sun, the moon and the stars.
- **Right from every side**: from below; from inside (you fly into white fog); from above, with the land showing
  through the gaps where it is in render distance; from under water through the surface; and in water
  reflections (a simpler flat version there).
- **Cloud shadows** move across the land with the clouds (*Cloud shadows*, one texture read per pixel).
- They drift east at about vanilla's speed and slowly change across the map, with no jump when the game's hourly
  timer restarts and no visible repeats.
- *Cloud quality* (Low on the Low preset, Medium, High, Max) sets how finely they're traced, *Cloud amount* how
  much sky they cover, *Cloud opacity* how solid they are. Off brings the vanilla clouds back.
- **Cost**: they are traced at half resolution (a quarter of the pixels) from a small noise picture that ships
  with the pack (`shaders/textures/noise.png`, made by `tools/make_cloud_noise.py`), then smoothed back up
  without spilling over the edges of hills and trees.

## Shadows (v0.6.1)
- **Your own shadow** shows under you, as in Complementary and most shader packs. In v0.6 it looked like a
  see-through grey ghost: the blur on shadow edges was about four times wider than it should be, wider than a
  player is thick. The blur now grows with the distance between the thing casting the shadow and the ground,
  like under a real sun (a little softer): sharp at your feet, soft under tall trees.
- The shadow map is sharpest right around you, which is why your shadow shows detail like 3D skin layers.
  That costs nothing extra: the cost is the number of things drawn into it. Your player is one model, a tiny part of
  a frame. All mobs, chests and item frames together cost more where there are many; *Shadows > Mob and
  chest shadows* turns them off (your own shadow with them), and *Mob shadow distance* shortens how far they reach.

## Fog, mist and sky
- **Days are clear.** A thin haze gives distance, and only the last fifth of your render distance fades into the horizon to hide the edge of the world.
- **Ground mist** comes at dawn and dusk, at night, lightly in rain, and after rain (v0.7, see above). It is thickest at sea level and thins out with height, so valleys and lakes sit in it and hills rise out of it.
- **Night fog** is the cold horror fog. It arrives after sunset, not during the golden hour, and is about half as thick as before v0.4.
- **Rain** (v0.7) mostly darkens the sky and light instead of adding fog; only a thin haze, more in humid biomes.
- Sliders: *Atmosphere > Haze and mist* (day haze, dawn and dusk mist, rain haze), *Weather > Mist after rain* and *Horror > Horror fog* (night). Either one at 0 turns its part off.
- **Underground** (v0.6.5) none of that applies. Deep caves get their own thin *Cave air*, lit by the torches, lamps and lava in it (see v0.6.5 above).
- The glow around the sun is tight, so the sky stays blue right up to it. Since v0.6 the fog never carries the sun's glow onto hills.

## Water
The lake you look at and the lake you dive into use the same numbers: red light is absorbed first, then green, and deep water ends in the same blue you see underwater (teal before v0.6.3), leaning toward the biome's own water color (swamps stay murky). Sunlight that reaches the bottom is dimmed and tinted by the water above it when you are under water.

## Debug view (for bug reports)
*Camera and post > Debug view* shows one stage of the shader instead of the picture. If something looks wrong, a screenshot of the matching view tells which stage is wrong:
- **Sunlight**: white where the sun or moon reaches, black in shadow, blue sky. All black outdoors at noon means the shadow pass isn't running; purple means shadows are switched off.
- **Surface directions**: each side of a block gets its own color.
- **Light levels**: red is torch light, blue is sky light.
- **What was drawn**: green solid blocks, yellow plants and leaves, blue water, pink hand, grey everything else.

## Presets
| | Potato | Low | Medium | Iris Xe (v0.14) | Gaming laptop (v0.21, default) | High | Ultra | Max |
|---|---|---|---|---|---|---|---|---|
| Shadows | off (faked from sky light) | 1024 px, 80 blocks, soft | 1536, 96, soft | 1536, 96, contact-hardening | 2048, 96, contact-hardening | 2560, 128, contact-hardening | 4096, 192 | 4096, 256 |
| Shadow filter taps | - | 4 | 8 | 8 | 8 | 12 | 16 | 24 |
| Mob and chest shadows | off | off | on, half distance | on, half distance | on, half distance | on, half distance | on, 3/4 | on, full |
| Colored shadows (stained glass) | off | off | on | on | on | on | on | on |
| Ambient occlusion (SSAO) | off | off | off | 6 samples | 6 samples | 8 samples | 12 | 16 |
| Light shafts | off | off | 6 steps | 8 | 8 | 10 | 16 | 24 |
| Bloom | off | small | medium | medium | medium | medium | large | large |
| Water | clear, flat, no reflections | clear, sky reflections | waves + refraction + sky | waves + refraction + screen-space reflections (12 steps) | same, 20 steps | same, 20 steps | 28 | 40 |
| Block materials (PBR, v0.20) | off | normals and shine | same | same | same, mirrors surroundings | same, mirrors surroundings | same | same |
| Wind | off | plants | plants + leaves | plants + leaves | plants + leaves | plants + leaves | plants + leaves | plants + leaves |
| FXAA, held-item light | off | on | on | on | on | on | on | on |
| Clouds | off (vanilla clouds) | Low | Medium | Medium | Max | High | High | Max |
| Rain drawn out to | 5 blocks | 5 | 7 | 7 | 7 | 7 | 7 | 10 (all) |

Colored light (v0.15) is not part of any preset: it stays as you set it in *Lighting > Colored light*.

## Menus
Horror (master *Horror mode* switch, night darkness, horror fog, night color loss, cave darkness, vignette, film grain,
chromatic aberration, torch flicker (held light only), blood moon) · Effects (hurt, low health, on fire, drowning, night vision look, water drops, sprint blur, lightning flash) · Materials (PBR: mode, own materials, depth, shape, mirroring, shine, glints, depth quality) · Glow (emissive ores and their strength, a switch for each ore, held items, light blocks, resource pack glow maps) · Lighting (sun, moon, moon phases, torches, colored light) · Shadows · Atmosphere (light shafts, sunbeams between clouds, haze, cave air, Hollowlight clouds, style, quality, amount, opacity, height, high clouds, cloud shadows, sun and moon and their size, stars) · Weather (biome weather, rain opacity, rain density, slant, gap around you and distance, puddles, puddle amount, wet ground, rain ripples, mist after rain) · Water (waves, wave speed, reflections, reflection quality, clarity, refraction, water texture) · Wind · Camera and post.

## How it renders (and why it's fast)
- **Terrain is lit once per pixel** in a deferred pass. v0.1 lit every surface as it was drawn, so overlapping leaves, grass and crops paid for shadows several times.
- **The solid terrain pass has no alpha test**, so the GPU can reject hidden pixels before shading. Plants, leaves and other blocks with holes use their own program (`gbuffers_terrain_cutout`), which cuts the holes itself. (Iris only adds an alpha test to packs written in the old style; before v0.4 this pack wrongly relied on it.)
- **Hardware-filtered shadows.** Each tap compares and blends 4 shadow texels for free, so fewer taps give smooth edges. The penumbra search only runs where something actually blocks the sun.
- **Clear water costs one copy.** The deferred pass also writes the lit scene to one extra buffer. Water reads it to filter what's under it (red fades first, then green, so a dirt bottom turns deep teal instead of purple) and to bend it with the waves. No extra pass.
- Entities, the hand, particles, water and glass are lit as they're drawn. They cover few pixels, and they work no matter which order Iris draws them in.
- Bloom reads from mipmaps (one pass, no big blurs). Light shafts are a short march with a fixed 4x4 pattern, written to their own buffer and averaged over each 4x4 block (skipped underground). Since v0.14 both run at half resolution, in one pass.
- **Ambient occlusion at half resolution (v0.15.1)**, in the pass that already draws the clouds, with a 4x4 ordered
  pattern that each pixel averages away over its own surface: smooth, no dots, never across an edge.
- **Colored light (v0.15) is found once per frame for the whole area**, not per pixel: the shadow pass marks the light sources in a 3D grid around you, one small compute pass spreads the light one step, and each lit pixel reads the grid (8 reads) only where the game's block light reaches it.
- **Clouds are traced at half resolution** (a pass of their own before the lighting, a quarter of the pixels), stopping at the first solid thing, from baked noise (a 2D cloud map and, since v0.8, a small 3D noise volume): a few texture reads per step, and only the cloud map where the sky is clear. Since v0.8.1 every pixel samples at the same distances from the eye, so there's nothing to blur or dither away. They go over the sky in the lighting pass and over land after the fog, so a far hill's fog never swallows a cloud in front of it.
- **Block materials (v0.20)** cost most where a joint is on screen: a pixel on the face of a stone reads 5 numbers, one in a
  joint about 20. Beyond 48 blocks nothing is looked up. The vertex shader recognizes a texture from 8 of its pixels. The
  mirror image of the surroundings is searched only for smooth blocks, in at most as many steps as for water.
- **The 2D sky (v0.19)** is two pictures of 2560x2560 (two skies in each) and one for the storm, drawn for every pixel of sky: one
  read per pixel, two in rain or with *Cloud amount* above the middle. They take about 70 MB of video memory, and are only
  loaded with this style.
- **The cirrus above the 3D clouds** is one or two reads per pixel. Its picture carries its own smaller sizes, because Iris
  makes none for a pack's pictures.
- The sunbeams are 28 reads of the clouds around and toward the sun, in the half-resolution bloom pass. Since v0.19.1 they
  read small, soft copies: with the 2D sky a picture of 256x256, with 3D clouds the smaller sizes of the cloud layer.
- **Soft shadows and corner shading share one smoothing step (v0.17).** Both are worked out with a 4x4 ordered pattern in
  the pass before the lighting, and the 16 reads that average the corner shading now average the shadow too.
- **The sun and moon (v0.17)** are drawn only on the few pixels the game draws its own on: one small picture of the moon,
  no extra pass.

## Testing done (v0.6 to v0.23)
**v0.23** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at 1280x720 with the block pack: a sparse jungle, a forest, a cave mouth
and windswept hills, by day and with a low sun. Every view was taken with the dark caves in the shadow map and without them: the
two pictures differ no more than two pictures with the same setting. In the test renderer, standing still, at most 0.54% of the pixels
change from frame to frame, as before, and 90 frames over the day, weather and places have no broken number. All 145 settings
combinations compile (12180 programs).

**v0.22** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at render distance 10 in a normal world, each place next to v0.21:
desert, badlands, swamp, cherry grove, pale garden, dark forest, plains, lush caves, dripstone caves, the deep dark, the warped
and the crimson forest; some also at sunset, at night, in rain and with the 2D sky, and with two biomes of a made-up mod that
have their own fog colors. The other biomes were seen only in the test renderer. There, standing still, at most 0.53% of the pixels
change from frame to frame, as with v0.21, and 90 frames over the day, weather and places have no broken number. All 136
settings combinations compile (11288 programs).

**v0.21** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at 1920x1080 next to v0.20 with the Left Behind block pack: a forest
in the morning, a wide view, a house, floors, a room by torchlight and a dark room of sculk. In the test renderer: standing still
with the laptop preset, at most 0.53% of the pixels change from frame to frame (under water; 0.51% with v0.20, and 0.25% or less
on land with 3D clouds), and 90 frames over the day, weather and places have no broken number. All 133 settings combinations
compile (11039 programs).

**v0.20** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at 1920x1080 next to v0.19: a house, a wall of 48 blocks, polished
floors and ice at noon, in the afternoon, at dusk, at night, by torchlight and in rain with plain Minecraft textures, and the
same places with the new Left Behind Vintage sample, which has PBR maps for some blocks and none for the others. In the test
renderer: standing still (at most 0.51% of the pixels change from frame to frame, measured again for v0.21), jumping, 90 frames over the day, weather and
places without one broken number, and the hourly restart of Iris' clock. All 126 settings combinations compile (10458
programs).

**v0.19.1** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 next to v0.19, with the 2D sky and the sun passing behind a cloud, a
picture every half second of the sun's way. In two stretches of about 15 seconds, v0.19's sky jumped by up to 2.0 (of 255) from one picture to
the next and back again, 13 times in all; v0.19.1's changed by at most 0.2 and never jumped back. In the test renderer: moments spread over four days and nights, walking,
turning and with 3D clouds; nothing jumps any more, what is left is the sun and moon moving on and the smooth change of dusk
and dawn. 90 frames over the day, weather and places without one broken number. All 111 settings combinations compile (9213
programs).

**v0.19** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at 1920x1080 with the 2D sky: noon, afternoon, sunset toward
the sun and away from it, dusk, moonlight, over water and in rain. In the test renderer: 90 frames over the day, weather and
places without one broken number, no jump at midnight, from one day to the next or when Iris restarts its clock, and the land
getting darker when a cloud passes the sun. All 111 settings combinations compile (9213 programs).
The finished zip was loaded in the game with both cloud styles and measured with `/hollowlight bench quick` at 1920x1080 on High: a
middle frame took 509 ms with 3D and 411 ms with 2D. The test computer has no graphics card, so only the difference between the two
means something, and on a real one it will not be the same.

**v0.18** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at 1920x1080 with both cloud styles: the sky at noon, in
the afternoon, at sunset and by moonlight, toward the low sun, from under water, shades in the pit and under trees, the
hand and a tool, twilight, a cave pool, and low sun on open ground next to v0.17. In the test renderer: 90 frames
over the day, weather and places without one broken number, standing still (under 0.1% of the pixels change from frame to
frame), jumping, the change from one day to the next and the hourly restart of Iris' clock. All 111 settings
combinations compile (9213 programs).
Speed, measured in the game with `/hollowlight bench quick` at 1920x1080 on High: a middle frame took 612 ms with v0.17, 651 ms
with v0.18 and 3D clouds (the painted cirrus; the ground fix cost nothing). In a second run on the finished version: 575 ms with 3D
clouds, 631 ms with Painted. The test computer has no graphics card, so only differences within one run mean something,
and on a real one they will not be the same.

**v0.17** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at 1920x1080, side by side with v0.16: shadow edges
in the clay pit in the morning and in the forest in the afternoon, the row of light sources, the full moon, the
crescent and the low sun; also a half moon, the moon coming up, the sun high in the sky, colored light on Fast, a
held soul torch, and lamps the pack does not know (its own list taken out, so every lamp's color had to come from
its texture). Companion 0.4.0: the whole of `/hollowlight capture` (20 pictures, the zip and the report; options,
camera, screen and time of day as before afterwards), and the game with the Breathe mod next to it. All 100
settings combinations compile (8300 programs).
Speed, measured in the game with `/hollowlight bench quick` at 1920x1080 on High: a middle frame took 471 ms with
v0.17 and 467 ms with v0.16 (over the six views on average 5% longer, most of it looking down at the ground). The test
computer has no graphics card, so only the difference means something, and on a real one it will not be the same number.
All of it comes from the finer shadow map.
**v0.16** was run in the real game on Iris 1.12.3 + Sodium 0.9.4: v0.15.2, v0.16 with 3D clouds and v0.16 with Fast
clouds side by side, looking at the horizon at noon, in the afternoon and at dusk, up at the moonlit clouds at
night, toward the sun high, in the afternoon and low (the sunbeams), and from above the cloud layer, plus cloud
shadows on the plain. 3D looks as in v0.15.2 apart from the new high clouds. In the test renderer: 3D and Fast in
six views (from the ground, level with the clouds, inside, above, far above, moonlit night), the cost of each
(cloud pass: Fast 43, 3D Low 52, 3D High 89 in the test renderer's units; sunbeams about 3% of a frame, high
clouds about free). All settings combinations compile.
**v0.15.2** was run in the real game on Iris 1.12.3 + Sodium 0.9.4: v0.15.1 and v0.15.2 (Effects resolution Full
and Half) side by side at dusk and dawn in the forest with a villager, under water in the test cave holding an
apple and a torch at the angle of Temur's screenshot (the mirrored apple shows in v0.15.1 and is gone in v0.15.2),
the clay pit, the forest at noon and the torch-lit cave. Companion 0.3.2: the player walked, sprinted,
sprint-jumped, sprinted with Speed II and fell 30 blocks in the game, with the wind loudness and the stride swell
read every tick (walk 0.05, sprint 0.18, sprint-jump 0.43, Speed II 0.54, a fall up to 1.0; the swell lands
between footsteps; silent 0.2 s after stopping). The sandbox has no sound card, so the sounds themselves were
checked by their spectrum, not by ear. All settings combinations compile.
**v0.15.1** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 at 1920x1080 in a clay pit built like Temur's
screenshot (dirt walls, a raised block, steps, sword in hand) at noon, in the morning and in rain: v0.15, v0.15
with ambient occlusion off, v0.15 with shadows off, the game without shaders, and v0.15.1 side by side, plus the
forest, a sunset, the torch-lit cave and an axe under leaves. All settings combinations compile.
**v0.15** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 in a sealed test hall with every kind of light
source, a torch-lit room with a soul-lantern room behind its wall, and the torch-lit test cave: Off, Fast and
Accurate side by side; the held soul torch; the benchmark with Colored light Fast and Accurate. All settings
combinations compile, the compute pass included.
**v0.14** was run in the real game on Iris 1.12.3 + Sodium 0.9.4: v0.13 and v0.14 side by side at sunset,
in the morning forest, in a torch-lit cave and with an enchanted sword and armor in first and third person; the
full benchmark (all eight runs, options put back exactly). In the test renderer: per-pass timings and image
differences before and after, cloud quality 2 against 3. All 73 settings combinations compile.
**v0.13** was run in the real game on Iris 1.12.3 + Sodium 0.9.4 (your versions): a cave pool with a
one-block-deep shelf, eyes just under the surface looking across the pool, at the side wall and up at the
surface, and from the deep part looking at the shelf; an open lake from below at noon and at night; v0.12 and
v0.13 side by side. All 72 settings combinations compile.
**v0.12** was run in the real game on Iris 1.11.7 + Sodium 0.9.2: clouds toward the horizon from a hilltop at
noon, afternoon and dusk, v0.11.1 and v0.12 side by side; in the test renderer, the whole cloud sheet (overhead,
low sun, inside and above the layer, night, rain) and the cost of the cloud pass. All 72 settings combinations
compile.
**v0.11.1** was run in the real game on Iris 1.11.7 + Sodium 0.9.2: an iron axe in your hand in full sun, under a
small leaf roof and with the sun behind you, before and after; a villager's face at dusk from 3 and 6 blocks; the
forest at dusk. All 72 settings combinations compile.
**v0.11** was run in the real game with the companion mod, on Iris 1.12.3 + Sodium 0.9.4 and on Iris 1.11.7 +
Sodium 0.9.2 (your versions): poison, wither, nausea, strength, regeneration, slowness, levitation, bad omen and
invisibility in first person, at noon and at night; strength with regeneration, wither and speed in third person;
an enchanted sword in hand (day and night) and enchanted armor in third person; drowning at a quarter of the air
and out of air, in a four-block-deep lake; coming out of the water after 0.3, 0.9 and 1.5 seconds. The mod's
values were read back from the screen with *Debug view > Companion mod*, and its sounds were logged as they
fired (the sandbox has no sound card, so I could check when each sound plays, not hear it). The in-game run
caught two things the offline renderer didn't: the missing glint (Minecraft 26.3 changed how it is drawn) and a
variable name that Iris's GLSL parser rejects.

**v0.10** was run in the real game for the first time: Minecraft 26.3, Fabric, Iris 1.12.3 and Sodium 0.9.4 on
Mesa, in a test world built for it (a forest with a villager, a closed cave with torches, a lantern, ores, lava,
a roof shaft and a pool, a sealed dark room, an open plain) at noon, morning, sunset, dusk, dawn, a full-moon and a
new-moon night and in a thunderstorm with a bolt summoned, each shot also taken with v0.9.1. All 69 option sets
compile on Mesa (5658 programs). The eye values were read back from the game with *Debug view > Eyes*.

I can't run Minecraft with Iris in my sandbox (the mod download sites are blocked there). So I built a test
renderer that runs this pack's pipeline on a real OpenGL driver (Mesa), over test worlds built from the Left
Behind Vintage models and textures: a small one with ores, crops, trees, a pond, a farm, a cave, a hut with
glass and 3D doors, rails and ladders; a wide landscape (a lake in a valley, hills, forest) since v0.4; and
since v0.6 a cave room inside a hill, which sky light reaches through a tunnel and a narrow shaft, with a pool, a
waterfall, a torch and glowstone.

**The test renderer was kinder than the game again, and is fixed.** Up to v0.5 it left out the back faces of
blocks in the shadow pass and drew every chunk into the shadow map. Iris does neither (I read this in the Iris
source): it draws both sides of every block, and only the chunks within the shadow distance. With that
fixed, and with a cave scene, the bright caves and the glow over far hills could be seen and checked. It also
now turns off the vanilla clouds when the pack asks Iris to.

- **Sunset and sunrise**: frame to frame, looking into a low sun over and under the trees, nothing changes
  any more (v0.5: a crawling grain, with up to 0.4% of pixels jumping by more than 8 levels every frame).
- **Caves**: rock lit only by sky light that came round corners is several times darker than in v0.5; the floor
  under an open shaft and the mouth of a tunnel are still lit. Torches, glowstone and ores look as before.
- **Daytime and night in the open look as in v0.5**, apart from the clouds and slightly darker spots under
  roofs and overhangs (sky light 12 to 13).
- **The underwater view changed only when you look up at the surface**; the water itself, the fog and the
  floor are as before.
- All **3,420 shader programs compile and link** on the real driver: every program x every preset x
  Overworld/Nether/End, plus 39 option combinations (soft clouds off, cloud amount, water texture at 0 and 2,
  no light shafts, the new underwater and shadow options). glslang passes. The pack rules check (Iris options, shadow pass on every
  preset but Potato, cutout terrain cuts its own holes) passes.
- **No NaN, infinity or black-frame bugs** in 324 frames (6 presets x 9 views x 6 times and rain, all 8 moon
  phases). The stress tests (a held item with broken normals and a water texture with holes, 144 frames) give
  the same result as v0.5.
- **v0.6.1**: thin things casting shadows on sand (a door like a standing player, a torch, a log) at noon,
  afternoon and low sun: the door's shadow went from a pale blur to a solid shadow with the door's window holes
  in it, with no shadow acne. Inside a one-block water column (v0.6 showed the bug from your screenshot, v0.6.1
  doesn't) and looking up from a lake at several depths and angles, with a held sword in view.
- **Speed**: in the test renderer High costs about 1% more than v0.5 and Max about 3% (the clouds and the
  smoothing of the light shafts). It runs on the CPU, so only relative numbers mean anything.
- **v0.6.2 clouds**: from the ground at noon, afternoon, sunset, sunrise toward the sun, night with a full moon
  and in rain; from inside the layer, inside a cloud, just above the tops and high above at noon and at sunset;
  from under water; low clouds over land in render distance; cloud shadows on and off. All **3,950 programs
  compile and link** (50 option combinations, new: every cloud quality, cloud height 128 and 320, cloud shadows
  off). No NaN or black frames in 140 more frames (4 presets x 7 times x 5 cloud views, rain, moon phases, the
  timer at 0 and 3600 seconds). The hourly timer restart and moving the camera far away leave the clouds exactly
  where they were. Caves and the underwater view are unchanged from v0.6.1; open-air views differ only in the
  sky and cloud shadows.
- **Speed v0.6.2**: the cloud pass is about 2% of a frame on High in the test renderer, and the whole frame
  costs about the same as v0.6.1 on Low and High (the old flat clouds also cost something).
- **v0.6.3 under water**: a lake at depths of 2, 3 and 7 blocks, looking up, up at an angle, level and down, at
  noon, in the afternoon and at night with a full moon, with a torch in hand; the small test world's pond at
  day, full moon and new moon; inside a waterfall column in a cave. Measured on screen, the water at night is
  now about as bright as the land at night (v0.6.2: half as bright), and by day about a quarter brighter and
  bluer. All **3,950 programs compile and link**, the pack rules check and glslang pass, no NaN or black frames
  in 324 frames, and the stress test gives the same result as v0.6.2. Every view without your head in water is
  unchanged, apart from lakes seen from above being a little clearer and bluer; caves look the same, also from
  a pool inside one. Speed is the same as v0.6.2 (within the test renderer's noise).

- **v0.6.4 ocean horizon and far water**: a new test world, a beach by a sea that runs past the render
  distance with a rock spire out at sea near the edge, like your screenshots. The test renderer now draws
  Minecraft's own sky lid and clears the picture to the game's fog color first, as Iris does, so it shows the
  same band over the sea as the game (it hid it before). Checked at noon, in the afternoon, at sunset and
  sunrise looking into the sun, at dusk and at night with a full moon, toward and away from the moon: the sea
  meets the sky with no band or line, the sun and moon stay where they set, and the far water has no grain.
  All **3,950 programs compile and link**, the pack rules check and glslang pass, no NaN or black frames in
  324 frames plus 150 on the new beach (5 presets x 6 times x 5 views, under the sea too), and the stress test
  gives the same result as v0.6.3. Caves, the underwater view and land away from the edge are unchanged.
  Speed: the same as v0.6.3 within the test renderer's noise (the passes that changed cost about 1% more of a
  frame at most).

- **v0.8 clouds, waterfalls, light and night**: clouds from a hilltop, looking up, toward and away from the sun,
  at sunset, under a full moon and in rain, on Low, Medium, High and Max, and while jumping (the change between
  frames stays on the cloud edges, with no band sliding under them). A new test world with a cliff, a waterfall,
  a lava fall and a lava channel in front of the water, seen up close, from afar, from above, from the side
  and at night: the lava smear of v0.7 is reproduced there and gone in v0.8. A diorite, granite and andesite
  cliff at noon and at 9:00; a lantern-lit hut at night with the sky in view (v0.7 turned it grey, as in your
  screenshot); a torch-lit cave by day and night (the same as v0.7 apart from warmer torch light). All
  **4,819 programs in 61 option combinations compile and link**, the pack rules check passes, and there are no
  NaN or black frames in 324 frames (6 presets x 6 times of day x 3 views, also just after rain). Speed on High:
  the cloud pass costs a bit more and the final grading reads two more buffers, about 2 to 3% of a frame in
  total in the test renderer.

- v0.9: rain looking ahead and up by day, toward the afternoon sun, at dusk, at night with a torch in hand and
  light rain on a hilltop, against v0.8.3. The rain pass timed over 7 rounds, two interleaved runs, looking
  ahead and up: 30 to 40% less time and a third to a half fewer blended pixels. Cloud shadows: worked out from
  the sun's speed (a cloud shadow now moves at most 0.2 blocks a second with the sun; before, up to 25). Ores:
  every ore texture of vanilla, Left Behind Vintage and Pixlli run through the ore test, checked against the
  Pixlli Emissive Ores maps (97 to 100% of the glowing bits caught, under 1% of the stone lit on average), and
  a cave at night and the ore cliff by day in vanilla, Left Behind Vintage, Pixlli and Pixlli + Emissive Ores.
  The test renderer now reads labPBR maps and stacks several packs. The default world (farm, hut, pond,
  overview, dusk, night) with Pixlli against v0.8.3. All **5,135 programs in 65 option combinations compile and
  link** (new: ore glow modes, pack glow maps off, rain distance and gap at both ends), the Iris rules check
  passes, and no NaN or black frames in 324 frames. The check found one stray dark line (a grass blade seen
  exactly edge-on, which a first version of the plant cut-out change drew); fixed before release.
- v0.9.1: every effect on its own and all at once, in a house-and-forest scene by day, at night and in a night
  thunderstorm (lit from a bolt 30 blocks away), in first and third person (third person shows none); water drops
  at 1 s and 4 s after coming out; ore switches on and off in the cave (all on is pixel for pixel v0.9). The
  forest from your screenshots, looking up through an oak at clouds with clouds traced at half and at full
  resolution (the half-resolution clouds in the leaf gaps match), and v0.9 against v0.8.3 at noon (identical).
  Every preset and dimension compiles and links (5135 programs), Iris rule checks pass, no NaNs in 324 frames
  with the effects switched on in turn, and frame times with no effect active match v0.9.

**Never run in the real game yet, so please look at these first:**
- A sunset in a forest, standing still and walking: the grain and flicker should be gone. Without temporal
  anti-aliasing the noise now stands still on the screen; if you see a faint fixed pattern in soft shadow
  edges, a screenshot helps.
- A low sun behind a far mountain: no glow on the mountain itself.
- A cave you open up from above: the rock should stay dark, apart from the light that falls straight in.
- A pool in a cave next to a torch, and diving into a lake and looking up.
- The clouds (v0.6.2): from the ground, flying up into them and above them, at sunset and at night, and your FPS
  on High. If they cost too much, *Cloud quality* Low or Medium.
- Diving into a lake or the sea (v0.6.3), by day and at night: looking up at the surface, at the shore from
  below, and down into deep water.
- The sea to the horizon (v0.6.4) by day, at sunset and at night: no band or line where it meets the sky, no
  grain on far water, and far hills fading into the sky at the edge of your render distance.
- v0.6.5: torches and lamps steady; the clouds up close, level with them and from inside, with no grid; a deep
  cave or trial chamber: no grey haze, dark rock readable, warm glow in the air around lava and lamps, far dark
  tunnels fading into darkness; and whether the cave air is too much or too little (*Cave air* slider).
- v0.7: jumping and walking under clouds (no blurry band under them); rain at noon, at dusk and at night (far
  trees should stay dark, not white); puddles in a plains or forest biome during and after rain, and the mist
  after it; a desert in a storm (no rain look) and a snowy biome; grass and flower shadows at noon and with a low
  sun; leaves in shade.
- v0.8: clouds from the ground at noon, sunset and night, and while jumping (no broken lines, no band under
  them); a waterfall next to lava from up close and from far away (no lava smear); sunlit stone and diorite in
  a ravine; a room lit by a torch or lantern at night with windows, and a torch-lit cave (warm, not grey).
- v0.8.1: the clouds at 1920x1080, looking 4 to 14 degrees over the horizon in the morning, at noon and in the
  afternoon from 45 blocks above the land, as in your badlands screenshots (no lines, no rings, no boxy slabs);
  a reference render with 1,500 samples per ray, to tell sampling errors from shape and lighting errors; the
  amount of cloud measured against v0.8 over four views (the same); noon, sunset, night, rain, from inside and
  above the layer, right under its base, while jumping, and on Low, Medium, High and Max cloud quality. All 61
  option combinations compile and link, no NaNs, and the wind still wraps without a seam.
- v0.8.2: the same patch of grass on a rainy and a dry night with no light, a torch in the off hand, a torch in
  the main hand, and a torch placed on it (the held torch now gives the same warm color as the placed one,
  and lights the rain near you); placed lights unchanged. All 61 option combinations compile, no NaNs.
- v0.8.3: a pit of water in dripstone with an orange terracotta wall behind it, as in your screenshot, seen from
  its edge with a torch in hand: open to the sky, half under an overhang, and in a closed cave. v0.8, v0.8.1 and
  v0.8.2 all look the same there (the grey look was not new). Checked against v0.8.2 that deep lakes, the lake
  shore at five times of day, the sea and the cave pool are unchanged apart from bluer shallows. Every preset
  and dimension compiles and links (4819 programs), Iris rule checks pass, no NaNs in 324 frames.
- v0.9: rain by day, at dusk and at night with a torch (thin clear streaks, no blue, a grey sky), and your FPS
  in a storm; cloud shadows at sunrise and sunset (they should drift slowly with the clouds); a cave with ores
  in the dark (glowing bits, dark stone) with Left Behind Vintage and with Pixlli; Mizuno's crops.
- v0.9.1: get hit, burn, swim until your air runs low, come up out of water, sprint, drink night vision and stand
  in a thunderstorm at night; switch a few ores off in *Glow > Ores* in a cave.

## Changelog
**v0.23 and Hollowlight Companion 0.5.1** (cheaper shadows)
- Faster: caves without daylight are left out of the shadow map (companion), and solid blocks take a shorter way into it (pack).
- Fixed: a big white spot of sun on the water in the rain.
- Fixed: a thin dark line in the soft edge of shadows.
- Changed: the 2D sky is the default cloud style, and biome fog is 0.75 by default.
- `/hollowlight bench`: a clock on every step of a frame, a run without biome fog, a run with the caves in the shadow map, your
  settings measured twice, and the place, weather and resource packs in the report.

**Hollowlight Companion 0.5.0** (for v0.22 and every older version)
- The companion is only the shader's helper now: all its sounds are gone. Sounds are the Breathe mod's.
- What stays: your potion effects, heartbeat, air and speed for the shader, `/hollowlight bench`, `/hollowlight capture`.
- It shares its heartbeat, so a mod that plays the sound of one can keep to the beat you see on the screen.
- The file is 20 times smaller (55 KB).

**v0.22** (fog by biome)
- New: every biome colors its far land and its low sky; cave biomes color their air, and so does each part of the Nether.
  *Atmosphere > Biome fog*.
- Fixed: a fine grid of dots along the edges of what the water mirrors (boats, posts, the shore).
- Fixed: purple holes in the far distance of the Nether, most of all in the warped forest.
- Everything else is as in v0.21. The companion mod stays at 0.4.0.

**v0.21** (normals and shine, a laptop preset)
- Changed: blocks have normals and shine but no parallax, in every preset. *Materials > Block materials > With depth* brings it back.
- New preset, and the default: *Gaming laptop (RTX 3050 Ti)*, the look of High with cheaper shadows and the best clouds.
- New: sculk glows where the resource pack's glow map says so.
- *Iris Xe (laptop)* is now called *Iris Xe*.
- Everything else is as in v0.20. The companion mod stays at 0.4.0.

**v0.20** (its own PBR)
- New: *Materials (PBR)*: joints with real depth for 148 of the game's textures, 17 materials for about 700 blocks, soft
  mirroring on smooth blocks, and support for the PBR maps (labPBR) of any resource pack.
- The cracks while you mine a block are as strong as in plain Minecraft.
- Better edge smoothing: slanted edges have finer stairs, and thin bright lines no longer break up into dots.
- All presets set it: Potato off, Low shape and shine, Medium and Iris Xe with depth, High and up also mirror what stands
  around a block.
- Everything else is as in v0.19.1. The companion mod stays at 0.4.0.

**v0.19.1** (the sky no longer flashes)
- Fixed: the sky flashed and flickered while the sun moved or you did, with *Sunbeams between clouds* on, in both cloud styles.
- Fixed: with the 2D sky, the shade a cloud throws on the land when it passes the sun now comes and goes softly.
- Everything else is as in v0.19. The companion mod stays at 0.4.0.

**v0.19** (a whole new 2D sky)
- New: *Atmosphere > Cloud style > 2D*: four real skies that take turns by day, a storm sky for rain, and sky colors of its
  own, lit live by the sun and moon, with matching sunbeams, cloud shade and water reflections.
- Removed: v0.18's Painted cloud style, which this replaces.
- Everything else is as in v0.18. The companion mod stays at 0.4.0.

**v0.18** (painted 2D clouds, clean open ground)
- New: *Atmosphere > Cloud style* 3D / Painted. Painted is a high sheet of sheep clouds under combed cirrus, made from
  traced sunlight and lit live, with matching shadows, sunbeams and water reflections, and a different sky every day.
- Changed: *High clouds* are painted cirrus now, and on by default above the 3D clouds.
- Fixed: faint rings, grids and lines on all open sunlit ground (from the shadow map), and a faint line in the sky at
  the horizon.
- Everything else is as in v0.17. The companion mod stays at 0.4.0.
**v0.17** (sharper shadows, sun and moon, colored light) + Hollowlight Companion 0.4.0
- Fixed: soft lines in the shades (a comb along shadow edges, hatching over soft shadows, a smudge at the foot of blocks).
- Changed: sharper shadows. High uses a 2560 shadow map, Ultra 4096.
- New: *Atmosphere > Sun and moon*, with sizes: a round sun that reddens as it sets, a moon with seas, craters, all eight
  phases and earthshine, and a glow of thin cloud around a bright moon.
- Colored light: brighter pools around weak lamps, colors kept in the dark, cleaner blends, water in the lamp's color,
  lamps from other mods in the color of their texture.
- Removed: the Fast (2D) cloud style. High clouds are off by default.
- Companion: `/hollowlight capture` takes the pictures I need from your game and zips them. With the Breathe mod
  installed, the companion leaves all sounds to it.
**v0.16** (clouds, part 5 of the second round)
- New: *Atmosphere > Cloud style* 3D / Fast. Fast draws the same clouds and shadows for about half the cost.
- New: *Atmosphere > Sunbeams between clouds*: beams through the gaps toward the sun, darker air behind clouds.
- New: *Atmosphere > High clouds*: thin cirrus streaks far above, pink after sunset.
- Changed: light shafts go dark in a cloud's shadow; bloom and shafts always at half resolution (*Effects
  resolution* is now only for the ambient occlusion); the Low, Medium and Iris Xe presets use Fast clouds.
**v0.15.2** (fixes) + Hollowlight Companion 0.3.2
- Changed: *G'ira-shira* is now *Twilight vision*: much less blur (1 to 3 pixels), and colours fade at dusk and
  dawn (reds darker, blues and greens lighter) so things separate by brightness.
- Fixed: under water, a held torch or apple showed mirrored in the surface above. Reflections from above skip
  your hand too.
- New: *Post > Effects resolution* Full / Half for ambient occlusion, bloom and light shafts (Full by default).
- Companion: the running wind follows your speed and keeps time with your steps; a new, real-water sound for
  coming up out of the water; the benchmark isn't capped by the game's AFK frame limit any more.
**v0.15.1** (fix)
- Fixed: a fine grid of dark dots on blocks near walls, corners and step edges (the ambient occlusion was never
  smoothed). It is now worked out at half resolution and averaged over each surface: smooth, same cost.
**v0.15** (colored light, part 2 of the second round)
- New: *Lighting > Colored light* Off / Fast / Accurate, with range (Low 64 / High 96 blocks) and saturation.
  Each light source lights in its own color, colors mix like real light, Accurate stops them at walls; brightness
  stays the game's own, so nothing leaks. The light you hold takes its color too.
- Hollowlight Companion 0.3.1: the benchmark also measures Colored light Fast and Accurate.

**v0.14** (smoother FPS, part 1 of the second round; enchantment outlines)
- Bloom and light shafts run at half resolution in one pass (same look, those passes about half the cost).
- New preset *Iris Xe (laptop)*.
- `/hollowlight bench` in Hollowlight Companion 0.3.0 measures what the pack and each of its parts cost on your PC.
- Enchanted things get a crisp glowing rim with a sweeping band of light instead of a soft haze.

**v0.13** (shallow water, part 4 of the big update)
- Fixed: swimming in shallow cave water you couldn't see the surface or its edges; it looked like air. The
  surface now mirrors a share of the pool below where you look at it at a slant (mostly in caves), a thin bright
  line marks where the water meets walls, and water tints things blue from the first block.
- New option: *Water > Edge line from below*.
- Tested in the real game on Iris 1.12.3 + Sodium 0.9.4, before and after, in a cave pool and an open lake.

**v0.12** (clouds toward the horizon, part 3 of the big update)
- Fixed: clouds near the horizon came apart into flat stacked slices with grey lines and upright streaks. Far
  clouds are sampled 3 times closer, their undersides curl up at the edges, and they sit in a little more haze.
  Clouds overhead and at night are unchanged. Cloud pass about 20% slower.
- Tested in the real game (Iris 1.11.7 + Sodium 0.9.2) from a hilltop at noon, in the afternoon and at dusk,
  before and after.

**v0.11.1** (fixes from Temur's v0.11 screenshots)
- Fixed: the item in your hand (and your arm) looked blurry and smeared, with dark streaks and a fine dotted
  pattern, most of all in the soft edge of a shadow. The hand is drawn right in front of your eyes, not where your
  arm really is, so each of its pixels looked up its shadow inside the shadow of your own body, and the shadow
  filter's per-pixel pattern showed magnified across the screen. Since v0.1. Now the whole hand takes one smooth
  shadow, read just outside your head toward the sun: in the sun it is lit, under a leaf or a small block it
  darkens evenly as one piece. The same goes for your own body when a mod draws it in first person (First-person
  Model and similar).
- Changed: *G'ira-shira* keeps shapes. v0.10 blurred everything past three blocks. Now outlines stay (you can
  tell what is there and where), while the detail inside them melts: block textures, and the eyes and mouth of a
  face. The shapes drift a little, slowly, so your eyes can't quite trust them; colors fade a bit. The gaps in
  leaves blur away, so trees are soft dark shapes against the sky. Sharp within arm's reach.
- Tested in the real game with Iris 1.11.7 + Sodium 0.9.2 (and with First-person Model installed).

**v0.11** (effects and sounds, part 2 of the big update)
- New: the **Hollowlight Companion** mod (optional): passes every status effect, your heartbeat, air, speed and
  the moment you come out of water to the shader, and plays wind, heartbeat, drowning, water and effect sounds.
- New: *Effects > Status effects*: poison, wither, nausea (double vision), strength, regeneration, slowness,
  levitation, omens and every other effect show on screen, also in third person (*Screen effects in third
  person*); a wave of color when an effect takes hold. *Effect glow in third person*: your character glows in
  its effects' colors. Water breathing, conduit power and dolphin's grace clear the water; fire resistance the lava.
- Changed: *Drowning* is alarming: sway, blur, drained color and a dark tunnel that tightens with each heartbeat
  and flushes red on the beat. Starts at half your air.
- Changed: coming out of water shows a film of water draining from your eyes (replaces the drops; the option is
  now *Coming out of water*).
- Fixed: enchanted items, armor and books had no glint with Hollowlight in Minecraft 26.3 (the game now draws the
  glint inside the item's pass). New: *Enchanted outlines* and *Enchanted glow*.
- Changed: sprint blur follows your real speed with the mod. New: *Debug view > Companion mod*, and *What was
  drawn* shows enchanted pixels in purple.
- Tested in the real game with Iris 1.12.3 + Sodium 0.9.4 and Iris 1.11.7 + Sodium 0.9.2.

**v0.10** (light, part 1 of the big update)
- New: *Eyes* menu. The eyes measure the scene you look at and adjust within half a second (replaces the guess
  from the light level where you stand); *Dark vision*: in the dark, shapes come out over about half a minute,
  grey, soft and grainy; *G'ira-shira*: at dusk and dawn things farther than about three blocks go soft.
- New: *Lighting > Realistic light falloff* (on): torches and lamps fade by the square of the distance; unlit
  places start darker and dark vision brings them up.
- Fixed: cloud shadows follow the true line to the sun (a cloud overhead no longer shades you when the sun is
  to the side); they fade out when the sun is low.
- Changed: lightning: a bright bolt with a white core, light in strokes, the sky lit above the bolt, sheet
  lightning inside the clouds during thunderstorms.
- New: *Debug view > Eyes*.
- Tested in the real game (Iris 1.12.3, Sodium 0.9.4) on vanilla textures, side by side with v0.9.1.

**v0.9.1** (effects, ore switches)
- New: *Effects* menu: hurt, low health (heartbeat), on fire (heat shimmer), drowning, night vision look, water
  drops after coming out of water, sprint blur, lightning that lights the world. Each has its own slider, and they
  cost nothing when nothing is happening.
- New: *Glow > Ores*, a switch for each of the 9 glowing ores.
- Checked: the forest lighting in your screenshots (working as designed; nothing changed there).

**v0.9** (rain, cloud shadows, emissive ores, resource packs)
- Changed: rain is drawn by the shader as thin, clear streaks lit by the light around them (no blue, no pack
  texture), leaning slightly with the wind; heavy rain closes the sky and greys it. 30 to 40% cheaper.
  New options *Rain density*, *Rain slant*, *Rain gap around you*, *Rain distance*.
- Fixed: cloud shadows raced across the ground with the sun, most of all at sunrise and sunset; they drift with
  the wind now.
- New: emissive ores in any resource pack (*Glow > Emissive ores*, default *Any pack*), each ore found by its own
  color or by the pack's labPBR glow map, balanced like Complementary Reimagined; *Ore glow strength* 0 to 3.
- New: labPBR glow maps (Pixlli and others) light lamps, fires and ores where the pack drew them
  (*Glow > Resource pack glow maps*). Soft-edged HD plant pixels are kept up close.
- Unchanged: caves, the ore and item glow of Left Behind Vintage (same rule now, old plate mode still there),
  the moonlit night clouds, water, everything else.

**v0.8.3** (water)
- Fixed: shallow water (pools, ponds, the water in your cave screenshot) looked like grey stone; what you see
  through water now takes on the biome's water color from the surface down. New option *Water color*.
- Fixed: the torch in your hand didn't light the water's own glow, only placed lights did.
- Unchanged: deep water, under water, waterfalls, everything that isn't water.

**v0.8.2** (held light)
- Fixed: a torch (or lantern, glowstone...) held in your hand lit things grey at night while a placed one lit
  them warm; the night grading now counts the held light.
- Changed: held light reaches as far as a placed torch, comes from the hand that holds it, lights faces turned
  toward it more than faces turned away, and lights the rain near you.
- Unchanged: placed lights, the clouds of v0.8.1, everything else.

**v0.8.1** (clouds)
- Fixed: broken horizontal lines and ring patterns across the clouds (every pixel now samples the clouds at
  the same distances from the eye).
- Fixed: boxy, cut-out clouds with hard-edged shading; clumps are domes now, with soft self-shadow.
- Changed: taller heads (cloud layer 96 blocks thick, was 64), rounder billows, puffy relief on the sunlit side
  and deeper, cooler bellies by day; finer sampling over the horizon. Same amount of cloud. The cloud pass
  costs about 5% more.
- Unchanged: the moonlit night clouds and everything that isn't clouds.

**v0.8** (clouds, waterfalls, sunlight, night colors)
- Changed: new 3D-noise cumulus clouds with billowy tops and wispy bases; far clouds no longer break into
  lines. With the rest, about 2 to 3% more frame time on High.
- Fixed: waterfalls showed a smear of lava (or whatever stood in front) from afar and nothing up close.
- New: falling water is pale churned water that moves with the pack's flowing texture (*White water on
  waterfalls*).
- Changed: softer, warmer sunlight on surfaces, deeper bluer shade with a warm bounce from the ground, a longer
  tone-curve shoulder; white stone no longer blows out.
- Changed: torch light runs from golden near the flame to amber at its edge.
- Fixed: torch-lit rooms and caves turned grey at night; only moonlit and unlit places are graded cold now.
- Unchanged: caves (apart from warmer torch light), the moonlit night look, ore and item glow, water, rain.

**v0.7** (clouds, rain, puddles, fog, shadows)
- Changed: cloud bases are lumpy, lit by light from the ground and more detailed up close, so there is no
  blurry band under the clouds when you jump or move. Same cost.
- Changed: rain darkens the sky instead of adding bright grey fog; far trees stay visible. Night fog in rain is
  thinner too.
- New: thin, lit, see-through rain streaks (*Rain opacity*).
- New: wet ground and puddles with reflections and rain ripples that dry slowly after the rain (*Weather* menu).
- New: mist after the rain that lifts over a few minutes, stronger in humid biomes (*Mist after rain*).
- New: weather by biome: no rain look in dry biomes, snow in cold ones, more rain and mist in humid ones,
  a little mist in swamps (*Biome weather*).
- Changed: plant and leaf shadows match the plant's shape; shadow edges harden near the caster.
- Changed: leaves and plants are lit from both sides, and shaded leaves are no longer near black.
- Fixed: rain streaks cut lines into water reflections.
- Unchanged: dry-weather look, caves, water, under water, ore and item glow.

**v0.6.5** (light flicker, clouds, cave air)
- Fixed: all lights in the world flickered together. Placed lights are steady; *Torch flicker* is off by
  default and only touches the light in your hand.
- Fixed: a blurry diagonal grid over the clouds. The clouds find their exact edge and trace from there, so
  they are crisp up close, with a finer layer of puffs near you. About 1% more frame time.
- Fixed: grey haze in caves (the surface mist and haze reached underground). They now stop underground.
- New: *Atmosphere > Cave air*: thin air deep down, lit by nearby lights so it glows around torches and lava and
  never hides lit places.
- Changed: dark caves are a little brighter (readable rock, no fog).
- Fixed: a grey column of light in dark caves (light shafts reading a shadow map that has no rock above you).
- Unchanged: surface look, water, under water, ore and item glow.

**v0.6.4** (ocean horizon and far water)
- Fixed: a dark or pale band with a blurry line where the sea meets the sky. Minecraft's sky doesn't reach the
  last two degrees above the horizon; the pack now fills that gap with its own sky.
- Fixed: far water looked grainy and blurry by day, from ripples smaller than a pixel. Far water is now smooth,
  with a calm sun path and soft cloud reflections. Near water looks as before.
- Fixed: far land at the edge of your render distance showed as a pale ghost in front of the clouds. It now
  fades into the sky and clouds behind it.
- Unchanged: caves, the underwater view, clouds, ore and item glow. Speed is the same.

**v0.6.3** (under water)
- Changed: looking up from under water you see the world above clearly through the whole surface, rippled by
  the waves. No round window and no reflection on the underside any more.
- Changed: water is brighter, clearer and bluer from inside, and readable at night (dark blue, not black).
  Lakes seen from above are a little clearer and bluer too, since both sides share the same water.
- Changed: the land above the water keeps its normal light when you look at it from under water.
- Changed: *Water > Surface from below* now sets how much of the water texture shows on the surface (0 hides it).
- Unchanged: caves, clouds, land, ore and item glow.

**v0.6.2** (real 3D clouds)
- Changed: the clouds are now real 3D cumulus, traced through the layer: flat bases, heaped puffy tops, shaded
  bellies, glowing edges toward the sun, warm sunsets, moonlit nights. They look right from below, inside and
  above, from under water and in water reflections, and hide the stars and the sun.
- New: cloud shadows on the land, *Cloud quality*, *Cloud height*, *Cloud shadows*. *Cloud opacity* now defaults
  to full (thick clouds are solid).

**v0.6.1** (your shadow, under water)
- Fixed: your shadow (and mobs' shadows) looked see-through. Shadow edges are now sharp where things touch the
  ground and soft further away.
- Fixed: inside a one-block water column the sides showed stretched sky and a mirror image of your hand.
- Changed: looking up from under water shows a lit, textured water ceiling fading into the haze, like vanilla
  and Complementary, instead of v0.6's sharp sky window. New: light rays under water, caustics, water that is
  brighter looking up and darker looking down. *Water > Surface from below*, *Light rays under water*, *Caustics*.
- Next: the clouds get rebuilt as real 3D clouds.

**v0.6** (sunsets, sun, caves, water, clouds)
- Fixed: grain and flicker at sunrise and sunset that made the light look wrong, also while moving.
- Fixed: the sun seemed to shine through mountains, and a pale line ran down from the sun.
- Fixed: caves were lit blue-white by sky light that creeps round corners, more the more you opened them up.
- New: water in caves shows its texture (*Water > Water texture*).
- New: from under water you see the sky, clouds and shore through the surface, with a mirror toward the edge.
- New: soft painted clouds (*Atmosphere > Soft clouds*, *Cloud amount*).
- Not added on purpose: sun and moon reflections on ordinary blocks. Only water and glass glint.
- Unchanged: daytime, ore and item glow, the moon phases, the underwater fog and colors.

**v0.5** (moon and light blocks)
- New: the moon's phase sets the night. Full moon: cold blue light, moon shadows, a halo around the moon, a
  slightly brighter sky and mist. New moon: only starlight. *Lighting > Moon phases change the light*.
- Changed: moonlight is about twice as strong at full moon as it was, and moonlit nights lose less color.
  Nights around the new moon are darker than before.
- New: every block that gives off light glows, including blocks from mods and blocks that only light up
  sometimes (furnaces, copper bulbs). *Glow > Glow of other light blocks*.
- Not added on purpose: sparkle on shiny blocks. Left Behind Vintage already animates its shiny blocks
  (glint, pulse and sparkle on 17 blocks), which also works without shaders; a second sparkle from the shader
  on top would fight with it.
- Unchanged: daytime, caves, the underwater view, ore and item glow.

**v0.4** (plants, sunlight, fog, sky, water)
- Fixed: grass, flowers, crops, leaves and every other block with holes were drawn as solid squares.
- Fixed: there was no direct sunlight, no moonlight and no shadows in the game, on any preset. The world was lit by sky light only, which is why days looked dark and flat. *Shadows*, *Mob and chest shadows* and *Light shafts* were also missing from the menu and ignored by the presets; they work now.
- Changed: fog reworked (see *Fog, mist and sky*). Clear days, ground mist in valleys and over water at dawn, dusk and night, thinner night and rain fog.
- Changed: the glow around the sun no longer washes half the sky out to white.
- Changed: dawn and dusk are shorter, and the light no longer jumps when the sun or moon crosses the horizon.
- Changed: the water surface now has the color of the underwater view (deep teal instead of bright blue).
- Changed: light shafts are fainter, so looking toward a low sun isn't hazy.
- New: *Camera and post > Debug view* for bug reports.
- Unchanged on purpose: caves, the underwater view, ore and item glow.

**v0.3.3** (hardening against other mods and packs)
- Correction: the squares over lakes and land that this version was meant to fix came from Sodium 0.9.3 beta, not from this pack or a resource pack. They are gone on Sodium 0.9.2. The changes below are still useful protection.
- Hardened: broken values from a mod or pack model (zero, NaN or infinite normals) can no longer spread through the bloom into black squares.
- Hardened: water is no longer cut by its texture, so a water texture with see-through spots can't punch holes into a lake.
- Fixed: the world behind see-through entities (slimes, a faded player) showed in flat, unlit colors.
- Changed: a pack's water texture now only adds ripple detail relative to its own average color, so bright, dark or patterned water textures all give the same clean water.
- Changed: particles are always lit as camera-facing sprites.

**v0.3.2** (for Left Behind Vintage v0.6)
- Checked: the new flat block style, glass, 3D doors, trapdoors, ladders and rails, and the re-fitted ore plates. No shader changes were needed for them.
- Changed: on nether gold ore the darker orange edges of each nugget now glow with the rest of the nugget.
- Changed: ore plate texels that don't look like a nugget still get some glow, since the pack's plates now hug the nuggets.

**v0.3.1** (for Left Behind Vintage v0.5)
- New: all of v0.5's glowing items glow in your hand (tools, spears, gems, glowing items, held torch flames). Iron and netherite armor have no glow in the pack, so they don't glow here either.
- Fixed: right after walking into torch light, a held diamond or golden sword could glow all over for a moment.
- Checked: the pack's trimmed ore plates are still found on all 16 ores, and now only the nuggets glow at night.

**v0.3** (retuned for Left Behind Vintage v0.4)
- New: water filters and bends what's under it, using the biome's water color. Shallow water is clear, deep water turns blue, and a dirt or farmland bottom no longer looks purple. New *Water > Refraction* slider.
- New: nether gold and nether quartz ores glow (the pack gave them plates). Only their bright nuggets glow, not the netherrack.
- New glowing blocks: glow berries, spore blossom (dim), all copper lanterns, the awake creaking heart, and the nether portal. Poplar leaves wave; poplar saplings, golden dandelion, cactus flower, seagrass and nether roots sway.
- Changed: noon is less bright and less yellow. The sun is softer and more neutral (the pack is warm already), and the tonemapper keeps texture colors. Vintage tone default is now 0.25.
- Fixed: ore glow lit up the dull rock sockets around emerald and copper gems.
- Fixed: candles (white wax) glowed like a light source. They don't anymore.

**v0.2**
- New: Left Behind Vintage support (ore glow plates, sword and armor gem glow, 3D crop wind, vintage tone).
- New: depth-based water color, teal underwater fog, mob shadow toggle and distance, block corner shading slider.
- Faster: deferred terrain lighting, early depth test kept for solid terrain, hardware shadow filtering, lighter presets.
- Fixed: light shafts were far too bright when facing a low sun.
- Fixed: the daytime sky was washed out (now a clear blue).
- Fixed: night color loss also greyed out glowing ores and torches.
- Changed: vanilla block-corner shading now darkens only sky and torch light, not direct sunlight (uses Iris `separateAo`).

**v0.1**: first version.

## Not in v0.17 (coming in the next parts)
3. A library mod with the API, which Left Behind will require and ship inside itself; the companion's features
   move into Left Behind.
4. Herobrine screen effects through that API.
6. A jagged, branching lightning bolt with glow and afterimage.
Also not done: a glow for
Continuity/OptiFine emissive overlays, temporal anti-aliasing, colored light in the Nether and the End.
