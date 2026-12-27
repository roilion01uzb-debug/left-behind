# Breathe 0.1.1

A client-side Fabric mod for **Minecraft 26.3**: the sounds and feel of your body in the world. It grew out of the
sounds of the Hollowlight companion mod (the companion stays as the small helper for the Hollowlight shader pack).

## What it does
- **Wind in your ears only when you really go fast.** Walking, sprinting, sprint-jumping and a Speed I sprint are
  silent. The rush starts above 7.5 blocks per second held for a moment: a Speed II sprint, a long fall, a fast horse,
  a boat on ice, a minecart at full speed. It grows with how much faster you go (+2 b/s soft, +7 clear, +20 a roar)
  and its pitch rises with your speed. A single jump, a knockback or a short drop never sets it off. Creative and
  elytra flight are left alone (the game has its own elytra wind). While it's loud, other sounds dip a little.
- **Coming out of the water** is made from the game's own water recordings and depends on what happened: water
  running off your hair (louder the longer you were under), a splash if you burst up or jump out, water streaming
  off your clothes when you climb out. Then drops keep falling off you, at uneven gaps that thin out over about 15
  seconds, from either side, and your first steps squelch. Every piece is picked from several recordings with its own
  pitch and loudness, so it never sounds the same twice. Rain makes you a little wet too.
- **Drops you can see** falling off wet players (you in third person, and other players).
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

## Install
Needs Fabric Loader and Fabric API. Put `breathe-0.1.1.jar` in `mods/`. Client-only: works on any server.
If you also use the Hollowlight companion, keep it (the shader needs it); Breathe turns its old sounds off, so
nothing plays twice.

## Settings
`config/breathe.properties` (type `/breathe reload` in game after changing it; `/breathe status` shows your speed,
how wet and how cold you are). Volumes go from 0 (off) to 2 (double): `volume.master`, `volume.speedWind`,
`volume.gusts`, `volume.heartbeat`, `volume.drowning`, `volume.water`, `volume.wetSteps`, `volume.ringing`,
`volume.effectStings`, `volume.effectLoops`. `speedWind.fromBlocksPerSecond` (7.5) is where the wind starts.
`show.coldBreath`, `show.drips`, `show.otherPlayers` turn the visuals on or off.

## Building and testing
`./gradlew build` (Java 25). In-game checks: `XDG_RUNTIME_DIR=/tmp/xdg LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s
"-screen 0 1280x720x24 +extension GLX +render -noreset" ./gradlew runClientGameTest` (BREATHE_PARTS=speeds,boat,water,cold,blast;
BREATHE_WITH=other.jar adds mods; BREATHE_DEBUG=1 logs every sound). The ring is made by `tools/synth_ring.py`,
the breath picture by `tools/make_breath_texture.py`; the other own sounds come from the companion's `synth_sounds.py`.
Water, wind and step sounds are the game's own recordings, referenced from the game, not copied into the jar.

## Changelog
**0.1.1** (2026-12-27): `/breathe test`. Water sounds were far too quiet (the game's drip recordings are very soft
files): drops, running water, splashes and wet steps are now 3 to 6 times louder. Coming up after 0.6 s under
counts (was 1.5 s). In first person some drops fall just in front of you.
**0.1.0** (2026-12-25): first version.
