package studio.booger.features.modules.hud;

import studio.booger.Booger;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

public final class PvpInfoHudModule extends HudModule {
    public static PvpInfoHudModule INSTANCE;

    public enum Mode {
        VERTICAL,
        HORIZONTAL
    }

    public final Setting<Mode> mode = mode("Mode", Mode.VERTICAL);
    public final Setting<Boolean> showHtr = bool("HTR", true);
    public final Setting<Boolean> showPlr = bool("PLR", true);
    public final Setting<Boolean> showPing = bool("Ping", true);
    public final Setting<Boolean> showTotem = bool("Totem", true);
    public final Setting<Boolean> showLby = bool("LBY", true);

    public PvpInfoHudModule() {
        super("PvpInfo", "Displays critical PvP combat indicators.", 50.0f, 50.0f);
        pos.setValueNoEvent(new Vector2f(0.0016666661f, 0.37592593f));
        INSTANCE = this;
    }

    @Override
    protected void render(Render2DEvent event) {
        super.render(event);
        if (nullCheck() || mc.player == null || mc.level == null) return;

        GuiGraphics context = event.getContext();
        int curX = (int) getX();
        int curY = (int) getY();

        List<String> items = new ArrayList<>();
        Player nearestEnemy = getNearestEnemy(12.0);

        if (showHtr.getValue()) {
            boolean inHitRange = nearestEnemy != null && mc.player.distanceTo(nearestEnemy) <= 4.0f;
            items.add((inHitRange ? ChatFormatting.GREEN : ChatFormatting.DARK_RED) + "HTR");
        }

        if (showPlr.getValue()) {
            boolean playerNearby = nearestEnemy != null && mc.player.distanceTo(nearestEnemy) <= 10.0f;
            items.add((playerNearby ? ChatFormatting.GREEN : ChatFormatting.DARK_RED) + "PLR");
        }

        if (showPing.getValue()) {
            int ping = getPlayerPing();
            ChatFormatting pingColor = ping < 40 ? ChatFormatting.GREEN
                    : (ping < 80 ? ChatFormatting.YELLOW : ChatFormatting.RED);
            items.add(pingColor + String.valueOf(ping) + " MS");
        }

        if (showTotem.getValue()) {
            int totems = countTotems();
            ChatFormatting totemColor = totems > 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
            items.add(totemColor + String.valueOf(totems));
        }

        if (showLby.getValue()) {
            boolean inSafeHole = isPlayerInSafeHole();
            items.add((inSafeHole ? ChatFormatting.GREEN : ChatFormatting.DARK_RED) + "LBY");
        }

        if (items.isEmpty()) return;

        if (mode.getValue() == Mode.VERTICAL) {

            float maxWidth = 0;
            int drawY = curY;
            float lineH = 10.0f;

            for (String str : items) {
                FontRenderUtil.draw(context, str, curX, drawY, 0xFFFFFFFF, true);
                maxWidth = Math.max(maxWidth, FontRenderUtil.width(str));
                drawY += (int) lineH;
            }

            setWidth(maxWidth);
            setHeight(items.size() * lineH);
        } else {

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < items.size(); i++) {
                sb.append(items.get(i));
                if (i < items.size() - 1) sb.append(ChatFormatting.RESET).append(" ");
            }
            String fullLine = sb.toString();

            FontRenderUtil.draw(context, fullLine, curX, curY, 0xFFFFFFFF, true);
            setWidth(FontRenderUtil.width(fullLine));
            setHeight(10.0f);
        }
    }

    private int countTotems() {
        int count = mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? mc.player.getOffhandItem().getCount() : 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.is(Items.TOTEM_OF_UNDYING)) count += stack.getCount();
        }
        return count;
    }

    private int getPlayerPing() {
        if (mc.getConnection() == null || mc.player == null) return 0;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info != null ? info.getLatency() : 0;
    }

    private Player getNearestEnemy(double maxDistance) {
        Player closest = null;
        double closestDist = maxDistance * maxDistance;

        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;

            double dist = mc.player.distanceToSqr(p);
            if (dist <= closestDist) {
                closestDist = dist;
                closest = p;
            }
        }
        return closest;
    }

    private boolean isPlayerInSafeHole() {
        BlockPos feetPos = mc.player.blockPosition();
        Direction[] directions = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

        for (Direction dir : directions) {
            BlockPos sidePos = feetPos.relative(dir);
            BlockState state = mc.level.getBlockState(sidePos);
            if (!state.is(Blocks.BEDROCK) && !state.is(Blocks.OBSIDIAN)
                    && !state.is(Blocks.CRYING_OBSIDIAN) && !state.is(Blocks.RESPAWN_ANCHOR)) {
                return false;
            }
        }
        return true;
    }
}
