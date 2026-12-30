package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.DeathEvent;
import studio.booger.event.impl.entity.EntitySpawnEvent;
import studio.booger.event.impl.entity.RemoveEntityEvent;
import studio.booger.event.impl.entity.TotemEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.chat.ChatUtil;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.models.Timer;
import studio.booger.util.render.RoundedRect;
import studio.booger.util.render.StrinovaBlur;
import studio.booger.util.render.skia.SkiaFonts;
import io.github.humbleui.skija.Font;
import studio.booger.util.render.skia.SkiaRuntime;
import studio.booger.util.render.skia.SkiaTextGlow;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.concurrent.ThreadLocalRandom;

import static studio.booger.util.chat.SimpleSignature.fromInt;

public class TipsModule extends Module {
    private static final Identifier WARNING_ICON = Identifier.fromNamespaceAndPath(
            "booger", "textures/healthwarn/warning.png");
    private static final int ORIGINAL_ICON_SIZE = 32;
    private static final long SOUND_COOLDOWN = 1_000L;
    private static final int WARNING_COLOR = new Color(255, 30, 30).getRGB();
    private static final SoundEvent ARMOR_WARN_SOUND = SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath("booger", "armorwarn"));

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public static TipsModule INSTANCE;

    public final Setting<Boolean> animation = bool("Animation", true);

    public final Setting<Boolean> visualRange = bool("VisualRange", false);
    public final Setting<Boolean> friends = bool("Friends", false);
    public final Setting<Boolean> popCounter = bool("PopCounter", true);
    public final Setting<Boolean> deathCoords = bool("DeathCoords", true);
    public final Setting<Boolean> serverLag = bool("ServerLag", true);
    public final Setting<Boolean> lagBack = bool("LagBack", true);
    public final Setting<Boolean> potion = bool("Potion", true);
    public final Setting<PotionStyle> potionStyle = mode("PotionStyle", PotionStyle.MODERN);
    public final Setting<Boolean> potionBlur = bool("PotionBlur", true);
    public final Setting<Double> potionRadius = num("PotionRadius", 5.0, 0.0, 16.0, 0.5);
    public final Setting<Integer> potionBgAlpha = num("PotionBgAlpha", 120, 0, 255);
    public final Setting<Color> starColor = color("StarColor", 85, 255, 231, 255);
    public final Setting<Double> fillTime = num("FillTime", 20.0, 1.0, 60.0, 1.0);
    public final Setting<Boolean> resistanceLevelCheck = bool("ResistanceLevelCheck", true);
    public final Setting<Double> yOffset = num("YOffset", -113.0, -200.0, 200.0, 1.0);
    public final Setting<Boolean> healthWarn = bool("HealthWarn", true);
    public final Setting<Double> minHealth = num("MinHealth", 6.0, 0.0, 20.0, 1.0);
    public final Setting<Double> xPos = num("XPos", 469.0, 0.0, 1000.0, 1.0);
    public final Setting<Double> yPos = num("YPos", 378.0, 0.0, 1000.0, 1.0);
    public final Setting<Boolean> hwPlaySound = bool("HWPlaySound", false);
    public final Setting<Boolean> blinkEffect = bool("BlinkEffect", true);
    public final Setting<Boolean> showHealthText = bool("ShowHealthText", true);
    public final Setting<Boolean> shadowText = bool("ShadowText", true);
    public final Setting<Double> iconSize = num("IconSize", 32.0, 16.0, 64.0, 1.0);

    public final Setting<Boolean> armorWarn = bool("ArmorWarn", true);
    public final Setting<Double> armorThreshold = num("ArmorThreshold", 20.0, 1.0, 100.0, 1.0);
    public final Setting<Boolean> armorSound = bool("ArmorSound", false);
    public final Setting<Double> soundStrength = num("SoundStrength", 1.0, 0.1, 2.0, 0.1);
    public final Setting<Double> textOffset = num("TextOffset", -122.0, -200.0, 200.0, 1.0);

    public final Setting<Boolean> armorFade = bool("ArmorFade", true);
    public final Setting<Double> fadeSpeed = num("FadeSpeed", 8.0, 1.0, 20.0, 0.5);

    private final DecimalFormat decimalFormat = new DecimalFormat("0.0");
    private final Timer lagTimer = new Timer();
    private final Timer lagBackTimer = new Timer();
    private final Timer armorSoundTimer = new Timer();

    private int resistancePotions;
    private long lastSoundTime;
    private boolean wasArmorLow;

    private float animatedStarFill = -1.0f;

    private float animatedCountX = -1.0f;
    private int lastPotionCount = -1;
    private int prevPotionCount = -1;
    private float countFlipProgress = 1.0f;
    private float armorWarnProgress = 0.0f;
    private long lastRenderTime = System.currentTimeMillis();

    public TipsModule() {
        super("Tips", "Shows visual-range, combat, potion, and connection tips with smooth animations.", Category.MISC);
        INSTANCE = this;

        friends.setParent(visualRange);
        resistanceLevelCheck.setParent(potion);
        yOffset.setParent(potion);
        potionStyle.setVisibility(v -> potion.getValue());
        potionBlur.setVisibility(v -> potion.getValue() && potionStyle.getValue() == PotionStyle.MODERN);
        potionRadius.setVisibility(v -> potion.getValue() && potionStyle.getValue() == PotionStyle.MODERN);
        potionBgAlpha.setVisibility(v -> potion.getValue() && potionStyle.getValue() == PotionStyle.MODERN);
        starColor.setVisibility(v -> potion.getValue() && potionStyle.getValue() == PotionStyle.MODERN);
        fillTime.setVisibility(v -> potion.getValue() && potionStyle.getValue() == PotionStyle.MODERN);
        minHealth.setParent(healthWarn);
        xPos.setParent(healthWarn);
        yPos.setParent(healthWarn);
        hwPlaySound.setParent(healthWarn);
        blinkEffect.setParent(healthWarn);
        showHealthText.setParent(healthWarn);
        shadowText.setParent(healthWarn);
        iconSize.setParent(healthWarn);

        armorThreshold.setParent(armorWarn);
        armorSound.setParent(armorWarn);
        soundStrength.setParent(armorSound);
        textOffset.setParent(armorWarn);
        armorFade.setParent(armorWarn);
        fadeSpeed.setParent(armorFade);

        lagTimer.reset();
        lagBackTimer.reset();
        armorSoundTimer.reset();
    }

    @Override
    public void onDisable() {
        wasArmorLow = false;
        animatedCountX = -1.0f;
        countFlipProgress = 1.0f;
        armorWarnProgress = 0.0f;
        animatedStarFill = -1.0f;
    }

    @Override
    public void onTick() {
        if (nullCheck()) {
            return;
        }

        if (potion.getValue()) {
            int currentPotCount = getPotionCount(MobEffects.RESISTANCE);

            if (lastPotionCount == -1) {
                lastPotionCount = currentPotCount;
                prevPotionCount = currentPotCount;
            } else if (currentPotCount != lastPotionCount) {
                if (currentPotCount < lastPotionCount) {
                    prevPotionCount = lastPotionCount;
                    countFlipProgress = 0.0f;
                } else {
                    prevPotionCount = currentPotCount;
                    countFlipProgress = 1.0f;
                }
                lastPotionCount = currentPotCount;
            }
            resistancePotions = currentPotCount;
        }

        boolean currentArmorLow = isArmorLow();
        if (armorWarn.getValue() && armorSound.getValue() && currentArmorLow) {
            if (!wasArmorLow || armorSoundTimer.passedMs(12_000L)) {
                playArmorWarnSound();
                armorSoundTimer.reset();
            }
        }
        wasArmorLow = currentArmorLow;

        if (!healthWarn.getValue()) {
            return;
        }

        float health = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (health <= minHealth.getValue().floatValue() && hwPlaySound.getValue()) {
            long now = System.currentTimeMillis();
            if (now - lastSoundTime > SOUND_COOLDOWN) {
                mc.level.playLocalSound(mc.player, SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0F, 1.0F);
                lastSoundTime = now;
            }
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        lagTimer.reset();
        if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            lagBackTimer.reset();
        }
    }

    @Subscribe
    public void onEntitySpawn(EntitySpawnEvent event) {
        if (!visualRange.getValue() || !(event.getEntity() instanceof Player player)
                || player == mc.player || player.getDisplayName() == null) {
            return;
        }

        boolean isFriend = Booger.friendManager != null
                && Booger.friendManager.isFriend(player.getDisplayName().getString());
        if (isFriend && !friends.getValue()) {
            return;
        }

        sendMessage(Component.empty()
                        .append(Component.literal(player.getDisplayName().getString())
                                .withStyle(isFriend ? ChatFormatting.AQUA : ChatFormatting.WHITE))
                        .append(Component.literal(" entered your visual range.").withStyle(ChatFormatting.WHITE)),
                player.getId() + 777);
        playVisualRangeSound();
    }

    @Subscribe
    public void onEntityRemove(RemoveEntityEvent event) {
        if (!visualRange.getValue() || !(event.getEntity() instanceof Player player)
                || player == mc.player || player.getDisplayName() == null) {
            return;
        }

        boolean isFriend = Booger.friendManager != null
                && Booger.friendManager.isFriend(player.getDisplayName().getString());
        if (isFriend && !friends.getValue()) {
            return;
        }

        sendMessage(Component.empty()
                        .append(Component.literal(player.getDisplayName().getString())
                                .withStyle(isFriend ? ChatFormatting.AQUA : ChatFormatting.WHITE))
                        .append(Component.literal(" left your visual range.").withStyle(ChatFormatting.WHITE)),
                player.getId() + 777);
        playVisualRangeSound();
    }

    @Subscribe
    public void onPlayerDeath(DeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        if (popCounter.getValue()) {
            int pops = Booger.popManager == null ? 0 : Booger.popManager.getPop(player);
            sendMessage(deathMessage(player, pops), player.getId());
        }

        if (deathCoords.getValue() && player == mc.player) {
            sendMessage(Component.literal("You died at " + player.getBlockX() + ", " + player.getBlockY() + ", "
                    + player.getBlockZ()).withStyle(ChatFormatting.DARK_RED), ThreadLocalRandom.current().nextInt());
        }
    }

    @Subscribe
    public void onTotem(TotemEvent event) {
        if (!popCounter.getValue()) {
            return;
        }

        Player player = event.getPlayer();
        int pops = Booger.popManager == null ? 1 : Booger.popManager.getPop(player);
        sendMessage(totemMessage(player, pops), player.getId());
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (nullCheck()) {
            return;
        }

        long now = System.currentTimeMillis();
        float delta = Math.min(0.1f, Math.max(0.001f, (now - lastRenderTime) / 1000.0f));
        lastRenderTime = now;

        GuiGraphics context = event.getContext();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();

        if (serverLag.getValue() && lagTimer.passedMs(1_000L)) {
            String text = "Server not responding (" + decimalFormat.format(lagTimer.getPassedTimeMs() / 1000.0) + "s)";
            context.drawString(mc.font, text, width / 2 - mc.font.width(text) / 2, 19, WARNING_COLOR, true);
        }

        if (lagBack.getValue() && !lagBackTimer.passedMs(1_000L)) {
            String text = "Lagback (" + decimalFormat.format((1_500L - lagBackTimer.getPassedTimeMs()) / 1000.0) + "s)";
            context.drawString(mc.font, text, width / 2 - mc.font.width(text) / 2, 28, WARNING_COLOR, true);
        }

        if (potion.getValue()) {
            renderPotionHUD(context, width, height, delta);
        }

        renderArmorWarn(context, width, height, delta);

        if (!healthWarn.getValue()) {
            return;
        }

        float health = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        if (health <= minHealth.getValue().floatValue()) {
            drawWarningIcon(context, xPos.getValue().intValue(), yPos.getValue().intValue(), health);
        }
    }

    private void renderPotionHUD(GuiGraphics context, int width, int height, float delta) {
        int baseY = height / 2 + 9 - yOffset.getValue().intValue();

        if (potionStyle.getValue() == PotionStyle.MODERN && SkiaRuntime.isAvailable()) {
            renderPotionModern(context, width, baseY, delta);
            return;
        }

        if (!animation.getValue()) {
            MutableComponent potionText = buildPotionText();
            context.drawString(mc.font, potionText, width / 2 - mc.font.width(potionText) / 2, baseY, -1, true);
            return;
        }

        if (countFlipProgress < 1.0f) {
            countFlipProgress = Math.min(1.0f, countFlipProgress + delta * 6.0f);
        }

        String countStr = Integer.toString(resistancePotions);
        int countW = resistancePotions > 0 ? mc.font.width(countStr) : 0;

        MutableComponent suffix = buildSuffixText(resistancePotions > 0);
        int suffixW = suffix != null ? mc.font.width(suffix) : 0;

        if (countW == 0 && suffixW == 0) return;

        float targetCountX;
        if (countW > 0 && suffixW > 0) {
            targetCountX = width / 2.0f - (countW + suffixW) / 2.0f;
        } else if (countW > 0) {
            targetCountX = width / 2.0f - countW / 2.0f;
        } else {
            targetCountX = width / 2.0f - suffixW / 2.0f;
        }

        if (animatedCountX < 0) {
            animatedCountX = targetCountX;
        } else {

            animatedCountX = lerp(animatedCountX, targetCountX, Math.min(1.0f, delta * 12.0f));
        }

        if (resistancePotions > 0) {
            int yellowRgb = 0xFFFF55;

            if (countFlipProgress < 1.0f && prevPotionCount > 0) {

                float oldY = baseY + (countFlipProgress * 7.0f);
                int oldAlpha = Math.round(255 * (1.0f - countFlipProgress));
                context.drawString(mc.font, Integer.toString(prevPotionCount),
                        (int) animatedCountX, (int) oldY, withAlpha(yellowRgb, oldAlpha), true);

                float newY = baseY - ((1.0f - countFlipProgress) * 7.0f);
                int newAlpha = Math.round(255 * countFlipProgress);
                context.drawString(mc.font, countStr,
                        (int) animatedCountX, (int) newY, withAlpha(yellowRgb, newAlpha), true);
            } else {
                context.drawString(mc.font, countStr, (int) animatedCountX, baseY, withAlpha(yellowRgb, 255), true);
            }
        }

        if (suffix != null) {
            float suffixX = (countW > 0) ? (animatedCountX + countW) : animatedCountX;
            context.drawString(mc.font, suffix, (int) suffixX, baseY, -1, true);
        }
    }

    private void renderArmorWarn(GuiGraphics context, int width, int height, float delta) {
        boolean isLow = armorWarn.getValue() && isArmorLow();

        if (animation.getValue() && armorFade.getValue()) {
            float speed = fadeSpeed.getValue().floatValue();
            if (isLow) {
                armorWarnProgress = Math.min(1.0f, armorWarnProgress + delta * speed);
            } else {
                armorWarnProgress = Math.max(0.0f, armorWarnProgress - delta * speed);
            }
        } else {
            armorWarnProgress = isLow ? 1.0f : 0.0f;
        }

        if (armorWarnProgress > 0.001f) {
            String warnText = "Warning: Armor Durability Low!";
            float textWidth = FontRenderUtil.width(warnText);
            float targetX = (width - textWidth) / 2.0f;
            float y = (height - 55.0f) + textOffset.getValue().floatValue();

            float slideOffset = animation.getValue() ? (1.0f - armorWarnProgress) * -24.0f : 0.0f;
            float renderX = targetX + slideOffset;

            int alpha = Math.round(255 * armorWarnProgress);
            int color = withAlpha(WARNING_COLOR, alpha);

            FontRenderUtil.draw(context, warnText, renderX, y, color, true);
        }
    }

    private void renderPotionModern(GuiGraphics context, int width, float centerY, float delta) {
        try {
            var window = mc.getWindow();
            float scale = window.getWidth() / (float) window.getGuiScaledWidth();
            if (scale <= 0.0f) return;
            float invScale = 1.0f / scale;
            Font font = SkiaFonts.font(scale);

            int count = resistancePotions;
            MobEffectInstance resistance = mc.player.getEffect(MobEffects.RESISTANCE);
            int resistanceSeconds = resistance != null
                    && (!resistanceLevelCheck.getValue() || resistance.getAmplifier() > 0)
                    ? resistance.getDuration() / 20 + 1 : -1;
            if (count <= 0 && resistanceSeconds < 0) {
                animatedStarFill = -1.0f;
                return;
            }

            float targetFill = 0.0f;
            if (resistance != null) {
                targetFill = Math.min(1.0f, resistance.getDuration() / 20.0f / fillTime.getValue().floatValue());
            }
            animatedStarFill = animatedStarFill < 0.0f ? 0.0f
                    : animatedStarFill + (targetFill - animatedStarFill) * Math.min(1.0f, delta * 8.0f);

            String countText = Integer.toString(count);
            String timeText = resistanceSeconds >= 0 ? resistanceSeconds + "s" : "--";

            float lineHeight = FontRenderUtil.height();
            float padY = 3.0f;
            float panelH = lineHeight * 2.0f + padY * 2.0f;
            float starRadius = lineHeight * 1.05f;
            float padL = 4.0f;
            float padR = 8.0f;
            float gap = 4.0f;

            float countW = font.measureTextWidth(countText) * invScale;
            float timeW = font.measureTextWidth(timeText) * invScale;
            float panelW = padL + starRadius * 2.0f + gap + Math.max(countW, timeW) + padR;
            float panelX = width / 2.0f - panelW / 2.0f;
            float panelY = centerY - panelH / 2.0f;

            int star = starColor.getValue().getRGB();
            int track = withAlpha(star, 70);
            int blue = 0xFF5555FF;
            int bgArgb = (Mth.clamp(potionBgAlpha.getValue(), 0, 255) << 24);
            float radius = potionRadius.getValue().floatValue();

            if (potionBlur.getValue()) {
                StrinovaBlur.drawRoundedRectCorners(context, 6, panelX, panelY, panelW, panelH,
                        radius, radius, radius, radius, bgArgb);
            } else {
                RoundedRect.fillCorners(context, panelX, panelY, panelW, panelH,
                        radius, radius, radius, radius, bgArgb);
            }

            float starCenterX = panelX + padL + starRadius;
            float starCenterY = panelY + panelH / 2.0f;
            SkiaTextGlow.drawStarProgress(context, starCenterX, starCenterY, starRadius, animatedStarFill,
                    star, track, star, 2.5f, 0.8f, scale);

            float textX = panelX + padL + starRadius * 2.0f + gap;
            float lineH = (panelH - padY * 2.0f) / 2.0f;
            float top1 = panelY + padY;
            float top2 = top1 + lineH;
            float fontOffset = Booger.fontManager != null ? Booger.fontManager.offset() : 0.0f;
            SkiaTextGlow.drawText(context, countText, textX,
                    SkiaTextGlow.glyphTop(font, scale, top1, lineH, fontOffset),
                    yellow(), yellow(), 2.5f, 0.9f, scale);
            SkiaTextGlow.drawText(context, timeText, textX,
                    SkiaTextGlow.glyphTop(font, scale, top2, lineH, fontOffset),
                    blue, blue, 2.5f, 0.7f, scale);
        } catch (Throwable t) {
            if (Booger.LOGGER != null) {
                Booger.LOGGER.debug("Tips modern potion render failed", t);
            }
        }
    }

    private int yellow() {
        Color star = starColor.getValue();
        int r = Math.min(255, star.getRed() + 64);
        int g = Math.min(255, star.getGreen() + 64);
        int b = Math.min(255, star.getBlue() + 64);
        return star.getAlpha() << 24 | r << 16 | g << 8 | b;
    }

    private MutableComponent buildSuffixText(boolean hasLeadingSpace) {
        MutableComponent result = Component.empty();
        boolean hasEntry = false;

        MobEffectInstance resistance = mc.player.getEffect(MobEffects.RESISTANCE);
        if (resistance != null && (!resistanceLevelCheck.getValue() || resistance.getAmplifier() > 0)) {
            if (hasLeadingSpace || hasEntry) result.append(" ");
            result.append(Component.literal(Integer.toString(resistance.getDuration() / 20 + 1))
                    .withStyle(ChatFormatting.BLUE));
            hasEntry = true;
        }

        MobEffectInstance strength = mc.player.getEffect(MobEffects.STRENGTH);
        if (strength != null) {
            if (hasLeadingSpace || hasEntry) result.append(" ");
            result.append(Component.literal(Integer.toString(strength.getDuration() / 20 + 1))
                    .withStyle(ChatFormatting.DARK_RED));
            hasEntry = true;
        }

        MobEffectInstance speed = mc.player.getEffect(MobEffects.SPEED);
        if (speed != null) {
            if (hasLeadingSpace || hasEntry) result.append(" ");
            result.append(Component.literal(Integer.toString(speed.getDuration() / 20 + 1))
                    .withStyle(ChatFormatting.AQUA));
            hasEntry = true;
        }

        return hasEntry ? result : null;
    }

    private boolean isArmorLow() {
        if (mc.player == null) return false;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (stack.isEmpty() || !stack.isDamageableItem()) continue;

            int maxDamage = stack.getMaxDamage();
            int currentDamage = stack.getDamageValue();
            int percent = Math.round((maxDamage - currentDamage) * 100.0f / maxDamage);

            if (percent <= armorThreshold.getValue().intValue()) {
                return true;
            }
        }
        return false;
    }

    private void playArmorWarnSound() {
        try {
            float volume = soundStrength.getValue().floatValue();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ARMOR_WARN_SOUND, 1.0F, volume));
        } catch (Exception ignored) {}
    }

    private MutableComponent buildPotionText() {
        MutableComponent result = Component.empty();
        boolean hasEntry = false;
        if (resistancePotions > 0) {
            result.append(Component.literal(Integer.toString(resistancePotions)).withStyle(ChatFormatting.YELLOW));
            hasEntry = true;
        }

        MobEffectInstance resistance = mc.player.getEffect(MobEffects.RESISTANCE);
        if (resistance != null && (!resistanceLevelCheck.getValue() || resistance.getAmplifier() > 0)) {
            if (hasEntry) {
                result.append(" ");
            }
            result.append(Component.literal(Integer.toString(resistance.getDuration() / 20 + 1))
                    .withStyle(ChatFormatting.BLUE));
            hasEntry = true;
        }

        MobEffectInstance strength = mc.player.getEffect(MobEffects.STRENGTH);
        if (strength != null) {
            if (hasEntry) {
                result.append(" ");
            }
            result.append(Component.literal(Integer.toString(strength.getDuration() / 20 + 1))
                    .withStyle(ChatFormatting.DARK_RED));
            hasEntry = true;
        }

        MobEffectInstance speed = mc.player.getEffect(MobEffects.SPEED);
        if (speed != null) {
            if (hasEntry) {
                result.append(" ");
            }
            result.append(Component.literal(Integer.toString(speed.getDuration() / 20 + 1))
                    .withStyle(ChatFormatting.AQUA));
        }

        return result;
    }

    private int getPotionCount(Holder<MobEffect> targetEffect) {
        int count = 0;
        for (int slot = 35; slot >= 0; slot--) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (!stack.is(Items.SPLASH_POTION)) {
                continue;
            }

            PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            for (MobEffectInstance effect : contents.getAllEffects()) {
                if (effect.getEffect() == targetEffect) {
                    count += stack.getCount();
                }
            }
        }
        return count;
    }

    private void drawWarningIcon(GuiGraphics context, int x, int y, float currentHealth) {
        int size = iconSize.getValue().intValue();
        try {
            context.blit(RenderPipelines.GUI_TEXTURED, WARNING_ICON, x, y, 0.0F, 0.0F, size, size,
                    ORIGINAL_ICON_SIZE, ORIGINAL_ICON_SIZE, ORIGINAL_ICON_SIZE, ORIGINAL_ICON_SIZE);
            if (blinkEffect.getValue() && System.currentTimeMillis() % 1_000L < 500L) {
                context.renderOutline(x, y, size, size, 0x40FF0000);
            }
            if (showHealthText.getValue()) {
                String text = String.format("%.1f", currentHealth);
                int textX = x + size / 2 - mc.font.width(text) / 2;
                context.drawString(mc.font, text, textX, y + size + 3,
                        getHealthColor(currentHealth, minHealth.getValue().floatValue()), shadowText.getValue());
            }
        } catch (Exception ignored) {
            context.fill(x, y, x + size, y + size, 0x80FF0000);
            context.renderOutline(x, y, size, size, 0xFFFF0000);
            context.drawString(mc.font, "!", x + size / 2 - 3, y + size / 2 - 4, 0xFFFF0000, true);
        }
    }

    private void playVisualRangeSound() {
        if (!nullCheck()) {
            mc.level.playLocalSound(mc.player, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 100.0F, 1.9F);
        }
    }

    private MutableComponent deathMessage(Player player, int pops) {
        MutableComponent message = white(player == mc.player ? "You" : player.getName().getString());
        if (pops == 0) {
            return appendReset(message, " died.");
        }

        appendReset(message, " died after popping ");
        message.append(white(Integer.toString(pops)));
        return appendReset(message, pops == 1 ? " totem." : " totems.");
    }

    private MutableComponent totemMessage(Player player, int pops) {
        boolean self = player == mc.player;
        MutableComponent message = white(self ? "You" : player.getName().getString());
        appendReset(message, self || pops == 1 ? " popped " : " has popped ");
        message.append(white(Integer.toString(pops)));
        if (self) {
            return appendReset(message, " totem.");
        }
        return appendReset(message, " totems.");
    }

    private static MutableComponent white(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    private static MutableComponent appendReset(MutableComponent component, String text) {
        component.append(Component.literal(text).withStyle(ChatFormatting.WHITE));
        return component;
    }

    private void sendMessage(String message, int id) {
        sendMessage(Component.literal(message), id);
    }

    private void sendMessage(Component message, int id) {
        mc.execute(() -> {
            if (!nullCheck()) {
                ChatUtil.sendMessage(message, fromInt(id));
            }
        });
    }

    public enum PotionStyle {
        LEGACY,
        MODERN
    }

    private static int getHealthColor(float currentHealth, float minHealthThreshold) {
        if (minHealthThreshold <= 0.0F || currentHealth / minHealthThreshold <= 0.5F) {
            return 0xFFFF0000;
        }
        if (currentHealth / minHealthThreshold <= 0.75F) {
            return 0xFFFFA500;
        }
        if (currentHealth / minHealthThreshold <= 1.0F) {
            return 0xFFFFFF00;
        }
        return 0xFF00FF00;
    }

    private static float lerp(float from, float to, float delta) {
        return from + (to - from) * delta;
    }

    private static int withAlpha(int rgb, int alpha) {
        return (rgb & 0x00FFFFFF) | (Mth.clamp(alpha, 0, 255) << 24);
    }
}
