package dev.leftbehind.registry;

import dev.leftbehind.LeftBehind;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** The mod's own sounds. All of them are synthesised by tools/make_sounds.py. */
public final class ModSounds {
    public static final Holder<SoundEvent> DREAD = register("ambient.dread");
    public static final Holder<SoundEvent> WIND_HOWL = register("ambient.wind_howl");
    public static final Holder<SoundEvent> STATIC = register("ambient.static");
    public static final Holder<SoundEvent> KNOCK = register("ambient.knock");
    public static final Holder<SoundEvent> PAGE = register("ambient.page");
    public static final Holder<SoundEvent> PRESENCE = register("herobrine.presence");
    public static final Holder<SoundEvent> HEARTBEAT = register("herobrine.heartbeat");
    public static final Holder<SoundEvent> STING = register("herobrine.sting");
    public static final Holder<SoundEvent> CHASE = register("herobrine.chase");
    public static final Holder<SoundEvent> VANISH = register("herobrine.vanish");
    public static final Holder<SoundEvent> WHISPER = register("herobrine.whisper");
    public static final Holder<SoundEvent> BREATH = register("herobrine.breath");
    public static final Holder<SoundEvent> KILL = register("herobrine.kill");
    public static final Holder<SoundEvent> STALK_STEP = register("herobrine.step");
    public static final Holder<SoundEvent> TORCH_OUT = register("ambient.torch_out");
    public static final Holder<SoundEvent> STONE_GRIND = register("ambient.stone_grind");
    public static final Holder<SoundEvent> FAR_STEPS = register("ambient.far_steps");
    public static final Holder<SoundEvent> PRESENCE_DRONE = register("presence.drone");
    /** The air going out of the world: always the first sign. And it coming back, when you did the right thing. */
    public static final Holder<SoundEvent> HUSH = register("haunt.hush");
    public static final Holder<SoundEvent> LET_GO = register("haunt.let_go");
    public static final Holder<SoundEvent> TWIG = register("presence.twig");
    public static final Holder<SoundEvent> RUSTLE = register("presence.rustle");
    public static final Holder<SoundEvent> PASS = register("presence.pass");
    public static final Holder<SoundEvent> FAR_MINING = register("ambient.far_mining");
    public static final Holder<SoundEvent> DRIP = register("ambient.drip");
    public static final Holder<SoundEvent> CREAK = register("ambient.creak");
    public static final Holder<SoundEvent> DOOR_FAR = register("ambient.door_far");
    public static final Holder<SoundEvent> BREACH = register("steve.breach");
    public static final Holder<SoundEvent> PANIC_BREATH = register("steve.panic_breath");
    public static final Holder<SoundEvent> MUTTER = register("steve.mutter");
    public static final Holder<SoundEvent> GHOST_APPEAR = register("ghost.appear");
    public static final Holder<SoundEvent> GHOST_HUM = register("ghost.hum");
    public static final Holder<SoundEvent> FRAGMENT = register("memory.fragment");
    public static final Holder<SoundEvent> THEME = register("memory.theme");
    // 0.7: sounds that belong to this story, instead of the usual horror drone.
    /** Steve's tune, on a note block somewhere you can't see. */
    public static final Holder<SoundEvent> TUNE_FAR = register("lore.tune_far");
    /** Steve's tune played back by someone who only heard it once. */
    public static final Holder<SoundEvent> TUNE_WRONG = register("lore.tune_wrong");
    /** The music box running down. */
    public static final Holder<SoundEvent> WINDING_DOWN = register("lore.winding_down");
    /** Seven knocks on stone, a gap, then an eighth. He counts things. */
    public static final Holder<SoundEvent> COUNT = register("lore.count");
    /** Somebody placing blocks a long way off. */
    public static final Holder<SoundEvent> BUILDING_FAR = register("lore.building_far");
    /** Somebody digging straight down. */
    public static final Holder<SoundEvent> DIGGING_DOWN = register("lore.digging_down");
    /** The tone of a world before its seed. */
    public static final Holder<SoundEvent> SEED = register("lore.seed");
    /** The world forgetting itself for a second. */
    public static final Holder<SoundEvent> RESET = register("lore.reset");
    /** Steve humming his tune, far off, while he is standing next to you. */
    public static final Holder<SoundEvent> HUM = register("lore.hum");
    /** A wooden door, opening slowly by itself. */
    public static final Holder<SoundEvent> DOOR_OPEN = register("lore.door_open");

    /** A crossing point that has woken up: a low hum with something like a held breath in it. */
    public static final Holder<SoundEvent> CROSSING_HUM = register("dream.crossing");
    /** The Return Bell, rung by you. */
    public static final Holder<SoundEvent> RETURN_BELL = register("item.return_bell");
    /** The bell answering, from the direction of the way out. */
    public static final Holder<SoundEvent> BELL_ANSWER = register("dream.bell_answer");
    /** Waking up: a breath in, sheets, a bed creaking. */
    public static final Holder<SoundEvent> WAKE = register("dream.wake");

    // 0.8.2: the creatures of the World That Left Behind, and the sound of each region.
    public static final Holder<SoundEvent> MOSSBACK_AMBIENT = register("entity.mossback.ambient");
    public static final Holder<SoundEvent> MOSSBACK_HURT = register("entity.mossback.hurt");
    public static final Holder<SoundEvent> MOSSBACK_DEATH = register("entity.mossback.death");
    public static final Holder<SoundEvent> STONEBACK_AMBIENT = register("entity.stoneback.ambient");
    public static final Holder<SoundEvent> STONEBACK_HURT = register("entity.stoneback.hurt");
    public static final Holder<SoundEvent> STONEBACK_DEATH = register("entity.stoneback.death");
    public static final Holder<SoundEvent> STONEBACK_HIDE = register("entity.stoneback.hide");
    public static final Holder<SoundEvent> STONEBACK_DIG = register("entity.stoneback.dig");
    public static final Holder<SoundEvent> AMBERWING_FLUTTER = register("entity.amberwing.flutter");
    public static final Holder<SoundEvent> AMBERWING_HURT = register("entity.amberwing.hurt");
    public static final Holder<SoundEvent> BRAMBLEFOX_AMBIENT = register("entity.bramblefox.ambient");
    public static final Holder<SoundEvent> BRAMBLEFOX_HURT = register("entity.bramblefox.hurt");
    public static final Holder<SoundEvent> BRAMBLEFOX_DEATH = register("entity.bramblefox.death");
    public static final Holder<SoundEvent> CAIRN_AMBIENT = register("entity.cairn.ambient");
    public static final Holder<SoundEvent> CAIRN_WAKE = register("entity.cairn.wake");
    public static final Holder<SoundEvent> CAIRN_WINDUP = register("entity.cairn.windup");
    public static final Holder<SoundEvent> CAIRN_SLAM = register("entity.cairn.slam");
    public static final Holder<SoundEvent> CAIRN_STEP = register("entity.cairn.step");
    public static final Holder<SoundEvent> CAIRN_HURT = register("entity.cairn.hurt");
    public static final Holder<SoundEvent> CAIRN_DEATH = register("entity.cairn.death");
    public static final Holder<SoundEvent> BURROWER_AMBIENT = register("entity.burrower.ambient");
    public static final Holder<SoundEvent> BURROWER_DIG = register("entity.burrower.dig");
    public static final Holder<SoundEvent> BURROWER_EMERGE = register("entity.burrower.emerge");
    public static final Holder<SoundEvent> BURROWER_HURT = register("entity.burrower.hurt");
    public static final Holder<SoundEvent> BURROWER_DEATH = register("entity.burrower.death");
    public static final Holder<SoundEvent> THORNBOAR_AMBIENT = register("entity.thornboar.ambient");
    public static final Holder<SoundEvent> THORNBOAR_SNORT = register("entity.thornboar.snort");
    public static final Holder<SoundEvent> THORNBOAR_CHARGE = register("entity.thornboar.charge");
    public static final Holder<SoundEvent> THORNBOAR_HURT = register("entity.thornboar.hurt");
    public static final Holder<SoundEvent> THORNBOAR_DEATH = register("entity.thornboar.death");
    public static final Holder<SoundEvent> OWL_HOOT = register("entity.hollow_owl.hoot");
    public static final Holder<SoundEvent> OWL_SCREECH = register("entity.hollow_owl.screech");
    public static final Holder<SoundEvent> OWL_HURT = register("entity.hollow_owl.hurt");
    public static final Holder<SoundEvent> OWL_DEATH = register("entity.hollow_owl.death");
    public static final Holder<SoundEvent> DREAM_BIRDS = register("dream.birds");
    public static final Holder<SoundEvent> DREAM_CRICKETS = register("dream.crickets");
    public static final Holder<SoundEvent> DREAM_LEAVES = register("dream.leaves");
    public static final Holder<SoundEvent> DREAM_EMBERS = register("dream.embers");
    public static final Holder<SoundEvent> DREAM_VOID_WIND = register("dream.void_wind");
    /** All that is left to hear when he is close: Steve breathing. */
    public static final Holder<SoundEvent> STEVE_BREATHING = register("dream.steve_breathing");
    public static final Holder<SoundEvent> CHALK = register("item.chalk");
    public static final Holder<SoundEvent> GEAR_FIT = register("item.gear_fit");
    public static final Holder<SoundEvent> BANDAGE = register("item.bandage");
    public static final Holder<SoundEvent> DISC_LISTENS = register("item.disc_listens");
    /** "The Quiet Lake", recorded on a blank disc: the lake and Steve's memory. */
    public static final Holder<SoundEvent> DISC_QUIET_LAKE = register("music_disc.quiet_lake");

    // ---- the witnesses (0.8.3) ----
    /** Something handed over: a small, warm sound. */
    public static final Holder<SoundEvent> GIFT = register("witness.gift");
    /** He takes one of them: a breath drawn in, backwards. */
    public static final Holder<SoundEvent> POSSESSION_TAKE = register("witness.possession_take");
    /** His hold breaks. */
    public static final Holder<SoundEvent> POSSESSION_FREED = register("witness.possession_freed");
    public static final Holder<SoundEvent> WITNESS_FALTER = register("witness.falter");
    /** Beast Boy, looked at: a hiss through teeth. */
    public static final Holder<SoundEvent> WITNESS_SEEN = register("witness.seen");
    public static final Holder<SoundEvent> WITNESS_CAUGHT = register("witness.caught");
    public static final Holder<SoundEvent> WITNESS_PUSH = register("witness.push");
    public static final Holder<SoundEvent> HAMMER_WINDUP = register("witness.hammer_windup");
    public static final Holder<SoundEvent> HAMMER_BLOCK = register("witness.hammer_block");
    public static final Holder<SoundEvent> SUPPORT_BREAK = register("block.bridge_support.break");
    public static final Holder<SoundEvent> SUPPORT_MEND = register("block.bridge_support.mend");
    public static final Holder<SoundEvent> BRIDGE_CREAK = register("block.bridge_support.creak");
    public static final Holder<SoundEvent> BRIDGE_COLLAPSE = register("block.bridge_support.collapse");
    public static final Holder<SoundEvent> MAP_REDRAWN = register("block.old_map.redrawn");
    public static final Holder<SoundEvent> CANVAS_MEND = register("block.torn_canvas.mend");
    public static final Holder<SoundEvent> CANVAS_TEAR = register("block.torn_canvas.tear");
    public static final Holder<SoundEvent> LOCKET_OPEN = register("item.locket_open");

    /** The music cues, in the order of the cue numbers in {@link dev.leftbehind.story.Score}. */
    public static final List<Holder<SoundEvent>> MUSIC = List.of(THEME, register("music.night"), register("music.underground"),
            register("music.fire"), register("music.flashback"), register("music.near"), register("music.act_2"),
            register("music.act_3"), register("music.act_4"), register("music.home"), register("music.dream"),
            register("music.world"), register("music.garden"), register("music.woods"), register("music.bridge"), register("music.hell"),
            register("music.possession"), register("music.rose"), register("music.after"),
            register("music.four"), register("music.stay"), register("music.next"), register("music.tomorrow"), register("music.left"),
            register("music.nothing"));

    private ModSounds() {}

    private static Holder<SoundEvent> register(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, name);
        return Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static void init() {}
}
