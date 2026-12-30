package studio.booger.manager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import studio.booger.features.Feature;
import studio.booger.features.modules.Module;
import studio.booger.Booger;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.EnumConverter;
import studio.booger.features.settings.Setting;
import studio.booger.util.traits.Jsonable;
import net.fabricmc.loader.api.FabricLoader;
import org.joml.Vector2f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;

public class ConfigManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("ConfigManager");
    private static final Path BOOGER_PATH = FabricLoader.getInstance().getGameDir().resolve("booger");
    private static final Path CONFIGS_PATH = BOOGER_PATH.resolve("configs");
    private static final Path FRIENDS_PATH = BOOGER_PATH.resolve("friends");
    private static final Path YEGOU_PATH = BOOGER_PATH.resolve("yegou");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final List<Jsonable> jsonables = new LinkedList<>();

    public void addConfig(Jsonable jsonable) {
        jsonables.add(jsonable);
    }

    public void load() {
        mkdirs();
        for (Jsonable jsonable : jsonables) {
            try {
                Path path = BOOGER_PATH.resolve(jsonable.getFileName());
                Path parent = path.getParent();
                if (parent != null) Files.createDirectories(parent);
                String read = Files.readString(path);
                jsonable.fromJson(JsonParser.parseString(read));
            } catch (Throwable e) {
                LOGGER.error("Failed to load", e);
            }
        }
    }

    public void save() {
        mkdirs();
        for (Jsonable jsonable : jsonables) {
            try {
                Path path = BOOGER_PATH.resolve(jsonable.getFileName());
                Path parent = path.getParent();
                if (parent != null) Files.createDirectories(parent);
                JsonElement json = jsonable.toJson();
                Files.writeString(path, GSON.toJson(json));
            } catch (Throwable e) {
                LOGGER.error("Failed to write to file", e);
            }
        }
    }

    public void saveModules() {
        mkdirs();
        if (Booger.moduleManager == null) return;
        writeJson(BOOGER_PATH.resolve(Booger.moduleManager.getFileName()), Booger.moduleManager);
    }

    public boolean clearLiveConfig() {
        if (Booger.moduleManager == null) return false;
        try {
            for (Module module : Booger.moduleManager.getModules()) {
                module.disable();
                module.reset();
            }
            saveModules();
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to clear live config", e);
            return false;
        }
    }

    public boolean saveNamed(String name) {
        Path path = configPath(name);
        if (path == null || Booger.moduleManager == null) return false;
        try {
            Files.createDirectories(CONFIGS_PATH);
            Files.writeString(path, GSON.toJson(Booger.moduleManager.toJson()));
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to save config {}", name, e);
            return false;
        }
    }

    public boolean loadNamed(String name) {
        Path path = configPath(name);
        if (path == null || Booger.moduleManager == null || !Files.isRegularFile(path)) return false;
        try {
            Booger.moduleManager.fromJson(JsonParser.parseString(Files.readString(path)));
            saveModules();
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to load config {}", name, e);
            return false;
        }
    }

    public boolean deleteNamed(String name) {
        Path path = configPath(name);
        if (path == null) return false;
        try {
            return Files.deleteIfExists(path);
        } catch (Throwable e) {
            LOGGER.error("Failed to delete config {}", name, e);
            return false;
        }
    }

    public List<String> listNamed() {
        List<String> names = new ArrayList<>();
        try {
            if (!Files.isDirectory(CONFIGS_PATH)) return names;
            try (var stream = Files.list(CONFIGS_PATH)) {
                stream.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".json"))
                        .map(path -> path.getFileName().toString().replaceFirst("\\.json$", ""))
                        .sorted(Comparator.naturalOrder())
                        .forEach(names::add);
            }
        } catch (Throwable e) {
            LOGGER.error("Failed to list configs", e);
        }
        return names;
    }

    public boolean migrateLegacyFriendFile() {
        Path legacy = BOOGER_PATH.resolve("friends.json");
        Path current = FRIENDS_PATH.resolve("DefaultFriend.json");
        try {
            if (!Files.exists(legacy)) return false;
            Files.createDirectories(FRIENDS_PATH);
            if (!Files.exists(current)) {
                try {
                    Files.move(legacy, current);
                } catch (Throwable moveFailure) {
                    Files.copy(legacy, current);
                }
            }
            Files.deleteIfExists(legacy);
            LOGGER.info("Migrated legacy friends.json to friends/DefaultFriend.json");
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to migrate legacy friends.json", e);
            return false;
        }
    }

    public boolean saveDefaultFriend() {
        if (Booger.friendManager == null) return false;
        Path path = FRIENDS_PATH.resolve("DefaultFriend.json");
        try {
            Files.createDirectories(FRIENDS_PATH);
            Files.writeString(path, GSON.toJson(Booger.friendManager.toJson()));
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to save DefaultFriend", e);
            return false;
        }
    }

    public boolean saveYegou() {
        if (Booger.yegouManager == null) return false;
        Path path = YEGOU_PATH.resolve("DefaultYegou.json");
        try {
            Files.createDirectories(YEGOU_PATH);
            Files.writeString(path, GSON.toJson(Booger.yegouManager.toJson()));
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to save DefaultYegou", e);
            return false;
        }
    }

    public boolean saveFriendNamed(String name) {
        Path path = friendPath(name);
        if (path == null || Booger.friendManager == null) return false;
        try {
            Files.createDirectories(FRIENDS_PATH);
            Files.writeString(path, GSON.toJson(Booger.friendManager.toJson()));
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to save friend list {}", name, e);
            return false;
        }
    }

    public boolean loadFriendNamed(String name) {
        Path path = friendPath(name);
        if (path == null || Booger.friendManager == null || !Files.isRegularFile(path)) return false;
        try {
            Booger.friendManager.fromJson(JsonParser.parseString(Files.readString(path)));
            saveDefaultFriend();
            return true;
        } catch (Throwable e) {
            LOGGER.error("Failed to load friend list {}", name, e);
            return false;
        }
    }

    public List<String> listFriendNamed() {
        List<String> names = new ArrayList<>();
        try {
            if (!Files.isDirectory(FRIENDS_PATH)) return names;
            try (var stream = Files.list(FRIENDS_PATH)) {
                stream.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".json"))
                        .map(path -> path.getFileName().toString().replace(".json", ""))
                        .sorted(Comparator.naturalOrder())
                        .forEach(names::add);
            }
        } catch (Throwable e) {
            LOGGER.error("Failed to list friend collections", e);
        }
        return names;
    }

    private void writeJson(Path path, Jsonable jsonable) {
        try {
            Files.writeString(path, GSON.toJson(jsonable.toJson()));
        } catch (Throwable e) {
            LOGGER.error("Failed to write {}", path, e);
        }
    }

    private static Path friendPath(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_-]+")) return null;
        return FRIENDS_PATH.resolve(name + ".json").normalize();
    }

    private static Path configPath(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_-]+")) return null;
        return CONFIGS_PATH.resolve(name + ".json").normalize();
    }

    private void mkdirs() {
        try {
            Files.createDirectories(CONFIGS_PATH);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create needed directories!", e);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void setValueFromJson(Feature feature, Setting setting, JsonElement element) {
        if (element == null || element.isJsonNull()) return;
        switch (setting.getType()) {
            case "Boolean" -> setting.setValue(element.getAsBoolean());
            case "Double" -> setting.setValue(element.getAsDouble());
            case "Float" -> setting.setValue(element.getAsFloat());
            case "Integer" -> setting.setValue(element.getAsInt());
            case "Long" -> setting.setValue(element.getAsLong());

            case "String" -> setting.setValue(element.getAsString());
            case "Bind" -> setting.setValue(new Bind(element.getAsInt()));
            case "Color" -> {
                try {
                    String colorStr = element.getAsString();
                    String[] parts = colorStr.split(",");
                    if (parts.length == 4) {
                        int r = Integer.parseInt(parts[0]);
                        int g = Integer.parseInt(parts[1]);
                        int b = Integer.parseInt(parts[2]);
                        int a = Integer.parseInt(parts[3]);
                        setting.setValue(new Color(r, g, b, a));
                    }
                } catch (Exception exception) {
                    LOGGER.error("Error parsing color for: {} : {}", feature.getName(), setting.getName());
                }
            }
            case "Pos" -> {
                try {
                    String posStr = element.getAsString();
                    String[] parts = posStr.split(",");
                    if (parts.length == 2) {
                        float x = Float.parseFloat(parts[0]);
                        float y = Float.parseFloat(parts[1]);
                        setting.setValue(new Vector2f(x, y));
                    }
                } catch (Exception exception) {
                    LOGGER.error("Error parsing position for: {} : {}", feature.getName(), setting.getName());
                }
            }
            case "Enum" -> {
                try {
                    Class<? extends Enum> enumClass = ((Enum<?>) setting.getValue()).getDeclaringClass();
                    EnumConverter converter = new EnumConverter(enumClass);
                    Enum value = converter.doBackward(element);
                    setting.setValue(value);
                } catch (Exception exception) {
                    LOGGER.error("Error parsing enum for {}.{}: {}", feature.getName(), setting.getName(), exception);
                }
            }
            default -> LOGGER.error("Unknown Setting type for: {} : {}", feature.getName(), setting.getName());
        }
    }
}
