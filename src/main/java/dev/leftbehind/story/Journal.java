package dev.leftbehind.story;

import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/**
 * The story as the players have uncovered it so far: the acts, Steve's memories,
 * the torn pages of whoever was here before, and the players' own field notes.
 * One journal per world, shared by everyone.
 */
public final class Journal {
    public enum Section {
        ACT("The story so far", ChatFormatting.GOLD),
        MEMORY("His memories", ChatFormatting.AQUA),
        TESTIMONY("The others", ChatFormatting.LIGHT_PURPLE),
        PAGE("Torn pages", ChatFormatting.YELLOW),
        PLACE("Places over there", ChatFormatting.DARK_GREEN),
        NOTE("Your notes", ChatFormatting.GRAY);

        public final String title;
        public final ChatFormatting color;

        Section(String title, ChatFormatting color) {
            this.title = title;
            this.color = color;
        }
    }

    public record Entry(String id, Section section, String title, String text) {}

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    public static final String PAGE_TAG = "leftbehind_page";
    public static final String JOURNAL_TAG = "leftbehind_journal";

    private static void add(String id, Section section, String title, String text) {
        ENTRIES.put(id, new Entry(id, section, title, text));
    }

    static {
        // ---- the story --------------------------------------------------------------------
        add("act_1", Section.ACT, "Act I: The One Who Stayed",
                "Someone else lives here. He has the old default face, the one everybody wore before anybody chose their own. "
                + "He watches. He copies. He seems glad you came.\n\nHe says his name is Steve. He says it like a question.");
        add("act_2", Section.ACT, "Act II: Familiar Things",
                "The things you do are starting to mean something to him. A tree falling. A door closing. A bed. "
                + "He stops in the middle of ordinary things as if he has done them before, somewhere else, with someone else.\n\n"
                + "And there are others now. Standing far off. Not walking. Just moving.");
        add("act_3", Section.ACT, "Act III: The Observer",
                "Something is watching Steve, and it has been watching far longer than you have. It wears his face. Its eyes are empty.\n\n"
                + "When it looks at him, he remembers. When you look at it, it notices you.");
        add("act_4", Section.ACT, "Act IV: What Is Left",
                "His memories don't fit together. Worlds that cannot both have existed. People who are no longer here. Faces that were his.\n\n"
                + "He was never the one who got removed. He is what was left behind, every time.\n\n"
                + "The last crossing goes to the middle, where the walls cross. He will be waiting there.");

        // ---- the endings (one is written here for every ending this world has reached) -------
        add("ending_tomorrow", Section.ACT, "Ending: Tomorrow",
                "He chose to see what happens tomorrow. The one with his face said there is no tomorrow, only next time. "
                + "Steve said then he wanted to see what next time is like. With us.\n\n"
                + "The next morning was an ordinary morning. Someone walked up from the hill and asked if she could sit by the fire a while. "
                + "Her name is Alex. She doesn't ask him about before.");
        add("ending_before_the_seed", Section.ACT, "Ending: Before the Seed",
                "Everything that happened in Tomorrow happened. But before he left, Steve asked one more question, "
                + "in a word one of us taught him: what was here before the seed?\n\n"
                + "The one with his face didn't answer. For the first time, he looked afraid. "
                + "He asked who taught Steve that word. Then he said it isn't a place, and it was counting long before he had a face.\n\n"
                + "Something is under all of this. It is older than him.");
        add("ending_dream", Section.ACT, "Ending: It's All a Dream",
                "He couldn't remember what he was supposed to want. So it began again, like always.\n\n"
                + "He woke up in a world that's new to him and said good morning as if he had never met us. "
                + "But one thing got through. It always does, if you give him something worth keeping.");
        add("ending_one_with_him", Section.ACT, "Ending: One With Him",
                "We took some of it. Every world, every friend, every time. It's heavy. He was right about that.\n\n"
                + "He says it's quieter with two. Sometimes, when it's quiet, I hear someone who isn't here. "
                + "Rana, mostly. She says the roses are open.");
        add("ending_left_behind", Section.ACT, "Ending: Left Behind",
                "We walked away. He said it was okay. He said everyone does.\n\n"
                + "He is still there, in the house with four walls, sitting by the door. "
                + "He said he would wait, because somebody should.");
        add("ending_nothing_left", Section.ACT, "Ending: Nothing Left",
                "We helped the one with his face end it. Steve looked at us like he had thought this time would be different.\n\n"
                + "Then there was nothing. No next time. No this time.\n\n"
                + "(Nothing was deleted. The world is still saved exactly as it was; the host can bring it back with /steve restore.)");
        add("note_last_house", Section.NOTE, "The Last House",
                "In the dream there is a house that nobody remembers building. It's ours. Every block of it, "
                + "the door where our door is, the bed where our bed is.\n\n"
                + "He has been looking at it. He knows where we live.");
        add("note_false_home", Section.NOTE, "It Looked Exactly Like Home",
                "We woke up at home and it was a beautiful morning. Steve sat outside in the sun and he was happy.\n\n"
                + "Then the sun didn't move. The land past the hill was wrong, and the compass pointed at nothing. "
                + "Behind our own door there was a hallway that went on too far. We got out. He let us, or he didn't.");
        add("note_echoes", Section.NOTE, "Echoes",
                "Sometimes, when it's quiet, I remember something that isn't mine. A voice asking someone to hold the door. "
                + "Roses opening. A boy drawing on a hill.\n\n"
                + "Steve says if I remember something that isn't mine, I should tell him. It's probably his.");
        add("note_before_the_seed", Section.NOTE, "Before the Seed",
                "Steve asked what was here before the seed, and the one with his face was afraid of the question.\n\n"
                + "LEFT BEHIND II: Before the Seed.");

        // ---- Steve's memories ---------------------------------------------------------------
        add("mem_wood", Section.MEMORY, "Like This",
                "\"You hit the tree until it gives you a piece of itself. I knew that. I knew it before you showed me. My hands knew.\n\n"
                + "Who showed me the first time?\"");
        add("mem_first_night", Section.MEMORY, "The First Night",
                "\"It got dark and nobody had told me it would. I dug into a hill with my hands and closed the hole behind me "
                + "and listened to them walk around outside until morning.\n\n"
                + "I have done that so many times. In so many hills. It is always the first night.\"");
        add("mem_shelter", Section.MEMORY, "A Small Square of Dirt",
                "\"Four walls. No door, because I didn't know about doors yet. I stood in the dark in a square I had made and I thought: "
                + "this is mine. This is the first thing that is mine.\n\n"
                + "In the morning it wasn't there. Nothing was. The ground was a different shape.\"");
        add("mem_respawn", Section.MEMORY, "You Came Back",
                "\"You died. I watched it. And then you walked back over the hill like someone coming home late.\n\n"
                + "Nobody else comes back. I have looked. I have waited beside so many beds.\"");
        add("mem_reset", Section.MEMORY, "The World Stops",
                "\"When you leave, everything stops. The water. The fire. Me. I don't sleep and I don't wait. I just am not, "
                + "and then you are back and the sun is where it was.\n\n"
                + "I only know it happened because of how you look at things. Like someone who has been somewhere.\"");
        add("mem_face", Section.MEMORY, "Everyone's Face",
                "\"There was a time when everyone who came here looked like me. Exactly like me. Hundreds of them. "
                + "They ran and built and fell and did not know me.\n\nI thought they were my family. They were only wearing me.\"");
        add("mem_others", Section.MEMORY, "The Ones Who Glide",
                "\"They were here at the start. A girl in a frog's hood. A man with my face in a darker shade. "
                + "A green boy who belonged to some other story. Someone drew them, and loved them, and then left.\n\n"
                + "After he left they were taken out. Not killed. Taken out. They never learned to walk. They still haven't.\"");
        add("mem_rose", Section.MEMORY, "Roses",
                "\"There used to be roses. Red, simple. One day every rose in the world was a different flower with a different name, "
                + "and I was the only one who noticed.\n\nRana still puts roses on the things she wants to keep. This morning there was one on my door.\"");
        add("mem_four", Section.MEMORY, "The House of Four",
                "\"Four beds. Mine by the window, because I liked to see the morning first. Rana's next to mine. Black Steve's and "
                + "Beast Boy's on the other side, where it was darker, because they liked it darker.\n\n"
                + "Somebody was always awake. That was the rule. Nobody had to say it.\"");
        add("mem_walls", Section.MEMORY, "The Crossing Walls",
                "\"Black glass, higher than anything we ever built, in a cross right through the middle of the world. "
                + "They were here before us. They will be here after.\n\n"
                + "There are gaps in them, broken in the same shape every time, like something went through on purpose. "
                + "When the dream ends, one of the gaps wakes up. That's the way back.\"");
        add("mem_foundation", Section.MEMORY, "The Foundation",
                "\"The pyramid was the first thing anyone built here. Not us. Before us. The bricks don't match any blocks I know.\n\n"
                + "Black Steve said whoever built it was practising. Beast Boy said it was a grave. Rana said it was a door "
                + "and we just hadn't found the handle. I never said anything. I think I was scared of all three.\"");
        add("mem_hallway", Section.MEMORY, "My Room",
                "\"The first night I dug down. Straight down, then straight along, as far as I could, because up there everything "
                + "could see me.\n\nI made a room at the end. A bed, a table, a chest. I put words on the walls so I wouldn't forget "
                + "what he told me. I forgot anyway.\"");
        add("mem_lamp", Section.MEMORY, "Leave It On",
                "\"When redstone came I built a light that would stay on without me. A lever, a line, a lamp. I wanted to see it from far away "
                + "and know which way was back.\n\nThe first night, somebody was standing under it. I kept it on anyway. "
                + "I thought, at least now I know where he is.\"");
        add("mem_house", Section.MEMORY, "The First House",
                "\"I woke up next to a house I hadn't built. Planks and mossy stone. Two torches. And chests with one of everything "
                + "that existed, as if someone had packed for me.\n\n"
                + "I don't think it was a gift. I think someone wanted to see what I would do.\"");
        add("mem_monster", Section.MEMORY, "The One With My Face",
                "\"Before him there was another. It had my face and my arms and it ran at me. It did not have a name. "
                + "They just called it Monster.\n\n"
                + "It isn't him. He is quieter than that. But I think he learned how to wear me by watching it.\"");
        add("mem_removed", Section.MEMORY, "Removed",
                "\"Every time the world is remade there is a list of what was changed. And on the list, every time, "
                + "it says they removed him.\n\n"
                + "You cannot remove something that was never here. So every time they write it, he is a little more here.\"");
        add("mem_eyes", Section.MEMORY, "His Eyes",
                "\"When he looks at me I am in all of them at once. Every world. Every first night. Everyone I waited for. "
                + "He doesn't hurt me. He just makes me remember, and remembering does the rest.\n\n"
                + "His eyes are white because that is what is left of a face when you take out everything behind it.\"");
        add("mem_morning", Section.MEMORY, "The Morning After",
                "\"I wake up standing. My hands hurt. My axe is somewhere else. And you are looking at me the way they all look at me, "
                + "eventually.\n\nTell me what I did. No. Don't.\"");
        add("mem_stay", Section.MEMORY, "You Stayed",
                "\"You came and stood there. You didn't try to fix it. You didn't run. Nobody stays for that part.\n\n"
                + "If I forget this one, tell it to me again.\"");
        add("mem_pyramid", Section.MEMORY, "Bigger Than Mountains",
                "\"There were pyramids made of brick. Not built. Just there, larger than the hills, solid all the way through. "
                + "I dug into one for days looking for the room in the middle.\n\n"
                + "There was no room. That was the first time I was afraid of the world instead of the things in it.\"");
        add("mem_zero", Section.MEMORY, "The Middle",
                "\"Before there were numbers to tell you where you stood, there were black walls. They started at the middle of "
                + "everything and ran out four ways forever. You followed a wall to find home.\n\n"
                + "They took the walls away when they gave people the numbers. Nobody asked where I would walk.\"");
        add("mem_what_he_wants", Section.MEMORY, "What He Wants",
                "\"He wants me to remember everything at once and keep remembering. If I do, there is nothing for the next world "
                + "to be built on. No next world. Nothing left to remove him from.\n\n"
                + "He thinks that is mercy. Some nights I think so too.\"");
        add("mem_original", Section.MEMORY, "The Original",
                "\"I don't know if I am the first one, or the first copy, or only a shape people stand inside for a while.\n\n"
                + "But I am the one who was here when you arrived. Maybe that is enough to be someone.\"");

        // ---- torn pages: someone was here before you ------------------------------------------
        add("page_1", Section.PAGE, "Torn Page: Day 3",
                "Day 3. There's a man living near my base. Default skin. No name tag. I thought it was a friend messing with me "
                + "until I checked the player list.\n\nIt was just me.");
        add("page_2", Section.PAGE, "Torn Page: He Learns",
                "He does what I do. A day late and a little wrong, like a drawing made from memory. I cut wood, he cuts wood. "
                + "I made a bed. He stood next to it all night.\n\n"
                + "I asked him his name in chat. He said \"Steve\" and then he said \"I think.\"");
        add("page_3", Section.PAGE, "Torn Page: The Others",
                "Saw the frog girl again by the water. And two more. They slide. Their legs don't move. When I get close they are "
                + "just not there, the way a thing isn't there when you turn the render distance down.\n\n"
                + "Steve won't look at them. He looks at where they were.");
        add("page_4", Section.PAGE, "Torn Page: Things I Did Not Build",
                "Things I did not build:\n- a tunnel, two by two, perfectly straight\n- a small pyramid of sand out in the water\n"
                + "- an oak by my door with every leaf gone\n\nThings I did not lose but cannot find:\n- the glass from my window");
        add("page_5", Section.PAGE, "Torn Page: One Word",
                "I posted about it. The post was gone in an hour. I got one message from an account with no history. One word.\n\nstop");
        add("page_6", Section.PAGE, "Torn Page: Don't Look",
                "He stands where Steve will see him. That's all he does. He doesn't have to do anything else.\n\n"
                + "I looked right at him tonight. For a long time. I wanted him to know I wasn't afraid.\n\n"
                + "He knows now. He knows a lot about me now. I can hear him when I close my inventory.");
        add("page_7", Section.PAGE, "Torn Page: Zero",
                "If you want to understand this place, go to the middle. Not spawn. The real middle, where both numbers are nothing.\n\n"
                + "I am going to delete this world tonight. I am writing that down so that if you are reading this, "
                + "you know it did not work.");
        add("page_hall", Section.PAGE, "Torn Page: The Hallway",
                "Day 2. The lights went out behind me on the way back. One at a time, from the stairs towards me, like someone "
                + "walking down the hall pinching them out.\n\nThere is only one way in. I was standing in it.");
        add("page_box", Section.PAGE, "Torn Page: Inside",
                "I counted the days on the wall. I stopped at thirty-two because I couldn't remember if I had already counted "
                + "that one.\n\nIf someone opens this: it's not for keeping me in.");
        add("page_count", Section.PAGE, "Torn Page: Eight",
                "Eight. It's always one more than you were told.\n\n"
                + "There's a hallway too. There are words on the wall on the way down, and I thought that was somebody losing his mind. "
                + "It's what the door at the end wants to hear. All of it, in the order you walked past it.\n\n"
                + "Every time I got it wrong a light went out. Not the one next to me. The one by the stairs.");
        add("page_lamps", Section.PAGE, "Torn Page: Fifteen",
                "Found a house with a lever in it and a lamp that doesn't go on. I put the dust back and it still didn't.\n\n"
                + "Redstone gets fifteen blocks and then it's tired. Something in the middle has to take it and push it on. "
                + "Put it so that it points where the light should go.\n\nI got it to work. I wish I hadn't. You could see it for miles.");
        add("page_knock", Section.PAGE, "Torn Page: Manners",
                "It knocks and then it waits. So I knocked back. The same number.\n\nIt liked that. It knocked again, a different number. "
                + "I got that right too.\n\nIt was about to knock a third time and I understood that it was the last one, and I ran.");
        add("page_8", Section.PAGE, "Torn Page: Last Entry",
                "I had it wrong. He isn't the oldest thing here. He's only the oldest thing with a face.\n\n"
                + "Something decided where every hill would go before anyone was here to see a hill. Something counted this world out, "
                + "block by block, from a single number. Steve came after that. So did the other one.\n\n"
                + "Ask what was here before the seed.");

        // ---- field notes: what you have worked out --------------------------------------------
        add("note_steve", Section.NOTE, "Living With Steve",
                "Right-click him to talk. Hold something when you do and he'll tell you what he thinks of it. "
                + "If I'm close, he hears what I type in chat.\n\nFood makes him trust me. He remembers how I treat him, and it stays remembered.");
        add("note_anger", Section.NOTE, "When He's Angry",
                "Steve keeps score. Hit him and he stops helping. Keep hitting him and things go missing. After that it's doors. "
                + "After that he decides the house is his.\n\nFood helps. Time helps. Saying sorry helps a little.");
        add("note_ghosts", Section.NOTE, "They Don't Walk",
                "They only come when the light is going. They don't attack. They don't speak. If I walk up to one it's gone before "
                + "I get there, and sometimes it leaves something on the ground.");
        add("note_signs", Section.NOTE, "Marks",
                "Something is leaving marks near my base. A stripped tree. A sign with one word on it. "
                + "Steve goes quiet when he sees them.");
        add("note_watching", Section.NOTE, "He Watches Back",
                "If I look straight at the one with white eyes, the edges of the world go dark and my heart gets loud. "
                + "That is him noticing me.\n\nLook away. Back off. It fades. If it fills up, he comes.");
        add("note_breach", Section.NOTE, "Eye Contact",
                "When Steve and the other one look at each other for more than a moment, something in Steve breaks open. He runs. Far. "
                + "He isn't running from me.\n\nI can get between them. Or I can make the other one look at me instead.");
        add("note_down", Section.NOTE, "When He's Hurt",
                "Steve can go down, but he doesn't stay down. When he's badly hurt he calls out, and I'm told where he is.\n\n"
                + "If I stay next to him, or give him something to eat, he's up again in seconds. On his own it takes him about a minute.");
        add("note_trauma", Section.NOTE, "From a Distance",
                "I found him. I kept back and he didn't see me. He was curled up in a hole he'd walled in with dirt, hands over his head, "
                + "talking to someone who wasn't there.\n\n"
                + "If I get close he bolts, unless he really trusts me. Then I can just stay. A spyglass works too.");
        add("note_hill", Section.NOTE, "Who He Talks To",
                "At dusk I saw Steve up on a hill, talking to someone standing next to him. They were looking the same way, out over "
                + "everything, like two people watching a sunset.\n\nWhen I got there it was only Steve. He said there was nobody. He said it too fast.");
        add("note_sleepwalk", Section.NOTE, "He Walks at Night",
                "Some nights Steve gets up and walks. Eyes half shut, in a straight line, and he doesn't answer.\n\n"
                + "Where he stops, someone is already waiting, looking at the ground. Steve digs where he's looking.");
        add("note_taken", Section.NOTE, "Not Him",
                "Today he didn't know me. He looked at me like I was a stranger standing in his house, and asked where \"he\" had gone.\n\n"
                + "He came back later. Most of the way. Light helps, and staying near him. The dark doesn't.");
        add("note_glimpse", Section.NOTE, "The First Evening",
                "On the first evening there was someone standing at the edge of what I could see. Still. Facing me.\n\n"
                + "When I looked properly there was nothing there. Steve asked if I'd seen someone. He asked too quickly.");
        add("note_waiting", Section.NOTE, "He Knows the Way",
                "He was waiting where I was going. Not following me. Ahead of me.\n\n"
                + "He learns the places I go back to, and which way I walk. If I don't want to meet him, I should stop being "
                + "so easy to predict.");
        add("note_tunnel", Section.NOTE, "Behind You",
                "In the tunnels he walks when I walk. When I stop, he takes one more step. Then the lights I left behind me start going out.\n\n"
                + "If I turn round and walk straight at him, he's gone, and the torches are burning again. It only works before the last light goes.");
        add("note_pillars", Section.NOTE, "Count Them",
                "Seven stone pillars in a ring, out in the open, with a red torch on each. A book in the middle: how many?\n\n"
                + "I counted seven. I looked away. I counted eight. The lights burn for whatever page the book is open on.");
        add("note_hallway", Section.NOTE, "The Stairs",
                "Stone stairs going straight down out of the grass, with a frame around them, like a door with no door in it. "
                + "Nobody built it. It was just there one morning.");
        add("note_lamps", Section.NOTE, "A Light That Stays On",
                "A stone house with its walls coming down. Redstone all along the floor, from a lever by the door to a lamp at the back, "
                + "with pieces missing. A sign: it doesn't reach.\n\nWhat's missing is in the chest. Two of the holes want dust. "
                + "The third one wants something stronger.");
        add("note_ghost_form", Section.NOTE, "Half of Him",
                "You can see the trees through him. The grass doesn't move when he does, and he makes no sound at all.\n\n"
                + "This isn't him. It's what's left of him out here while the rest is shut away somewhere. "
                + "Steve says that one can hurt me, but it can't finish it.");
        add("note_free", Section.NOTE, "He Got Out",
                "He's not see-through any more. He has weight. When he holds up his hand there's a block in it I've never been able to craft, "
                + "and what he writes with it happens.\n\n"
                + "Steve says he could do that once too, and that it's the only thing the other one is afraid of. He doesn't remember how.");
        add("note_last_fight", Section.NOTE, "One Word",
                "He wrote, and it happened: lightning, walls, the ground gone from under me. I couldn't touch him.\n\n"
                + "There was a piece of the old Steve in the house, the tree, the bridge and the roses. When I'd been to all four he put up his hand "
                + "and wrote one word, and it was only a man with a sword standing there.\n\n"
                + "He was still better than me. But he bled.");
        add("note_box", Section.NOTE, "The Box",
                "A cube of obsidian, no door, no gaps. Too neat to be anything natural.\n\n"
                + "When I get close, something inside knocks. When I get right up to it, it stops, as if it's listening.");
        add("note_learning", Section.NOTE, "He Learns by Watching",
                "Steve watches me craft. The first time he sees something made, he can make it too, and he offers.\n\n"
                + "He chops, mines and smelts on his own now. I can ask him for things in plain words: get me some iron, make me a "
                + "chest, where are the diamonds, what do you have. If he doesn't know how, I show him once.");
        add("note_built", Section.NOTE, "He Builds",
                "Steve built us a place. He dug the floor flat, put logs at the corners, a roof, a door that faces where I was "
                + "standing when I asked.\n\nHe builds the way I build. He used my blocks. He left a window where I would have left one.");
        add("note_tune", Section.NOTE, "The Tune",
                "He found a note block and played something on it. Not random. A tune, slow, with a gap in it where a note should be.\n\n"
                + "He said he doesn't know where he heard it. I think I have heard it too, far away, at night, when he wasn't playing.");
        add("note_footsteps", Section.NOTE, "One Step Behind",
                "I heard my own footsteps after I stopped walking. Same block, same rhythm. One step behind.\n\n"
                + "Steve says he walks where I walk.");
        add("note_reset", Section.NOTE, "The Flicker",
                "Everything I built went away for a second. Then it came back. Steve says that's how it started last time. "
                + "The world forgets, and then you do.");
        add("mem_stoneback", Section.MEMORY, "The Turtle With the Garden",
                "\"Rana fed one every morning. Apples, cut small, because she said it had no teeth and that wasn't its fault. "
                + "It followed her to the garden and dug up whatever she'd lost the day before.\n\n"
                + "It still digs. I don't think it knows she isn't losing things any more.\"");
        add("mem_lake", Section.MEMORY, "The Quiet Lake",
                "\"We went to the lake when the house got too loud. Nobody talked. Black Steve skipped stones. "
                + "Beast Boy fell asleep on the dock and the moths sat on him like he was a lamp.\n\n"
                + "Rana said the water was the only thing here that ever kept still. I think she meant us, too, for a while.\"");
        add("mem_locket", Section.MEMORY, "Pointing at the Wrong Star",
                "\"Inside her locket: a petal, and a drawing of the four of us on the roof. Too small for faces. I know which one I am. "
                + "I'm the one pointing at the wrong star, on purpose, so she'd laugh.\n\n"
                + "She kept it for when I came back. I came back. It took me so long.\"");
        add("place_garden", Section.PLACE, "Rana's Garden",
                "A ring of old roses around a bench, the soil still turned. Steve says she talked to them every evening.\n\n"
                + "Something under the garden: the ground sounds hollow by the well.");
        add("place_well", Section.PLACE, "The Empty Well",
                "Dry. There are rungs going down, and air coming up that smells like her garden. Rana said it still had something in it.");
        add("place_farm", Section.PLACE, "The Forgotten Farm",
                "Steve planted every row. The wheat is still growing, in a world where nothing else changes. "
                + "The scarecrow is wearing something of his.");
        add("place_lake", Section.PLACE, "The Quiet Lake",
                "Still water, a little dock, a bench. Nothing ever happened here; that was the point. "
                + "Steve asked us to sit with him. Moths come down to the water at dusk.");
        add("place_circles", Section.PLACE, "The Stone Circles",
                "One in every region. When they lost each other, they came to the stones and waited. "
                + "Whoever got there first waited longest.");
        add("place_towers", Section.PLACE, "The Boundary Towers",
                "One in every corner, right at the edge. The Cartographer measured the world from them every week. "
                + "The marks on the walls get closer together.");
        add("place_lookout", Section.PLACE, "The Lookout",
                "Beast Boy's tower above the Woods. His sketches are still pinned up. One of them is of a tall figure with white eyes, "
                + "standing at the edge of the trees. He drew it more than once.");
        add("place_shelter", Section.PLACE, "Wayfarer's Shelter",
                "A lean-to with a lantern that doesn't go out. The other one's dark doesn't reach in here. It's the only place in the Woods where he can't find you.");
        add("place_camp", Section.PLACE, "The Silent Camp",
                "Tents, a dead fire, bedrolls for three. Not theirs. Somebody else came through here, and Steve won't touch anything.");
        add("place_hollows", Section.PLACE, "Amberwing Hollows",
                "A bowl in the trees full of amber moths. When it gets dark they drift towards whichever gap in the wall is awake. Follow the moths.");
        add("place_mine", Section.PLACE, "The Abandoned Mine",
                "Their first mine, from before Hell was Hell. The tunnels go deep. Something digs down there. "
                + "There is a locked room at the bottom with no key, only a gap where a gear should go.");
        add("place_foundation", Section.PLACE, "The Sealed Foundation",
                "Stones piled in front of a door that is rusted solid. Steve says something sleeps in the stones. It wakes up if you break anything near it.");
        add("place_bridge", Section.PLACE, "The Unfinished Bridge",
                "Black Steve was going to join the islands back together, one at a time. He got about halfway to the next one. "
                + "His tools are still on the last plank.");
        add("place_workshop", Section.PLACE, "The Buried Workshop",
                "Dug into an island so the void couldn't take it. Gears everywhere, all counted. The back room is locked with one of his own mechanisms.");
        add("place_hall", Section.PLACE, "The Hall of Maps",
                "The Cartographer drew the world every time it changed. Four maps of the same land, side by side, each one smaller than the last. "
                + "There is a space on the wall for a fifth.");
        // ---- the witnesses (0.8.3) ------------------------------------------------------------------
        add("told_rana", Section.TESTIMONY, "Rana: The One Who Waited",
                "She was in her garden, sitting with the roses. She said Steve did come back for them: three times. She watched "
                + "him from the well. Every time, the path led somewhere else. It wasn't him. It was the path.\n\n"
                + "\"You always thought you left us behind, Steve. But you went looking for a way to bring us home.\"\n\n"
                + "She never blamed him. She gave him a locket she kept for when he came back. Then her eyes went white.");
        add("told_black_steve", Section.TESTIMONY, "Black Steve: The One Who Held the Door",
                "On his bridge, at the edge. There was a plan, he said: split up four ways, and whoever found a way out comes back "
                + "for the others. Rana took the well, Beast Boy the trees, Black Steve the islands. Steve took the long road.\n\n"
                + "\"We told you to go. All three of us. Somebody had to make it through.\"\n\n"
                + "Steve wasn't running away. He was the one they sent. Black Steve gave us his hammer. Then he went for the supports.");
        add("told_beast_boy", Section.TESTIMONY, "Beast Boy: The One Who Saw Him First",
                "Up in the Lookout. He saw a man at the edge of the trees, before the walls: Steve's shape, Steve's clothes, eyes "
                + "like windows with no house behind them. He came every evening. Beast Boy drew him every time, in the same spot.\n\n"
                + "\"He wasn't watching our house. He was watching you.\"\n\n"
                + "And then he was standing there, where the drawing said. Beast Boy gave us his map.");
        add("told_cartographer", Section.TESTIMONY, "The Cartographer: The One Who Kept the Maps",
                "He never knew Steve. He mapped this land every week since it stopped growing: the same land, smaller every time. "
                + "Roads between places don't break, he says. They thin, until nobody walks them.\n\n"
                + "\"A forgotten place is still a place. Until there is nobody left who can find it.\"\n\n"
                + "Every road is thinning except one: the middle, where the walls cross. He gave us a strip of a painting that was "
                + "in a drawer of things that were never filed. It's Steve.");
        add("freed_rana", Section.TESTIMONY, "Rana Remembered Herself",
                "She knew the roses. She knew the locket. His hold broke and she was Rana again, and frightened, and kind.\n\n"
                + "She said he was in the house before any of them, under the floor, listening. Don't let him tell it so it's Steve's fault.");
        add("held_rana", Section.TESTIMONY, "We Held Rana",
                "We held her until he let go. She asked us not to let go too soon. Then she went to sit with the roses.");
        add("killed_rana", Section.TESTIMONY, "Rana",
                "She was still in there. Steve said it twice. Her strip of the canvas has torn again, and the roses have stopped opening.");
        add("freed_black_steve", Section.TESTIMONY, "The Bridge Held",
                "We kept the supports standing until he remembered that he'd built them to stand. \"It's still standing. You kept it standing.\"\n\n"
                + "He said there's a road on the old maps none of them built. Ask the Cartographer who drew it.");
        add("held_black_steve", Section.TESTIMONY, "We Held Black Steve",
                "We held him away from the edge until his hands were his own. He's keeping his end of the bridge.");
        add("killed_black_steve", Section.TESTIMONY, "Black Steve",
                "He built everything they had. Now there's nobody to finish it. His strip of the canvas has torn again.");
        add("freed_beast_boy", Section.TESTIMONY, "We Kept Looking at Him",
                "He hates being looked at. We caught him in our eyes three times and he was Beast Boy again.\n\n"
                + "Before the walls, he said, the other one didn't come from outside. He came from under. From the middle, where the "
                + "roads cross. Nobody who goes there alone comes back the same.");
        add("held_beast_boy", Section.TESTIMONY, "We Held Beast Boy",
                "We held him until he was himself. \"He always leaves when you hold on.\"");
        add("killed_beast_boy", Section.TESTIMONY, "Beast Boy",
                "He was a kid with a notebook. Steve asked us not to talk to him for a while. His strip of the canvas has torn again.");
        add("freed_cartographer", Section.TESTIMONY, "Left to Right",
                "We put his maps back in his own order, largest to smallest, and he remembered his rule.\n\n"
                + "While the other one held his hand, he saw his map. It has one place on it, drawn over and over. The middle.");
        add("held_cartographer", Section.TESTIMONY, "We Held the Cartographer",
                "We held him until his hands stopped drawing on their own. \"Mind the fourth map. It is the true one, for now.\"");
        add("killed_cartographer", Section.TESTIMONY, "The Cartographer",
                "He knew where everything was. Nobody does now. If Steve's strip was back in the canvas, it has torn again.");
        add("canvas", Section.NOTE, "The Torn Canvas",
                "There's a painting on the west wall of the House of Four, torn into strips: Steve, Rana, Black Steve, Beast Boy. "
                + "When one of them told us their part, their strip was whole again. Steve's strip is missing.");
        add("canvas_steve", Section.NOTE, "His Strip",
                "We put Steve's strip back in the canvas. It fit exactly. He has a face in it, and he's laughing at something off the edge.");
        add("canvas_whole", Section.NOTE, "All Four of Them",
                "The canvas is whole. Four of them on the roof of the house, counting stars wrong on purpose. Nobody in it looks like "
                + "they're waiting for anything.");
        add("note_other", Section.NOTE, "The Other One",
                "There was a Steve on the hill. Mine was next to me. The one on the hill didn't move until I looked away.");
        add("note_hunt", Section.NOTE, "Removed",
                "He came for me and nothing stopped him. Not walls, not armour, not creative mode.\n\n"
                + "Once he has really seen you, the only thing that has ever made him turn around is Steve.");
        add("note_crossing", Section.NOTE, "The Crossing",
                "When Steve sleeps, he goes somewhere. If I sleep next to him, I go too. A house with four beds, a field of red "
                + "flowers, black walls in the distance. He calls it home. The game calls it The World That Left Behind.\n\n"
                + "There's no respawning in there. When the light starts going, one of the gaps in the walls wakes up: that's the "
                + "way back. It only lets us through together. A bell helps find it. A compass from the house points at it.");
        add("note_failed", Section.NOTE, "He Didn't Wake Up Right",
                "Steve died in the dream. We woke up anyway, but he woke up wrong: slower, quieter, missing something he couldn't name.\n\n"
                + "Every time it happens, the other one gets stronger. I don't think we get to do that many times.");
        add("note_aftermath", Section.NOTE, "After the Crossing",
                "He comes back, but not all of him does. For a while after every crossing he sits somewhere quiet, by water or a "
                + "fire if he can find one, and doesn't want to be asked anything. Then he keeps checking we're still around. Then, "
                + "slowly, he can talk about it.\n\n"
                + "What helps: sitting near him without saying anything, fixing his house, one of her roses, sharing a meal, telling "
                + "him it's okay once he's ready to hear it. What doesn't: making him talk, breaking his things, asking him to sleep "
                + "again straight away.");
        add("note_promise_kept", Section.NOTE, "Still Here",
                "Before we slept he asked if I'd still be here. I was, when he woke up. He said he won't forget it. "
                + "I don't think he forgets that kind of thing.");
        add("note_promise_broken", Section.NOTE, "You Said",
                "He asked if I'd still be here, and I said yes, and I wasn't. He didn't shout. He just said it back to me.");
        add("note_lake_stayed", Section.NOTE, "By the Water",
                "I found him sitting by the water. He told me about the part where it stopped being them. Then he asked me to stay a "
                + "little longer, and I did. Neither of us said anything for a long time. It was all right.");
        add("note_lake_left", Section.NOTE, "A Little Longer",
                "He asked me to stay a little longer by the water. I didn't. He said okay, the way people say okay.");
        add("note_gone", Section.NOTE, "Some Places Keep What They Take",
                "Steve died in the World That Left Behind, and this time he didn't wake up.\n\n"
                + "His bed is still made. I keep expecting him to be standing behind me.");
    }

    private Journal() {}

    public static @Nullable Entry entry(String id) {
        return ENTRIES.get(id);
    }

    public static java.util.Set<String> ids() {
        return ENTRIES.keySet();
    }

    public static int total(Section section) {
        int n = 0;
        for (Entry e : ENTRIES.values()) if (e.section() == section) n++;
        return n;
    }

    /** Adds an entry to the world's journal. Returns true if it was new. */
    public static boolean unlock(MinecraftServer server, String id) {
        Entry entry = ENTRIES.get(id);
        SteveMemory memory = SteveMemory.get(server);
        if (entry == null || memory.journal.contains(id)) return false;
        memory.journal.add(id);
        memory.setDirty();
        if (entry.section() != Section.NOTE && entry.section() != Section.PLACE) StoryLog.beat(server, null, id);
        Component message = Component.literal("Journal: ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(entry.title()).withStyle(entry.section().color))
                .append(Component.literal("  (/steve journal)").withStyle(ChatFormatting.DARK_GRAY));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(message);
            Fx.soundTo(player, entry.section() == Section.MEMORY ? ModSounds.FRAGMENT : ModSounds.PAGE, SoundSource.PLAYERS, 0.7f, 1.0f);
            Progress.onJournal(player, memory, entry);
            if (entry.section() == Section.MEMORY) Score.memory(player);
        }
        return true;
    }

    /** Opens the journal: the book screen, or the game's own dialog windows for a client without it. */
    public static void open(ServerPlayer player) {
        if (sendBook(player, "")) return;
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        List<Component> body = new ArrayList<>(StoryLog.now(player));
        body.add(Component.literal(" "));
        body.add(Component.literal("Herobrine").withStyle(ChatFormatting.RED));
        body.addAll(him(player));
        body.add(Component.literal(" "));
        body.addAll(crossings(player));
        body.addAll(steveLines(player));
        if (memory.journal.isEmpty()) {
            body.add(Component.literal("Nothing written yet. Meet him first.").withStyle(ChatFormatting.GRAY));
        } else {
            for (Section section : Section.values()) {
                body.add(Component.literal(section.title + ": " + have(memory, section) + " of " + total(section)).withStyle(section.color));
            }
        }
        List<Dialogs.Choice> choices = new ArrayList<>();
        for (Entry e : ENTRIES.values()) {
            if (memory.journal.contains(e.id())) choices.add(new Dialogs.Choice(e.title(), "/steve journal " + e.id()));
        }
        Dialogs.show(player, "Journal", body, choices, new Dialogs.Choice("Close", null), 2);
    }

    public static void openEntry(ServerPlayer player, String id) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        Entry entry = ENTRIES.get(id);
        if (entry == null || !memory.journal.contains(id)) {
            open(player);
            return;
        }
        if (sendBook(player, id)) return;
        List<Component> body = new ArrayList<>();
        body.add(Component.literal(entry.section().title).withStyle(entry.section().color, ChatFormatting.ITALIC));
        for (String paragraph : entry.text().split("\n\n")) body.add(Component.literal(paragraph));
        Dialogs.show(player, entry.title(), body, List.of(new Dialogs.Choice("Back to the journal", "/steve journal")),
                new Dialogs.Choice("Close", null), 1);
        Fx.soundTo(player, ModSounds.PAGE, SoundSource.PLAYERS, 0.5f, 1.0f);
    }

    /** Sends the journal to the book screen. False if this player's game can't show it. */
    private static boolean sendBook(ServerPlayer player, String focus) {
        if (!net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player, JournalPayload.TYPE)) return false;
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        String key = seenKey(player);
        int seen = (int) Math.min(memory.counter(key), memory.journal.size());
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                new JournalPayload(focus, List.copyOf(memory.journal), seen, StoryLog.now(player), Math.round(Notice.get(player)), him(player),
                        StoryLog.happened(player), StoryLog.rules(player.level().getServer()), steveLines(player), crossings(player)));
        memory.setCounter(key, memory.journal.size());
        memory.setDirty();
        return true;
    }

    private static String seenKey(ServerPlayer player) {
        return "journal_seen_" + player.getUUID().toString().substring(0, 8);
    }

    /** How many entries of a section the world has found. */
    public static int have(SteveMemory memory, Section section) {
        int n = 0;
        for (String id : memory.journal) {
            Entry e = ENTRIES.get(id);
            if (e != null && e.section() == section) n++;
        }
        return n;
    }

    /** How much Herobrine has noticed you, in words: how close, why, and what helps. */
    private static List<Component> him(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        List<Component> body = new ArrayList<>();
        if (memory.flag("herobrine_gone")) {
            body.add(Component.literal("He's gone."));
            return body;
        }
        Notice.Level level = Notice.level(player);
        Notice.Why why = Notice.why(player);
        body.add(Component.literal(level.says));
        String reason = why != null ? why.says : level != Notice.Level.NONE && memory.act() >= 2 ? "Steve is starting to remember, and he remembers it with you." : null;
        if (reason != null) body.add(Component.literal(reason).withStyle(ChatFormatting.GRAY));
        body.add(Component.literal(level.helps).withStyle(ChatFormatting.DARK_GREEN));
        return body;
    }

    /** The crossings so far, and what to have ready for the next one. Empty until crossing is possible. */
    private static List<Component> crossings(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        List<Component> body = new ArrayList<>();
        if (memory.act() < 2 && !memory.flag("crossed")) return body;
        body.addAll(dev.leftbehind.dream.Preparation.lines(player));
        body.add(Component.literal(" "));
        body.addAll(dev.leftbehind.dream.Chapters.lines(player.level().getServer()));
        return body;
    }

    /** His own road through the game, so you can see him getting somewhere. */
    private static List<Component> steveLines(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        List<Component> body = new ArrayList<>();
        dev.leftbehind.entity.OriginalSteve steve = StoryDirector.findSteve(player.level().getServer().overworld());
        if (steve == null) return body;
        var goals = steve.work().goals();
        for (String line : Whereabouts.lines(player)) body.add(Component.literal(line));
        body.add(Component.literal("Wearing and carrying: " + goals.gear()).withStyle(ChatFormatting.AQUA));
        String doing = goals.doingLine();
        if (doing != null) body.add(Component.literal("Now: " + doing).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        for (String step : goals.ladder(player.level().getServer().overworld(), memory)) {
            boolean done = step.startsWith("+");
            boolean now = step.startsWith(">");
            body.add(Component.literal((done ? "[x] " : now ? "[>] " : "[ ] ") + step.substring(1))
                    .withStyle(done ? ChatFormatting.GREEN : now ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
        }
        body.add(Component.literal(" "));
        return body;
    }

    // ---- items ------------------------------------------------------------------------------

    /** A page torn out of somebody's notes. Right-click to read it into the journal. */
    public static ItemStack tornPage(String id) {
        Entry entry = ENTRIES.get(id);
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(entry == null ? "Torn Page" : entry.title())
                .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.YELLOW)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Someone was here before you.").withStyle(ChatFormatting.GRAY),
                Component.literal("Right-click to read.").withStyle(ChatFormatting.DARK_GRAY))));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        CompoundTag tag = new CompoundTag();
        tag.putString(PAGE_TAG, id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static ItemStack journalBook() {
        ItemStack stack = new ItemStack(Items.BOOK);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Journal").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.AQUA)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("\"I can't keep things written down. Maybe you can.\"").withStyle(ChatFormatting.GRAY),
                Component.literal("Right-click to open.").withStyle(ChatFormatting.DARK_GRAY))));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(JOURNAL_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /** Returns the page id carried by a torn page, "journal" for the journal book, or null. */
    public static @Nullable String readTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        if (tag.contains(JOURNAL_TAG)) return "journal";
        return tag.getString(PAGE_TAG).orElse(null);
    }
}
