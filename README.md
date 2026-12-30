# Left Behind

A Minecraft horror mod for **Fabric, Minecraft 26.3**. This is *Left Behind 1*.

Original Steve is always around. He isn't a monster. He watches you, learns from you, talks to you and remembers you.
Herobrine is always one step ahead of both of you, and he knows exactly which memories to wake up.

## Download

`downloads/left-behind-1.4.0.jar`. Put it in your `mods` folder together with Fabric API.

Optional: `downloads/left-behind-claude-1.4.0.jar` lets Steve's AI brain use Claude (see **Steve's AI brain** below).
You don't need it for anything else.

## What's in it

### A story that moves forward

The world goes through four acts, each announced with a title card: **The One Who Stayed**, **Familiar Things**,
**The Observer** and **What Is Left**. The story moves on when you have spent time with Steve, talked to him,
helped him remember and lived through his memory breaches. It doesn't move on by itself just because days pass.

- **Steve's Journal**: Steve hands you a book the first time you talk. Use it (or `/steve journal`) to read everything
  the world has given up so far: 18 memories, 8 torn pages and a set of survival notes.
- **Torn pages**: pieces of an old diary. They are found inside relics, dropped by ghosts and left where Herobrine stood.
- **Relics**: things nobody built start appearing near you. A tree with no leaves and a sign. A starting house with a chest.
  A brick pyramid. Something at 0, 0. Bring Steve near one and he remembers.
- **36 advancements** in their own "Left Behind" tab track all of it.

### A Steve who talks (new in 0.3)

Steve speaks English, and you talk to him the way you talk to anyone: **type in chat**. No menus, no buttons.

- **You can hear him (new in 0.4).** Around 700 of his lines are recorded with a natural voice and real emotion:
  calm, warm, curious, sad, hushed at night, scared, panicking and angry. He takes a breath before he says something
  frightening and sighs before something sad. The voice comes from where he stands, and his words type out at the
  pace he says them. Herobrine speaks low and calm, as if from the back of a cave.
  The volume is the game's **Voice/Speech** slider. Lines built from what you tell him (your answers, words you teach him)
  are text only, and the recordings never say your name.

- **His words appear above his head**, typed out as he says them, and as a **subtitle just above your hotbar**
  when he is behind you or too far to read. What Herobrine says in your head shows up as grey subtitles.
- **Just type near him.** Within about 10 blocks he hears you if he can see you; once you are talking, 20 blocks is fine;
  say "Steve" and he hears you from 40. Slang and typos are fine ("u ok?", "wru doing", "helloooo").
- **He starts conversations himself.** He says hello when you come back, asks your name the first time you meet,
  and later asks you things: what you are afraid of, what you like to build, whether you dream, why you stay.
  He **remembers your answers** and brings them up again days later.
- **He always has an answer.** He knows how things are made and which creatures are trouble ("what is a blast furnace?"),
  and whatever else you say, he answers like somebody who's listening. You can also teach him a word: "a castle means a
  very big house", and he remembers it, and who taught him.
- **Ask him anything**: who he is, if he is real, about "him", about "the others", about this place, how he feels,
  what he remembers, what he thinks of you. Ask for a joke or a story. Over 60 subjects, and his answers change as the
  acts move on and as he trusts you more.
- **Ask him to do things**: "follow me", "stay here", "go where you want". He only follows people he trusts.
- **Hold something and right-click him** and he reacts to it: food, tools, flowers, music discs, a compass, bricks,
  a bed, TNT and about thirty other things. Gifts raise his trust. Right-clicking him with an empty hand gets his attention.
- **He comments on what you do**: mining, building, fighting, dying, sleeping, sneaking behind him, standing still too long,
  being on fire, the weather, the time of day. He keeps quiet about it while you are talking.
- Insult him and he remembers. Tell him to shut up and he will, for a while. Some things only "sorry" fixes.
- He still learns from you (chop enough trees and he starts chopping), still gets angry in stages if you hurt him,
  and defends players he trusts from monsters.
- Players without the mod on a server still get his words in chat.

### New: the ghost's eyes, and five more things he can do

- **The ghost has eyes of his own.** No more two white lamps on a face you can see through: there are two dark hollows, with
  cold light smouldering in them like embers, never quite even and never quite still, and nothing at all from behind. His face
  can be made out round them, with a shader pack too. The eyes in dark tunnels are the same ones now.
- When all of him is there his eyes are colder and tighter: white, not lamplight, and no ring round them.
- **He goes straight through you.** Walk up to the ghost and sometimes he doesn't leave: he draws back, and then he comes.
- **You are being watched.** In the dark, not often: eyes open between the trees, one pair after another, all round you.
- **He's behind you, isn't he?** You look at him and he isn't there any more. Then the ground trembles a little, and a shadow
  that isn't yours falls past your feet. Turn round and he turns with you. Turn round again.
- **`/attribute @s scale base set 7`.** He grows as tall as a hill, and where he puts his foot down the ground rolls at you, block
  by block. Jump over it.
- **`/tick freeze`.** Everything stops in the air, except you and him. Every time you look he is nearer. Walk.
- None of this can kill you: it hurts, and it leaves you at least half a heart.
- All of them are in `/leftbehind show`, which has 29 parts now: `through`, `eyes`, `back`, `giant` and `freeze` are their names.

### New in 1.4.0: he's behind you

- **You look back at him, and he isn't there any more.** Then the ground trembles a little and somebody's shadow falls past
  your feet from behind. Turn round and you only catch the edge of him, because he turns with you. Turn round again. It
  happens when he watches you from far off and you look back at him, when you walk up to him, and in a hunt when you have
  got a wall between you. It never hurts, and it's never twice in a row.
- **The ghost has a new face and new eyes.** Dark hollows with a cold light deep inside them, and no more lamps.
- **He goes straight through you**, as long as he is only a ghost. Step aside at the last moment and he misses.
- **You are being watched.** Eyes open in the dark all round you, and shut when you look at them.
- **The giant.** He writes himself as tall as a tower and stamps. The ground rolls towards you: jump over it.
- **Time stands still**, for everything but you and him. Walk, or he reaches you.
- All of it on command: `/leftbehind show back`, `through`, `eyes`, `giant`, `freeze`.

### New in 1.3.1: a fair Herobrine

- **His stare only has you if you look him in the face yourself.** When he comes for you he steps into the corner of your
  view (in a narrow tunnel, straight ahead), and the screen says "Don't look at his eyes." You have about a second before
  looking counts. Look past him, turn away or get a wall in between and nothing pulls at you. Sweeping past his face while
  you look around isn't looking at it.
- **From far off it counts too.** If you look right at him while he's looking at you, with a spyglass, a zoom or in third
  person, he stares back from where he stands, up to 72 blocks away.
- **The first time, he lets you live and he leaves.** It costs half of what you have. The second time it kills.
- **What he writes can't kill you.** Lightning, the storm and the splitting ground hurt, but they leave you half a heart.
  Only his stare and his touch end you.
- **You're told when he's near, also when you're alone.** Steve says it when he's with you. When he isn't, it's on the screen:
  "He's following you.", "He's close.", "He's coming for you.", and what to do about it.

### New in 1.3.0: one thing at a time

- **Every place and every big event waits for its turn.** The Pillars, the Hallway, the Lamp House, the Obsidian Box, the
  old relics, Steve's evening on the hill, his sleepwalk and his first three bad nights stand in one line. The next one only
  comes when the last one has happened, and some quiet minutes after that. The small things go on in between: the steps, the
  haunts, the presence, Herobrine far off. While you are at a place, they leave it alone.
- **Signs before it comes.** A sound a long way off, something small on the ground that wasn't there yesterday, a sentence
  from Steve that he can't explain. The journal writes down what you saw, not what it means.
- **Not found? It moves.** If nobody goes there, Steve looks that way, the journal says which direction, and after a while
  it is gone from there (the ground is as it was) and stands nearer to you.
- **Four puzzles, made of the game's own redstone:**
  - *The Pillars*: a book on a lectern asks how many. As many lights burn as the page says. Seven is right until it isn't.
  - *The Hallway*: an iron door at the end wants to hear a sentence, and there is a button for every word. Each wrong one
    costs a light, the one furthest behind you first.
  - *The Lamp House* (new): a line of redstone that doesn't reach its lamp. Mend it with what's in the chest. Somebody will
    see the light.
  - *The Obsidian Box*: it knocks. You can knock back. Nobody says you should.
  - Stuck? Ask Steve what to do while you stand at it. He starts with a hint and gets plainer each time you ask.
- **The older relics have their own moment now** when you find them: the tree, the house, the pyramid, the middle, the
  glass pillar.
- **Steve gets out of more places.** Shut in a flooded shaft he holds still in the water while he digs and goes out through
  the side, and at a cliff or a gap with nothing to build with he digs stairs or climbs down instead of standing there.
- **Steve in your boat.** He has his own seat now, behind you and at your height (he used to sit inside you). Get in near him
  and he gets in too, with empty hands; get out and he gets out. Tell him to stay and you go alone. An empty boat no longer
  picks him up, and Herobrine neither.
- `/leftbehind order` says what's going on and what's next, `/leftbehind order next` skips the waiting.

### New in 1.3.0: everything Herobrine can do, on command

- **`/leftbehind show`** (operators) brings him out and plays all of his effects, one after another, with the name of each
  at the top of the screen and what to do about it above the hotbar. It takes about five minutes.
- `/leftbehind show next` goes on to the next one, `/leftbehind show stop` ends it, and `/leftbehind show storm` (or any other
  name, press Tab for the list) plays only that one.
- He is only acting. You can't be hurt while he does, in survival either; the story doesn't count it as a visit; and
  afterwards your torches, your eyes and your place are what they were. It looks best in the dark.
- Fixed on the way: his "midnight" sometimes changed nothing, and could leave your sky at the wrong hour until you slept.
- In creative you now see his hits as well (the glass breaks, the ground throws you). They still cost nothing.

### Fixed in 1.2.1: his hands and his eyes

- **His hands follow your rules.** He breaks, places and uses only what he could reach from where he stands with nothing in
  between. For coal under another block he digs that one away first. For something behind a window he walks round.
- **He knows only what he has seen.** No more ore from under the floor. What he passes and leaves in a wall he remembers, and
  he goes back for it when somebody needs it. Ask for something that isn't in sight and he has a look round first.
- **His eyes are on what he's looking at.** The block he's working on, you, a sheep that walks by. They get there first, his
  head comes after, and then his shoulders. With you he looks aside for a moment now and then, and while he works he looks
  up at you.
- **He goes when you ask.** After "get me coal" he used to stand there looking at you for up to 20 seconds.
- **He keeps the ground under his feet.** He doesn't mine the block he stands on when there's a cave under it, he leans out
  over the edge to place the next block of a bridge, and he no longer locks himself in with a step behind his own door.

### What's new in 1.2: a Steve who doesn't narrate

He used to say about six things a minute while you played. Now he does his work without telling you about it, and most of
the time he's just there.

- **He's quiet, and then he says something.** Four to nine minutes go by between two remarks. A warning comes at once, and
  only for something you haven't seen: behind you, not in front of you. The story still gets its words.
- **Once.** He remembers every line he has said. A thing gets its remark when you're both standing in front of it, and after
  that a nod, or a look, or nothing.
- **He's dry about it.** Around a hundred new lines, some of them dark. You'll hear them when you die, when you fall, when
  you've dug straight down, and when a creeper has made a window.
- **He looks at what you're holding, and into your chest while it's open.** He has opinions about hoes made of diamonds. He
  also remembers what was in there: ask "where are my diamonds?" and he'll tell you.
- **He listens to music.** Put a disc on and he comes to know it: he has heard "cat" and "13" before, anything newer is new to
  him, and he tells you to leave it on. Once he knows a disc, he dances to it a little, in time with it, until he notices you
  watching.
- **A new voice.** Warm, tired and dry, a man in his late forties. All 2,241 of his lines are recorded again.
- **A face.** He looks at you, blinks, smiles, frowns and moves his lips to what he says, and he talks with his hands.
- Tell him "you talk too much" and he'll talk even less. "You're so quiet" gives him permission. "What song is
  this?" works while a disc plays. Asking him to sing doesn't.

### Also new in 1.2: Herobrine's own voice

- **Herobrine has a voice of his own.** A deep Danish man who never raises his voice: slow, exact and threatening, and no
  echo. He is made up, not a copy of anybody. All 288 of his lines are recorded again, and you can hear him from far off.
  Everything else gets quieter while he talks.
- **What he does looks real.** Lightning, frost, broken glass and storm clouds come from photographs, fire and smoke from
  simulations. Lightning crawls over the ground before it strikes.
- **Three new commands.** `/weather thunder`: he looks down out of the sky and lightning walks about you, and the ground glows
  before each strike. `/fill`: the ground splits from his feet to yours and then opens, so step to the side. `/rotate`: if
  you won't look at him, he turns your head.
- **More of him.** Pieces of the ground hang round him while he writes. When all of him moves, he goes through a rip in the
  air. When he gets you, your view breaks like a window. Mist and frost come with his ghost, ash with the real one. Lose him
  under the open sky, and the clouds draw together into a head with two eyes.
- **Caves sound different.** The game's cave noises are replaced by 20 of the mod's own.

### What's new in 1.1: Steve knows today's world

Steve is the first one, from the beta days. Most of Minecraft came after him, but he has had a good look at it since.
None of this needs an AI key; with one, the AI knows the same things.

- **He knows which Minecraft this is.** "What version is this?", "what's new?", "do you remember 1.13?", "when was the
  creaking added?", "what was it like in the old days?", "do you miss it?". He knows all updates from beta to today, and
  which one every block, item and creature came with (about 1,900 of them, worked out from Mojang's own releases).
- **"What is this?"** Look at something or hold it up and ask. He tells you what it is, what to do with it and since when
  it's been around. If he can make it, he says what it takes.
- **He knows you have mods.** "Which mods do I have?", "which mod is this from?", "do you like the waystones?". He knows
  about 50 mods by name, works out what kind of thing the others are, and names the mod behind any block, item, creature,
  place or land that isn't Minecraft's own.
- **He deals with what mods change.** Tools, weapons, armour, food, ores and wood from other mods are judged by what they
  do, so he uses them, mines them, saws them into planks and doesn't eat what would make him sick. If a mod changed a
  recipe or needs its own workbench, he tells you.
- **He learns new rules by watching.** Cut one log and the whole tree comes down? He stares, and from then on it works for
  him too. The same with ore veins. If you take the mod out, he goes back to one block at a time.
- **He notices new things by himself**, once each and with long pauses: the first bee, the first sulfur cave, the first
  creature from one of your mods.
- **He sees the light.** Turn shaders on or off (Iris) and he says something about it. He knows **Hollowlight** by name, and
  while shaders are on he looks at things he never had: puddles, sunsets on a wall, how far a torch really reaches.
- **"Where is Steve?" is on Y now.** It was on K, and K is Iris' own key for turning shaders on and off.
- **Fixed:** he took copper tools and armour for iron ones, so with a copper pickaxe he went for gold and diamonds he
  couldn't get, and never made iron. New stone (sulfur, cinnabar) counts as ground now, so he can dig through it.
- **Fixed:** told to stay and then asked to get something, he said yes and went on standing there. Now he goes.
- **Fixed:** when you're badly hurt he brings you food right away, instead of finishing what he was saying first.
- **Fixed:** he doesn't stand there wanting a fight he can't get to, he doesn't close the roof around his own head any more,
  and his front door faces open ground, not a tree. Shut in under water he digs himself out in seconds. If you spend the
  night up in a tree, he makes his fire under it.
- About 360 new lines, all recorded in his voice.

### What's new in 1.0.1: Steve's nights

- **He keeps working when you're not next to him.** An old mistake (since 0.6): at the trust you start with, he did
  nothing at all as soon as you were more than 21 blocks away. He just stood there. Now he works anywhere within 48
  blocks of you, and what he's building he finishes even if you go for a walk.
- **He builds on hills, and in forests.** Steve only ever built his house on flat ground, and where there was none he gave up on it for
  good. Now he levels a slope: he digs into the high side, puts a stone foundation under the low side and puts the door
  where you can walk up to it. Trees in the way come down first. The same when you ask him for a shelter or a base.
- **He makes a fire.** When it gets dark and he has no house to go to, he makes a campfire near you and sits by it,
  or by yours.
- **He finishes what he builds.** He stays at the site instead of walking over to you between two blocks, skips a block he
  can't reach instead of getting stuck on it, and takes his scaffolding down at the end. He keeps his own doorway clear,
  so he can't wall himself in any more.
- **He builds with the wood he has.** He saws all the logs he needs in one go instead of one at a time, mixes woods if he
  has to, and makes his door from them. It was always an oak door before, so in a birch or spruce forest he never finished.
- **He gets down from anything.** With no blocks in his pockets he could be stuck on a treetop or a ledge for good. Now he
  jumps if it isn't far, climbs down through the tree, or digs up a bit of ground and builds with that. And he doesn't
  turn up in treetops any more.
- **He comes back up from the mine.** Two things could keep him down there: ankle-deep running water, which he took for a
  dangerous current, and a calm creeper in his tunnel, which he kept running from. Now he wades through the one and walks
  past the other. If it stays right in his way, he hits it and jumps back until it's gone. A hissing one he still runs from.
- **He doesn't drown under a roof.** Under water with stone or earth over his head, he only swam against it. Now he digs
  up through it, and if fighting the water gets him nowhere, he builds or digs his way out instead.
- **Fixed:** "no, stay up here" when he wants to go mining always counts. If he had just asked you something, like your
  favourite food, he took it as the answer to that, and left.
- **Fixed:** when you were suddenly far away (a teleport, a respawn, an elytra), he could run back the way he came for a
  few seconds before he turned round and came after you.
- **Fixed:** he didn't count grass as ground. So he never showed you the view from a grassy hill, and if you dug up grass
  near him in the days after a crossing, he thought you broke something of his.

### What's new in 1.0: the last fight

Stand with Steve at the middle, and Herobrine won't have it.

1. **He has everything.** His commands, his stare, and nothing hurts him. But he took all of it from Steve, and there's a
   piece of what Steve used to be in the house, the tree, the bridge and the roses. Get to the four lights and stay a
   moment at each. The people they belonged to tell Steve what he could do once, and Steve throws Herobrine off you when
   he gets too close.
2. **Steve remembers**, and writes one word: `/deop Herobrine`.
3. **Now he's a player**, like you, only smarter and stronger. He circles, he times his hits with his jumps, he raises
   his shield when you're about to swing and takes an axe to yours. He shoots where you're going to be, throws pearls,
   backs off to eat a golden apple (hit him and he drops it), builds up after you and digs through what's in his way.
   He never cheats: everything he does can be seen coming.

You can't lose the world in this fight. If you go down, Steve gets you up again, and it costs you something. If you came
with empty hands, he writes you a sword.

For testing: `/leftbehind chapter set last`, `/leftbehind crossing start`, `/leftbehind finale start`, walk to the middle,
`/leftbehind finale choose stand`, and then `/leftbehind finale fight pieces`, `duel` or `win` to skip ahead.

### What's new in 0.9.9: real voices, and what he is

**Everybody has a new voice, except him.** Steve, Rana, Black Steve, Beast Boy, the Cartographer and Alex were all
recorded again, about 1,860 lines, and they talk like people do: short sentences run together, nobody announces
anything, nobody acts. Herobrine keeps his voice and gets new lines. The voices were designed from written
descriptions, so nobody's real voice was copied.

**Herobrine is a ghost, until he isn't.**
- As long as he's in the obsidian prison, what you meet in your world is only a ghost of him, half as strong as he is.
- Once he's out, or in the World That Left Behind, he is himself: he has his commands, and he can kill with a look.
- Steve and the journal say what he is as you find it out. Ask Steve "what is he?" or "how do we beat him?".

### What's new in 0.9.8: things happen for a reason

- **How much he has noticed you.** Herobrine's interest in you is one meter now, and the journal shows it. It climbs when
  you're out alone at night, underground without a light, when you stare at him, say his name or open his box. It falls when
  you stay near Steve, keep a light on and sleep. While it's low he leaves you alone. As it climbs, things start to happen,
  closer and more often. When it's full, he comes himself: early in the story to show you what he is, later to hunt you.
- **What happens fits what you did.** Walk alone in the dark and something walks behind you. Build a lot and the world
  flickers. Talk out loud and your words turn up on a sign. Go home and your door opens.
- **It always goes quiet first.** The wind, the animals and the music drop away for a few seconds before anything happens.
- **You can do something about it.** Turn round and the footsteps stop. Look where the animals are looking and he goes.
  Shut the door yourself, break the sign, put a block down when the world flickers, and don't follow Steve's voice when Steve
  isn't there. Do the right thing and he loses interest. Do the wrong thing and he gets closer.
- **A simpler journal.** It opens on one page: what to do next, how Steve is, and how close Herobrine is, why, and what helps.
  "What happened" lists each day in plain words, with the reason and what you did about it. "What to do when..." fills in as
  you learn. Chapters with nothing in them aren't shown.

### What's new in 0.9.7: he isn't a picture any more

- **When he's had enough of you.** His meter fills, and he's standing a few steps in front of you. A drone swells, he
  screeches, your view is pulled onto him, and lightning strikes around him: each strike blinds everything white except
  his dark shape and his eyes. He comes for you when it stops.
- **When he reaches you**: face to face, his hand coming up. It isn't instant any more, and a pearl or a friend can still
  get you out of it.
- **Somebody walks behind you in the tunnels.** After a few minutes underground you hear steps a long way back, the way you
  came. He walks when you walk, and takes one more step after you stop. Then the torches you left go out one by one, coming
  towards you, and he's standing where the light ends. **Turn round and walk at him** before that and he goes. (Only you see
  it. Your torches are never really out.)
- **He moves.** He stalks, lunges, tilts and snaps his head, and when he leaves, his neck cracks and he smears away.
- **111 new lines for him**, about what you're doing right now: digging, building, holding a map, bleeding, standing still
  too long. He doesn't repeat himself.
- The flashes of static and eyes on the screen are gone. The picture itself stutters and tears instead.
- These effects come from **Dread**, our own animation and effects library. It's inside the jar, so there's nothing extra to
  install. Sensitive to bright flashes? Set `reduceFlashing=true` in
  `config/dread.properties` and every flash becomes a slow fade.

### What's new in 0.9.6: Steve doesn't get lost

- **He's never just gone.** Go down a mine and he comes down after you. Walk off and he drops what he was doing and comes
  along. If he can't find a way, he turns up close by, out of your sight, on ground you can walk to.
- **You can always tell where he is.** Press **Y** ("Where is Steve?" in Controls; it was K before 1.1), or type "steve where are you" from any
  distance: "Steve is digging for iron, 40 blocks north, below you." The game also tells you when he goes off somewhere,
  when he's hurt and when he's on his way back. Crouch and press Y, or type "steve come here", and he comes.
- **The world can't kill him.** In the overworld a creeper or a fall puts him down instead. Stand beside him and he gets up
  in a few seconds, faster if you give him food. Leave him and he gets up on his own in under a minute, and comes to find
  you. Only a player can kill him, and then he's back the next morning.
- **He does what you're doing.** Chop, and he takes the next tree and gives you half the wood. Mine, and he digs the ore
  beside yours. Build, and he hands you more of the block you're using. Fight, and he fights the same thing.
- **He helps sooner.** He follows you and fights beside you almost from the start, not only once he trusts you.
- **After a crossing** he wants to be alone for 5 to 11 minutes, not 9 to 18.
- **He always has an answer** and never says he doesn't have a word for something. None of this needs an AI key.

### What's new in 0.9.5: the journal is a book

- **A real journal.** `/steve journal`, the journal item, or the **J** key (rebind it in Controls) now opens a
  leather-bound book instead of plain windows. The chapters are down the left page: where things stand, Steve's own
  progress, and each part of the journal with how much of it you've found. Sections you haven't found anything for yet
  stay hidden.
- **Read it like a book.** Whatever you open is written on the right-hand page, one page at a time: turn pages with the
  arrows under the text, the mouse wheel, or the arrow keys. Backspace goes back to the list.
- **What's new is marked.** Entries found since you last opened the journal carry a red mark, and each chapter shows how
  many are new. Reading one clears its mark. A torn page you pick up opens straight to what's written on it.

### What's new in 0.9.4: places that behave

A pass over the places nobody built and the things that happen to you, fixing what was wrong with them:

- **They stay off your things.** The Pillars, the Obsidian Box, the old house and the others no longer appear on top
  of your base, Steve's house, or each other. The Hallway won't dig its way through your mine or cellar.
- **Pillars stand on the ground**, not on top of a tree trunk.
- **The sleepwalk** leaves what Steve was led to on the ground when he can't dig (with mob griefing off), instead of
  inside the dirt.
- **The hill** no longer gives up the moment Steve arrives after a long walk, and neither scene starts in the middle of
  hide and seek, a sunset, or while he's getting over a crossing.
- **Haunts that don't hurt:** your door still creaks open by itself, but now it swings shut again a little later
  instead of letting the night in. When the world "forgets" what you built, your floor stays under your feet.
- **After a crossing** Steve stays where he went to sit. He no longer leaves to come looking for you, or turns up next
  to you, if you go far away.

### What's new in 0.9.3: something in the trees

- **A presence you never find.** Something keeps pace with you. It is strongest in thick trees, in the dark,
  underground and when Steve is far away, and each act lets it come a little closer. You hear it as a low drone
  under everything, and the edges of the screen slowly darken.
- **The woods aren't empty.** A twig snaps behind you. A tree off to the side shakes and drops its leaves as if
  something went through it. Footsteps keep time with yours. Something hums one low note close by. A shape passes the corner
  of your eye. Late in the story, a figure stands between the trees, and is gone the moment you look straight at it.
  If Steve is with you, he heard it too.
- **A chase you can survive.** When Herobrine hunts you, your heartbeat speeds up as he gets closer and you hear his
  steps. Break his line of sight and he runs to where he last saw you, then searches. Keep still or crouch (he hears
  you move when he's close), stay out of sight for about twenty seconds, and he loses you.

### What's new in 0.9.2: doing things together

Steve starts things with you now, not just near you.

- **"Come see."** When he finds something he comes and gets you and leads the way: his house the first time, ore
  showing in a wall, a baby animal, a high place with a view. If you fall behind he stops and waits. Ask him
  "show me something" any time.
- **Hide and seek.** Once you know each other he asks to play. Say yes (or "let's play hide and seek") and he runs off
  and crouches somewhere you can't see him. Find him. Later in the story, he may not be the only one hiding.
- **Sunsets.** At dusk he asks you to sit with him, sits facing the sun and tells you something he remembers.
  "Sit with me" works any time.
- **He looks out for you.** Low on health or hungry, he brings you food. Out in the dark with no torches, he gives you
  some. Things he gives you go straight into your hands when you're close.

### What's new in 0.9.1: his own house

- **One house, kept.** Steve picks one spot for his house and remembers it. If the build gets cut short he comes back
  to the same spot and carries on. If the house gets broken he mends it where it stands. He never starts a second one.
- **He lives in it.** At night, when you're close by, he walks home and sleeps in his own bed, and gets up in the
  morning. Ask him "where do you live?" or "why do you have a house?". "Go home" sends him there for a while.
- **Trips he explains.** He no longer vanishes underground out of nowhere. He says what he needs and why, offers to
  take you, and waits a moment. Say "no" and he stays up top until tomorrow. Trips he chose himself end at dusk.
- **No more snapping to you.** If you wander off he walks after you, the whole way. If he's busy (building, mining,
  at home, told to stay) he carries on and comes when he's done. He only appears beside you if you go very far, or
  his part of the world stops running for a long while.

### What's new in 0.9: what is left

The story has an end now. Six of them.

- **Eight crossings, one story.** From the second crossing on, each one has a purpose, shown as you wake up in the
  House of Four: find Rana, then Black Steve, then Beast Boy, then the Cartographer, then something in Hell, then a
  crossing that doesn't end where it should, then the last one. The journal lists them under **The crossings**, with
  what each one taught you. Rana's crossing ends Act II, the false awakening ends Act III.
- **The Last House.** The first time you fall asleep for a crossing, the dream quietly keeps a copy of the room around
  your bed. In the sixth crossing you find it standing in Hell. Every block of it.
- **The False Awakening.** The seventh crossing ends and you wake up at home. Steve sits outside in the sun, happy. Then
  the sun doesn't move. The land past the hill is new, the compass spins, and behind your own front door there's a
  hallway that goes on too far. Get out through it together, or wait until he lets you go (that costs).
- **The Middle.** The last crossing goes to where the walls cross. He is waiting there, and so are the people he kept.
  Pieces of the old world grow out of the ground while he explains why. Then Steve turns to you, says what is between
  you (a rose, a kept promise, the lake, your name), and you answer. A window you can't close asks: stand with Steve,
  take some of what he carries, walk away, or help him end it. You can also just type your answer.
- **The endings.** **Tomorrow** (the true ending: he chooses to see what happens tomorrow, and the next morning someone
  walks up from the hill: Alex), **Before the Seed** (the secret one: all eight torn pages, and the last page's
  question taught to Steve before the end), **It's All a Dream** (he can't get there this time, and everything begins
  again; one thing gets through), **One With Him** (you carry some of it, and sometimes you remember things that aren't
  yours), **Left Behind** (you walk away; he waits), and **Nothing Left** (his ending). Whether standing with him
  reaches Tomorrow depends on everything you did together, not on one answer.
- **Nothing Left never deletes anything.** The world comes apart on your screen only. The save is untouched, and the
  host (or an operator) brings it back with `/steve restore`.
- **After Tomorrow** the world is quiet: no more haunting, no more Herobrine. Alex stays near Steve, and doesn't ask
  him about before.
- Six new pieces of music, Alex's own voice, 97 new voiced lines, credits for each ending, and new advancements.

### What's new in 0.8.4: aftermath

Coming back is not the end of a crossing. Steve remembers what happened in there, and it takes him a while.

- **After every crossing**, good or bad, Steve withdraws. He goes somewhere quiet (by a fire you lit near his house,
  or by water) and sits. He won't work, won't follow, won't make conversation. It lasts about a third to two thirds of a
  day depending on how bad it was: **mild** if you all came back safe, **severe** if he saw one of them possessed, saw
  someone die, died himself or woke up alone, **critical** if Herobrine got within a few steps. There's no timer on
  screen. He shows it: first he wants to be left alone, then he keeps checking that you're still there, then he's
  ready to talk about it.
- **What helps** (each once per player, and he remembers who): sitting near him quietly, mending his house, one of
  Rana's roses, sharing a meal, telling him it's okay once he's ready to hear it, someone who trusts him a lot keeping
  him company. **What doesn't**: pushing him to talk (he gets up and goes farther away), breaking his things, asking
  him to sleep again straight away.
- **"You'll still be here, right?"** is now a promise. Be there when he wakes up and he never forgets it. Leave first,
  and he says your words back to you.
- **"You came back"**: after a bad crossing he goes to a lake. Find him there and he tells you about it, the way only
  he can (it depends on who you lost, or nearly lost), and asks you to stay a little longer. Stay with him, or walk
  away. He remembers which.
- **The journal** has a new page at the top, **Before the next crossing**: whether Steve is ready (and if not, why),
  what you're carrying (food, bandages, light, a weapon, armour, the bell or the compass), who is waiting in there, and
  the rules of the Last Crossing.
- **The Last Crossing**: your wounds no longer close on their own near a witness while he has them, or while Herobrine
  hunts you in there.
- 108 new voiced lines and a new piece of music, "After the Crossing".

### What's new in 0.8.3: the witnesses

The four who lived in the House of Four are still here. They remember what happened to Steve, and Herobrine doesn't
want you to hear it.

- **One witness a crossing**, from the second crossing on, in order: **Rana** in her garden, **Black Steve** on the
  Unfinished Bridge, **Beast Boy** up the Lookout, **the Cartographer** in the Hall of Maps. Bring Steve. With him
  there, they tell him what he forgot, in their own voices, and give you something:
  **Keepsake Locket**, **Black Steve's Hammer**, **Field Map**, a **Strip of Canvas**.
- **Then Herobrine takes them.** Each one is a different fight:
  - **Rana** goes for Steve. Hold out the locket or one of her roses, with Steve close, and she comes back.
  - **Black Steve** breaks the bridge's three supports one by one. Mend them with his hammer, keep them standing and he
    lets go. Hit him from the front and his guard takes it.
  - **Beast Boy** only moves when you're not looking, and calls to you in voices you know. Catch him in your sight and
    hold it, three times, and he lets go.
  - **The Cartographer** seals the hall and keeps redrawing the maps. Put the four maps back in order.
- **Or beat them down.** They fall to their knees for a little while: hold them on a lead, with Steve close, and
  they're restrained. Kill them instead and they're gone for good. Steve won't forget who did it, Herobrine gets
  stronger, and their strip of the canvas tears.
- **The Torn Canvas** in the House of Four: the painting of the four of them on the roof, with Steve. Each witness you
  saved puts a strip back. Steve's own strip you have to carry there yourself.
- **Seeing things**: once you've met any of them, you start seeing them standing out in the open, and hearing them call
  from behind you. Steve notices you staring.
- A new journal section, **What They Told**, 143 new voiced lines (four new voices), and two pieces of music:
  "Don't Close Your Eyes" and "The Rose She Left".

### What's new in 0.8.2: the forgotten world

The World That Left Behind is no longer empty. Somebody lived here.

- **Places to find**, each with what Steve says the first time you find it together and a journal page:
  - Paradise: **Rana's Garden** (and what is under it), **the Empty Well**, **the Forgotten Farm**, **the Quiet Lake**.
  - The Woods: **the Lookout**, **the Wayfarer's Shelter** (rest there; he leaves you alone while the afternoon lasts),
    **the Silent Camp** (not theirs), **Amberwing Hollows**, and three Bramblefox dens.
  - Hell: **the Abandoned Mine** (listen before you go down) and **the Sealed Foundation**.
  - The Floating Remains: **the Unfinished Bridge**, **the Buried Workshop** and **the Hall of Maps**.
  - A **Stone Circle** in three regions and a **Boundary Tower** in every corner.
- **Eight creatures**, with their own models, animations and sounds, and all of them feel him coming before you do:
  - **Mossback**, a mossy little deer that walks the old paths between safe places. Follow one.
  - **Stoneback**, a cobblestone tortoise that digs up what was buried near old buildings.
  - **Amberwing**, moths that drift towards the way out when it opens.
  - **Bramblefox**, which steals dropped things and keeps them in its den.
  - **Cairn**, a ruin that stands up when you disturb what it guards. Watch its arms and don't stand still.
  - **Burrower**, which comes up from under loose ground when you make noise.
  - **Thornboar**, which warns you once and then charges.
  - **Hollow Owl**, which drops on you when you cross the islands in the open.
- **When Herobrine comes**, the world notices first: the animals leave, the moths come down and go dark, the Cairn sits
  back down, the birds stop, then the wind, and the last thing you hear is Steve breathing. Torches near him go out.
  Amber light holds.
- **New things**:
  - **Amber Lantern**: a lantern with a honeycomb; it stays lit when he's near.
  - **Old Gear**: fits a **seized lock**, and the whole door turns.
  - **Woven Bandage**: two string and wheat; heals you, or Steve if you give it to him.
  - **Surveyor's Chalk**: marks on the ground that point the way you were facing.
  - **Blank Music Disc**: take it to the Quiet Lake with Steve and stand with him on the dock.
- **Lore books** in the chests, old maps on the walls, region music for each quarter and a piece for Rana's Garden,
  52 new voiced lines and 2 new memories.
- **If you already crossed in 0.8.1**, the dream is regrown once with the new places in it (the old one is moved aside
  to `dimensions/leftbehind/world_that_left_behind_before_v2` in your world folder, nothing is deleted).

### What's new in 0.8.1: the first crossing

When Steve sleeps, he goes somewhere. Now you can go with him.

- **Ask him to sleep** in chat ("can you sleep?", "let's go to sleep", "take me to the dream"). He only agrees from
  Act II, at night, when he trusts you, once something from the old world has turned up, and not too soon after the last
  time. If he says no, he says why.
- **Lie down in a bed under a roof.** He takes the bed next to yours, says what he says, and asks *"You'll still be here,
  right?"*. Answer him. Everyone asleep near him goes too.
- **The World That Left Behind** is a real dimension, the same in every world: a finite square cut into four by the
  **Crossing Walls**, black walls that meet at 0, 0. **Paradise** (the days they had), **The Woods**, **Hell** (red sky,
  ash, lava for water) and **The Floating Remains** (islands, nothing alive). An old washed-out sky and a haze over everything.
- **The House of Four**: you wake up inside, four beds, a red door. **The Foundation Pyramid** to the south-east.
  **Rana's roses** along the paths between them, and the **Old Rose**, the flower the world had before the poppy.
- **The afternoon doesn't last.** After a few minutes the light starts to go, one breach in the walls wakes up, and that
  is the way home. It only lets you through **with Steve**. Then it's night in there, and he is looking for you.
- **Return Bell** and **Faded Compass** (in the house): the bell rings towards the way out and calls Steve to you; the
  compass points at the open breach, or at the next place you haven't found. Out here its needle only spins.
- **The Last Crossing rules**: no respawning in there. Die and you wake up in your bed, out of this crossing. If Steve dies,
  the crossing fails: he wakes up missing something, trusts you less, and Herobrine gets stronger. With
  `/leftbehind settings hardcore true` his death in there is permanent. Leave him in there alone and he remembers.
- New music for the dream, 4 new sounds, new voiced lines, 6 journal entries and an advancement.

### What's new in 0.8

- **Steve plays the game for himself.** He no longer runs out of things to do. He works up a ladder of goals the way a
  player does: stone tools, a furnace, food (he hunts and cooks), torches, an iron pickaxe and sword, a bed, a house of
  his own near yours, a shield, a full set of iron armour, then a diamond pickaxe, a diamond sword and diamond armour, and
  after that he goes treasure hunting for you. He works about twice as fast as a player.
- **He goes mining.** When he needs iron, coal or diamonds he finds a spot away from your house, digs a staircase down
  (never straight down), tunnels at the right depth, mines the ores he sees in the walls, lights the way with torches,
  and comes back up the same stairs to tell you what he found. He turns back when he's hurt, full, too far from you, or
  when lava and water are in the way.
- **He wears what he makes.** Armour shows on him, a shield goes in his other hand, and he fights back against monsters
  with his best sword. If he dies or wanders off, he comes back with his things.
- **He never gets stranded.** If you go far away he catches up, even from underground, and if one goal goes nowhere (an
  animal he can't catch, a furnace he can't reach) he puts it aside and does the next thing. A bug that could leave
  him standing still after he came back (after dying, or when you reloaded the world) is fixed, and he climbs ladders
  straight up instead of sliding off the side.
- **Ask him what he's doing** and he tells you his real plan ("Iron armour. A whole set. It takes a lot of iron, so I'm
  digging for it."). "What are you wearing?" and "how strong are you?" work too, and the journal shows his own progress.
- **Optional: a real AI brain** (below). Without it everything above still works; with it, what he says comes from a
  real AI that knows the story, what's going on and what you've told him, and turns your requests into actions.

### Steve's AI brain (optional)

With an API key, a real AI answers for Steve when you talk to him: anything you say gets an answer that fits, and
requests like "go get diamonds", "make me an iron sword" or "remember that I hate creepers" become actions his survival
code carries out. The story, the scares and Herobrine stay written; the AI only speaks for Steve. If the AI doesn't
answer (no internet, a wrong key, too many requests), his built-in talk answers instead.

1. Start the game once with the mod. It writes `config/leftbehind-ai.json` in your `.minecraft` folder.
2. Get a key and fill in the file:

   | `provider` | Key from | Cost |
   |---|---|---|
   | `gemini` | [aistudio.google.com](https://aistudio.google.com) (Google account, "Get API key") | Free tier |
   | `claude` | [console.anthropic.com](https://console.anthropic.com) (also put the `left-behind-claude` jar of the same version in `mods`) | Paid |
   | `openai` | [platform.openai.com](https://platform.openai.com) (a ChatGPT Plus subscription doesn't include this) | Paid |
   | `openrouter` | [openrouter.ai](https://openrouter.ai) | Some free models |
   | `ollama` | No key: install [Ollama](https://ollama.com) and run a model on your own PC | Free |
   | `custom` | Any OpenAI-compatible server: set `base_url` too | |

   ```json
   {
     "provider": "gemini",
     "api_key": "paste your key here",
     "model": "",
     "base_url": "",
     "max_requests_per_minute": 12
   }
   ```

   Leave `model` empty for the default. For OpenAI that is `gpt-6.1-terra`; `gpt-6-luna` costs a tenth of it and answers
   more simply (on OpenRouter: `openai/gpt-6.1-terra` and `openai/gpt-6-luna`). Instead of the file you can also set
   the key in the `LEFTBEHIND_AI_KEY` environment variable.
3. In game, type `/steveai reload`, then `/steveai test`. `/steveai` shows whether it's on and the last problem, if any.

Your key stays on your computer. It is only sent to the provider you picked, never shown in chat or logs. Don't share
the file, and don't post screenshots of it.

### What's new in 0.7

- **Steve gets around like a player.** He swims (head up, kicking, diving after you), climbs ladders and vines, opens
  trapdoors over his head, opens and closes fence gates and doors, and when there is no path he makes one: he pillars
  up under himself, digs stairs down (never straight down), clears a two-high tunnel and bridges gaps crouching at the
  edge. He won't dig through bedrock, lava, water, or anybody's walls.
- **He watches out for himself.** He notices flowing water that would carry him over an edge, drops, lava, fire, a
  hissing creeper and running out of air, and gets clear before it happens. He eats when he's hurt and heals slowly.
- **No more crafting tables everywhere.** He carries his own table and furnace, puts them down when he needs them, and
  picks them back up when you move on.
- **He uses the world.** Chests (he stores what he doesn't need and doesn't take yours), ripe crops (harvests and
  replants), signs (reads them out), beds (sleeps when you sleep), note blocks (plays a tune he half remembers), bells,
  levers, buttons, doors, barrels, cakes, furnaces, lecterns, jukeboxes, flowers (picks one for you), and has something to
  say about nearly every other block.
- **He builds.** Say "build us a shelter" or "we need a real base": he finds flat ground, levels it, and builds walls,
  windows, a roof, a door facing you and torches inside, with the same blocks you build with. When it's getting dark and
  you have nowhere to go, he offers.
- **He understands more.** Reminders ("remind me to..."), plans ("what should we do?", "first we need a real base"), and
  when he doesn't get something he says what he can do instead of "say it simpler". "Follow me" gets him moving at once
  (he used to stand there talking for twenty seconds), and telling him to do something is never mistaken for the answer
  to a question he just asked you.
- **The story explains itself.** Every time something happens (a glimpse, the pillars, a ghost, a lost night) it is
  written down with the day, and the next time Steve is near you and calm he tells you what it was. The journal opens on
  **Where things stand**: the act you're in and what it means, how Steve is, what has happened lately, and a checklist of
  what moves the story on. When an act begins, chat says what it means.
- **New things happen to you**, one at a time with long gaps: your footsteps one step behind you, everything you built
  flickering out of the world for a second, Steve's voice saying old things from the dark, another Steve standing far
  away, every animal staring at the same empty spot, a sign with your own words on it, a few seconds of lost time, and
  your door opening by itself.
- **Sounds from the story instead of the usual horror drone**: Steve's tune on a far note block, the same tune played
  back wrong, a music box running down, knocks counting to seven and then eight, someone placing blocks or digging
  straight down out of sight, Steve humming, the tones of an old seed, the world resetting, a door opening slowly.
  27 new sound files, a new "presence" sound, and 184 new voiced lines for Steve.

### What's new in 0.6

- **Steve does his part.** He plays like a player now instead of carrying a wooden axe around. He chops trees, makes
  planks, a crafting table, sticks and a wooden pickaxe, digs stone for stone tools, finds iron, builds and lights a
  furnace, smelts, makes an iron pickaxe, mines coal and lights the dark around you at night, and when he finds something
  rare (diamonds, gold, emeralds, lapis, redstone) he brings it to you. He crafts with the game's real recipes, and his
  pockets are saved (he drops them if he dies). When he has nothing left to do he asks what you need.
- **He learns from what you make.** Craft something new where he can see, and he learns the recipe: "Ladder? I watched
  how you made that. Do you want one?" Say yes and he makes it himself, from the first log, table included. Things you
  keep making, he offers to make for you.
- **He understands sentences.** Ask in your own words: "can you get me some iron", "make me a chest", "do you have
  coal?", "how do I make a furnace", "where can I find diamonds" (he looks around you and tells you which way and how
  far), "what are you doing", "what do you have", "light it up", "stop working", "never mind", "I like emeralds" (he
  keeps some for you). Any item in the game by its name or a plain word for it (wood, stone, iron), with numbers. When
  he only gets part of it, he asks about that part instead of saying he doesn't understand.
- **He is in the moment.** He warns you about the creeper behind you, the skeleton, lava near your feet, drowning, falling,
  being hungry, digging straight down, walking around at night without armour, and thunder.
- **Herobrine from the first evening.** On day one, as the sun goes down, someone is standing far off at the edge of
  what you can see, facing you. Look properly and he isn't there. After that he is around now and then from day two.
- **Herobrine learns you.** He remembers the places you keep going back to (saved with the world) and which way you
  walk, and goes to stand where you're about to be. You get there and he has just left: "you always come this way".
  When he watches you, he comes a few blocks closer whenever your back is turned. His whispers come from what he knows
  about you: your house, your bed, how much Steve trusts you, what you're holding, where you dig.
- **Three structures** show up near you over the first days. **The Pillars**: seven stone pillars in a ring with a sign,
  "count them"; stand in the middle and look away, and there are eight. **The Hallway**: stone stairs going down out of the
  grass into a long hallway with words on the walls, ending in a small room someone lived in on their first night; when
  you reach it, the lights behind you go out one by one. **The Obsidian Box**: a closed cube of obsidian. Something inside
  knocks when you come close.
- **313 new sounds**: 260 new voiced lines (210 for Steve, 50 for Herobrine) and 53 new sound effects (Herobrine's
  footsteps, torches going out, stone grinding, distant footsteps, someone mining far away, cave drips, creaking wood,
  far doors, more knocks, breathing and wind).

### What's new in 0.5

- **You can catch Herobrine with Steve.** At dusk Steve may walk up somewhere high, a long way off, and talk to someone
  standing next to him. You only ever hear Steve. Get close, or stare, and there is only Steve: "Who? There's nobody."
  From Act II, some nights he **sleepwalks**: he walks off in a straight line, and if you follow him you find Herobrine
  waiting where he stops, looking at the ground. Steve digs there and finds something somebody buried. Meet Herobrine's
  eyes and he says "not yet". Herobrine is rare: at most one Herobrine moment a day before Act III.
- **Sanity** replaces memory stability. It is never on screen; you read it from Steve. Steady, he is friendly and curious.
  Uneasy, he counts, repeats himself and wants the lights on. Fraying, he talks to someone who isn't there, sees him where
  there's nothing and sometimes calls you by someone else's name. Breaking, Herobrine's words come out of his mouth.
  At nothing he is **Taken** for a while and doesn't know anyone. Daylight, torches and a player he trusts staying near him
  bring it back; the dark and deep caves wear it down.
- **Caves turn on you, slowly.** His torches from an older world already burning ahead of you. Mining inside the wall that
  stops when you stop. Footsteps one step behind yours. A torch behind you gone when you turn round. A sign deep down.
  And from Act II, someone standing at the far end of your light.
- **The wordless muttering and vowel whispers are gone.** Steve mutters real words now ("Not mine. Not mine."), and the
  whispers behind you say "turn around" and "I'm right behind you" in Herobrine's voice.
- **Eight new music pieces** in the style of the theme: the first dark of a night, deep underground, by the fire when
  Steve trusts you, when he is near, a flashback when a memory comes back, and a variation for each act card. They play
  through the game's own music player, on the Music slider.
- Rana was Steve's closest friend. Her lines now say so.

### Breaches you can watch

When Herobrine holds Steve's eyes, a memory breaks. Steve no longer disappears.

1. He **runs**, a long way, faster than you can sprint.
2. He stops about fifty blocks off and **falls apart where you can see it**: he sits with his hands over his head,
   paces, stares at something that isn't there, hits at nothing, walls himself in with dirt.
3. If you walk up to him and he doesn't trust you, he shouts and runs again. If he trusts you (60 or more) and you walk
   up slowly and stay next to him, he calms down. That is one of the most important memories in the journal.
4. After enough breaches he doesn't calm down at night. He goes to the home of the player he trusts most
   and takes it apart. In the morning he remembers nothing.

### Herobrine

- He has the **original Herobrine look**: Steve's own skin with blank white eyes that glow in the dark.
  (In 0.1 the game was drawing him as a plain player. That is fixed.)
- **He senses you.** Looking at him, standing near him and running near him all fill a hidden meter.
  Sneaking halves it. Your screen darkens at the edges and your heart gets louder as it fills.
- In the first two acts he only watches, and leaves when you notice him too much.
- From Act III, when the meter is full, **he hunts you**. He walks at first. Then he doesn't. He will follow you until you are
  dead, through walls if he has to. The death message is "was removed".
- The only way out is Steve: if a Steve who trusts you is close by, he steps in front of you. It costs him a breach.
- You can right-click Herobrine and type **one** question in chat. Don't ask a second one. Don't hit him.

### The removed ones

Three figures from a much older version of the world: **Rana**, **Black Steve** and **Beast Boy**.
They are see-through, they never move their legs, and they fade when you get close. They never hurt you.
Sometimes they leave something behind.

### Effects and sound

- Screen effects: dread vignette with a heartbeat pulse, a picture that stutters and tears, blinding lightning, blackouts, camera shake.
- An ambience director that gets worse with each act: low drones, howling wind, knocking behind you when you are indoors,
  footsteps in the grass, cave sounds, and later his voice right behind your shoulder, a picture that stutters, and something in the dark that looks back.
- Original sounds and music, made for this mod with `tools/make_sounds.py` and `tools/make_voice.py`. The few recordings
  that come from other people are listed in [CREDITS.md](CREDITS.md). Every sound effect has a subtitle.

## Settings (operators)

| Command | What it does |
|---|---|
| `/leftbehind settings hunt false` | Herobrine never hunts players |
| `/leftbehind settings creative_kill false` | A hunt can't kill players in creative mode |
| `/leftbehind settings griefing false` | Steve and the story never change blocks |
| `/leftbehind settings hardcore true` | If Steve dies in the World That Left Behind, he is gone for good |

Block changes also respect the `mob_griefing` game rule.

## Testing commands (operators)

| Command | What it does |
|---|---|
| `/leftbehind status` | Act, Steve's mood and memory, each player's trust, anger and how sensed they are |
| `/leftbehind summon` | Brings Steve to you (and revives him) |
| `/leftbehind act <1-4>` | Jumps to an act |
| `/leftbehind show` | Everything Herobrine can do, one after another; `next`, `stop`, or the name of one effect |
| `/leftbehind herobrine` | Herobrine appears near Steve |
| `/leftbehind herobrine watch` | Herobrine appears and watches you |
| `/leftbehind herobrine hunt` | Herobrine hunts you right now |
| `/leftbehind herobrine glimpse` | The first-evening glimpse: far off, gone when looked at |
| `/leftbehind herobrine ahead` | Herobrine waits where you're going (needs a few of your places first) |
| `/leftbehind structure <pillars\|hallway\|machine\|box>` | Builds a structure in front of you |
| `/leftbehind order [next]` | What's going on and what comes next; `next` skips the waiting |
| `/leftbehind breach` | Triggers a memory breach |
| `/leftbehind calm` | Ends Steve's episode |
| `/leftbehind ghost [0-2]` | Spawns one of the removed ones near you |
| `/leftbehind relic <tree\|house\|pyramid\|zero\|pillar>` | Places a relic near you |
| `/leftbehind journal all` | Unlocks every journal entry |
| `/leftbehind trust <player> <0-100>` | Sets Steve's trust in a player |
| `/leftbehind anger <player> <0-100>` | Sets Steve's anger toward a player |
| `/leftbehind sense <player> <0-100>` | Sets how much Herobrine senses a player |
| `/leftbehind sanity <0-100>` | Sets Steve's sanity |
| `/leftbehind scene <hill\|sleepwalk>` | Starts a scene with Herobrine and Steve now |
| `/leftbehind cave <torches\|mining\|torch\|footsteps\|sign\|end>` | Runs one cave event where you stand |
| `/leftbehind haunt <footsteps\|reset\|echo\|other_steve\|animals\|sign_words\|lost_time\|door>` | Makes one of the 0.7 haunts happen to you now |
| `/leftbehind crossing start` | Starts a crossing now with Steve and everyone near him |
| `/leftbehind crossing fade` | Skips to the end of the afternoon: a breach wakes up |
| `/leftbehind crossing end` | Wakes everyone up |
| `/leftbehind crossing status` | What the current crossing is doing |
| `/leftbehind crossing visit [x z]` | Looks around the dream without a crossing |
| `/leftbehind witness status` | Where each witness's story is |
| `/leftbehind witness <who> <spawn\|testify\|possess\|falter\|free\|hold\|kill\|reset>` | Moves one witness's story along (`rana`, `black_steve`, `beast_boy`, `cartographer`) |
| `/leftbehind witness reset` | Forgets all four |
| `/leftbehind hallucinate <see\|hear>` | Shows you a phantom or calls you, now |
| `/leftbehind aftermath start <mild\|severe\|critical> [who]` | Starts an aftermath now (with `who`, it's about that witness being possessed) |
| `/leftbehind aftermath <status\|ready\|progress <0-99>\|end>` | What it's doing, skip to "You came back" being ready, skip ahead, or end it |
| `/leftbehind chapter [status\|set <chapter>]` | Which crossing is next; `set` marks the ones before it as done (`home`, `promise`, `road`, `watcher`, `map`, `no_morning`, `false_home`, `last`) |
| `/leftbehind lasthouse <snapshot\|build\|visit>` | Copies the house you stand in, builds the Last House in Hell, or takes you there |
| `/leftbehind crossing back` | Everyone comes back out through the walls with Steve (the false home starts here when it's next) |
| `/leftbehind falsehome` | What the false home is doing |
| `/leftbehind finale <status\|start\|ask\|choose <answer>>` | The middle: take you near it, skip to the question, or answer it (`stand`, `share`, `leave`, `end_yes`) |
| `/leftbehind ending <status\|play <ending>\|undo>` | Play what comes after an ending, or undo one (`tomorrow`, `before_the_seed`, `dream`, `one_with_him`, `left_behind`, `nothing_left`) |
| `/leftbehind reset` | Makes the world forget everything |
| `/steveai [status\|reload\|test]` | The optional AI brain: whether it's on, reload its settings, ask it one test question (also works for the singleplayer host without cheats) |

Everyone can use `/steve journal`, and `/steve say <text>` talks to Steve without chat (for servers where chat is off). The host in singleplayer, or an operator, can use `/steve restore` to bring a world back after Nothing Left (or Left Behind).

## Building

You need JDK 25.

```
./gradlew build
```

The mod jar ends up in `build/libs/left-behind-<version>.jar`, and the optional Claude add-on (which bundles
Anthropic's official Java SDK) in `claude-addon/build/libs/left-behind-claude-<version>.jar`.

`./gradlew runClientGameTest` starts a real game, walks through the main features and saves screenshots to
`build/run/clientGameTest/screenshots`.

The sounds, skins and data files are generated by the scripts in `tools/` (Python with numpy, scipy, soundfile, Pillow, and ffmpeg).
Steve's voice is recorded by `tools/make_voice.py` with the [Kokoro-82M](https://github.com/hexgrad/kokoro) voice model
(Apache-2.0), run locally; the script explains how to get the model. Run it again after changing what Steve says.

## What comes next

1.0 polish, then the fixes and wishes from playing 0.8.4: a Steve who keeps his home and roams on his own, more of him
starting things, a presence in the woods you can never quite find, a better chase, and a proper journal screen. And
the question the last torn page asks: what was here before the seed?
