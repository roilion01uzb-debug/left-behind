package dev.leftbehind.client.render.creature;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * Reads the creature shapes written by tools/make_creatures.py (assets/leftbehind/geo/NAME.json): a texture size and
 * a list of parts, each with a parent, a pivot, a rotation in degrees and its cubes.
 */
public final class Geo {
    private static final Map<String, JsonObject> CACHE = new HashMap<>();

    private Geo() {}

    private static JsonObject json(String name) {
        return CACHE.computeIfAbsent(name, n -> {
            try (InputStream in = Geo.class.getResourceAsStream("/assets/leftbehind/geo/" + n + ".json")) {
                if (in == null) throw new IllegalStateException("missing creature shape " + n);
                return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (java.io.IOException e) {
                throw new IllegalStateException("can't read creature shape " + n, e);
            }
        });
    }

    private static float f(JsonArray a, int i) {
        return a.get(i).getAsFloat();
    }

    public static LayerDefinition layer(String name) {
        JsonObject json = json(name);
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        parts.put("root", mesh.getRoot());
        for (JsonElement e : json.getAsJsonArray("parts")) {
            JsonObject part = e.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement c : part.getAsJsonArray("cubes")) {
                JsonObject cube = c.getAsJsonObject();
                JsonArray uv = cube.getAsJsonArray("uv"), o = cube.getAsJsonArray("origin"), s = cube.getAsJsonArray("size");
                float inflate = cube.has("inflate") ? cube.get("inflate").getAsFloat() : 0.0F;
                cubes.texOffs(uv.get(0).getAsInt(), uv.get(1).getAsInt())
                        .addBox(f(o, 0), f(o, 1), f(o, 2), f(s, 0), f(s, 1), f(s, 2), new CubeDeformation(inflate));
            }
            JsonArray pivot = part.getAsJsonArray("pivot");
            JsonArray rot = part.has("rotation") ? part.getAsJsonArray("rotation") : null;
            PartPose pose = PartPose.offsetAndRotation(f(pivot, 0), f(pivot, 1), f(pivot, 2),
                    rot == null ? 0 : f(rot, 0) * Mth.DEG_TO_RAD, rot == null ? 0 : f(rot, 1) * Mth.DEG_TO_RAD, rot == null ? 0 : f(rot, 2) * Mth.DEG_TO_RAD);
            PartDefinition parent = parts.get(part.get("parent").getAsString());
            String id = part.get("name").getAsString();
            parts.put(id, parent.addOrReplaceChild(id, cubes, pose));
        }
        JsonArray tex = json.getAsJsonArray("texture");
        return LayerDefinition.create(mesh, tex.get(0).getAsInt(), tex.get(1).getAsInt());
    }

    /** Every named part of a baked model, found by walking the parent chain from the shape file. */
    public static Map<String, ModelPart> parts(String name, ModelPart root) {
        Map<String, String> parent = new LinkedHashMap<>();
        for (JsonElement e : json(name).getAsJsonArray("parts")) {
            JsonObject part = e.getAsJsonObject();
            parent.put(part.get("name").getAsString(), part.get("parent").getAsString());
        }
        Map<String, ModelPart> found = new HashMap<>();
        for (String id : parent.keySet()) {
            List<String> path = new ArrayList<>();
            for (String at = id; !at.equals("root"); at = parent.get(at)) path.addFirst(at);
            ModelPart p = root;
            for (String step : path) p = p.getChild(step);
            found.put(id, p);
        }
        return found;
    }
}
