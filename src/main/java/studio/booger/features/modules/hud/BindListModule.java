package studio.booger.features.modules.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import studio.booger.Booger;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.gui.HudEditorScreen;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.render.StrinovaBlur;
import org.joml.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class BindListModule extends HudModule {
    public static BindListModule INSTANCE;

    public final Setting<Color> color = color("Color", new Color(255, 255, 255, 255));
    public final Setting<Boolean> background = bool("Background", true);
    public final Setting<Integer> bgAlpha = num("BgAlpha", 131, 0, 255);
    public final Setting<Boolean> onlyEnabled = bool("OnlyEnabled", false);

    public final Setting<Boolean> blur = bool("Blur", true);
    public final Setting<Integer> blurRadius = num("BlurRadius", 1, 1, 20);
    public final Setting<Integer> blurStrength = num("BlurStrength", 100, 0, 100);

    public final Setting<Boolean> combat = bool("Combat", true);
    public final Setting<Boolean> movement = bool("Movement", false);
    public final Setting<Boolean> render = bool("Render", false);
    public final Setting<Boolean> client = bool("Client", false);
    public final Setting<Boolean> player = bool("Player", true);
    public final Setting<Boolean> misc = bool("Misc", false);

    private final Set<String> hiddenModules = ConcurrentHashMap.newKeySet();

    public BindListModule() {
        super("BindList", "Displays all modules assigned to a keybind.", 100.0f, 40.0f);
        pos.setValueNoEvent(new Vector2f(0.0f, 0.2074074f));
        bgAlpha.setVisibility(v -> background.getValue());
        blurRadius.setVisibility(v -> blur.getValue());
        blurStrength.setVisibility(v -> blur.getValue());
        INSTANCE = this;
    }

    @Override
    protected void render(Render2DEvent event) {
        if (nullCheck()) return;

        List<Module> boundModules = collectBoundModules();
        int fontH = FontRenderUtil.height();
        int rowH = fontH + 2;

        if (boundModules.isEmpty() && mc.screen instanceof HudEditorScreen) {
            String preview = "Keybinds [Empty]";
            setWidth(FontRenderUtil.width(preview) + 8);
            setHeight(rowH + 15);
            super.render(event);

            int x = (int) getX();
            int y = (int) getY();
            event.getContext().fill(x, y, x + (int) getWidth(), y + (int) getHeight(), new Color(15, 15, 15, 120).getRGB());
            FontRenderUtil.draw(event.getContext(), preview, x + 4, y + 4, 0xFFFFFFFF, true);
            return;
        }

        if (boundModules.isEmpty()) return;

        int maxNameWidth = 0;
        for (Module mod : boundModules) {
            maxNameWidth = Math.max(maxNameWidth, FontRenderUtil.width(mod.getName()));
        }

        int statusWidth = FontRenderUtil.width("[toggled]");
        int totalWidth = maxNameWidth + statusWidth + 18;
        int totalHeight = 14 + (boundModules.size() * rowH) + 2;

        setWidth(totalWidth);
        setHeight(totalHeight);
        super.render(event);

        int posX = (int) getX();
        int posY = (int) getY();

        int topBarColor = color.getValue().getRGB();
        int bg = background.getValue() ? new Color(15, 15, 15, bgAlpha.getValue()).getRGB() : 0x00000000;

        if (blur.getValue()) {
            float strength = blurStrength.getValue() / 100.0f;
            StrinovaBlur.drawRect(
                    event.getContext(),
                    blurRadius.getValue(),
                    posX, posY,
                    totalWidth, totalHeight,
                    bg,
                    strength
            );
        } else if (background.getValue()) {
            event.getContext().fill(posX, posY, posX + totalWidth, posY + totalHeight, bg);
        }

        event.getContext().fill(posX, posY, posX + totalWidth, posY + 1, topBarColor);

        String title = "keybinds";
        float titleX = posX + (totalWidth - FontRenderUtil.width(title)) / 2.0f;
        FontRenderUtil.draw(event.getContext(), title, titleX, posY + 3, 0xFFFFFFFF, true);

        int curY = posY + 14;
        for (Module mod : boundModules) {
            boolean enabled = mod.isEnabled();
            String name = mod.getName();
            String status = enabled ? "§a[toggled]" : "§7[idle]";

            FontRenderUtil.draw(event.getContext(), name, posX + 4, curY + 1, enabled ? 0xFFFFFFFF : 0xFFAAAAAA, true);

            float statusX = posX + totalWidth - FontRenderUtil.width(status) - 4;
            FontRenderUtil.draw(event.getContext(), status, statusX, curY + 1, -1, true);

            curY += rowH;
        }
    }

    private List<Module> collectBoundModules() {
        List<Module> list = new ArrayList<>();
        if (Booger.moduleManager == null) return list;

        for (Module mod : Booger.moduleManager.getModules()) {
            if (mod == this) continue;

            if (hiddenModules.contains(mod.getName().toLowerCase())) continue;

            Bind bind = mod.getBind();
            if (bind == null || bind.isEmpty()) continue;

            if (onlyEnabled.getValue() && !mod.isEnabled()) continue;

            if (!isCategoryAllowed(mod.getCategory())) continue;

            list.add(mod);
        }
        return list;
    }

    private boolean isCategoryAllowed(Category cat) {
        if (cat == null) return true;
        return switch (cat) {
            case COMBAT -> combat.getValue();
            case MOVEMENT -> movement.getValue();
            case RENDER -> render.getValue();
            case PLAYER -> player.getValue();
            case MISC -> misc.getValue();
            case CLIENT, HUD -> client.getValue();
        };
    }

    public boolean toggleHide(String moduleName) {
        String key = moduleName.toLowerCase();
        if (hiddenModules.contains(key)) {
            hiddenModules.remove(key);
            return false;
        } else {
            hiddenModules.add(key);
            return true;
        }
    }

    @Override
    public JsonElement toJson() {
        JsonObject object = super.toJson().getAsJsonObject();
        JsonArray array = new JsonArray();
        for (String name : hiddenModules) {
            array.add(name);
        }
        object.add("HiddenModules", array);
        return object;
    }

    @Override
    public void fromJson(JsonElement element) {
        super.fromJson(element);
        if (element != null && element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("HiddenModules")) {
                hiddenModules.clear();
                JsonArray array = object.getAsJsonArray("HiddenModules");
                for (JsonElement e : array) {
                    hiddenModules.add(e.getAsString().toLowerCase());
                }
            }
        }
    }
}
