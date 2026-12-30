package studio.booger.features.modules.render;

import studio.booger.event.system.Subscribe;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import studio.booger.Booger;
import studio.booger.event.impl.entity.TotemEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.chat.ChatUtil;
import studio.booger.util.chat.SimpleSignature;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class PopChamsModule extends Module {

    public enum ColorMode { CUSTOM, RAINBOW, ASTOLFO }
    public enum ModelMode { MANNEQUIN, BOX }

    public final Setting<ModelMode> modelMode = mode("Model", ModelMode.BOX);
    public final Setting<ColorMode> colorMode = mode("ColorMode", ColorMode.CUSTOM);
    public final Setting<Color> fillColor = color("FillColor", new Color(106, 175, 213, 60));
    public final Setting<Color> outlineColor = color("OutlineColor", new Color(121, 193, 222, 255));
    public final Setting<Boolean> filled = bool("Filled", true);
    public final Setting<Boolean> outline = bool("Outline", true);
    public final Setting<Float> lineWidth = num("LineWidth", 1.5f, 0.5f, 5.0f, 0.1f);
    public final Setting<Double> riseSpeed = num("Rise", 0.0, 0.0, 5.0, 0.1);
    public final Setting<Long> duration = num("Duration", 1500L, 400L, 4000L, 100L);
    public final Setting<Double> scaleExpand = num("ScaleExpand", 0.0, 0.0, 0.5, 0.01);

    public final Setting<Boolean> self = bool("Self", true);
    public final Setting<Boolean> selfChams = bool("SelfChams", false);
    public final Setting<Boolean> selfTips = bool("SelfTips", true);
    public final Setting<Boolean> selfNotify = bool("SelfNotify", true);
    public final Setting<Color> notifyColor = color("NotifyColor", 255, 92, 92, 255);
    public final Setting<Double> notifyDuration = num("NotifyDuration", 2600.0, 600.0, 8000.0, 100.0);
    public final Setting<Boolean> selfSound = bool("SelfSound", true);
    public final Setting<Double> soundVolume = num("SoundVolume", 0.8, 0.1, 2.0, 0.1);
    public final Setting<Boolean> selfVignette = bool("SelfVignette", true);
    public final Setting<Color> vignetteColor = color("VignetteColor", 255, 35, 35, 105);
    public final Setting<Double> vignetteWidth = num("VignetteWidth", 55.0, 10.0, 200.0, 5.0);
    public final Setting<Double> vignetteDuration = num("VignetteDuration", 700.0, 100.0, 3000.0, 50.0);
    public final Setting<Boolean> vignettePulse = bool("VignettePulse", true);

    public final Setting<Integer> maxGhosts = num("MaxGhosts", 6, 1, 20);
    public final Setting<Boolean> test = bool("Test", false);

    private static final int CARD_BACKGROUND_RGB = 0x101014;

    private final List<PopGhost> ghosts = new CopyOnWriteArrayList<>();
    private final Map<Integer, Long> lastPopTimes = new ConcurrentHashMap<>();

    private volatile long selfPopAt = 0L;
    private volatile int selfPopCount = 0;

    public PopChamsModule() {
        super("PopChams", "Spawns ascending holographic souls on totem pop, with chat, card, sound and screen-edge alerts for your own pops.", Category.RENDER);
        fillColor.setVisibility(v -> colorMode.getValue() == ColorMode.CUSTOM);
        outlineColor.setVisibility(v -> colorMode.getValue() == ColorMode.CUSTOM);
        lineWidth.setVisibility(v -> outline.getValue());

        selfChams.setParent(self);
        selfTips.setParent(self);
        selfNotify.setParent(self);
        notifyColor.setParent(selfNotify);
        notifyDuration.setParent(selfNotify);
        selfSound.setParent(self);
        soundVolume.setParent(selfSound);
        selfVignette.setParent(self);
        vignetteColor.setParent(selfVignette);
        vignetteWidth.setParent(selfVignette);
        vignetteDuration.setParent(selfVignette);
        vignettePulse.setParent(selfVignette);

        self.setExpanded(true);
        selfNotify.setExpanded(true);
        selfSound.setExpanded(true);
        selfVignette.setExpanded(true);
    }

    @Override
    public void onDisable() {
        clearAll();
    }

    @Override
    public void onUnload() {
        clearAll();
    }

    private void clearAll() {
        ghosts.clear();
        lastPopTimes.clear();
        selfPopAt = 0L;
        selfPopCount = 0;
    }

    @Override
    public void onTick() {
        if (nullCheck()) {

            if (!ghosts.isEmpty() || !lastPopTimes.isEmpty() || selfPopAt != 0L) {
                clearAll();
            }
            return;
        }

        if (test.getValue()) {
            test.setValue(false);
            spawnGhost(mc.player);
        }

        long now = System.currentTimeMillis();
        lastPopTimes.entrySet().removeIf(entry -> now - entry.getValue() > 5000L);
    }

    @Subscribe
    public void onTotem(TotemEvent event) {
        if (nullCheck()) return;
        Player player = event.getPlayer();
        if (player == null) return;
        handlePop(player);
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (nullCheck()) return;
        if (event.getPacket() instanceof ClientboundEntityEventPacket packet) {
            if (packet.getEventId() == 35) {
                Entity entity = packet.getEntity(mc.level);
                if (entity instanceof Player player) {
                    handlePop(player);
                }
            }
        }
    }

    private void handlePop(Player player) {
        boolean isSelf = player == mc.player;
        if (isSelf && !self.getValue()) return;

        long now = System.currentTimeMillis();
        Long lastTime = lastPopTimes.get(player.getId());
        if (lastTime != null && now - lastTime < 50L) {
            return;
        }
        lastPopTimes.put(player.getId(), now);

        if (!isSelf || selfChams.getValue()) {
            spawnGhost(player);
        }
        if (isSelf) {
            onSelfPop(player);
        }
    }

    private void onSelfPop(Player player) {
        int pops = Booger.popManager == null ? 1 : Booger.popManager.getPop(player);
        selfPopCount = pops;
        selfPopAt = System.currentTimeMillis();

        if (selfTips.getValue()) {
            mc.execute(() -> ChatUtil.sendMessage(
                    Component.literal("你爆图腾了 ×" + pops + "（剩 " + countTotems() + " 个）"),
                    SimpleSignature.from("PopChams")));
        }
        if (selfSound.getValue()) {
            float volume = soundVolume.getValue().floatValue();
            mc.execute(() -> mc.getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.TOTEM_USE, 1.2F, volume)));
        }
    }

    private void spawnGhost(Player player) {

        while (ghosts.size() >= maxGhosts.getValue()) {
            ghosts.remove(0);
        }

        ghosts.add(new PopGhost(
                player.getX(), player.getY(), player.getZ(),
                player.yBodyRot, player.getYHeadRot(), player.getXRot(),
                duration.getValue()
        ));
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck() || ghosts.isEmpty()) return;

        long now = System.currentTimeMillis();

        ghosts.removeIf(ghost -> now - ghost.spawnTime >= ghost.lifetime);
        if (ghosts.isEmpty()) return;

        PoseStack poseStack = event.getMatrix();
        Vec3 cam = mc.gameRenderer.getMainCamera().position();

        for (PopGhost ghost : ghosts) {
            long elapsed = now - ghost.spawnTime;
            float progress = (float) elapsed / (float) ghost.lifetime;
            float alphaFactor = Math.max(0.0f, 1.0f - progress);

            double rise = Math.sin(progress * Math.PI * 0.5) * riseSpeed.getValue();
            float scale = 1.0f + (progress * scaleExpand.getValue().floatValue());

            double gx = ghost.x;
            double gy = ghost.y + rise;
            double gz = ghost.z;

            Color fillC = withAlpha(resolveColor(now, ghost.spawnTime, true), alphaFactor);
            Color lineC = withAlpha(resolveColor(now, ghost.spawnTime, false), alphaFactor);

            if (fillC.getAlpha() <= 2 && lineC.getAlpha() <= 2) continue;

            poseStack.pushPose();
            poseStack.translate(gx - cam.x, gy - cam.y, gz - cam.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-ghost.bodyYaw));
            poseStack.scale(scale, scale, scale);
            poseStack.translate(-(gx - cam.x), -(gy - cam.y), -(gz - cam.z));

            if (modelMode.getValue() == ModelMode.BOX) {
                AABB fullBox = new AABB(gx - 0.35, gy, gz - 0.35, gx + 0.35, gy + 1.85, gz + 0.35);
                renderBox(poseStack, fullBox, fillC, lineC);
            } else {
                renderMannequin(poseStack, gx, gy, gz, ghost, fillC, lineC);
            }

            poseStack.popPose();
        }
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (selfPopAt == 0L || !self.getValue() || nullCheck()) return;
        GuiGraphics graphics = event.getContext();
        if (graphics == null) return;

        renderSelfVignette(graphics);
        renderSelfCard(graphics);
    }

    private void renderSelfVignette(GuiGraphics graphics) {
        if (!selfVignette.getValue()) return;

        long durationMs = Math.round(vignetteDuration.getValue());
        long elapsed = System.currentTimeMillis() - selfPopAt;
        if (elapsed < 0L || elapsed >= durationMs) return;

        float progress = elapsed / (float) durationMs;
        float fade = (float) Math.pow(1.0f - progress, 1.6);

        float pulse = vignettePulse.getValue()
                ? 0.82f + 0.18f * (float) Math.sin(progress * Math.PI * 4.0) : 1.0f;

        Color base = vignetteColor.getValue();
        int alpha = Math.round(base.getAlpha() * fade * pulse);
        if (alpha <= 2) return;

        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        float edge = Math.min(vignetteWidth.getValue().floatValue(), Math.min(width, height) * 0.35f);

        Color solid = new Color(base.getRed(), base.getGreen(), base.getBlue(), alpha);
        Color clear = new Color(base.getRed(), base.getGreen(), base.getBlue(), 0);

        RenderUtil.verticalGradient(graphics, 0, 0, width, edge, solid, clear);
        RenderUtil.verticalGradient(graphics, 0, height - edge, width, height, clear, solid);
        RenderUtil.horizontalGradient(graphics, 0, edge, edge, height - edge, solid, clear);
        RenderUtil.horizontalGradient(graphics, width - edge, edge, width, height - edge, clear, solid);
    }

    private void renderSelfCard(GuiGraphics graphics) {
        if (!selfNotify.getValue()) return;

        long durationMs = Math.round(notifyDuration.getValue());
        long elapsed = System.currentTimeMillis() - selfPopAt;
        if (elapsed < 0L || elapsed >= durationMs + 240L) return;

        String title = "自身爆图腾";
        String detail = "已爆 ×" + selfPopCount + "   剩余 " + countTotems() + " 个";

        float lineHeight = FontRenderUtil.height();
        float cardWidth = Math.max(132.0f, Math.max(FontRenderUtil.width(title),
                FontRenderUtil.width(detail)) + 16.0f);
        float cardHeight = lineHeight * 2.0f + 11.0f;

        long remaining = durationMs - elapsed;
        float fade = remaining < 260L ? Math.max(0.0f, remaining / 260.0f) : 1.0f;
        float slide = 1.0f - (float) Math.pow(1.0f - Math.min(1.0f, elapsed / 170.0f), 3.0);

        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        float x = screenWidth - cardWidth - 8.0f + (1.0f - slide) * (cardWidth + 14.0f);
        float y = screenHeight * 0.30f;

        Color accent = notifyColor.getValue();
        int accentArgb = withAlpha(accent.getRGB(), Math.round(accent.getAlpha() * fade));
        int background = withAlpha(CARD_BACKGROUND_RGB, Math.round(185 * fade));
        int titleColor = withAlpha(0xFFFFFF, Math.round(255 * fade));

        graphics.fill((int) x, (int) y, (int) (x + cardWidth), (int) (y + cardHeight), background);
        graphics.fill((int) x, (int) y, (int) x + 2, (int) (y + cardHeight), accentArgb);
        FontRenderUtil.draw(graphics, title, x + 8.0f, y + 3.0f, titleColor, true);
        FontRenderUtil.draw(graphics, detail, x + 8.0f, y + 4.0f + lineHeight, accentArgb, true);
    }

    private int countTotems() {
        if (nullCheck()) return 0;

        int count = 0;
        ItemStack offhand = mc.player.getOffhandItem();
        if (offhand.is(Items.TOTEM_OF_UNDYING)) {
            count += offhand.getCount();
        }
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.is(Items.TOTEM_OF_UNDYING)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private void renderMannequin(PoseStack poseStack, double gx, double gy, double gz, PopGhost ghost, Color fillC, Color lineC) {

        AABB torso = new AABB(gx - 0.22, gy + 0.72, gz - 0.12, gx + 0.22, gy + 1.42, gz + 0.12);
        renderBox(poseStack, torso, fillC, lineC);

        AABB leftArm = new AABB(gx - 0.34, gy + 0.72, gz - 0.10, gx - 0.22, gy + 1.40, gz + 0.10);
        AABB rightArm = new AABB(gx + 0.22, gy + 0.72, gz - 0.10, gx + 0.34, gy + 1.40, gz + 0.10);
        renderBox(poseStack, leftArm, fillC, lineC);
        renderBox(poseStack, rightArm, fillC, lineC);

        AABB leftLeg = new AABB(gx - 0.21, gy, gz - 0.10, gx - 0.01, gy + 0.72, gz + 0.10);
        AABB rightLeg = new AABB(gx + 0.01, gy, gz - 0.10, gx + 0.21, gy + 0.72, gz + 0.10);
        renderBox(poseStack, leftLeg, fillC, lineC);
        renderBox(poseStack, rightLeg, fillC, lineC);

        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        poseStack.pushPose();
        poseStack.translate(gx - cam.x, gy + 1.42 - cam.y, gz - cam.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(ghost.headYaw - ghost.bodyYaw)));
        poseStack.mulPose(Axis.XP.rotationDegrees(ghost.pitch));
        poseStack.translate(-(gx - cam.x), -(gy + 1.42 - cam.y), -(gz - cam.z));

        AABB head = new AABB(gx - 0.24, gy + 1.42, gz - 0.24, gx + 0.24, gy + 1.90, gz + 0.24);
        renderBox(poseStack, head, fillC, lineC);

        poseStack.popPose();
    }

    private void renderBox(PoseStack poseStack, AABB box, Color fill, Color outlineCol) {
        if (filled.getValue() && fill.getAlpha() > 0) {
            RenderUtil.drawBoxFilled(poseStack, box, fill);
        }
        if (outline.getValue() && outlineCol.getAlpha() > 0) {
            RenderUtil.drawBox(poseStack, box, outlineCol, lineWidth.getValue());
        }
    }

    private Color resolveColor(long now, long seed, boolean isFill) {
        Color base = isFill ? fillColor.getValue() : outlineColor.getValue();

        return switch (colorMode.getValue()) {
            case CUSTOM -> base;

            case RAINBOW -> {
                float hue = (float) (((now + seed) % 4000L) / 4000.0);
                int rgb = Color.HSBtoRGB(hue, 0.75f, 1.0f);
                yield new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, base.getAlpha());
            }

            case ASTOLFO -> {
                double speed = 2500.0;
                float hue = (float) (((now + seed) % (int) speed) / speed);
                if (hue > 0.5f) {
                    hue = 1.0f - hue;
                }
                hue += 0.5f;
                int rgb = Color.HSBtoRGB(hue, 0.65f, 1.0f);
                yield new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, base.getAlpha());
            }
        };
    }

    private static Color withAlpha(Color color, float factor) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, Math.round(color.getAlpha() * factor))));
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0x00FFFFFF);
    }

    private static class PopGhost {
        final double x, y, z;
        final float bodyYaw, headYaw, pitch;
        final long spawnTime;
        final long lifetime;

        PopGhost(double x, double y, double z, float bodyYaw, float headYaw, float pitch, long lifetime) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.bodyYaw = bodyYaw;
            this.headYaw = headYaw;
            this.pitch = pitch;
            this.spawnTime = System.currentTimeMillis();
            this.lifetime = lifetime;
        }
    }
}
