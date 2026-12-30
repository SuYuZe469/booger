package studio.booger.handler;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import studio.booger.Booger;
import studio.booger.features.modules.render.NametagsModule;
import studio.booger.features.modules.render.NoRenderModule;
import studio.booger.manager.FontManager;
import studio.booger.util.font.FontRenderer;
import studio.booger.util.render.NametagTextQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class RenderHandler {
    private RenderHandler() {
    }

    public static Object handleHeartType(Object originalType) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module == null || !NoRenderModule.option(module.witherHearts) || !(originalType instanceof Enum<?> original)) {
            return originalType;
        }
        if (!"WITHERED".equals(original.name())) {
            return originalType;
        }

        Object[] constants = original.getDeclaringClass().getEnumConstants();
        if (constants == null) {
            return originalType;
        }
        for (Object constant : constants) {
            if (constant instanceof Enum<?> enumConstant && "NORMAL".equals(enumConstant.name())) {
                return constant;
            }
        }
        return originalType;
    }

    public static boolean handleNametag(AvatarRenderState state, PoseStack pose,
                                        SubmitNodeCollector collector, CameraRenderState cameraState) {
        NametagsModule module = NametagsModule.INSTANCE;
        Minecraft mc = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || mc.level == null) return false;

        Entity entity = mc.level.getEntity(state.id);
        if (!(entity instanceof Player player)) return false;
        if (!shouldRender(module, mc, player, state)
                || NametagTextQueue.skipShadowPass()) return true;

        Vec3 attachment = state.nameTagAttachment;
        if (attachment == null) {
            attachment = player.getAttachments().getNullable(
                    EntityAttachment.NAME_TAG, 0, player.getYRot(1.0f));
        }
        if (attachment == null) {
            attachment = new Vec3(0.0, player.getBbHeight(), 0.0);
        }

        pose.pushPose();
        pose.translate(attachment.x, attachment.y + 0.5, attachment.z);
        if (module.vertical.getValue()) {
            pose.mulPose(cameraState.orientation);
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(-mc.gameRenderer.getMainCamera().yRot()));
        }

        float distance = (float) Math.sqrt(Math.max(0.0, state.distanceToCameraSq));
        float earthhackScale = distance <= 8.0f ? 0.0245f : 0.0018f + 0.003f * distance;
        float finalScale = earthhackScale * module.scale.getValue();
        pose.scale(finalScale, -finalScale, finalScale);

        Component label = construct(module, mc, player);
        submitText(module, mc, pose, collector, label, 0.0f, state.lightCoords, true);
        if (module.items.getValue()) {
            submitItems(module, mc, pose, collector, player, state.lightCoords);
        }
        pose.popPose();
        return true;
    }

    private static boolean shouldRender(NametagsModule module, Minecraft mc, Player player,
                                        AvatarRenderState state) {
        if (!module.dead.getValue() && !player.isAlive()) return false;
        if (player == mc.player) {
            if (!module.self.getValue()) return false;
            if (mc.options.getCameraType().isFirstPerson()) return false;
        }
        return state.distanceToCameraSq <= 16_777_216.0;
    }

    private static Component construct(NametagsModule module, Minecraft mc, Player player) {
        Integer ping = null;
        if (module.other.getValue() && module.latency.getValue()) {
            PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player.getUUID());
            if (info != null) ping = info.getLatency();
        }

        int pops = 0;
        if (module.other.getValue() && module.totems.getValue() && Booger.popManager != null) {
            pops = Booger.popManager.getPop(player);
        }

        MutableComponent result = Component.empty();
        if (module.other.getValue() && module.gamemode.getValue()) {
            append(result, gameMode(player) + " ", 0xFFAAAAAA);
        }

        String playerName = player.getGameProfile().name();

        if (Booger.yegouManager != null && Booger.yegouManager.isYegou(playerName)) {
            append(result, "[野狗] ", 0xFFFF5555);
        } else if (isCatGirl(playerName)) {
            append(result, "[猫娘] ", 0xFFFF55FF);
        }

        append(result, playerName, nameColor(module, player));

        if (!module.other.getValue()) return result;

        if (module.health.getValue()) {
            float value = player.getHealth() + player.getAbsorptionAmount();
            append(result, " " + format(value), healthColor(value));
        }
        if (module.latency.getValue() && ping != null) {
            append(result, " " + ping + "ms", latencyColor(ping));
        }
        if (module.totems.getValue() && pops > 0) {
            append(result, " -" + pops, totemColor(pops));
        }
        return result;
    }

    private static void submitItems(NametagsModule module, Minecraft mc, PoseStack pose,
                                    SubmitNodeCollector collector, Player player, int light) {
        List<ItemStack> stacks = stacks(module, player);
        if (stacks.isEmpty()) return;

        float cellWidth = itemCellWidth(module, mc);
        float startX = -stacks.size() * cellWidth * 0.5f;
        float itemY = -19.0f;
        for (int index = 0; index < stacks.size(); index++) {
            ItemStack stack = stacks.get(index);
            float x = startX + index * cellWidth + (cellWidth - 16.0f) * 0.5f;
            submitItem(mc, pose, collector, player, stack, x, itemY);
            submitItemText(module, mc, pose, collector, stack, x, itemY, light);
        }

        if (module.name.getValue() && !player.getMainHandItem().isEmpty()) {
            submitText(module, mc, pose, collector, player.getMainHandItem().getHoverName(),
                    itemY - 12.0f, light, false);
        }
    }

    private static List<ItemStack> stacks(NametagsModule module, Player player) {
        List<ItemStack> result = new ArrayList<>(6);
        if (module.hands.getValue() && !player.getMainHandItem().isEmpty()) result.add(player.getMainHandItem());
        addIfPresent(result, player.getItemBySlot(EquipmentSlot.HEAD));
        addIfPresent(result, player.getItemBySlot(EquipmentSlot.CHEST));
        addIfPresent(result, player.getItemBySlot(EquipmentSlot.LEGS));
        addIfPresent(result, player.getItemBySlot(EquipmentSlot.FEET));
        if (module.hands.getValue() && !player.getOffhandItem().isEmpty()) result.add(player.getOffhandItem());
        return result;
    }

    private static float itemCellWidth(NametagsModule module, Minecraft mc) {
        int textWidth = module.durability.getValue() ? Math.round(durabilityWidth(mc, "100%")) : 0;
        if (module.durability.getValue() && module.bar.getValue()) {
            textWidth = Math.max(textWidth, Math.round(durabilityWidth(mc, "[#############]")));
        }
        return Math.max(16.0f, textWidth + 4.0f);
    }

    private static void submitItem(Minecraft mc, PoseStack pose, SubmitNodeCollector collector,
                                   Player player, ItemStack stack, float x, float y) {
        ItemStackRenderState itemState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForLiving(itemState, stack, ItemDisplayContext.GUI, player);
        pose.pushPose();
        pose.translate(x + 8.0f, y + 8.0f, 0.0f);
        pose.scale(16.0f, -16.0f, 16.0f);
        itemState.submit(pose, collector, 0x00F000F0, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    private static void submitItemText(NametagsModule module, Minecraft mc, PoseStack pose,
                                       SubmitNodeCollector collector, ItemStack stack,
                                       float x, float y, int light) {
        if (stack.getCount() > 1) {
            submitText(module, mc, pose, collector, Component.literal(Integer.toString(stack.getCount())),
                    x + 8.0f, y + 8.0f, light, false);
        }

        if (module.durability.getValue() && stack.isDamageableItem()) {
            int remaining = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
            int percent = Math.round(remaining * 100.0f / Math.max(1, stack.getMaxDamage()));
            int color = durabilityColor(percent);
            String text = percent + "%";
            submitDurabilityText(module, mc, pose, collector, text,
                    x + 8.0f - durabilityWidth(mc, text) * 0.5f, y - 8.0f, light, color);
            if (module.bar.getValue()) {
                int filled = Math.max(0, Math.min(13, Math.round(percent * 13.0f / 100.0f)));
                String bar = "[" + "#".repeat(filled) + "-".repeat(13 - filled) + "]";
                submitDurabilityText(module, mc, pose, collector, bar,
                        x + 8.0f - durabilityWidth(mc, bar) * 0.5f, y + 15.0f, light, color);
            }
        }

        if (!module.enchants.getValue()) return;
        List<Component> enchantmentLines = enchantmentLines(stack);
        for (int line = 0; line < enchantmentLines.size(); line++) {
            submitText(module, mc, pose, collector, enchantmentLines.get(line), x + 2.0f,
                    y - 10.0f - line * 5.0f, light, false);
        }
    }

    private static void submitDurabilityText(NametagsModule module, Minecraft mc, PoseStack pose,
                                             SubmitNodeCollector collector, String text, float x, float y,
                                             int light, int color) {
        if (Booger.fontManager == null) {
            submitText(module, mc, pose, collector, colored(text, color), x, y, light, false);
            return;
        }
        FontRenderer renderer = Booger.fontManager.worldRenderer();
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        float scale = 1.0f / FontManager.WORLD_FONT_OVERSAMPLE;
        pose.scale(scale, scale, 1.0f);
        renderer.submitWorldText(NametagTextQueue.pose(pose), NametagTextQueue.collector(collector),
                text, 0.0f, 0.0f, color, false);
        pose.popPose();
    }

    private static void submitText(NametagsModule module, Minecraft mc, PoseStack pose,
                                   SubmitNodeCollector collector, Component text, float y, int light,
                                   boolean decorate) {
        int width = mc.font.width(text);
        submitText(module, mc, pose, collector, text, -width / 2.0f, y, light, decorate);
    }

    private static void submitText(NametagsModule module, Minecraft mc, PoseStack pose,
                                   SubmitNodeCollector collector, Component text, float x, float y,
                                   int light, boolean decorate) {
        FormattedCharSequence sequence = text.getVisualOrderText();
        pose = NametagTextQueue.pose(pose);
        collector = NametagTextQueue.collector(collector);
        collector.submitText(pose, x, y, sequence, decorate && module.shadow.getValue(),
                Font.DisplayMode.SEE_THROUGH, light, 0xFFFFFFFF,
                decorate ? module.background.getValue().getRGB() : 0, 0);

        if (!decorate) return;
        Color outlineValue = module.outline.getValue();
        int outlineAlpha = Math.round(outlineValue.getAlpha() * Math.min(1.0f, module.outlineWidth.getValue()));
        int outlineColor = outlineAlpha == 0 ? 0
                : outlineAlpha << 24 | outlineValue.getRGB() & 0x00FFFFFF;
        if (outlineColor == 0) return;

        int extraRadius = Math.max(0, Math.round(module.outlineWidth.getValue() - 1.0f));
        for (int offsetX = -extraRadius; offsetX <= extraRadius; offsetX++) {
            for (int offsetY = -extraRadius; offsetY <= extraRadius; offsetY++) {
                collector.submitText(pose, x + offsetX, y + offsetY, sequence, false,
                        Font.DisplayMode.SEE_THROUGH, light, 0xFFFFFFFF, 0, outlineColor);
            }
        }
    }

    private static List<Component> enchantmentLines(ItemStack stack) {
        List<Component> result = new ArrayList<>();
        if (stack.getEnchantments().isEmpty()) return result;
        int line = 0;
        for (var enchantment : stack.getEnchantments().entrySet()) {
            if (line >= 4) {
                result.add(Component.literal("..."));
                break;
            }
            result.add(Component.literal(compactEnchantment(enchantment.getKey(), enchantment.getIntValue())));
            line++;
        }
        return result;
    }

    private static void append(MutableComponent destination, String text, int color) {
        destination.append(colored(text, color));
    }

    private static Component colored(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(color & 0x00FFFFFF));
    }

    private static String gameMode(Player player) {
        if (player.isCreative()) return "[C]";
        return player.isSpectator() ? "[SP]" : "[S]";
    }

    private static String format(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    public static boolean isCatGirl(String name) {
        return "DPisGOD".equalsIgnoreCase(name);
    }

    private static int nameColor(NametagsModule module, Player player) {
        if (isCatGirl(player.getGameProfile().name())) {
            return 0xFFFF55FF;
        }
        return Booger.friendManager != null && Booger.friendManager.isFriend(player)
                ? module.friendColor.getValue().getRGB()
                : module.playerColor.getValue().getRGB();
    }

    private static int healthColor(float health) {
        float normalized = Math.max(0.0f, Math.min(1.0f, health / 20.0f));
        return Color.HSBtoRGB(normalized / 3.0f, 0.90f, 1.0f) | 0xFF000000;
    }

    private static int latencyColor(int latency) {
        return latency < 100 ? 0xFF55FF55 : latency < 300 ? 0xFFFFFF55 : 0xFFFF5555;
    }

    private static int totemColor(int pops) {
        return pops <= 5 ? 0xFF55FF55 : pops <= 10 ? 0xFFFFAA00 : 0xFFFF5555;
    }

    private static int durabilityColor(int percent) {
        float hue = Math.max(0.0f, Math.min(1.0f, percent / 100.0f)) / 3.0f;
        return Color.HSBtoRGB(hue, 1.0f, 1.0f) | 0xFF000000;
    }

    private static String compactEnchantment(Holder<Enchantment> enchantment, int level) {
        String name = enchantment.value().description().getString();
        StringBuilder initials = new StringBuilder(3);
        for (String part : name.split("\\s+")) {
            if (!part.isEmpty()) initials.append(part.charAt(0));
            if (initials.length() >= 3) break;
        }
        if (initials.length() == 0) initials.append(name, 0, Math.min(3, name.length()));
        return initials + Integer.toString(level);
    }

    private static float durabilityWidth(Minecraft mc, String text) {
        return Booger.fontManager == null ? mc.font.width(text)
                : Booger.fontManager.worldRenderer().width(text) / FontManager.WORLD_FONT_OVERSAMPLE;
    }

    private static void addIfPresent(List<ItemStack> stacks, ItemStack stack) {
        if (!stack.isEmpty()) stacks.add(stack);
    }
}
