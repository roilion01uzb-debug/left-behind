package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.face.FaceClient;
import dev.leftbehind.client.face.LipSync;
import dev.leftbehind.client.render.SteveModel;
import dev.leftbehind.client.render.SteveRenderState;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.Expression;
import dev.leftbehind.face.Gesture;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Manners;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.talk.VoiceIndex;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.MinecraftServer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Steve's face and body (LB_QUICK=face): every emotion close up, every gesture from a step back and measured so no arm
 * goes through his head, his mouth on the letters of a recorded line, the way lines are read, and crouching back at you.
 * LB_FACE=r,p,e,g,l,c picks parts, LB_FACE=film makes a film instead, LB_FACE=dance one of him dancing to a disc.
 */
final class FaceScenes {
    private FaceScenes() {}

    private static final String STEVE = "@e[type=leftbehind:original_steve,limit=1]";
    private static final List<String> WRONG = new ArrayList<>();

    static void run(ClientGameTestContext context, TestServerContext server) {
        WRONG.clear();
        server.runCommand("gamemode creative @a");
        server.runCommand("leftbehind settings hunt false");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("time set 6000");
        server.runCommand("gamerule advance_time false");
        server.runCommand("leftbehind summon");
        server.runCommand("leftbehind trust @p 60");
        server.runCommand("leftbehind sanity 90");
        // Let the chapter title fade first.
        context.waitTicks(220);
        String only = System.getenv().getOrDefault("LB_FACE", "r,p,e,g,l,c");
        if (only.contains("dance")) {
            dance(context, server);
            return;
        }
        if (only.contains("film")) {
            film(context, server);
            return;
        }
        if (only.contains("r")) reading();
        if (only.contains("p")) poses(context);
        if (only.contains("e")) emotions(context, server);
        if (only.contains("g")) gestures(context, server);
        if (only.contains("l")) lips(context, server);
        if (only.contains("c")) crouch(context, server);
        if (!WRONG.isEmpty()) throw new AssertionError(WRONG.size() + " wrong:\n" + String.join("\n", WRONG));
    }

    private static void check(boolean good, String what) {
        LeftBehind.LOGGER.info("[face] {} {}", good ? "ok" : "WRONG", what);
        if (!good) WRONG.add(what);
    }

    private static OriginalSteve steve(MinecraftServer s) {
        return StoryDirector.findSteve(s.overworld());
    }

    /** Steve stands still in front of you, facing you, distance blocks away. */
    private static void stage(ClientGameTestContext context, TestServerContext server, double distance, double up) {
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
        server.runCommand("execute at @p run tp " + STEVE + " ~ ~ ~" + distance + " 180 0");
        server.runCommand("data merge entity " + STEVE + " {NoAI:1b}");
        context.waitTicks(4);
        server.runCommand("execute as @p at @s anchored eyes run tp @s ~ ~" + up + " ~ facing entity " + STEVE + " eyes");
        context.waitTicks(6);
    }

    private static void reading() {
        record Case(String line, String tone, Emotion e) {}
        for (Case c : new Case[] {
                new Case("Haha, you fell in again.", null, Emotion.AMUSED),
                new Case("Oh great. Another hole.", null, Emotion.SMUG),
                new Case("Run! He's here!", null, Emotion.AFRAID),
                new Case("Thank you. Really.", null, Emotion.HAPPY),
                new Case("Where did you get that?", null, Emotion.CURIOUS),
                new Case("Don't touch my chest.", null, Emotion.ANGRY),
                new Case("I can't remember her name.", null, Emotion.SAD),
                new Case("Nice sword. You'll look great in a grave.", "DARK", Emotion.DEADPAN),
                new Case("Hmm, maybe the cave goes on.", null, Emotion.THINKING),
                new Case("Wood.", null, Emotion.NEUTRAL)}) {
            Expression.Reading r = Expression.read(c.line, c.tone);
            check(r.emotion() == c.e, "\"" + c.line + "\" reads as " + r.emotion() + " (wanted " + c.e + "), hands " + r.gesture());
        }
        check(Expression.read("Hello!", null).gesture() == Gesture.WAVE, "hello waves");
        check(Expression.read("I don't know.", null).gesture() == Gesture.SHRUG, "\"I don't know\" shrugs");
        check(Expression.read("No.", null).gesture() == Gesture.SHAKE_HEAD, "no shakes his head");
        check(Expression.read("Yeah.", null).gesture() == Gesture.NOD, "yeah nods");
    }

    private static void emotions(ClientGameTestContext context, TestServerContext server) {
        stage(context, server, 2.0, 0.0);
        context.takeScreenshot(TestScreenshotOptions.of("face_00_classic"));
        int n = 1;
        for (Emotion e : Emotion.values()) {
            server.runOnServer(s -> Expression.feel(steve(s), e, 1.0F, 400));
            context.waitTicks(8);
            boolean painted = context.computeOnClient(c -> {
                int id = shown(c).getId();
                return FaceClient.face(id).emotion(FaceClient.age()) == e;
            });
            check(painted, "client shows " + e);
            context.takeScreenshot(TestScreenshotOptions.of(String.format("face_%02d_%s", n++, e.name().toLowerCase())));
        }
        server.runOnServer(s -> Expression.feel(steve(s), Emotion.NEUTRAL, 0.0F, 1));
    }

    private static void gestures(ClientGameTestContext context, TestServerContext server) {
        stage(context, server, 3.6, 0.0);
        int n = 1;
        for (Gesture g : Gesture.values()) {
            server.runOnServer(s -> Expression.gesture(steve(s), g, true));
            context.waitTicks(Math.max(4, g.ticks / 2));
            context.takeScreenshot(TestScreenshotOptions.of(String.format("gesture_%02d_%s", n++, g.name().toLowerCase())));
            context.waitTicks(g.ticks / 2 + 6);
        }
    }

    private static void lips(ClientGameTestContext context, TestServerContext server) {
        stage(context, server, 1.6, 0.0);
        // Every recording of his should have its shapes, or his mouth only goes by how loud it is.
        int[] known = context.computeOnClient(c -> {
            int all = 0, have = 0;
            for (String voice : VoiceIndex.sounds(VoiceIndex.STEVE)) {
                all++;
                if (LipSync.shapesOf(voice) != null) have++;
            }
            return new int[] {all, have};
        });
        check(known[1] > known[0] * 0.98, "mouth shapes for " + known[1] + " of " + known[0] + " recordings (tools/make_mouth.py makes the rest)");

        String line = "Hey. It's you.";
        String voice = VoiceIndex.sound(VoiceIndex.STEVE, line);
        String shapes = context.computeOnClient(c -> LipSync.shapesOf(voice));
        check(shapes != null, "shapes for \"" + line + "\": " + shapes);
        if (shapes == null) return;
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.steve(steve(s), line);
        });
        StringBuilder seen = new StringBuilder(), wanted = new StringBuilder();
        int openInSilence = 0;
        for (int i = 0; i < VoiceIndex.ticks(voice) + 12; i++) {
            context.waitTicks(1);
            float[] now = context.computeOnClient(c -> {
                int id = shown(c).getId();
                return new float[] {LipSync.time(id, 0.0F), LipSync.lips(id, 0.0F).ordinal()};
            });
            if (now[0] < 0) {
                if (now[1] != 0) openInSilence++;
                continue;
            }
            seen.append((int) now[1]);
            int at = (int) (now[0] * 2);
            wanted.append(at < shapes.length() ? shapes.charAt(at) : '0');
            if (now[1] > 0 && seen.length() % 4 == 0) context.takeScreenshot(TestScreenshotOptions.of("lips_" + seen.length() + "_" + (int) now[1]));
        }
        check(openInSilence == 0, "mouth shut before and after he talks");
        check(seen.toString().contentEquals(wanted) && seen.chars().distinct().count() >= 3, "his mouth goes " + seen + " (wanted " + wanted + ")");
    }

    private static OriginalSteve shown(net.minecraft.client.Minecraft c) {
        return c.level.getEntitiesOfClass(OriginalSteve.class, c.player.getBoundingBox().inflate(12)).getFirst();
    }

    // ---- arms through heads -----------------------------------------------------------------

    /** Plays every gesture on the bare model and measures how deep an arm gets into his head or his other arm. */
    private static void poses(ClientGameTestContext context) {
        context.runOnClient(c -> {
            SteveModel m = new SteveModel(c.getEntityModels().bakeLayer(ModelLayers.PLAYER));
            for (Gesture g : Gesture.values()) {
                float head = 0, arms = 0;
                for (float yaw = -45; yaw <= 45; yaw += 45) {
                    for (float pitch = -30; pitch <= 30; pitch += 30) {
                        for (int t = 0; t <= g.ticks; t += 2) {
                            SteveRenderState s = new SteveRenderState();
                            s.yRot = yaw;
                            s.xRot = pitch;
                            s.ageInTicks = 100 + t;
                            s.gesture = g;
                            s.gestureTime = t;
                            m.setupAnim(s);
                            float right = depth(m.rightArm, -3, m.head), left = depth(m.leftArm, -1, m.head);
                            arms = Math.max(arms, depthInArm(m.rightArm, m.leftArm));
                            // A turned head's corner is in his shoulder anyway, as with every player: only count what the gesture adds.
                            s.gesture = null;
                            m.setupAnim(s);
                            head = Math.max(head, Math.max(right - depth(m.rightArm, -3, m.head), left - depth(m.leftArm, -1, m.head)));
                        }
                    }
                }
                // A raised shoulder under his chin is about 1; a hand on his face goes a little further.
                float most = g == Gesture.FACEPALM ? 2.4F : 1.5F;
                check(head < most && arms < 1.2F, String.format(java.util.Locale.ROOT, "%s: arm %.1f into his head, %.1f into the other arm", g, head, arms));
            }
        });
    }

    /** How far inside the head the 4 by 12 by 4 arm gets, in pixels; x is where its box starts. */
    private static float depth(ModelPart arm, float x, ModelPart head) {
        return inside(arm, x, head, -4, -8, -4, 4, 0, 4);
    }

    private static float depthInArm(ModelPart arm, ModelPart other) {
        return inside(arm, -3, other, -1, -2, -2, 3, 10, 2);
    }

    private static float inside(ModelPart arm, float x, ModelPart box, float x0, float y0, float z0, float x1, float y1, float z1) {
        Matrix4f m = at(box).invert().mul(at(arm));
        float deepest = 0;
        for (int i = 0; i <= 8; i++) {
            for (int j = 0; j <= 16; j++) {
                for (int k = 0; k <= 8; k++) {
                    Vector3f p = m.transformPosition(new Vector3f(x + i * 0.5F, -2 + j * 0.75F, -2 + k * 0.5F));
                    float in = Math.min(Math.min(Math.min(p.x - x0, x1 - p.x), Math.min(p.y - y0, y1 - p.y)), Math.min(p.z - z0, z1 - p.z));
                    deepest = Math.max(deepest, in);
                }
            }
        }
        return deepest;
    }

    private static Matrix4f at(ModelPart p) {
        return new Matrix4f().translation(p.x, p.y, p.z).rotateZYX(p.zRot, p.yRot, p.xRot);
    }

    // ---- a short film: FILM_DIR gets one picture per tick and voices.txt (milliseconds, recording) ----

    private static java.nio.file.Path dir;
    private static int frame;
    private static final List<String> VOICES = new ArrayList<>();
    private static final List<java.util.concurrent.CompletableFuture<Void>> WRITING = new ArrayList<>();

    /** "Cat" in the jukebox behind him, and he dances. voices.txt says how far into the disc the first picture is. */
    private static void dance(ClientGameTestContext context, TestServerContext server) {
        set(context, server);
        stage(context, server, 4.0, 0.0);
        net.minecraft.core.BlockPos at = server.computeOnServer(s -> {
            net.minecraft.core.BlockPos p = steve(s).blockPosition().offset(2, 0, 2);
            s.overworld().setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.JUKEBOX.defaultBlockState());
            if (s.overworld().getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity box) {
                box.setTheItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MUSIC_DISC_CAT));
            }
            return p;
        });
        for (int i = 0; i < 60 && server.computeOnServer(s -> dev.leftbehind.story.Discs.dance(steve(s)) == null); i++) context.waitTicks(10);
        camera(context, server, 5.2, 20, -7);
        VOICES.add("disc " + server.computeOnServer(s -> s.overworld().getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity box
                ? box.getSongPlayer().getTicksSinceSongStarted() * 50 : 0));
        roll(context, 330);
        context.waitTicks(10);
        save();
    }

    private static void film(ClientGameTestContext context, TestServerContext server) {
        set(context, server);
        stage(context, server, 2.9, 0.0);
        // He just stands there: breathing, blinking, glancing about.
        camera(context, server, 2.9, 0, 4);
        roll(context, 40);
        // His mouth, from close by, then from the side.
        camera(context, server, 1.7, 0, 3);
        line(context, server, "Hey. It's you.", null, null);
        line(context, server, "Hey. Sleep okay? I slept great.", Emotion.HAPPY, null);
        line(context, server, "Behind you. ...sorry. That sounded worse than I meant.", null, null);
        camera(context, server, 1.7, 40, 3);
        line(context, server, "No. No, no, no. Not that. Not near the house.", Emotion.ANGRY, null);
        line(context, server, "Thank you. For letting me say it.", Emotion.SAD, null);
        // From a step back.
        camera(context, server, 2.9, 0, 4);
        line(context, server, "Hey. It's you.", null, Gesture.WAVE);
        line(context, server, "I don't know. I just know it's true.", null, Gesture.SHRUG);
        // Without words, and one running into the next.
        for (Object[] beat : new Object[][] {
                {Emotion.SMUG, Gesture.CROSS_ARMS, 25}, {Emotion.THINKING, Gesture.THINK, -25}, {Emotion.DEADPAN, Gesture.FACEPALM, 25},
                {Emotion.AMUSED, Gesture.LAUGH, -25}, {Emotion.SURPRISED, Gesture.HANDS_UP, 0}, {Emotion.HAPPY, Gesture.CHEER, 25},
                {Emotion.CURIOUS, Gesture.LEAN_IN, 70}, {Emotion.TIRED, Gesture.STRETCH, 0}, {Emotion.PAIN, null, 25}}) {
            Emotion e = (Emotion) beat[0];
            Gesture g = (Gesture) beat[1];
            camera(context, server, 2.9, (Integer) beat[2], 0);
            server.runOnServer(s -> {
                Expression.feel(steve(s), e, 1.0F, 50);
                if (g != null) Expression.gesture(steve(s), g, true);
            });
            roll(context, g == null ? 60 : Math.max(55, g.ticks + 6));
        }
        context.waitTicks(10);
        save();
    }

    static void set(ClientGameTestContext context, TestServerContext server) {
        dir = java.nio.file.Path.of(System.getenv().getOrDefault("FILM_DIR", "/tmp/facefilm"));
        try {
            java.nio.file.Files.createDirectories(dir);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        server.runCommand("gamerule send_command_feedback false");
        // Only the lines below: anything else he says would be a moving mouth without a sound.
        server.runOnServer(s -> Manners.hush(SteveMemory.get(s), s.overworld().getGameTime(), 20 * 60 * 10));
        context.runOnClient(m -> {
            m.getWindow().setWindowed(1280, 720);
            m.options.fov().set(50);
            if (!m.gui.hud.isHidden()) m.gui.hud.toggle();
        });
        context.waitTicks(20);
    }

    static void save() {
        java.util.concurrent.CompletableFuture.allOf(WRITING.toArray(new java.util.concurrent.CompletableFuture[0])).join();
        try {
            java.nio.file.Files.write(dir.resolve("voices.txt"), VOICES);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Moves you around him: angle 0 is in front of him, 90 beside him; you look up degrees above his eyes. */
    private static void camera(ClientGameTestContext context, TestServerContext server, double distance, double angle, double up) {
        double a = Math.toRadians(angle);
        server.runCommand(String.format(java.util.Locale.ROOT, "execute at %s run tp @p ~%.3f ~ ~%.3f", STEVE, Math.sin(a) * distance, -Math.cos(a) * distance));
        server.runCommand("execute as @p at @s anchored eyes run tp @s ~ ~ ~ facing entity " + STEVE + " eyes");
        if (up != 0) server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~ ~" + -up);
        context.waitTicks(4);
    }

    private static void line(ClientGameTestContext context, TestServerContext server, String line, Emotion feel, Gesture gesture) {
        String voice = VoiceIndex.sound(VoiceIndex.STEVE, line);
        int ticks = VoiceIndex.ticks(voice);
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.steve(steve(s), line);
            if (feel != null) Expression.feel(steve(s), feel, 1.0F, ticks + 10);
            if (gesture != null) Expression.gesture(steve(s), gesture, true);
        });
        int heard = VOICES.size();
        for (int i = 0; i < Math.max(40, ticks + 20); i++) {
            roll(context, 1);
            // The picture just taken shows him this far into the line, so that is where the sound goes.
            float t = context.computeOnClient(c -> LipSync.time(shown(c).getId(), c.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
            if (t >= 0 && VOICES.size() == heard) VOICES.add(Math.round((frame - 1 - t) * 50) + " " + voice);
        }
    }

    private static String heard = "";

    /** Rolls on, and writes down which of his recordings starts when. */
    static void listen(ClientGameTestContext context, int ticks) {
        for (int i = 0; i < ticks; i++) {
            roll(context, 1);
            String last = String.valueOf(SteveVoice.RECENT.peekLast());
            float t = context.computeOnClient(c -> LipSync.time(shown(c).getId(), c.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
            if (t < 0 || last.equals(heard)) continue;
            heard = last;
            String voice = VoiceIndex.sound(VoiceIndex.STEVE, last.substring(last.indexOf(": ") + 2));
            if (voice != null) VOICES.add(Math.round((frame - 1 - t) * 50) + " " + voice);
        }
    }

    /** The number of the next picture. */
    static int frame() {
        return frame;
    }

    static void note(String file, List<String> lines) {
        try {
            java.nio.file.Files.write(dir.resolve(file), lines);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static void roll(ClientGameTestContext context, int ticks) {
        for (int i = 0; i < ticks; i++) {
            context.waitTick();
            int n = frame++;
            var written = new java.util.concurrent.CompletableFuture<Void>();
            WRITING.add(written);
            context.runOnClient(m -> net.minecraft.client.Screenshot.takeScreenshot(m.gameRenderer.mainRenderTarget(), image -> java.util.concurrent.CompletableFuture.runAsync(() -> {
                try (image) {
                    image.writeToFile(dir.resolve(String.format("%05d.png", n)));
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                } finally {
                    written.complete(null);
                }
            })));
        }
    }

    private static void crouch(ClientGameTestContext context, TestServerContext server) {
        stage(context, server, 2.5, 0.0);
        server.runCommand("data merge entity " + STEVE + " {NoAI:0b}");
        for (int i = 0; i < 2; i++) {
            context.runOnClient(c -> c.options.keyShift.setDown(true));
            context.waitTicks(4);
            context.runOnClient(c -> c.options.keyShift.setDown(false));
            context.waitTicks(4);
        }
        boolean back = false;
        for (int i = 0; i < 20 && !back; i++) {
            context.waitTicks(2);
            back = context.computeOnClient(c -> {
                int id = shown(c).getId();
                return FaceClient.face(id).gesture(FaceClient.age()) == Gesture.CROUCH_BACK;
            });
        }
        check(back, "crouches back when you crouch at him");
    }
}
