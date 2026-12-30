package studio.booger.features.modules.hud;

import studio.booger.Booger;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.gui.HudEditorScreen;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class TextRadarHudModule extends HudModule {
    public final Setting<Double> range = num("Range", 64.0, 1.0, 256.0, 1.0);
    public final Setting<Integer> maxPlayers = num("MaxPlayers", 8, 1, 32);
    public final Setting<Boolean> health = bool("Health", true);
    public final Setting<Boolean> distance = bool("Distance", true);
    public final Setting<Boolean> shadow = bool("Shadow", true);
    public final Setting<Color> playerColor = color("PlayerColor", Color.WHITE);
    public final Setting<Color> friendColor = color("FriendColor", 85, 255, 85, 255);

    public TextRadarHudModule() {
        super("TextRadar", "Displays nearby players, health, and distance.", 96.0f, 12.0f);
        pos.setValueNoEvent(new Vector2f(0.001666673f, 0.05925926f));
    }

    @Override
    protected void render(Render2DEvent event) {
        List<RadarLine> lines = lines();
        int lineHeight = FontRenderUtil.height();
        int width = 0;
        float y = getY();
        for (RadarLine line : lines) {
            FontRenderUtil.draw(event.getContext(), line.text(), getX(), y, line.color(), shadow.getValue());
            width = Math.max(width, FontRenderUtil.width(line.text()));
            y += lineHeight;
        }
        setWidth(Math.max(96.0f, width));
        setHeight(Math.max(lineHeight, lines.size() * lineHeight));
        super.render(event);
    }

    private List<RadarLine> lines() {
        if (nullCheck()) {
            return mc.screen instanceof HudEditorScreen ? List.of(new RadarLine("TextRadar", 0xFFFFFFFF)) : List.of();
        }

        double maxDistanceSqr = range.getValue() * range.getValue();
        List<Player> players = new ArrayList<>();
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator()) continue;
            if (player.getGameProfile().name().isEmpty()) continue;

            if (mc.player.distanceToSqr(player) <= maxDistanceSqr) players.add(player);
        }
        players.sort(Comparator.comparingDouble(mc.player::distanceToSqr));

        List<RadarLine> result = new ArrayList<>();
        for (Player player : players) {
            if (result.size() >= maxPlayers.getValue()) break;
            StringBuilder text = new StringBuilder(player.getGameProfile().name());
            if (health.getValue()) {
                text.append(String.format(Locale.ROOT, " %.1f", player.getHealth() + player.getAbsorptionAmount()));
            }
            if (distance.getValue()) {
                text.append(String.format(Locale.ROOT, " %.1fm", mc.player.distanceTo(player)));
            }
            int color = Booger.friendManager != null && Booger.friendManager.isFriend(player)
                    ? friendColor.getValue().getRGB()
                    : playerColor.getValue().getRGB();
            result.add(new RadarLine(text.toString(), color));
        }
        if (result.isEmpty() && mc.screen instanceof HudEditorScreen) {
            result.add(new RadarLine("TextRadar", 0xFFFFFFFF));
        }
        return result;
    }

    private record RadarLine(String text, int color) {
    }
}
