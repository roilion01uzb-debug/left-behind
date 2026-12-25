# Dread

An effects and animation library for horror mods on Fabric, Minecraft 26.3. It does nothing on its own: a mod
calls `dev.dread.api.Dread` on the server and Dread draws, moves and sounds it on each player's client. Left Behind
bundles it inside its own jar, so players install one file.

Hard dependencies: Fabric API only. No GeckoLib: the animations use the game's own keyframe system (the one the
Warden and the Breeze use), so models stay vanilla models.

Works with Iris and shader packs: the overlays are drawn after the shader pack, the lightning goes through the
game's lightning render type, and the screen distortion is a vanilla post effect that runs after the pack's final
pass (checked with Iris 1.12.3, Sodium 0.9.4 and Hollowlight v0.16).

## What it does

| Effect | What the player sees and hears |
|---|---|
| **Stare** | A daunting drone swells; the view is pulled to his face and narrows; he darkens into his shadow form. His screech cuts in with the first of six lightning strikes. Each strike blinds the whole screen white except his black, smoking shape and his eyes; between strikes the picture tears and skips. Then everything goes dark except his eyes, which grow as the view closes in, and it cuts to black with a deep thump. |
| **Presence** | The edges darken toward where it is (heavier when it is behind you), a low hum and slow breathing come from there, the picture leans and stutters now and then. Strong enough, in a dark place, two eyes open in the darkness where it stands, and close when you hold their gaze. |
| **Lightning** | Jagged, branching bolts drawn as glowing ribbons (white-hot core, two softer glows) that re-strike along a slightly different path for their first ticks, then fade to a violet afterimage. Sparks and smoke at the ground, the sky flashes, close crack plus the game's thunder. Nothing burns. |
| **Effect frames** | The picture skips like a damaged tape: bands torn sideways, colours split, scanlines, dropped black frames, a digital stutter. |
| **Shadow form** | The entity's body sinks to near black, smeared echoes of it jitter around the outline, smoke peels off the edges, the eyes keep burning. |
| **Animations** | Keyframe clips that add to the model's own walk: `idle`, `walk`, `stalk`, `stare`, `peek`, `recede`, `lunge`, `vanish`, `twitch`, `head_snap`, `reach`. |

## Server API (`dev.dread.api.Dread`)

Every call is safe for players without Dread on their client: it simply does nothing for them.

```java
Dread.hasClient(player)                       // fall back to your own effects when false
Dread.presence(player, 0.8F, where)           // resend about once a second; fades ~2 s after you stop
int t = Dread.stare(player, herobrine, 0);    // 0 = 100 ticks; clamped 60..400; returns the real length
Dread.stop(player)                            // ends every effect on this player now
Dread.animate(entity, Dread.LUNGE)            // for everyone who can see it
Dread.animate(entity, "auto")                 // hand a forced loop back to the renderer
Dread.shadow(entity, 200)                     // shadow form for 200 ticks (0 ends it)
Dread.bolt(player, pos, true)                 // a bolt only this player sees; true also blinds
Dread.frames(player, 14)                      // effect frames for 14 ticks
Dread.vanish(entity)                          // plays the vanish, then removes the entity (18 ticks)
```

Looping clips (`idle`, `walk`, `stalk`, `stare`, `peek`, `recede`) stay until another loop or `"auto"` arrives.
One-shots (`lunge`, `vanish`, `twitch`, `head_snap`, `reach`) play once and blend back.

## Client API (for renderers)

```java
// In your model's setupAnim, after super:
DreadAnimations.apply(this, state.entityId, state.ageInTicks, moving ? "stalk" : "stare");

// In your renderer's extractRenderState:
state.shadow = DreadLook.shadow(id);          // 0..1: tint the body toward black
state.silhouette = DreadLook.silhouette();    // true: draw the body pure black (Dread is drawing it over white)
state.corruption = DreadLook.corruption(id);  // 0..1: jitter echoes around the outline
```

Add your own clips with `DreadClips.register(name, AnimationDefinition)`; Blockbench exports this format.
See `HerobrineRenderer` in Left Behind for a full example.

## Settings (`config/dread.properties`)

- `reduceFlashing=false`: every flash becomes a slow fade, nothing strobes, no dropped frames.
- `cameraPull=true`: the stare turns your view toward him.
- `distortion=true`: the post effect (tears, colour split, grade). Off leaves only the overlays.
- `shake=1.0` (0 to 2), `volume=1.0` (0 to 2).

## Trying it

`/dread stare [who] [ticks]`, `/dread presence <0..1>`, `/dread bolt`, `/dread frames`, `/dread stop`,
`/dread animate <who> <clip>`, `/dread shadow <who> <ticks>`, `/dread vanish <who>` (operators).

Game test: `LB_QUICK=dread ./gradlew runClientGameTest` (with `LB_IRIS=iris.jar,sodium.jar` and
`DREAD_SHADER=/path/pack.zip` for a shader pack). Sounds are made by `tools/make_assets.py`.
