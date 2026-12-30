package studio.booger.features.modules.render;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

import java.awt.Color;

public final class NametagsModule extends Module {
    public static NametagsModule INSTANCE;

    public final Setting<Boolean> other = bool("Other", true);
    public final Setting<Boolean> health = bool("Health", true);
    public final Setting<Boolean> latency = bool("Latency", true);
    public final Setting<Boolean> gamemode = bool("Gamemode", true);

    public final Setting<Boolean> items = bool("Items", true);
    public final Setting<Boolean> hands = bool("Hands", true);
    public final Setting<Boolean> durability = bool("Durability", true);
    public final Setting<Boolean> bar = bool("Bar", false);
    public final Setting<Boolean> enchants = bool("Enchants", false);
    public final Setting<Boolean> name = bool("Name", false);

    public final Setting<Boolean> vertical = bool("Vertical", true);
    public final Setting<Color> background = color("Background", 0, 0, 0, 50);
    public final Setting<Color> outline = color("Outline", 255, 255, 255, 0);
    public final Setting<Float> outlineWidth = num("Width", 1.0f, 0.1f, 2.0f, 0.1f);
    public final Setting<Boolean> shadow = bool("Shadow", false);
    public final Setting<Float> scale = num("Scale", 1.0f, 0.5f, 2.0f, 0.05f);

    public final Setting<Boolean> totems = bool("Totems", true);
    public final Setting<Boolean> dead = bool("Dead", true);
    public final Setting<Boolean> self = bool("Self", true);
    public final Setting<Color> playerColor = color("PlayerColor", Color.WHITE);
    public final Setting<Color> friendColor = color("FriendColor", 85, 255, 85, 255);

    public NametagsModule() {
        super("Nametags", "Displays EarthHack-style player information and equipment.", Category.RENDER);
        INSTANCE = this;

        health.setParent(other);
        latency.setParent(other);
        gamemode.setParent(other);
        hands.setParent(items);
        durability.setParent(items);
        bar.setParent(durability);
        enchants.setParent(items);
        name.setParent(items);
        outlineWidth.setParent(outline);

        health.setVisibility(value -> other.getValue() && other.isExpanded());
        latency.setVisibility(value -> other.getValue() && other.isExpanded());
        gamemode.setVisibility(value -> other.getValue() && other.isExpanded());
        hands.setVisibility(value -> items.getValue() && items.isExpanded());
        durability.setVisibility(value -> items.getValue() && items.isExpanded());
        bar.setVisibility(value -> items.getValue() && items.isExpanded()
                && durability.getValue() && durability.isExpanded());
        enchants.setVisibility(value -> items.getValue() && items.isExpanded());
        name.setVisibility(value -> items.getValue() && items.isExpanded());
        outlineWidth.setVisibility(value -> outline.getValue().getAlpha() > 0 && outline.isExpanded());

        other.description("Shows health, latency and gamemode information.");
        health.description("Displays health and absorption.");
        latency.description("Displays the server latency in milliseconds.");
        gamemode.description("Displays the target's gamemode prefix.");
        items.description("Displays armor and optionally held items above the label.");
        hands.description("Includes the main-hand and off-hand items.");
        durability.description("Displays each equipped item's remaining durability.");
        bar.description("Displays a compact durability bar below each item.");
        enchants.description("Displays compact enchantment names for equipped items.");
        name.description("Displays the main-hand item name.");
        vertical.description("Rotates the label vertically with the camera.");
        background.description("Background behind the text.");
        outline.description("Text outline color.");
        outlineWidth.description("Outline width for compatible render paths.");
        shadow.description("Renders a text shadow.");
        scale.description("Scales the label after EarthHack's distance scaling.");
        totems.description("Displays tracked totem pops.");
        dead.description("Renders labels for dead players.");
        self.description("Renders the local player's label in third person.");
        playerColor.description("Name color for non-friends.");
        friendColor.description("Name color for friends.");
    }
}
