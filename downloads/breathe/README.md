# Breathe 0.3.0

A client-side Fabric mod for **Minecraft 26.3**: the sounds and feel of your body in the world. It grew out of the
sounds of the Hollowlight companion mod (the companion stays as the small helper for the Hollowlight shader pack).

## What it does
- **Wind in your ears when you run** (0.2.0). Walking and sneaking are silent. A sprint is a soft, steady rush of air
  past your ears, a sprint-jump a little more, a Speed potion clearly more, a long fall, a fast horse or a boat on
  ice a roar. It follows your real speed (loudness grows the way wind noise at the ear is measured to: about 45 dB
  for ten times the speed), its pitch rises with speed, it swells a little with each stride, and its low flutter sits
  in the ear turned away from the air, so turning your head while running moves it. Made from two real recordings.
  Creative and elytra flight are left alone (the game has its own elytra wind). While it's loud, other sounds dip a little.
- **Coming out of the water** (real recordings since 0.2.0) depends on what happened: water
  running off your hair (louder the longer you were under), a splash if you burst up or jump out, water streaming
  off your clothes when you climb out. Then drops keep falling off you, at uneven gaps that thin out over about 15
  seconds, from either side, and your first steps squelch. Every piece is picked from several recordings with its own
  pitch and loudness, so it never sounds the same twice. Rain makes you look a little wet, without drip sounds (the rain covers them).
- **Drops you can see** falling off wet players (you in third person, and other players). Not in first person (0.2.1).
- **Your breath in the cold**: a soft white puff in snowy places and high up, and in cool places (taiga, windswept
  hills) at night or in the rain. About every 4 seconds, faster after running. Other players breathe too.
- **Ringing ears after a blast** close to you (TNT, creepers, beds in the Nether, lightning right next to you): a
  high whine that fades while the world goes quiet and slowly comes back. The closer, the stronger.
- From the companion: heartbeat when close to death or drowning, ringing and escaping air when drowning, a short
  sting when an effect takes hold, a chime when healed, quiet loops while poison, wither, nausea, levitation,
  invisibility, slowness or an omen last, and real recorded gusts on windy peaks and in storms.
- The gasp after nearly drowning is gone.

## Check that it works
Type `/breathe test` in game: it plays every effect once in about 25 seconds (wind, coming out of water with drops,
breath, ringing ears, heartbeat), with a line in chat for each. Most of Breathe only happens in special moments, so
normal walking around is meant to be quiet.

## With other sound mods
Tested against the code of Sound Physics Remastered 1.5.5: it skips sounds played relative to your head, which is how
Breathe plays everything on your body, so those stay dry and clear; only the gusts (out in the world) get its reverb
and muffling, as they should. Presence Footsteps: Breathe's wet squelch plays softer under its steps. Sounds and
CoolRain don't touch what Breathe plays.

## Install
Needs Fabric Loader and Fabric API. Put `breathe-0.3.0.jar` in `mods/`. Client-only: works on any server.
If you also use the Hollowlight companion, keep it (the shader needs it); Breathe turns its old sounds off, so
nothing plays twice.

## Settings
`config/breathe.properties` (type `/breathe reload` in game after changing it; `/breathe status` shows your speed,
how wet and how cold you are). Volumes go from 0 (off) to 2 (double): `volume.master`, `volume.speedWind`,
`volume.gusts`, `volume.heartbeat`, `volume.drowning`, `volume.water`, `volume.wetSteps`, `volume.ringing`,
`volume.effectStings`, `volume.effectLoops`. `speedWind.startBlocksPerSecond` (4.8) is where the wind starts; set it above 5.6 to keep sprinting silent.
`show.coldBreath`, `show.drips`, `show.otherPlayers` turn the visuals on or off.

## Building and testing
`./gradlew build` (Java 25). In-game checks: `XDG_RUNTIME_DIR=/tmp/xdg LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s
"-screen 0 1280x720x24 +extension GLX +render -noreset" ./gradlew runClientGameTest` (BREATHE_PARTS=speeds,boat,water,cold,blast;
BREATHE_WITH=other.jar adds mods; BREATHE_DEBUG=1 logs every sound). The ring is made by `tools/synth_ring.py`,
the breath picture by `tools/make_breath_texture.py`; the other own sounds come from the companion's `synth_sounds.py`.
The wind at your ears and the water run-off and drops are real recordings released as CC0 on freesound.org (found
through the FSD50K dataset) and cut by `tools/make_wind_loops.py` and `tools/make_water_sounds.py`: "Jet Plane Wind
Noise Loop of a KC-135 Stratotanker 1" by qubodup, "Strong wind directly on a microphone" by macdaddyno1,
"small_water_droplets" by j1987, "mop_dripping_in_water_bucket" by daboy291, "sink_water_drip" by swiftoid,
"Water Dripping on Water" by ftpalad, "Drip_001-003" by jamesabels, "Water_On_Paper" by moai15. Splashes, wet steps
and gusts are the game's own recordings, referenced from the game, not copied into the jar.

## Changelog
**0.3.0** (2026-12-30): the running wind is about 8 dB quieter (a sprint is just noticeable, never above 40%) and ducks the world much less. Coming out of water is simpler: the game's own swim-out sound plus one short, soft trickle off your head; a splash only when you jump or burst out. Drops are fewer, softer and stop once you are only damp; climbing out is quieter. Run-off and drop recordings recut shorter and cleaner.

**0.2.1** (2026-12-30): sounds on your own body (drops, splashes, wet steps, the wind's low flutter) are played
relative to your head, so Sound Physics Remastered no longer adds room reverb or wall muffling to them and they
stay clear (they still come from the right side). With Presence Footsteps the wet squelch is quieter, under its own
steps. No drops drawn in first person any more (they showed as big flat blue squares, seen in Temur's capture), and
rain makes no drip sounds. No start-up warning with the Hollowlight companion 0.5.0 or later.
**0.2.0** (2026-12-30): after Temur on 0.1.1 (too subtle, needs clarity and accuracy, no subtle wind when running):
the wind at your ears now starts just above walking, so sprinting has a soft rush, and is made from two real
recordings instead of the elytra loop and a made-up rumble; water run-off and drops are real recordings (drops onto
water when you stand in it, onto the ground otherwise). With the Hollowlight companion 0.5.0 or later the heartbeat
you hear keeps time with the pulse on screen. Sneaking is silent. New setting name `speedWind.startBlocksPerSecond`
(the old one is dropped, so an old 7.5 doesn't keep sprinting silent).
**0.1.1** (2026-12-27): `/breathe test`. Water sounds were far too quiet (the game's drip recordings are very soft
files): drops, running water, splashes and wet steps are now 3 to 6 times louder. Coming up after 0.6 s under
counts (was 1.5 s). In first person some drops fall just in front of you.
**0.1.0** (2026-12-25): first version.
