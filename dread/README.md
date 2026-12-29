# Dread

An effects and animation library for horror mods on Fabric, Minecraft 26.3. It does nothing on its own: a mod
calls `dev.dread.api.Dread` on the server and Dread draws, moves and sounds it on each player's client. Left Behind
bundles it inside its own jar, so players install one file.

Hard dependencies: Fabric API only. No GeckoLib: the animations use the game's own keyframe system (the one the
Warden and the Breeze use), so models stay vanilla models.

Works with Iris and shader packs: the ghost, the command block and the lightning go through the game's own entity and
lightning render types, and the screen effect is a vanilla post effect that runs after the pack's final pass.

## Three forms

| `Form` | What he is |
|---|---|
| `GHOST` | Only a ghost of himself, for as long as the rest of him is locked away. See-through, nothing below the knees, hanging a little above the ground and drifting, with echoes of where he was a moment ago. No steps, no shadow, no command block. His stare hurts but can't kill. |
| `REAL` | All of him. Solid, unhurried, arms almost still, a command block beside his hand. Anything he does to you, he writes in the air first. |
| `MORTAL` | Brought down to a thing with a body. Solid, no command block, no commands. `Dread.shatter(who)` breaks the block in front of everybody. |

## What it does

| Effect | What the player sees and hears |
|---|---|
| **Commands** | The block opens around a light and chalk scratches: a real command appears above him letter by letter, always big enough to read. Now and then he writes something else first, stops, wipes it away with his palm and writes another. The one that runs has always stood there finished for at least a second. If you aren't looking at him, it types itself into your own chat line instead. When it runs: for two frames more light than you can see in, and it happens. If it needed to find you and you are behind something solid, it turns red: *No entity was found*. |
| **Death stare** | Cellos swell; your eyes are drawn to his face; the world drains and narrows. His scream comes with the first of six lightning strikes. Each strike blinds the whole screen white except his black, smoking shape, his eyes, and one more piece of a command, and as the white fades there is a storm behind him: `/kill`, and then your name. Look away or get behind something before it runs, and it finds nobody. |
| **Coming and going** | His skin lets go of him piece by piece from the feet up, and the eyes go last. When he steps from one place to another, what he was comes apart there while he is put together here. |
| **Presence** | The edges darken toward where it is. What you hear is an empty house: wind, and at long uneven intervals a door, a chair, a step right behind you, somebody knocking from inside the ground, men holding one low note far below you; and sometimes the world goes quiet for a moment and he says something, low and slow, out of the rock. Strong enough, in a dark place, two eyes open in the darkness where it stands, and close when you hold their gaze. |
| **Lightning** | Photographs of real lightning, stood up where it hits. It lights up two or three more times down the same way and fades to violet. The ground it hits is thrown up and glows. Nothing in the world burns. |
| **Torn ground** | While he writes, the ground round his feet comes loose: pieces of whatever you are really standing on rise and hang about him, and when it runs they are hurled at you. |
| **Cracks** | Where lightning hits, the ground is left split in a star. The long one runs to you from his feet, and then all of it opens and throws up earth and fire. You can look down into it: rock walls, and something burning at the bottom. |
| **Rips** | When all of him steps from one place to another he goes into a hole in the air and out of another one, with burning edges and smoke turning slowly inside. |
| **Eyes in the sky** | The clouds draw together into a head as wide as a hill, with its eyes lighting it from inside. They find you, blink once, and it comes apart. Hills and leaves are in front of it. |
| **Cold** | Mist lies round the ghost's feet, and as he comes close frost grows in from the edges of what you see. Round the real one it isn't cold: ash hangs in the air and falls upward. |
| **Broken view** | What you see breaks like a window with you behind it: when his stare gets you, when he hits you, when he moves your head. |
| **His sign** | One sound that is only his, a church bell running backwards into one low sung note, when you first see him. |
| **Effect frames** | Seeing double for a moment, as if somebody looked through your eyes with you; and impact frames when a command runs: overexposed, smeared outward, and then your eyes have to get used to the dark again. |
| **Shadow form** | The body sinks to near black, his shadow leans slowly out of him and settles back, smoke comes off the edges, the eyes keep burning. |
| **Eyes** | White, cold, and two thin lines of light in the dark when he moves or turns his head. A ghost has none: there are two dark hollows in his face and cold light smouldering in them, never even, never quite still, with a little of it rising out. From behind there is nothing. |
| **Straight through you** | The ghost draws back, and then he comes and doesn't stop. For a moment what he is made of streams past your face, the light goes out from the edges, frost is all over what you see. Step aside at the last moment and he misses. |
| **Behind you** | He is gone from your sight, and then nothing. Then the ground trembles a little, the picture draws in from behind, and his shadow, longer than yours, falls past your feet. Turn round and he turns with you, once or twice; then he is there, for a blink. He does nothing to you. |
| **Watched** | Eyes open in the dark, one pair and then another, until there are some whichever way you turn. They shut when you look straight at them and others open where you aren't looking. Then all of them shut at once. That isn't the end of it. |
| **The giant** | He grows until he is seven times as big as you. Where he puts his foot down the ground rolls away from it in a ring, block by block, the real ground that is there. |
| **Time stands still** | The ground is thrown up round you and stops in the air, dust and stones and all, and so does everything that walks or falls. No colour, no sound. You can walk about in it. He is nearer every time you look. |

### The commands

| `Command` | Written | Does | Your answer |
|---|---|---|---|
| `STRIKE` | `/summon lightning_bolt` | Three strikes, each where you stood a moment before | The ground glows first: keep moving |
| `BEHIND` | `/tp @s behind you` | He is five blocks behind you | Turn and run |
| `COME` | `/tp you @s` | You are in front of him | Get behind something |
| `LIFT` | `/effect give you levitation` | Up you go, for two and a half seconds | Get behind something |
| `DARK` | `/effect give you blindness` | Five seconds | Get behind something |
| `COPIES` | `/summon herobrine` | Four of him around you | Only one has the command block; look at a copy and it falls apart |
| `SILENCE` | `/stopsound @a` | Seven seconds without any sound but his | Watch, don't listen |
| `LIGHTS` | `/fill … air replace torch` | The torches near you go out, for you, for eleven seconds | Know the way out |
| `NIGHT` | `/time set midnight` | Your sky turns to midnight for 45 seconds | It is only your sky |
| `STORM` | `/weather thunder` | He looks down out of the sky, and three chains of lightning walk about you | The ground glows before each: keep moving |
| `CRACK` | `/fill ~ ~-1 ~ ^ ^-1 ^20 air` | The ground splits from his feet to yours, and a moment later it opens | One step to the side |
| `TURN` | `/rotate you facing @s` | Your head turns until you look at him, and he is half as far away | Don't be alone with him |
| `GIANT` | `/attribute @s scale base set 7` | He is as tall as a hill for ten seconds and puts his foot down three times | Jump as the ground comes at you |
| `FREEZE` | `/tick freeze` | Nothing moves for eight seconds but you and him, and he comes a step at a time. Reached, you're thrown | You haven't stopped either: walk, or get behind a wall |
| `KILL` | `/kill you` | The stare's own; in a normal command it does nothing by itself | |

## Server API (`dev.dread.api.Dread`)

Every call is safe for players without Dread on their client: it simply does nothing for them.

```java
Dread.hasClient(player)                       // fall back to your own effects when false

// Commands. Returns the ticks until it runs, or -1 if he is going to change his mind.
Dread.command(target, him, Command.STRIKE)
Dread.command(target, him, Command.COME, seed, 0.35F /* feints */, 0.1F /* mercy */, how -> { /* RAN, MISSED, CHANGED_HIS_MIND, INTERRUPTED */ })
Dread.casting(him); Dread.interrupt(him); Dread.shatter(him)

// The stare. Dread tells you who was caught; what it costs them is up to you.
int t = Dread.stare(player, him, Form.REAL, 0, caught -> { if (caught) ... })   // 0 = 120 ticks; clamped 60..400

Dread.presence(player, 0.8F, where)           // resend about once a second; fades ~2 s after you stop
Dread.whisper(player, "presence_3")           // one phrase of his, from somewhere near ("whisper." sounds in sounds.json)
Dread.vanish(entity)                          // comes apart, then removes the entity (24 ticks)
Dread.stepOut(entity)                         // call it right before you move him somewhere else
Dread.animate(entity, Dread.TILT)             // for everyone who can see it; "auto" hands a loop back to the renderer
Dread.shadow(entity, 200)                     // shadow form for 200 ticks (0 ends it)
Dread.bolt(player, pos, true)                 // a bolt only this player sees; true also blinds
Dread.mark(player, pos, 14)                   // the ground glows there: something is about to hit it
Dread.frames(player, 14)                      // seeing double
Dread.sky(player, 130, him.position())        // the eyes in the sky, on his side of it
Dread.crack(him, player, to, 24)              // the ground splits from his feet to there and opens after 24 ticks (looks only)
Dread.glass(player, 0.7F)                     // the view breaks, this hard
Dread.turn(player, him)                       // their head turns until they look at him
Dread.through(him, player, went -> { })       // the ghost goes through them (false: they stepped aside)
Dread.behindYou(player, him, seen -> { })     // gone, and then at their back (true: they turned round and saw him)
Dread.watched(player, 200, 14)                // up to 14 pairs of eyes round them for 200 ticks
Dread.giant(him, player, 200, 7.0F)           // drawn 7 times his size for 200 ticks (looks only)
Dread.wave(player, from, 0.5F, 30.0F)         // the ground rolls away from there (looks only)
Dread.still(player, him, 160)                 // the world stands still on their screen, except for him
Dread.stop(player)                            // ends every effect on this player now
```

Loops: `idle`, `walk`, `stalk`, `stare`, `peek`, `recede`, `drift` (a ghost), `cast` (writing).
Once: `lunge`, `reach`, `point`, `tilt`, `notice`, `wipe`, `run_command`, `stomp`, `stomp_left`, `vanish`, `arrive`.
(`twitch` and `head_snap` from 0.1 still work, and play `tilt` and `notice`. He doesn't twitch.)

## Client API (for renderers)

```java
// extractRenderState
DreadLook.form(id, form);                     // every frame: REAL gets a command block
state.shadow = DreadLook.shadow(id);          // 0..1: tint the body toward black
state.silhouette = DreadLook.silhouette();    // true: draw the body pure black (Dread is drawing it over white)
state.unravel = DreadLook.unravel(id, age);   // 0..1: above 0, draw him with DreadBody instead of the model
state.behind = DreadLook.behind(id, pos, 5);  // where he was 5 ticks ago, for echoes
state.scale *= DreadLook.size(id, partial);   // more than 1 while he is a giant (make the culling box bigger too)
state.copy = DreadLook.copying();             // one of his copies: no name, no words

// your model's setupAnim, after super
DreadAnimations.apply(this, id, state.ageInTicks, moving ? "walk" : "stare");

// a render layer
new DreadBody().color(r, g, b, a).fade(0.95F, 0.12F).waver(0.09F, age).unravel(u).light(light).submit(model, state, poseStack, collector, type);
DreadEyes.submit(eyesModel, state, poseStack, collector, id, 2.0F, 3.5F, 1.0F);      // round eyes you draw yourself
DreadEyes.ghost(eyesModel, state, poseStack, collector, id, 2.0F, 3.5F, age, 1.0F);  // a ghost's: draw none of your own
DreadSkin.ghost(skin, shaderPack)             // his skin with no eyes in it, and light in its dark parts for a pack
```

Add your own clips with `DreadClips.register(name, AnimationDefinition)`; Blockbench exports this format.
See `HerobrineRenderer` in Left Behind for a full example.

## Sounds

Nothing you hear is calculated. `tools/make_sounds.py` cuts and layers public-domain recordings (a piano with dry ice on
its strings, gongs, cellos, a double bass, real thunder, doors, chalk, wind in a house) and plays them through the echo of
a real stairwell. The people who recorded them are in [CREDITS.md](CREDITS.md). His lines are in `tools/lines/`: a deep
Danish man made up for him by `tools/make_his_voice.py` in Left Behind, nobody's real voice. The script brings up the
ends of his words and puts the same words from a bigger chest and an octave down exactly under them. He speaks close by and clearly:
no echo, no whispering, no breath.

## Pictures

No plain colours and no square particles. `tools/fx/smoke.py` simulates hot gas and photographs it from the side (dust thrown up,
rolling fire, smoke, mist); `tools/fx/surfaces.py` makes the split rock and the burnt earth from Poly Haven's photographs, the edge of
the holes he walks through and his face in the storm clouds; `tools/fx/eyes.py` makes the ghost's eyes out of the simulated smoke; `tools/fx/shadow.py` draws the shadow he throws past you; `tools/fx/photos.py` cuts real lightning, real frost and a real broken
screen out of photographs. `Fx` draws them: `matter` lies in the light of its place, `light` only adds to it. Both know shader packs.

## Settings (`config/dread.properties`)

- `reduceFlashing=false`: every flash becomes a slow fade, and there are no impact frames.
- `cameraPull=true`: the stare turns your view toward him.
- `distortion=true`: the post effect (seeing double, impact frames, drained colours). Off leaves only the overlays.
- `shake=1.0` (0 to 2), `volume=1.0` (0 to 2).

## Trying it

With Left Behind, `/leftbehind show` plays every effect in a row, named, on a Herobrine who can't hurt you
(`next`, `stop`, or the name of one). By hand:

`/dread command <strike|behind|come|lift|dark|copies|silence|lights|night|storm|crack|turn|giant|freeze> [who]`, `/dread stare [who] [ticks]`,
`/dread presence <0..1>`, `/dread whisper <phrase>`, `/dread bolt`, `/dread frames`, `/dread sky`, `/dread glass`, `/dread watched`, `/dread through <who>`, `/dread behind <who>`, `/dread stop`,
`/dread animate <who> <clip>`, `/dread shadow <who> <ticks>`, `/dread vanish <who>`, `/dread shatter <who>` (operators).

Game test: `LB_QUICK=dread ./gradlew runClientGameTest` (`DREAD_PART=c` for only the commands; with
`LB_IRIS=iris.jar,sodium.jar` and `DREAD_SHADER=/path/pack.zip` for a shader pack).
