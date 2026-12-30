package studio.booger.util.lang;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class Translations {
    public enum Language {ENGLISH, CHINESE}

    private static final Map<Language, Map<String, String>> TABLES = new HashMap<>();
    private static volatile boolean loaded;

    private Translations() {
    }

    private static void ensureLoaded() {
        if (loaded) return;
        synchronized (TABLES) {
            if (loaded) return;
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.getResourceManager() == null) return;
            TABLES.put(Language.CHINESE, load("zh_cn"));
            TABLES.put(Language.ENGLISH, load("en_us"));
            loaded = true;
        }
    }

    public static void reload() {
        synchronized (TABLES) {
            TABLES.clear();
            loaded = false;
        }
        ensureLoaded();
    }

    private static Map<String, String> load(String code) {
        Map<String, String> table = new HashMap<>();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getResourceManager() == null) return table;

        byte[] bytes = readResource(minecraft, "lang/" + code + ".dat");
        boolean encrypted = bytes != null;
        if (!encrypted) {
            bytes = readResource(minecraft, "lang/" + code + ".json");
        }
        if (bytes == null) return table;

        byte[] plaintext = encrypted ? decryptLang(bytes) : bytes;
        try (var reader = new InputStreamReader(new ByteArrayInputStream(plaintext), StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return table;
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
                JsonElement value = entry.getValue();
                if (value.isJsonPrimitive()) table.put(entry.getKey(), value.getAsString());
            }
        } catch (Throwable ignored) {

        }
        return table;
    }

    private static byte[] readResource(Minecraft minecraft, String path) {
        Identifier id = Identifier.fromNamespaceAndPath("booger", path);
        try (var stream = minecraft.getResourceManager().open(id)) {
            return stream.readAllBytes();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static byte[] decryptLang(byte[] data) {
        long k0 = 0x8A5B3C7D1E9F4065L ^ 0x6E2A4F8B1D3C5079L;
        long k1 = 0xC4E8A9B7D6F01325L ^ 0x3D7B1E9F5A6C2048L;
        byte[] out = new byte[data.length];
        for (int i = 0; i < data.length; i++) {
            long state = k0 ^ (long) i * 0x9E3779B97F4A7C15L;
            state ^= state >>> 33;
            state *= 0xFF51AFD7ED558CCDL;
            state ^= state >>> 33;
            out[i] = (byte) (data[i] ^ (state >>> 56) ^ (k1 >>> ((i & 7) * 8)));
            if ((i & 3) == 3) {
                k0 ^= k1;
                k1 = Long.rotateLeft(k1, 13) ^ 0x2545F4914F6CDD1DL;
            }
        }
        int n = out.length - 1;
        for (int i = 0; i < (n + 1) / 2; i++) {
            byte t = out[i];
            out[i] = out[n - i];
            out[n - i] = t;
        }
        return out;
    }

    private static String lookup(Language language, String key) {
        ensureLoaded();
        Map<String, String> table = TABLES.getOrDefault(language, Collections.emptyMap());
        String value = table.get(key);
        if (value == null && language == Language.CHINESE && key.startsWith("setting.") && key.endsWith(".name")) {
            String suffix = key.substring("setting.".length());
            int moduleEnd = suffix.indexOf('.');
            int nameEnd = suffix.lastIndexOf(".name");
            if (moduleEnd >= 0 && nameEnd > moduleEnd) {
                String settingName = suffix.substring(moduleEnd + 1, nameEnd);
                String marker = "." + settingName + ".name";
                for (Map.Entry<String, String> entry : table.entrySet()) {
                    if (entry.getKey().startsWith("setting.") && entry.getKey().endsWith(marker)) {
                        value = entry.getValue();
                        break;
                    }
                }
                if (value == null) value = settingNameFromWords(table, settingName);
            }
        }
        return value == null || value.isEmpty() ? null : value;
    }

    private static String settingNameFromWords(Map<String, String> table, String settingName) {
        String spaced = settingName.replaceAll("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])", " ");
        String[] words = spaced.replace('-', ' ').split("[^A-Za-z0-9]+");
        StringBuilder translated = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            String part = table.get("setting._words." + word + ".name");
            if (part == null) return null;
            translated.append(part);
        }
        return translated.isEmpty() ? null : translated.toString();
    }

    public static String resolve(Language language, String key, String fallback) {
        if (language == null || language == Language.ENGLISH) {
            String english = lookup(Language.ENGLISH, key);
            return english == null ? fallback : english;
        }
        String translated = lookup(language, key);
        return translated == null ? fallback : translated;
    }

    public static String moduleNameKey(String module) {
        return "module." + module + ".name";
    }

    public static String moduleDescKey(String module) {
        return "module." + module + ".desc";
    }

    public static String settingNameKey(String module, String setting) {
        return "setting." + module + "." + setting + ".name";
    }

    public static String settingDescKey(String module, String setting) {
        return "setting." + module + "." + setting + ".desc";
    }
}
