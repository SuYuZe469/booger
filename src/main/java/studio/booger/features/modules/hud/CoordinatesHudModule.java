package studio.booger.features.modules.hud;

import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CoordinatesHudModule extends HudModule {
    public final Setting<Boolean> nether = bool("Nether", true);
    public final Setting<Boolean> direction = bool("Direction", true);
    public final Setting<Boolean> decimals = bool("Decimals", true);
    public final Setting<Color> color = color("Color", Color.WHITE);
    public final Setting<Boolean> shadow = bool("Shadow", true);

    public CoordinatesHudModule() {
        super("Coordinates", "Display coordinates", 150, 20);
    }

    @Override
    protected void render(Render2DEvent e) {
        super.render(e);

        List<String> lines = lines();
        float y = getY();
        int width = 0;
        int lineHeight = FontRenderUtil.height();
        for (String line : lines) {
            FontRenderUtil.draw(e.getContext(), line, getX(), y, color.getValue().getRGB(), shadow.getValue());
            width = Math.max(width, FontRenderUtil.width(line));
            y += lineHeight;
        }

        setWidth(width);
        setHeight(Math.max(lineHeight, lines.size() * lineHeight));
    }

    private List<String> lines() {
        if (nullCheck()) return List.of("South [+Z]", "XYZ: 0, 0, 0 [0, 0]");

        List<String> result = new ArrayList<>();
        if (direction.getValue()) {
            result.add(facing());
        }

        String coordinates;
        if (decimals.getValue()) {
            coordinates = String.format(Locale.ROOT, "XYZ: %.1f, %.1f, %.1f",
                    mc.player.getX(), mc.player.getY(), mc.player.getZ());
        } else {
            coordinates = "XYZ: " + mc.player.getBlockX() + ", " + mc.player.getBlockY() + ", " + mc.player.getBlockZ();
        }

        if (nether.getValue()) {
            boolean inNether = mc.level.dimension().equals(Level.NETHER);
            double factor = inNether ? 8.0 : 0.125;
            coordinates += String.format(Locale.ROOT, " [%d, %d]",
                    (int) (mc.player.getX() * factor), (int) (mc.player.getZ() * factor));
        }
        result.add(coordinates);
        return result;
    }

    private String facing() {
        float yaw = Mth.positiveModulo(mc.player.getYRot(), 360.0f);
        if (yaw >= 337.5f || yaw < 22.5f) return "South [+Z]";
        if (yaw < 67.5f) return "Southwest [-X +Z]";
        if (yaw < 112.5f) return "West [-X]";
        if (yaw < 157.5f) return "Northwest [-X -Z]";
        if (yaw < 202.5f) return "North [-Z]";
        if (yaw < 247.5f) return "Northeast [+X -Z]";
        if (yaw < 292.5f) return "East [+X]";
        return "Southeast [+X +Z]";
    }
}
