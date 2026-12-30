package studio.booger.features.gui;

import studio.booger.Booger;
import studio.booger.features.Feature;
import studio.booger.features.gui.items.Item;
import studio.booger.features.gui.items.buttons.ModuleButton;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.modules.Module;
import studio.booger.util.traits.Jsonable;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;

public class BoogerGui extends Screen implements Jsonable {
    private static BoogerGui INSTANCE;
    private static Color colorClipboard = null;

    private static final Module.Category[] DEFAULT_ORDER = {
            Module.Category.COMBAT,
            Module.Category.MISC,
            Module.Category.RENDER,
            Module.Category.MOVEMENT,
            Module.Category.PLAYER,
            Module.Category.CLIENT
    };
    private static final int[] DEFAULT_X = {6, 95, 184, 273, 362, 451};
    private static final int DEFAULT_Y = 14;

    static {
        INSTANCE = new BoogerGui();
    }

    private final ArrayList<Widget> widgets = new ArrayList<>();
    private String searchText = "";
    private boolean searchFocused;

    public BoogerGui() {
        super(Component.literal("Booger"));
        setInstance();
        load();
    }

    public static BoogerGui getInstance() {
        if (INSTANCE == null) {
            INSTANCE = new BoogerGui();
        }
        return INSTANCE;
    }

    public static BoogerGui getClickGui() {
        return BoogerGui.getInstance();
    }

    private void setInstance() {
        INSTANCE = this;
    }

    private void load() {
        for (int index = 0; index < DEFAULT_ORDER.length; index++) {
            Module.Category category = DEFAULT_ORDER[index];
            Widget panel = new Widget(category.getName(), DEFAULT_X[index], DEFAULT_Y, true);
            for (Module module : Booger.moduleManager.getModules()) {
                if (module.getCategory() == category && !module.hidden) {
                    panel.addButton(new ModuleButton(module));
                }
            }
            this.widgets.add(panel);
        }
        this.widgets.forEach(components -> components.getItems().sort(Comparator.comparing(Feature::getName)));
    }

    public void resetToDefaults() {
        for (int index = 0; index < this.widgets.size() && index < DEFAULT_X.length; index++) {
            Widget widget = this.widgets.get(index);
            widget.setX(DEFAULT_X[index]);
            widget.setY(DEFAULT_Y);
        }
        saveLayout();
    }

    @Override
    public String getFileName() {
        return "clickgui.json";
    }

    @Override
    public JsonElement toJson() {
        JsonObject root = new JsonObject();
        for (Widget widget : widgets) {
            JsonObject panel = new JsonObject();
            panel.addProperty("X", widget.getX());
            panel.addProperty("Y", widget.getY());
            panel.addProperty("Open", widget.isOpen());
            root.add(widget.getName(), panel);
        }
        return root;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) return;
        JsonObject root = element.getAsJsonObject();
        for (Widget widget : widgets) {
            JsonElement value = root.get(widget.getName());
            if (value == null || !value.isJsonObject()) continue;
            JsonObject panel = value.getAsJsonObject();
            if (panel.has("X")) widget.setX(panel.get("X").getAsInt());
            if (panel.has("Y")) widget.setY(panel.get("Y").getAsInt());
            if (panel.has("Open")) widget.setOpen(panel.get("Open").getAsBoolean());
        }
    }

    private void saveLayout() {
        if (Booger.configManager != null) Booger.configManager.save();
    }

    public String getSearchText() {
        return searchText;
    }

    public boolean isSearchFocused() {
        return searchFocused;
    }

    public int getModuleSearchAlpha(Module module) {
        String query = searchText.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return 255;
        String haystack = (module.getName() + " " + module.getDisplayName() + " " + module.getDescription())
                .toLowerCase(Locale.ROOT);
        return haystack.contains(query) ? 255 : 76;
    }

    private boolean handleSearchClick(int mouseX, int mouseY, int mouseButton) {
        for (Widget widget : widgets) {
            if (!widget.isSearchPanel()) continue;
            if (widget.isSearchBoxHovered(mouseX, mouseY)) {
                if (mouseButton == 0) {
                    searchFocused = true;
                    return true;
                }
                if (mouseButton == 1) {
                    searchText = "";
                    searchFocused = true;
                    return true;
                }
            }
        }
        searchFocused = false;
        return false;
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        Item.context = context;
        ClickGuiModule clickGui = ClickGuiModule.getInstance();
        if (clickGui != null && clickGui.background.getValue()) {
            context.fill(0, 0, context.guiWidth(), context.guiHeight(), new Color(0, 0, 0, 120).hashCode());
        }

        DescriptionOverlay.beginFrame();
        this.widgets.forEach(components -> components.drawScreen(context, mouseX, mouseY, delta));
        DescriptionOverlay.render(context, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (handleSearchClick((int) click.x(), (int) click.y(), click.button())) return true;
        this.widgets.forEach(components -> components.mouseClicked((int) click.x(), (int) click.y(), click.button()));
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        this.widgets.forEach(components -> components.mouseReleased((int) click.x(), (int) click.y(), click.button()));
        saveLayout();
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {

        if (verticalAmount < 0) {
            this.widgets.forEach(component -> component.setY(component.getY() - 10));
        } else if (verticalAmount > 0) {
            this.widgets.forEach(component -> component.setY(component.getY() + 10));
        }
        saveLayout();
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (searchFocused) {
            int key = input.input();
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
                searchFocused = false;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
                if (!searchText.isEmpty()) {
                    int end = searchText.offsetByCodePoints(searchText.length(), -1);
                    searchText = searchText.substring(0, end);
                }
                return true;
            }
            return true;
        }
        for (Widget widget : this.widgets) {
            if (widget.onKeyPressed(input.input())) return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharacterEvent input) {
        if (searchFocused && input.isAllowedChatCharacter()) {
            if (searchText.codePointCount(0, searchText.length()) < 32) {
                searchText += input.codepointAsString();
            }
            return true;
        }
        this.widgets.forEach(component -> component.onKeyTyped(input.codepointAsString(), input.modifiers()));
        return super.charTyped(input);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
    }

    public final ArrayList<Widget> getComponents() {
        return this.widgets;
    }

    public int getTextOffset() {
        ClickGuiModule settings = ClickGuiModule.getInstance();
        return settings == null ? -6 : settings.fontOffset.getValue();
    }

    public static Color getColorClipboard() {
        return colorClipboard;
    }

    public static void setColorClipboard(Color color) {
        colorClipboard = color;
    }
}
