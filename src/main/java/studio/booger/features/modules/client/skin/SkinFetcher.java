package studio.booger.features.modules.client.skin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class SkinFetcher {
    private static final String USER_AGENT = "Onyx/1.0";
    private static final Map<String, SkinCacheEntry> CACHE = new ConcurrentHashMap<>();

    private SkinFetcher() {
    }

    public static SkinCacheEntry fetchSkin(String playerName) {
        String key = cacheKey(playerName);
        SkinCacheEntry cached = getCached(playerName);
        if (cached != null) return cached;

        try {
            String uuid = fetchUUID(playerName);
            if (uuid == null) return null;

            SkinInfo skinInfo = fetchSkinInfo(uuid);
            if (skinInfo == null) return null;

            NativeImage image = downloadSkin(skinInfo);
            if (image == null) return null;

            Identifier id = Identifier.fromNamespaceAndPath("booger", "skin/custom_" + sanitizePath(key));
            SkinCacheEntry entry = new SkinCacheEntry(id, skinInfo.slim(), playerName, System.currentTimeMillis());
            CACHE.put(key, entry);

            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(() -> registerTexture(minecraft, key, entry, image));
            return entry;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static SkinCacheEntry getCached(String playerName) {
        String key = cacheKey(playerName);
        SkinCacheEntry entry = CACHE.get(key);
        if (entry != null && !entry.isExpired()) return entry;
        if (entry != null) CACHE.remove(key, entry);
        return null;
    }

    public static void clearCache(String playerName) {
        CACHE.remove(cacheKey(playerName));
    }

    private static void registerTexture(Minecraft minecraft, String key, SkinCacheEntry entry, NativeImage image) {
        DynamicTexture texture = null;
        try {
            texture = new DynamicTexture(() -> entry.identifier().toString(), image);
            minecraft.getTextureManager().register(entry.identifier(), texture);
            entry.markRegistered();
        } catch (Throwable ignored) {
            if (texture != null) texture.close();
            else image.close();
            CACHE.remove(key, entry);
        }
    }

    private static String fetchUUID(String playerName) throws Exception {
        String encodedName = URLEncoder.encode(playerName, StandardCharsets.UTF_8).replace("+", "%20");
        URL url = URI.create("https://api.mojang.com/users/profiles/minecraft/" + encodedName).toURL();
        HttpURLConnection connection = openConnection(url, 5000);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            JsonObject object = readJson(connection);
            return object.has("id") ? object.get("id").getAsString() : null;
        } finally {
            connection.disconnect();
        }
    }

    private static SkinInfo fetchSkinInfo(String uuid) throws Exception {
        URL url = URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid.replace("-", "")).toURL();
        HttpURLConnection connection = openConnection(url, 5000);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;

            JsonObject root = readJson(connection);
            JsonArray properties = root.has("properties") && root.get("properties").isJsonArray()
                    ? root.getAsJsonArray("properties")
                    : null;
            if (properties == null) return null;

            String encoded = null;
            for (int index = 0; index < properties.size(); index++) {
                JsonObject property = properties.get(index).getAsJsonObject();
                if ("textures".equals(property.has("name") ? property.get("name").getAsString() : "")) {
                    encoded = property.has("value") ? property.get("value").getAsString() : null;
                    break;
                }
            }
            if (encoded == null) return null;

            JsonObject textureJson = JsonParser.parseString(new String(
                    Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject textures = textureJson.getAsJsonObject("textures");
            if (textures == null) return null;

            JsonObject skin = textures.getAsJsonObject("SKIN");
            if (skin == null || !skin.has("url")) return null;

            JsonObject metadata = skin.getAsJsonObject("metadata");
            boolean slim = metadata != null && metadata.has("model")
                    && "slim".equals(metadata.get("model").getAsString());
            return new SkinInfo(skin.get("url").getAsString(), slim);
        } finally {
            connection.disconnect();
        }
    }

    private static NativeImage downloadSkin(SkinInfo info) throws Exception {
        HttpURLConnection connection = openConnection(URI.create(info.url()).toURL(), 10000);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            try (InputStream input = connection.getInputStream()) {
                return NativeImage.read(input);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection openConnection(URL url, int readTimeout) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(readTimeout);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        return connection;
    }

    private static JsonObject readJson(HttpURLConnection connection) throws Exception {
        try (InputStream input = connection.getInputStream()) {
            return JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static String cacheKey(String playerName) {
        return playerName.toLowerCase(Locale.ROOT);
    }

    private static String sanitizePath(String value) {
        return value.replaceAll("[^a-z0-9/._-]", "_");
    }

    private record SkinInfo(String url, boolean slim) {
    }
}
