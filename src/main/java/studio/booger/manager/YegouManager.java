package studio.booger.manager;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import studio.booger.Booger;
import studio.booger.util.traits.Jsonable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class YegouManager implements Jsonable {
    private static final Set<String> BUILTIN = Set.of("_XiaoMiaoMiao_");
    private final List<String> yegou = new ArrayList<>();

    public void init() {
        Booger.configManager.addConfig(this);
        for (String name : BUILTIN) {
            if (!isYegou(name)) {
                yegou.add(name);
            }
        }
    }

    public boolean isYegou(String name) {
        return this.yegou.stream().anyMatch(y -> y.equalsIgnoreCase(name));
    }

    public boolean isBuiltin(String name) {
        return BUILTIN.contains(name);
    }

    public boolean addYegou(String name) {
        if (name != null && !name.isBlank() && !isYegou(name)) {
            this.yegou.add(name);
            sync();
            return true;
        }
        return false;
    }

    public void removeYegou(String name) {
        if (isBuiltin(name)) return;
        if (yegou.removeIf(s -> s.equalsIgnoreCase(name))) {
            sync();
        }
    }

    public List<String> getYegou() {
        return this.yegou;
    }

    private void sync() {
        if (Booger.configManager != null) {
            Booger.configManager.saveYegou();
        }
    }

    @Override
    public JsonElement toJson() {
        JsonObject object = new JsonObject();
        JsonArray array = new JsonArray();
        for (String name : yegou) {
            array.add(name);
        }
        object.add("yegou", array);
        return object;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()
                || !element.getAsJsonObject().has("yegou")) return;
        yegou.clear();
        for (JsonElement e : element.getAsJsonObject().get("yegou").getAsJsonArray()) {
            yegou.add(e.getAsString());
        }
    }

    @Override
    public String getFileName() {
        return "yegou/DefaultYegou.json";
    }
}
