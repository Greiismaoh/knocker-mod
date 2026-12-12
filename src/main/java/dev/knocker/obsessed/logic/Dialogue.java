package dev.knocker.obsessed.logic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.RandomSource;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * All Knocker lines. Loaded from data/obsessedknocker/dialogue.json.
 * Structure: pool -> 4 tiers -> entries; an entry is either one line or a list of lines
 * that are said one after another.
 */
public final class Dialogue {
    private static final Map<String, List<List<String[]>>> POOLS = new HashMap<>();
    private static boolean loaded = false;

    private Dialogue() {}

    private static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        loadFile("dialogue.json");
        loadFile("dialogue_extra.json");
        String code = Lang.code();
        if (!code.equals("en")) {
            loadFile("dialogue_" + code + ".json");
            loadFile("dialogue_extra_" + code + ".json");
            loadFile("dialogue_mech_" + code + ".json"); // 1.8.0: sueno, celos, guardian, recuerdos, acecho
        }
    }

    private static void loadFile(String file) {
        try (InputStream in = Dialogue.class.getResourceAsStream("/data/obsessedknocker/" + file)) {
            if (in == null) return;
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            // cada clave de primer nivel es un grupo (R, T, L, E, C...); se leen todos los que haya
            for (Map.Entry<String, JsonElement> g : root.entrySet()) {
                if (g.getValue().isJsonObject()) readGroup(g.getValue().getAsJsonObject());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void readGroup(JsonObject group) {
        for (Map.Entry<String, JsonElement> e : group.entrySet()) {
            List<List<String[]>> tiers = new ArrayList<>();
            for (JsonElement tierEl : e.getValue().getAsJsonArray()) {
                List<String[]> entries = new ArrayList<>();
                for (JsonElement entry : tierEl.getAsJsonArray()) {
                    if (entry.isJsonArray()) {
                        JsonArray arr = entry.getAsJsonArray();
                        String[] lines = new String[arr.size()];
                        for (int i = 0; i < lines.length; i++) lines[i] = arr.get(i).getAsString();
                        entries.add(lines);
                    } else {
                        entries.add(new String[]{entry.getAsString()});
                    }
                }
                tiers.add(entries);
            }
            POOLS.put(e.getKey(), tiers);
        }
    }

    public static boolean has(String pool) {
        ensureLoaded();
        return POOLS.containsKey(pool);
    }

    /** Same as {@link #pick} but returns null when the pool does not exist or is empty for that tier. */
    public static String[] pickOrNull(String pool, int tier, RandomSource rnd) {
        ensureLoaded();
        List<List<String[]>> tiers = POOLS.get(pool);
        if (tiers == null || tiers.isEmpty()) return null;
        List<String[]> entries = tiers.get(Math.max(0, Math.min(tiers.size() - 1, tier)));
        if (entries.isEmpty()) return null;
        return entries.get(rnd.nextInt(entries.size()));
    }

    /** Returns the lines of one random entry of the pool for that tier (never null). */
    public static String[] pick(String pool, int tier, RandomSource rnd) {
        ensureLoaded();
        List<List<String[]>> tiers = POOLS.get(pool);
        if (tiers == null || tiers.isEmpty()) return new String[]{"..."};
        List<String[]> entries = tiers.get(Math.max(0, Math.min(tiers.size() - 1, tier)));
        if (entries.isEmpty()) return new String[]{"..."};
        return entries.get(rnd.nextInt(entries.size()));
    }
}
