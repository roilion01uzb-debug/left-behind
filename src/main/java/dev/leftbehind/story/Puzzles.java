package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The riddles at the places. They're made of the game's own redstone things and you answer them the way you'd use those
 * anyway: turn a page, press a button, count. The clue is always at the place itself, a wrong answer costs a little light, and
 * if you stand there for a while Steve says what he thinks.
 *
 * <ul>
 *   <li><b>How many?</b> A book on a lectern among the Pillars. As many red lights burn as the page you leave it open on says.
 *   Seven is right until it isn't.</li>
 *   <li><b>Say it.</b> Five buttons with a word each beside the iron door at the end of the Hallway. The walls on the way in
 *   have the words in the right order. Every wrong one puts out a torch, the one furthest behind you first.</li>
 *   <li><b>Knock back.</b> A button and a lamp on the Obsidian Box. It knocks, you knock as often. Three times, and it opens.
 *   Nobody says you should.</li>
 * </ul>
 */
public final class Puzzles {
    private Puzzles() {}

    static void resetTransient() {
        page = -1;
        pageSeconds = 0;
        java.util.Arrays.fill(pressed, false);
        doorSeconds = 0;
        knock = Knock.IDLE;
        knocks = 0;
        round = 0;
        bell = false;
    }

    /** Every tick: buttons only stay in for a second. */
    public static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        SteveMemory memory = SteveMemory.get(server);
        if (memory.flag("st_hallway") && !memory.flag("st_hallway_open")) doorTick(level, memory);
        if (memory.flag("st_box") && !memory.flag("st_box_done")) boxTick(level, memory);
    }

    private static void light(ServerLevel level, BlockPos pos, boolean on) {
        BlockState lamp = level.getBlockState(pos);
        if (lamp.is(Blocks.REDSTONE_LAMP) && lamp.getValue(RedstoneLampBlock.LIT) != on) {
            level.setBlock(pos, lamp.setValue(RedstoneLampBlock.LIT, on), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static @Nullable ServerPlayer nearest(ServerLevel level, BlockPos at, double within) {
        ServerPlayer best = null;
        double bestD = within * within;
        for (ServerPlayer player : level.players()) {
            double d = player.position().distanceToSqr(Vec3.atCenterOf(at));
            if (!player.isSpectator() && d < bestD) {
                bestD = d;
                best = player;
            }
        }
        return best;
    }

    private static void say(ServerLevel level, @Nullable ServerPlayer player, String key, String... lines) {
        OriginalSteve steve = player == null ? null : Structures.nearSteve(level, player);
        if (steve != null) Reactions.tell(steve, key, 60, lines);
    }

    // ---- asking Steve ----------------------------------------------------------------------------------

    /** You asked him what to do and there's a riddle in front of you: he helps, plainer every time you ask. Null if there's none. */
    public static @Nullable String hint(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        if (player.level() != player.level().getServer().overworld()) return null;
        BlockPos feet = player.blockPosition();
        if (memory.flag("st_hallway") && memory.counter("st_hallway_words") > 0 && !memory.flag("st_hallway_open") && Structures.inHallway(memory, feet, 0)) {
            return plainer(memory, "hallway", "There are words on the wall all the way down. Somebody put them there in that order.",
                    "Start with the first sign after the stairs. Find its button. Then the next sign.",
                    "You are. Not the. First one. He. Followed. In that order. Please don't make me say it again.");
        }
        if (memory.flag("st_pillars") && !memory.flag("st_pillars_solved") && at(memory, Structures.Kind.PILLARS, feet, 12)
                && player.level().getBlockState(Structures.pos(memory, Structures.Kind.PILLARS)).is(Blocks.LECTERN)) {
            if (memory.flag("st_pillars_done")) {
                return plainer(memory, "pillars_eight", "Count them again. I know. I know there were seven.", "Eight. It's eight now. Turn to eight and leave it open.");
            }
            return plainer(memory, "pillars", "Look at the lights. They burn for whatever page it's on.",
                    "Count the pillars. Turn to that page. Then leave the book alone for a moment.");
        }
        if (memory.flag("st_machine") && !memory.flag("st_machine_done") && at(memory, Structures.Kind.MACHINE, feet, 12)) {
            return plainer(memory, "machine", "Follow the line with your eyes. Wherever it stops, something's missing.",
                    "Two bits of dust. And the repeater goes in the gap in the middle row. It pushes the light along.",
                    "The repeater has to point the right way. Stand so you're looking where the light should go, then put it down.");
        }
        if (memory.flag("st_box") && !memory.flag("st_box_done") && at(memory, Structures.Kind.BOX, feet, 10)
                && player.level().getBlockState(boxButton(memory)).is(Blocks.STONE_BUTTON)) {
            return plainer(memory, "box", "What do we do? We leave. That's what we do.",
                    "It's counting. It wants the same number back. I'm only telling you so you know what not to do.",
                    "Three times right and it opens. I'd rather you didn't. You're going to, aren't you?");
        }
        return null;
    }

    private static boolean at(SteveMemory memory, Structures.Kind kind, BlockPos feet, int within) {
        BlockPos at = Structures.pos(memory, kind);
        return Structures.horizontalDistSqr(feet, at) < within * within && Math.abs(feet.getY() - at.getY()) < 10;
    }

    private static String plainer(SteveMemory memory, String id, String... hints) {
        return hints[(int) Math.min(hints.length, memory.addCounter("hint_" + id, 1)) - 1];
    }

    // ---- how many? ---------------------------------------------------------------------------------

    /** How long a page has to stay open to be an answer, in seconds. */
    private static final int ANSWER = 3;
    private static int page = -1;
    private static int pageSeconds;

    /** Which way the reader stands: with the gap behind them. */
    private static Direction reader(int gap) {
        return switch (gap / 2) {
            case 0 -> Direction.EAST;
            case 1 -> Direction.SOUTH;
            case 2 -> Direction.WEST;
            default -> Direction.NORTH;
        };
    }

    static void buildCount(ServerLevel level, SteveMemory memory, BlockPos center, int gap) {
        Direction out = reader(gap);
        Structures.set(level, center, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, out));
        putBook(level, center);
        // What the page says runs out of the side of it as redstone. It doesn't lead anywhere. The lights know anyway.
        Direction side = out.getClockWise();
        Structures.set(level, center.relative(side), Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, side.getOpposite()));
        Structures.set(level, center.relative(side, 2), Blocks.REDSTONE_WIRE.defaultBlockState());
        Relics.placeSign(level, center.relative(side.getOpposite()), "count them");
        // Under the gravel on the far side, for whoever gets it right.
        BlockPos under = center.relative(out.getOpposite()).below(2);
        Structures.set(level, under, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, out.getOpposite()));
        if (level.getBlockEntity(under) instanceof ChestBlockEntity chest) {
            chest.setItem(13, Journal.tornPage("page_count"));
            chest.setItem(11, new ItemStack(Items.SPYGLASS));
            chest.setItem(15, new ItemStack(Items.REDSTONE, 8));
            chest.setItem(12, new ItemStack(Items.GOLD_NUGGET, 7));
        }
    }

    // not spoken
    private static void putBook(ServerLevel level, BlockPos lectern) {
        List<Filterable<Component>> pages = new ArrayList<>();
        for (int n = 1; n <= 14; n++) {
            StringBuilder marks = new StringBuilder("\n\n\n\n\n      ");
            for (int i = 1; i <= n; i++) {
                marks.append('I');
                if (i % 4 == 0 && i < n) marks.append(i % 8 == 0 ? "\n      " : " ");
            }
            if (n == 1) marks.append("\n\n\n      how many?\n  turn to it and leave\n      it open");
            pages.add(Filterable.passThrough(Component.literal(marks.toString())));
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("how many"), "nobody", 0, pages, true));
        if (level.getBlockEntity(lectern) instanceof LecternBlockEntity stand) {
            stand.setBook(book);
            LecternBlock.resetBookState(null, level, lectern, level.getBlockState(lectern), true);
        }
    }
    // spoken again

    /** Once a second while the Pillars stand: the lights show the page, and a page left open is an answer. */
    static void countSecond(ServerLevel level, SteveMemory memory, BlockPos center) {
        if (memory.flag("st_pillars_solved") || !level.hasChunkAt(center) || !(level.getBlockEntity(center) instanceof LecternBlockEntity stand)) return;
        ServerPlayer player = nearest(level, center, 14);
        if (player == null) {
            page = -1;
            // Somebody took the book along: there's another one.
            if (!stand.hasBook()) putBook(level, center);
            return;
        }
        if (!stand.hasBook()) return;
        // Page seven says seven. The first one only asks.
        int now = stand.getPage() == 0 ? 0 : stand.getPage() + 1;
        if (now != page) {
            // The first look only says where it's open.
            if (page >= 0) {
                Order.hold(level, 20 * 15);
                Fx.soundTo(player, Vec3.atCenterOf(center), Omens.holder(SoundEvents.COMPARATOR_CLICK), SoundSource.BLOCKS, 0.7f, 0.8f);
            }
            page = now;
            pageSeconds = 0;
            torches(level, memory, center, now);
            return;
        }
        if (now == 0) {
            if (++pageSeconds == 25 && memory.flag("st_pillars_found")) {
                say(level, player, "count_book", "It's asking how many. Turn the pages. Careful what you tell it.");
            }
            return;
        }
        if (++pageSeconds < ANSWER) return;
        boolean eight = memory.flag("st_pillars_done");
        if (!eight) {
            // You told it a number, and he makes it wrong. Eight he hasn't put there yet: then he does it now.
            if (now == 7 || now == 8) memory.setFlag("st_pillars_told");
            return;
        }
        if (now == 8) {
            memory.setFlag("st_pillars_solved");
            open(level, memory, center, player);
        } else if (pageSeconds == ANSWER + 9) {
            say(level, player, "count_again", "There were seven when we got here. Count them again.");
        }
    }

    /** As many lights as the page says. All of them while nobody has said anything. */
    private static void torches(ServerLevel level, SteveMemory memory, BlockPos center, int say) {
        int n = 0;
        for (int i = 0; i < 8; i++) {
            long top = memory.counter("st_pillars_top" + i);
            if (top == 0) continue;
            BlockPos spot = Structures.pillarSpot(center, i);
            BlockPos at = new BlockPos(spot.getX(), (int) top, spot.getZ());
            BlockState torch = level.getBlockState(at);
            if (!torch.is(Blocks.REDSTONE_TORCH)) continue;
            boolean lit = say == 0 || n++ < say;
            if (torch.getValue(RedstoneTorchBlock.LIT) != lit) {
                level.setBlock(at, torch.setValue(RedstoneTorchBlock.LIT, lit), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
            }
        }
    }

    private static void open(ServerLevel level, SteveMemory memory, BlockPos center, ServerPlayer player) {
        Direction out = reader((int) memory.counter("st_pillars_gap"));
        BlockPos lid = center.relative(out.getOpposite()).below();
        level.levelEvent(null, 2001, lid, Block.getId(level.getBlockState(lid)));
        level.setBlock(lid, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        Fx.soundTo(player, Vec3.atCenterOf(lid), ModSounds.STONE_GRIND, SoundSource.BLOCKS, 0.9f, 1.2f);
        Herobrine.whisper(player, "good. you looked");
        StoryLog.beat(level.getServer(), player, "pillars_counted");
        Progress.grant(player, "riddle");
        LeftBehind.LOGGER.info("Puzzle: the pillars are counted by {}", player.getGameProfile().name());
    }

    // ---- say it --------------------------------------------------------------------------------------

    private static final int BUTTONS = 5;
    private static final boolean[] pressed = new boolean[BUTTONS];
    private static int doorSeconds;

    /** The n-th button, from the entrance: on the right-hand wall, just before the door. */
    private static BlockPos button(BlockPos start, Direction dir, int n) {
        return start.relative(dir, Structures.HALL_LENGTH - 6 + n).relative(dir.getClockWise()).above(1);
    }

    /** The lamps in the ceiling, one for every word that's right, up to the door. */
    static BlockPos doorLamp(BlockPos start, Direction dir, int n) {
        return start.relative(dir, Structures.HALL_LENGTH - 6 + n).above(3);
    }

    static void buildDoor(ServerLevel level, SteveMemory memory, BlockPos start, Direction dir) {
        Direction right = dir.getClockWise();
        BlockPos sill = start.relative(dir, Structures.HALL_LENGTH - 1);
        for (int l = -1; l <= 1; l++) {
            for (int h = 0; h < 3; h++) {
                if (l != 0 || h == 2) Structures.set(level, sill.relative(right, l).above(h), Structures.oldStone(level.getRandom()));
            }
        }
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, dir);
        level.setBlock(sill, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(sill.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Structures.sign(level, sill.relative(dir, -1).above(2), dir.getOpposite(), "say it");
        // The words, shuffled so that it doesn't simply read from one end to the other, whichever end you start at.
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4));
        do {
            Collections.shuffle(order, new java.util.Random(level.getRandom().nextLong()));
        } while (inLine(order) > 1);
        long code = 0;
        for (int n = 0; n < BUTTONS; n++) {
            code = code * 5 + order.get(n);
            BlockPos at = button(start, dir, n);
            Structures.set(level, at, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, right.getOpposite()));
            Structures.sign(level, at.above(), right.getOpposite(), Structures.HALL_WORDS[order.get(n)]);
            Structures.set(level, doorLamp(start, dir, n), Blocks.REDSTONE_LAMP.defaultBlockState());
        }
        memory.setCounter("st_hallway_words", code + 1);
        memory.setCounter("st_hallway_said", 0);
    }

    private static int inLine(List<Integer> order) {
        int n = 0;
        for (int i = 1; i < order.size(); i++) if (Math.abs(order.get(i) - order.get(i - 1)) == 1) n++;
        return n;
    }

    /** Which word is on the n-th button. */
    private static int word(SteveMemory memory, int n) {
        long code = memory.counter("st_hallway_words") - 1;
        for (int i = BUTTONS - 1; i > n; i--) code /= 5;
        return (int) (code % 5);
    }

    private static BlockPos hallStart(SteveMemory memory) {
        return Structures.pos(memory, Structures.Kind.HALLWAY).relative(Structures.dir(memory, Structures.Kind.HALLWAY), Structures.HALL_DEPTH).below(Structures.HALL_DEPTH);
    }

    private static void doorTick(ServerLevel level, SteveMemory memory) {
        if (memory.counter("st_hallway_words") == 0) return; // from before there was a door
        BlockPos start = hallStart(memory);
        Direction dir = Structures.dir(memory, Structures.Kind.HALLWAY);
        BlockPos middle = button(start, dir, 2);
        ServerPlayer player = nearest(level, middle, 12);
        if (player == null) {
            doorSeconds = 0;
            return;
        }
        for (int n = 0; n < BUTTONS; n++) {
            BlockState s = level.getBlockState(button(start, dir, n));
            boolean in = s.is(Blocks.STONE_BUTTON) && s.getValue(ButtonBlock.POWERED);
            if (in && !pressed[n]) say(level, memory, player, start, dir, word(memory, n));
            pressed[n] = in;
        }
        if (level.getGameTime() % 20 != 0) return;
        for (int n = 0; n < BUTTONS; n++) light(level, doorLamp(start, dir, n), n < memory.counter("st_hallway_said"));
        doorSeconds++;
        if (doorSeconds == 45) say(level, player, "door_words", "It wants the words off the walls. In the order you walked past them.");
        if (doorSeconds == 110) say(level, player, "door_words_2", "You are. Not the. You see? It's a sentence. I hate that it's a sentence.");
    }

    private static void say(ServerLevel level, SteveMemory memory, ServerPlayer player, BlockPos start, Direction dir, int word) {
        int said = (int) memory.counter("st_hallway_said");
        if (word < said) return; // that one is already said
        if (word == said) {
            memory.setCounter("st_hallway_said", said + 1);
            light(level, doorLamp(start, dir, said), true);
            level.playSound(null, doorLamp(start, dir, said), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.6f, 0.5f + said * 0.1f);
            if (said + 1 < BUTTONS) return;
            memory.setFlag("st_hallway_open");
            BlockPos sill = start.relative(dir, Structures.HALL_LENGTH - 1);
            BlockState door = level.getBlockState(sill);
            if (door.getBlock() instanceof DoorBlock iron) iron.setOpen(null, level, door, sill, true);
            StoryLog.beat(level.getServer(), player, "hallway_said");
            Progress.grant(player, "riddle");
            LeftBehind.LOGGER.info("Puzzle: {} said it, the door is open", player.getGameProfile().name());
            return;
        }
        // Wrong. The lamps go out, and so does a torch: the one furthest behind you.
        memory.setCounter("st_hallway_said", 0);
        long wrong = memory.addCounter("st_hallway_wrong", 1);
        for (int n = 0; n < BUTTONS; n++) light(level, doorLamp(start, dir, n), false);
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.8f, 0.5f);
        boolean dark = true;
        for (int i = 3; i < Structures.HALL_LENGTH; i += 6) {
            BlockPos torch = start.relative(dir, i).relative(dir.getClockWise()).above(1);
            if (!level.getBlockState(torch).is(Blocks.REDSTONE_WALL_TORCH)) continue;
            level.setBlock(torch, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            Fx.soundTo(player, Vec3.atCenterOf(torch), ModSounds.TORCH_OUT, SoundSource.BLOCKS, 1.6f, 0.9f);
            Fx.soundTo(player, Vec3.atCenterOf(torch), ModSounds.FAR_STEPS, SoundSource.HOSTILE, 1.4f, 0.9f);
            dark = false;
            break;
        }
        if (wrong == 1) Herobrine.whisper(player, "you put them up. i take them away");
        else if (wrong == 3) Herobrine.whisper(player, "you are going the wrong way");
        if (wrong == 2) say(level, player, "door_wrong", "That was the wrong one. He took a light for it. Read the walls again.");
        // No light left behind you, and somebody standing where the stairs are.
        if (dark && wrong % 2 == 0) Haunt.shape(player, Vec3.atBottomCenterOf(start.relative(dir, Structures.HALL_LENGTH - 16)));
        LeftBehind.LOGGER.info("Puzzle: wrong word number {}", wrong);
    }

    // ---- knock back ----------------------------------------------------------------------------------

    private enum Knock { IDLE, WAIT, KNOCKING, LISTENING }

    private static Knock knock = Knock.IDLE;
    /** How often it knocks this time, and how many are left of them. */
    private static int knocks;
    private static int left;
    private static int timer;
    /** What came back, and how long ago the last one was. */
    private static int heard;
    private static int quiet;
    private static int asked;
    private static int round;
    private static boolean bell;
    private static int flash;

    /** It's in a conversation with somebody: it doesn't knock for no reason meanwhile. */
    static boolean knocking() {
        return knock != Knock.IDLE;
    }

    private static BlockPos knocker(BlockPos at, Direction dir) {
        return at.relative(dir.getOpposite(), 3).above(1);
    }

    static void buildKnocker(ServerLevel level, BlockPos at, Direction dir) {
        Direction out = dir.getOpposite();
        // Room to stand in front of it.
        for (int l = -1; l <= 1; l++) {
            for (int f = 3; f <= 4; f++) {
                BlockPos p = at.relative(out, f).relative(out.getClockWise(), l);
                for (int h = 0; h < 3; h++) if (!level.getBlockState(p.above(h)).isAir()) Structures.set(level, p.above(h), Blocks.AIR.defaultBlockState());
                for (int down = 1; down < 4 && level.getBlockState(p.below(down)).canBeReplaced(); down++) {
                    Structures.set(level, p.below(down), Blocks.GRAVEL.defaultBlockState());
                }
            }
        }
        // The button lights the lamp above it while it's in. So does whatever is inside.
        Structures.set(level, knocker(at, dir).above(), Blocks.REDSTONE_LAMP.defaultBlockState());
        Structures.set(level, knocker(at, dir), Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, out));
    }

    private static void boxTick(ServerLevel level, SteveMemory memory) {
        BlockPos at = Structures.pos(memory, Structures.Kind.BOX);
        BlockPos button = knocker(at, Structures.dir(memory, Structures.Kind.BOX));
        ServerPlayer player = nearest(level, button, 9);
        if (player == null) {
            if (knock != Knock.IDLE) {
                knock = Knock.IDLE;
                round = 0;
                light(level, button.above(), false);
            }
            return;
        }
        BlockState s = level.getBlockState(button);
        if (!s.is(Blocks.STONE_BUTTON)) {
            knock = Knock.IDLE;
            return;
        }
        boolean in = s.getValue(ButtonBlock.POWERED);
        boolean yours = in && !bell;
        bell = in;
        if (yours) Fx.soundTo(player, Vec3.atCenterOf(button), ModSounds.KNOCK, SoundSource.BLOCKS, 0.7f, 1.25f);
        if (flash > 0 && --flash == 0 && !in) light(level, button.above(), false);
        if (knock != Knock.IDLE) Order.hold(level, 60);
        switch (knock) {
            case IDLE -> {
                if (yours) {
                    round = 0;
                    ask(level, 45);
                }
            }
            case WAIT -> {
                if (--timer <= 0) {
                    knock = Knock.KNOCKING;
                    left = knocks;
                    timer = 1;
                }
            }
            case KNOCKING -> {
                if (--timer > 0) return;
                if (left-- > 0) {
                    timer = 18;
                    flash = 8;
                    light(level, button.above(), true);
                    for (ServerPlayer p : level.players()) {
                        if (p.blockPosition().distSqr(at) < 24 * 24) {
                            Fx.soundTo(p, Vec3.atCenterOf(at.above()), ModSounds.KNOCK, SoundSource.HOSTILE, 1.3f, 0.7f);
                        }
                    }
                } else {
                    knock = Knock.LISTENING;
                    heard = 0;
                    quiet = 0;
                }
            }
            case LISTENING -> {
                quiet++;
                if (yours) {
                    heard++;
                    quiet = 0;
                }
                if (heard > knocks || heard > 0 && quiet > 45) judge(level, memory, player);
                else if (heard == 0 && quiet > 20 * 8) {
                    // It asks again, twice, and then it gives up on you.
                    if (++asked < 3) {
                        knock = Knock.WAIT;
                        timer = 1;
                    } else {
                        knock = Knock.IDLE;
                        round = 0;
                        Herobrine.whisper(player, "i can wait");
                    }
                }
            }
        }
    }

    private static void ask(ServerLevel level, int after) {
        int before = knocks;
        do {
            knocks = round == 0 ? 3 : 2 + level.getRandom().nextInt(4);
        } while (round > 0 && knocks == before);
        asked = 0;
        knock = Knock.WAIT;
        timer = after;
    }

    private static void judge(ServerLevel level, SteveMemory memory, ServerPlayer player) {
        LeftBehind.LOGGER.info("Puzzle: it knocked {} times, {} came back", knocks, heard);
        if (heard != knocks) {
            round = 0;
            Herobrine.whisper(player, "not yet.");
            ask(level, 20 * 5);
            return;
        }
        round++;
        if (round < 3) {
            if (round == 1) say(level, player, "knock_1", "You're answering it. Stop answering it.");
            else say(level, player, "knock_2", "One more and it opens. Walk away. Please walk away from it.");
            ask(level, 60);
            return;
        }
        knock = Knock.IDLE;
        round = 0;
        LeftBehind.LOGGER.info("Puzzle: {} knocked back three times", player.getGameProfile().name());
        Progress.grant(player, "riddle");
        breakOpen(level, memory);
        Fx.shake(player, 24);
    }

    /** The front of the box breaks. What happens then is the box's own business. */
    static void breakOpen(ServerLevel level, SteveMemory memory) {
        BlockPos at = Structures.pos(memory, Structures.Kind.BOX);
        Direction out = Structures.dir(memory, Structures.Kind.BOX).getOpposite();
        for (int l = -1; l <= 1; l++) {
            for (int h = 0; h < 3; h++) {
                for (int f = 3; f >= 2; f--) {
                    BlockPos p = at.relative(out, f).relative(out.getClockWise(), l).above(h);
                    BlockState s = level.getBlockState(p);
                    if (!s.is(f == 2 ? Blocks.OBSIDIAN : h == 1 ? Blocks.STONE_BUTTON : Blocks.REDSTONE_LAMP)) continue;
                    level.levelEvent(null, 2001, p, Block.getId(s));
                    Ground.set(level, p, Blocks.AIR.defaultBlockState());
                }
            }
        }
        // Pieces of it, thrown outwards.
        for (int[] piece : new int[][] {{-1, 4}, {1, 5}, {0, 6}}) {
            BlockPos p = at.relative(out, piece[1]).relative(out.getClockWise(), piece[0]);
            BlockPos ground = new BlockPos(p.getX(), Places.groundY(level, p.getX(), p.getZ()), p.getZ());
            if (Math.abs(ground.getY() - at.getY()) < 3 && level.getBlockState(ground).canBeReplaced()) Ground.set(level, ground, Blocks.OBSIDIAN.defaultBlockState());
        }
    }

    // ---- for the tests -------------------------------------------------------------------------------

    /** Where to press, in the right order. */
    public static List<BlockPos> rightButtons(SteveMemory memory) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos start = hallStart(memory);
        Direction dir = Structures.dir(memory, Structures.Kind.HALLWAY);
        for (int word = 0; word < BUTTONS; word++) for (int n = 0; n < BUTTONS; n++) if (word(memory, n) == word) out.add(button(start, dir, n));
        return out;
    }

    public static BlockPos boxButton(SteveMemory memory) {
        return knocker(Structures.pos(memory, Structures.Kind.BOX), Structures.dir(memory, Structures.Kind.BOX));
    }

    /** How many knocks it wants back right now, or 0 while it isn't listening. */
    public static int wanted() {
        return knock == Knock.LISTENING ? knocks : 0;
    }
}
