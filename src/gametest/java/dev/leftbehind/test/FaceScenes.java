package dev.leftbehind.test;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.face.FaceClient;
import dev.leftbehind.client.face.LipSync;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.Expression;
import dev.leftbehind.face.Gesture;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.talk.VoiceIndex;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.server.MinecraftServer;

/**
 * Steve's face and body (LB_QUICK=face): every emotion close up, every gesture from a step back, his mouth moving with a
 * recorded line, the way lines are read, and crouching back at you. LB_FACE=e,g,l,r,c picks parts.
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
        String only = System.getenv().getOrDefault("LB_FACE", "r,e,g,l,c");
        if (only.contains("film")) {
            film(context, server);
            return;
        }
        if (only.contains("r")) reading();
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
                int id = c.level.getEntitiesOfClass(OriginalSteve.class, c.player.getBoundingBox().inflate(8)).getFirst().getId();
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
        // A line he has a recording of.
        String line = server.computeOnServer(s -> {
            for (String l : new String[] {"Hello.", "Hey.", "Yeah.", "Okay.", "Thanks.", "Hi.", "Hello!", "Hey!"}) {
                if (!VoiceIndex.sound(VoiceIndex.STEVE, l).isEmpty()) return l;
            }
            return null;
        });
        check(line != null, "found a recorded line: " + line);
        if (line == null) return;
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.steve(steve(s), line);
        });
        float max = 0;
        int open = 0;
        for (int i = 0; i < 40; i++) {
            context.waitTicks(1);
            float level = context.computeOnClient(c -> {
                int id = c.level.getEntitiesOfClass(OriginalSteve.class, c.player.getBoundingBox().inflate(8)).getFirst().getId();
                return LipSync.level(id, 0.0F);
            });
            max = Math.max(max, level);
            if (level > 0.3F) open++;
            if (i == 8) context.takeScreenshot(TestScreenshotOptions.of("lips_talking"));
        }
        check(max > 0.6F && open >= 3, "mouth follows the recording (loudest " + max + ", open " + open + " ticks)");
    }

    // ---- a short film for Temur: FILM_DIR gets one picture per tick and voices.txt (frame, recording) ----

    private static java.nio.file.Path dir;
    private static int frame;
    private static final List<String> VOICES = new ArrayList<>();
    private static final List<java.util.concurrent.CompletableFuture<Void>> WRITING = new ArrayList<>();

    private static void film(ClientGameTestContext context, TestServerContext server) {
        dir = java.nio.file.Path.of(System.getenv().getOrDefault("FILM_DIR", "/tmp/facefilm"));
        try {
            java.nio.file.Files.createDirectories(dir);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        server.runCommand("gamerule send_command_feedback false");
        context.runOnClient(m -> {
            m.getWindow().setWindowed(1280, 720);
            m.options.fov().set(50);
            if (!m.gui.hud.isHidden()) m.gui.hud.toggle();
        });
        context.waitTicks(20);
        stage(context, server, 2.9, 0.0);
        server.runCommand("execute as @p at @s run tp @s ~ ~ ~ ~ ~-4");
        // He just stands there: breathing, blinking, glancing about, then the "hm?" when you keep looking at him.
        roll(context, 70);
        line(context, server, "Hey. It's you.", null, Gesture.WAVE);
        line(context, server, "Hey. Sleep okay? I slept great.", Emotion.HAPPY, null);
        line(context, server, "I don't know. I just know it's true.", null, Gesture.SHRUG);
        line(context, server, "Behind you. ...sorry. That sounded worse than I meant.", Emotion.AFRAID, Gesture.GLANCE_BACK);
        line(context, server, "No. No, no, no. Not that. Not near the house.", Emotion.ANGRY, Gesture.SHAKE_HEAD);
        line(context, server, "Thank you. For letting me say it.", Emotion.SAD, null);
        // Without words.
        for (Object[] beat : new Object[][] {
                {Emotion.SMUG, Gesture.CROSS_ARMS}, {Emotion.THINKING, Gesture.THINK}, {Emotion.DEADPAN, Gesture.FACEPALM},
                {Emotion.AMUSED, Gesture.LAUGH}, {Emotion.SURPRISED, Gesture.HANDS_UP}, {Emotion.CURIOUS, Gesture.LEAN_IN},
                {Emotion.TIRED, Gesture.STRETCH}, {Emotion.POSSESSED, null}}) {
            Emotion e = (Emotion) beat[0];
            Gesture g = (Gesture) beat[1];
            server.runOnServer(s -> {
                Expression.feel(steve(s), e, 1.0F, 70);
                if (g != null) Expression.gesture(steve(s), g, true);
            });
            roll(context, g == null ? 80 : Math.max(55, g.ticks + 10));
        }
        context.waitTicks(10);
        java.util.concurrent.CompletableFuture.allOf(WRITING.toArray(new java.util.concurrent.CompletableFuture[0])).join();
        try {
            java.nio.file.Files.write(dir.resolve("voices.txt"), VOICES);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void line(ClientGameTestContext context, TestServerContext server, String line, Emotion feel, Gesture gesture) {
        String voice = VoiceIndex.sound(VoiceIndex.STEVE, line);
        int ticks = VoiceIndex.ticks(voice);
        VOICES.add(frame + " " + voice);
        server.runOnServer(s -> {
            SteveVoice.reset();
            SteveVoice.steve(steve(s), line);
            if (feel != null) Expression.feel(steve(s), feel, 1.0F, ticks + 30);
            if (gesture != null) Expression.gesture(steve(s), gesture, true);
        });
        roll(context, Math.max(40, ticks + 24));
    }

    private static void roll(ClientGameTestContext context, int ticks) {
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
                int id = c.level.getEntitiesOfClass(OriginalSteve.class, c.player.getBoundingBox().inflate(8)).getFirst().getId();
                return FaceClient.face(id).gesture(FaceClient.age()) == Gesture.CROUCH_BACK;
            });
        }
        check(back, "crouches back when you crouch at him");
    }
}
