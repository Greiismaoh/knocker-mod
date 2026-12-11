package dev.knocker.obsessed.logic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.knocker.obsessed.Config;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Minimal translation layer. English text is the key; if the selected language has an entry for it
 * (data/obsessedknocker/strings_<code>.json) that text is used, otherwise the English text is shown.
 * Works on both client and server, using the "language" option of the common config.
 */
public final class Lang {
    private static final Map<String, String> TABLE = new HashMap<>();
    private static String loadedFor = null;

    private Lang() {}

    public static String code() {
        try {
            return Config.LANGUAGE.get();
        } catch (Exception e) {
            return "en";
        }
    }

    private static synchronized void ensureLoaded() {
        String code = code();
        if (code.equals(loadedFor)) return;
        loadedFor = code;
        TABLE.clear();
        if (code.equals("en")) return;
        try (InputStream in = Lang.class.getResourceAsStream("/data/obsessedknocker/strings_" + code + ".json")) {
            if (in == null) return;
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                TABLE.put(e.getKey(), e.getValue().getAsString());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static String t(String english) {
        ensureLoaded();
        String v = TABLE.get(english);
        return v != null ? v : english;
    }

    public static String f(String english, Object... args) {
        return String.format(t(english), args);
    }
}
