package dev.leftbehind.client.talk;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.talk.SpeechPayload;
import dev.leftbehind.talk.VoiceIndex;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Shows what Steve and the others say: typed out above their heads, and as a subtitle box
 * just above the hotbar, so it can't get lost in chat.
 */
public final class SpeechClient {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "speech");
    /** Characters typed out per tick. */
    private static final float TYPING = 1.6F;
    private static final int BUBBLE_WIDTH = 180;

    /** Where the recorded voices live: assets/leftbehind_voice, made by tools/make_voice.py. */
    private static final String VOICE_NAMESPACE = "leftbehind_voice";

    private record Line(int entityId, String speaker, int color, String text, int start, int ticks, int style, float typing) {
        int end() {
            return start + ticks;
        }
    }

    private static final Map<Integer, Line> BUBBLES = new HashMap<>();
    private static final ArrayDeque<Line> SUBTITLES = new ArrayDeque<>();
    private static int age;
    private static int voiced;

    private SpeechClient() {}

    private static final java.util.Map<Integer, SoundInstance> PLAYING = new java.util.HashMap<>();

    public static void receive(SpeechPayload payload) {
        // A new line from someone cuts off whatever they were still saying.
        if (payload.entityId() >= 0) {
            SoundInstance old = PLAYING.remove(payload.entityId());
            if (old != null) Minecraft.getInstance().getSoundManager().stop(old);
        }
        float typing = TYPING;
        int voiceTicks = VoiceIndex.ticks(payload.voice());
        if (voiceTicks > 0 && play(payload)) {
            // Type it out at the pace he says it, so the words and the voice end together.
            typing = Mth.clamp(payload.text().length() / (voiceTicks * 0.9F), 0.35F, TYPING);
        }
        Line line = new Line(payload.entityId(), payload.speaker(), payload.color(), payload.text(), age, payload.ticks(), payload.style(), typing);
        // The speaker's mouth moves with it.
        if (payload.style() == SpeechPayload.SPOKEN) {
            dev.leftbehind.client.face.LipSync.start(payload.entityId(), voiceTicks > 0 && PLAYING.containsKey(payload.entityId()) ? payload.voice() : "", payload.text(), typing);
        }
        if (payload.style() == SpeechPayload.SPOKEN && payload.entityId() >= 0) BUBBLES.put(payload.entityId(), line);
        SUBTITLES.addLast(line);
        while (SUBTITLES.size() > 3) SUBTITLES.removeFirst();
    }

    /** Plays the recording: from his mouth if he's in sight of the world, in your head if it's a whisper. */
    private static boolean play(SpeechPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return false;
        Identifier id = Identifier.fromNamespaceAndPath(VOICE_NAMESPACE, payload.voice());
        if (client.getSoundManager().getSoundEvent(id) == null) return false;
        // While he speaks the rest of the world steps back, and he is heard from as far away as he can be seen: every word of his counts.
        boolean his = "???".equals(payload.speaker());
        if (his) {
            dev.dread.client.Hush.VOICES.add(VOICE_NAMESPACE);
            dev.dread.client.Hush.duck(Math.min(VoiceIndex.ticks(payload.voice()), 200));
        }
        SoundInstance sound;
        Entity speaker = payload.entityId() >= 0 ? client.level.getEntity(payload.entityId()) : null;
        if (payload.style() == SpeechPayload.SPOKEN && speaker != null) {
            sound = new EntityBoundSoundInstance(SoundEvent.createVariableRangeEvent(id), SoundSource.VOICE, his ? 3.0F : 1.0F, 1.0F, speaker, client.level.getRandom().nextLong());
        } else {
            sound = new SimpleSoundInstance(id, SoundSource.VOICE, 1.0F, 1.0F, client.level.getRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        }
        client.getSoundManager().play(sound);
        if (payload.entityId() >= 0) PLAYING.put(payload.entityId(), sound);
        voiced++;
        return true;
    }

    /** How many lines have been played out loud this session (for the in-game test). */
    public static int voicedLines() {
        return voiced;
    }

    public static void reset() {
        BUBBLES.clear();
        PLAYING.clear();
        SUBTITLES.clear();
    }

    public static void tick(Minecraft client) {
        if (client.level == null) {
            reset();
            return;
        }
        if (client.isPaused()) return;
        age++;
        BUBBLES.values().removeIf(line -> age > line.end());
        SUBTITLES.removeIf(line -> age > line.end());
    }

    private static int shown(Line line, float partial) {
        return Math.min(line.text().length(), (int) ((age + partial - line.start()) * line.typing()) + 1);
    }

    /** Splits the whole line first, then reveals it, so words don't jump between rows while it types. */
    private static List<String> typed(Font font, Line line, int width, float partial) {
        List<String> rows = new ArrayList<>();
        int left = shown(line, partial);
        for (FormattedText part : font.getSplitter().splitLines(line.text(), width, Style.EMPTY)) {
            if (left <= 0) break;
            String row = part.getString();
            rows.add(row.substring(0, Math.min(row.length(), left)));
            left -= row.length() + 1;
        }
        return rows;
    }

    /** The rows to draw above this entity's head right now, top row first, or null if it isn't talking. */
    public static @Nullable List<Component> bubble(int entityId, float partial) {
        Line line = BUBBLES.get(entityId);
        if (line == null) return null;
        // While the credits roll, words go in the subtitle box under them, not over the names.
        if (dev.leftbehind.client.fx.EndScreens.creditsOn()) return null;
        List<Component> rows = new ArrayList<>();
        for (String row : typed(Minecraft.getInstance().font, line, BUBBLE_WIDTH, partial)) rows.add(Component.literal(row));
        return rows;
    }

    private static boolean bubbleInView(Minecraft client, int entityId) {
        if (client.level == null || entityId < 0 || dev.leftbehind.client.fx.EndScreens.creditsOn()) return false;
        Entity speaker = client.level.getEntity(entityId);
        if (speaker == null) return false;
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        Vec3 head = speaker.position().add(0, speaker.getBbHeight() + 0.4, 0);
        Vec3 to = head.subtract(eye);
        double dist = to.length();
        if (dist > 24.0 || dist < 0.01) return false;
        Vector3fc forward = camera.forwardVector();
        double dot = (to.x * forward.x() + to.y * forward.y() + to.z * forward.z()) / dist;
        return dot > 0.82;
    }

    /** The subtitle box above the hotbar. */
    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        if (SUBTITLES.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.gui.hud.isHidden()) return;
        Font font = client.font;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        int screenW = graphics.guiWidth();
        int width = Math.min(320, screenW - 40);
        // Under the credits, down by the hotbar and on a darker box, so the two don't run into each other.
        boolean credits = dev.leftbehind.client.fx.EndScreens.creditsOn();
        // Clear of the line the game writes above the hotbar (where he is, "you can sleep only at night").
        int bottom = graphics.guiHeight() - (credits ? 28 : 84);
        // Newest at the bottom, older lines above it.
        Iterator<Line> it = SUBTITLES.descendingIterator();
        while (it.hasNext()) {
            Line line = it.next();
            // If you're looking at him, his words are already above his head. The subtitle is for when you're not.
            if (line.style() == SpeechPayload.SPOKEN && bubbleInView(client, line.entityId())) continue;
            Component name = Component.literal(line.speaker() + ": ").withStyle(s -> s.withColor(TextColor.fromRgb(line.color())));
            int nameW = font.width(name);
            List<String> rows = typed(font, line, width - nameW, partial);
            if (rows.isEmpty()) continue;
            int rowsW = 0;
            for (String row : rows) rowsW = Math.max(rowsW, font.width(row));
            int boxW = nameW + rowsW;
            int boxH = rows.size() * 10;
            int x = (screenW - boxW) / 2;
            int y = bottom - boxH;
            float fade = Mth.clamp((line.end() - age - partial) / 12.0F, 0.0F, 1.0F);
            if (fade <= 0.02F) continue;
            graphics.fill(x - 4, y - 3, x + boxW + 4, y + boxH + 1, ARGB.color((credits ? 0.85F : 0.55F) * fade, 0x000000));
            graphics.text(font, name, x, y, ARGB.white(fade));
            int textColor = line.style() == SpeechPayload.WHISPER ? ARGB.color(fade, 0xB8B8B8) : ARGB.white(fade);
            for (int i = 0; i < rows.size(); i++) {
                graphics.text(font, rows.get(i), x + nameW, y + i * 10, textColor);
            }
            bottom = y - 6;
        }
    }
}
