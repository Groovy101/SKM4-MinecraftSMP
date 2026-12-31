package dev.skm4.fair;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The files of the pack on the day this jar was built, with all their earlier versions: fingerprint to {name, file name, Modrinth
 * project, path in the pack}. Made by tools/history.mjs.
 */
public final class PackHistory {
    public static final Map<String, List<String>> FILES = load();

    private PackHistory() {
    }

    public static boolean has(List<String> hashes) {
        return hashes.stream().anyMatch(h -> FILES.containsKey(Hashes.key(h)));
    }

    private static Map<String, List<String>> load() {
        try (Reader in = new InputStreamReader(PackHistory.class.getResourceAsStream("/skm4fair/pack_history.json"), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(in, new TypeToken<HashMap<String, List<String>>>() { }.getType());
        } catch (Exception e) {
            SKM4Fair.LOG.error("[SKM4 fair play] The built-in list of pack files is missing", e);
            return Map.of();
        }
    }
}
