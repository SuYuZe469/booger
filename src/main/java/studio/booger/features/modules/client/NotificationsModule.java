package studio.booger.features.modules.client;

import studio.booger.event.system.Subscribe;
import io.github.humbleui.skija.Font;
import studio.booger.Booger;
import studio.booger.event.impl.ClientEvent;
import studio.booger.event.impl.entity.DeathEvent;
import studio.booger.event.impl.entity.TotemEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.gui.HudEditorScreen;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.TextUtil;
import studio.booger.util.chat.ChatUtil;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.font.FontRenderer;
import studio.booger.util.font.HudIcons;
import studio.booger.util.render.RoundedRect;
import studio.booger.util.render.StrinovaBlur;
import studio.booger.util.render.skia.SkiaFonts;
import studio.booger.util.render.skia.SkiaRuntime;
import studio.booger.util.render.skia.SkiaTextGlow;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;

import java.awt.Color;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static studio.booger.util.chat.SimpleSignature.from;

public class NotificationsModule extends HudModule {
    public static NotificationsModule INSTANCE;

    private static final String MODULE_FORMAT = "{gray} %s %s%s";

    private static final float RECT_WIDTH = 1.5f;

    private static final int FIXED_RECT_WIDTH = 1;

    public enum Mode { Chat, Hud, Both, Modern }

    public final Setting<Mode> mode = mode("Mode", Mode.Both);
    public final Setting<Double> cardRadius = num("CardRadius", 3.0, 0.0, 16.0, 0.5);
    public final Setting<Boolean> blur = bool("Blur", true);
    public final Setting<Integer> blurRadius = num("BlurRadius", 6, 1, 20);
    public final Setting<Integer> blurStrength = num("BlurStrength", 100, 0, 100);
    public final Setting<Color> backgroundColor = color("BackgroundColor", 16, 16, 20, 69);

    public final Setting<Boolean> moduleToggle = bool("ModuleToggle", true);
    public final Setting<Double> toggleDuration = num("ToggleDuration", 1.0, 0.5, 5.0, 0.1);
    public final Setting<Color> enableRectColor = color("EnableRect", 67, 233, 221, 255);
    public final Setting<Color> disableRectColor = color("DisableRect", 255, 60, 80, 255);
    public final Setting<Color> enableTextColor = color("EnableText", 148, 222, 216, 255);
    public final Setting<Color> disableTextColor = color("DisableText", 255, 136, 136, 255);

    public final Setting<Boolean> popCounter = bool("PopCounter", true);
    public final Setting<Double> popDuration = num("PopDuration", 3.0, 0.5, 10.0, 0.1);
    public final Setting<Color> popRectColor = color("PopRect", 255, 170, 0, 255);
    public final Setting<Color> popTextColor = color("PopText", 255, 215, 0, 255);

    public final Setting<Boolean> lagBack = bool("LagBack", true);
    public final Setting<Double> lagDuration = num("LagDuration", 2.0, 0.5, 10.0, 0.1);
    public final Setting<Color> lagRectColor = color("LagRect", 255, 30, 30, 255);
    public final Setting<Color> lagTextColor = color("LagText", 255, 100, 100, 255);

    private final List<Notification> notifications = new CopyOnWriteArrayList<>();

    private long lastRenderTime = System.currentTimeMillis();

    public NotificationsModule() {
        super("Notifications", "Displays advanced visual notifications.", 130.0f, 25.0f);
        pos.setValueNoEvent(new Vector2f(1.0f, 0.7818519f));
        INSTANCE = this;

        blurRadius.setVisibility(v -> blur.getValue());
        blurStrength.setVisibility(v -> blur.getValue());
        cardRadius.setVisibility(v -> mode.getValue() == Mode.Modern);

        toggleDuration.setParent(moduleToggle);
        enableRectColor.setParent(moduleToggle);
        disableRectColor.setParent(moduleToggle);
        enableTextColor.setParent(moduleToggle);
        disableTextColor.setParent(moduleToggle);
        toggleDuration.setVisibility(v -> moduleToggle.getValue());
        enableRectColor.setVisibility(v -> moduleToggle.getValue());
        disableRectColor.setVisibility(v -> moduleToggle.getValue());
        enableTextColor.setVisibility(v -> moduleToggle.getValue());
        disableTextColor.setVisibility(v -> moduleToggle.getValue());

        popDuration.setParent(popCounter);
        popRectColor.setParent(popCounter);
        popTextColor.setParent(popCounter);
        popDuration.setVisibility(v -> popCounter.getValue());
        popRectColor.setVisibility(v -> popCounter.getValue());
        popTextColor.setVisibility(v -> popCounter.getValue());

        lagDuration.setParent(lagBack);
        lagRectColor.setParent(lagBack);
        lagTextColor.setParent(lagBack);
        lagDuration.setVisibility(v -> lagBack.getValue());
        lagRectColor.setVisibility(v -> lagBack.getValue());
        lagTextColor.setVisibility(v -> lagBack.getValue());
    }

    @Override
    public Category getCategory() {
        return Category.CLIENT;
    }

    @Override
    protected boolean isRightAligned() {
        return true;
    }

    @Subscribe
    public void onClient(ClientEvent event) {
        if (!moduleToggle.getValue() || event.getType() != ClientEvent.Type.TOGGLE_MODULE
                || event.getFeature() instanceof ClickGuiModule || event.getFeature() == this) {
            return;
        }

        boolean state = event.getFeature().isEnabled();
        String name = event.getFeature().getName();

        mc.execute(() -> {
            if (mode.getValue() != Mode.Hud) {
                ChatUtil.sendMessage(TextUtil.text(MODULE_FORMAT, name, state ? "{green}" : "{red}", state ? "on" : "off"), from(name));
            }
            if (mode.getValue() == Mode.Hud || mode.getValue() == Mode.Both || mode.getValue() == Mode.Modern) {
                long duration = Math.round(toggleDuration.getValue() * 1000.0);
                int rectColor = state ? enableRectColor.getValue().getRGB() : disableRectColor.getValue().getRGB();
                int textColor = state ? enableTextColor.getValue().getRGB() : disableTextColor.getValue().getRGB();
                String msg = state ? "Module is now enabled" : "Module is now disabled";
                String icon = state ? HudIcons.CHECK : HudIcons.CLOSE;

                pushOrUpdate("mod_" + name, icon, name, msg, -1, rectColor, textColor, duration, false);
            }
        });
    }

    @Subscribe
    public void onTotem(TotemEvent event) {
        if (!popCounter.getValue() || nullCheck()) return;

        Player player = event.getPlayer();
        if (player == null) return;

        if (mode.getValue() != Mode.Chat) {
            int pops = Booger.popManager == null ? 1 : Booger.popManager.getPop(player);
            String name = player.getName().getString();
            String uuid = player.getUUID().toString();
            String title = "PopCounter";
            String msg = name + " has popped " + pops + (pops == 1 ? " totem!" : " totems!");
            long duration = Math.round(popDuration.getValue() * 1000.0);

            mc.execute(() -> {

                pushOrUpdate("pop_" + uuid, HudIcons.STAR, title, msg, pops, popRectColor.getValue().getRGB(), popTextColor.getValue().getRGB(), duration, true);
            });
        }
    }

    @Subscribe
    public void onPlayerDeath(DeathEvent event) {
        if (!popCounter.getValue() || nullCheck()) return;

        if (event.getEntity() instanceof Player player) {
            if (mode.getValue() != Mode.Chat) {
                int pops = Booger.popManager == null ? 0 : Booger.popManager.getPop(player);
                String name = player.getName().getString();
                String uuid = player.getUUID().toString();
                String title = "DeathCounter";
                String msg = pops == 0 ? name + " died." : name + " died after popping " + pops + (pops == 1 ? " totem." : " totems.");
                long duration = Math.round(popDuration.getValue() * 1000.0);

                mc.execute(() -> {
                    pushOrUpdate("pop_" + uuid, HudIcons.PERSON, title, msg, pops, disableRectColor.getValue().getRGB(), disableTextColor.getValue().getRGB(), duration, true);
                });
            }
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (!lagBack.getValue() || nullCheck()) return;

        if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            if (mode.getValue() != Mode.Chat) {
                String title = "LagBack";
                String message = "Server forcefully corrected your position.";
                long duration = Math.round(lagDuration.getValue() * 1000.0);

                mc.execute(() -> {

                    pushOrUpdate("lagback", HudIcons.WIFI_OFF, title, message, -1, lagRectColor.getValue().getRGB(), lagTextColor.getValue().getRGB(), duration, true);
                });
            }
        }
    }

    private void pushOrUpdate(String id, String icon, String title, String fullMessage, int popCount, int rectColor, int textColor, long durationMs, boolean isFixedWidth) {
        long now = System.currentTimeMillis();
        for (Notification n : notifications) {
            if (n.id.equals(id)) {
                if (popCount != -1 && n.currentPopCount != popCount) {
                    n.prevPopCount = n.currentPopCount;
                    n.currentPopCount = popCount;
                    n.flipProgress = 0.0f;
                    n.message = fullMessage;
                } else {
                    n.message = fullMessage;
                }
                n.icon = icon;
                n.rectColor = rectColor;
                n.textColor = textColor;
                n.endTime = now + durationMs;
                n.fixedWidth = isFixedWidth;
                return;
            }
        }

        Notification fresh = new Notification(id, icon, title, fullMessage, rectColor, textColor, now, durationMs);
        fresh.fixedWidth = isFixedWidth;
        if (popCount != -1) {
            fresh.currentPopCount = popCount;
            fresh.prevPopCount = popCount;
        }
        notifications.add(0, fresh);
        if (notifications.size() > 8) {
            notifications.remove(notifications.size() - 1);
        }
    }

    @Override
    protected void render(Render2DEvent event) {
        if (nullCheck()) return;
        GuiGraphics graphics = event.getContext();
        if (graphics == null) return;

        float cardHeight = 27.0f;

        long nowMs = System.currentTimeMillis();
        float delta = Math.min(0.1f, Math.max(0.001f, (nowMs - lastRenderTime) / 1000.0f));
        lastRenderTime = nowMs;

        if (notifications.isEmpty() && mc.screen instanceof HudEditorScreen) {
            setWidth(130.0f);
            setHeight(cardHeight);
            super.render(event);

            float previewX = getX() + getWidth() - 130.0f;
            float previewY = getY();

            int bg = backgroundColor.getValue().getRGB();
            if (mode.getValue() == Mode.Modern) {
                renderModernCard(event, graphics, previewX, previewY, 130.0f, cardHeight,
                        HudIcons.TUNE, "Notification", "Preview", enableRectColor.getValue().getRGB(),
                        0xFFFFFFFF, 1.0f);
            } else {
                graphics.fill((int) previewX, (int) previewY, (int) (previewX + 130.0f), (int) (previewY + cardHeight), bg);
                graphics.fill((int) previewX, (int) previewY, (int) (previewX + RECT_WIDTH), (int) (previewY + cardHeight), enableRectColor.getValue().getRGB());
                drawString(graphics, "Notification [Preview]", previewX + RECT_WIDTH + 6.0f, previewY + 8.0f, 0xFFFFFFFF);
            }
            return;
        }

        if (notifications.isEmpty()) return;

        long now = System.currentTimeMillis();
        notifications.removeIf(n -> now >= n.endTime + 220L);

        boolean modern = mode.getValue() == Mode.Modern && SkiaRuntime.isAvailable();
        float maxCardW = 125.0f;
        for (Notification n : notifications) {
            float cardW = modern ? modernCardWidth(n) : legacyCardWidth(n);
            maxCardW = Math.max(maxCardW, cardW);
        }

        setWidth(maxCardW);
        super.render(event);

        float rightEdge = getX() + getWidth();
        float anchorY = getY();
        float yOffset = 0;

        for (Notification n : notifications) {
            long elapsedSinceStart = now - n.startTime;
            long remainingTime = n.endTime - now;

            float animProgress;
            long animTime = 200L;

            if (elapsedSinceStart < animTime) {
                float p = (float) elapsedSinceStart / animTime;
                animProgress = 1.0f - (float) Math.pow(1.0 - p, 3);
            } else if (remainingTime < 0) {
                float p = (float) (-remainingTime) / 220.0f;
                animProgress = 1.0f - Mth.clamp(p, 0.0f, 1.0f);
            } else {
                animProgress = 1.0f;
            }

            float cardWidth = modern ? modernCardWidth(n) : legacyCardWidth(n);
            float cardRight = rightEdge + (1.0f - animProgress) * (cardWidth + 15.0f);

            float x = cardRight - cardWidth;
            float y = anchorY - yOffset;

            if (modern) {
                float remaining = Mth.clamp(remainingTime / (float) Math.max(1L, n.endTime - n.startTime), 0.0f, 1.0f);
                renderModernCard(event, graphics, x, y, cardWidth, cardHeight,
                        n.icon, n.title, n.message, n.rectColor, n.textColor, remaining);
            } else {
                int bg = backgroundColor.getValue().getRGB();
                if (blur.getValue()) {
                    StrinovaBlur.drawRect(graphics, blurRadius.getValue(), (int) x, (int) y, (int) cardWidth, (int) cardHeight, bg, blurStrength.getValue() / 100.0f);
                } else {
                    graphics.fill((int) x, (int) y, (int) (x + cardWidth), (int) (y + cardHeight), bg);
                }

                float rw = n.fixedWidth ? FIXED_RECT_WIDTH : RECT_WIDTH;
                if (n.fixedWidth) {

                    int rectLeft = (int) x;
                    int rectRight = rectLeft + FIXED_RECT_WIDTH;
                    graphics.fill(rectLeft, (int) y, rectRight, (int) (y + cardHeight), n.rectColor);
                } else {

                    graphics.fill((int) x, (int) y, (int) (x + RECT_WIDTH), (int) (y + cardHeight), n.rectColor);
                }

                float textX = x + rw + 5.0f;
                drawString(graphics, n.title, textX, y + 3.0f, 0xFFFFFFFF);

                if (n.currentPopCount != -1 && n.message.contains(String.valueOf(n.currentPopCount))) {
                    if (n.flipProgress < 1.0f) {
                        n.flipProgress = Math.min(1.0f, n.flipProgress + delta * 6.0f);
                    }

                    String numStr = String.valueOf(n.currentPopCount);
                    int numIdx = n.message.indexOf(numStr);
                    String prefix = n.message.substring(0, numIdx);
                    String suffix = n.message.substring(numIdx + numStr.length());
                    float curX = textX;

                    drawString(graphics, prefix, curX, y + 13.0f, n.textColor);
                    curX += getStringWidth(prefix);

                    if (n.flipProgress < 1.0f && n.prevPopCount > 0 && n.prevPopCount != n.currentPopCount) {
                        float oldY = y + 13.0f + (n.flipProgress * 7.0f);
                        int oldAlpha = Math.round(255 * (1.0f - n.flipProgress));
                        drawString(graphics, String.valueOf(n.prevPopCount), curX, oldY, withAlpha(n.textColor, oldAlpha));

                        float newY = y + 13.0f - ((1.0f - n.flipProgress) * 7.0f);
                        int newAlpha = Math.round(255 * n.flipProgress);
                        drawString(graphics, numStr, curX, newY, withAlpha(n.textColor, newAlpha));
                    } else {
                        drawString(graphics, numStr, curX, y + 13.0f, n.textColor);
                    }
                    curX += getStringWidth(numStr);
                    drawString(graphics, suffix, curX, y + 13.0f, n.textColor);
                } else {
                    drawString(graphics, n.message, textX, y + 13.0f, n.textColor);
                }
            }

            yOffset += (cardHeight + 4.0f) * animProgress;
        }

        setHeight(Math.max(cardHeight, yOffset));
    }

    private float legacyCardWidth(Notification n) {
        float rw = n.fixedWidth ? FIXED_RECT_WIDTH : RECT_WIDTH;
        return Math.max(125.0f, Math.max(getStringWidth(n.title), getStringWidth(n.message)) + 18.0f + rw);
    }

    private void renderModernCard(Render2DEvent event, GuiGraphics graphics, float x, float y,
                                  float cardWidth, float cardHeight, String icon, String title, String message,
                                  int accentColor, int textColor, float remainingFraction) {
        var window = mc.getWindow();
        float scale = window.getWidth() / (float) window.getGuiScaledWidth();
        if (scale <= 0.0f) return;
        float invScale = 1.0f / scale;
        Font textFont = SkiaFonts.font(scale);

        float corner = cardRadius.getValue().floatValue();
        int bgArgb = backgroundColor.getValue().getRGB();
        if (blur.getValue()) {
            StrinovaBlur.drawRoundedRectCorners(graphics, blurRadius.getValue(),
                    x, y, cardWidth, cardHeight, corner, corner, corner, corner, bgArgb);
        } else {
            RoundedRect.fillCorners(graphics, x, y, cardWidth, cardHeight,
                    corner, corner, corner, corner, bgArgb);
        }

        float lineHeight = FontRenderUtil.height();
        float iconGui = lineHeight * 1.55f;
        float iconPad = 5.0f;
        float iconBox = 0.0f;
        Font iconFont = null;
        float iconW = 0.0f;
        if (icon != null) {
            iconFont = SkiaFonts.iconFontAt(Math.max(6, Math.round(iconGui * scale)));
            io.github.humbleui.skija.FontMetrics iconMetrics = iconFont.getMetrics();
            iconBox = (iconMetrics.getDescent() - iconMetrics.getAscent()) * invScale;
            iconW = iconFont.measureTextWidth(icon) * invScale;
        }

        float titleW = textFont.measureTextWidth(title) * invScale;
        float messageW = textFont.measureTextWidth(message) * invScale;

        float textX = x + 6.0f + (icon != null ? iconW + 5.0f : 0.0f);

        float titleTop = y + 3.0f;
        float messageTop = y + 3.0f + lineHeight + 1.5f;

        if (icon != null) {
            float iconTop = y + (cardHeight - 2.0f - iconBox) * 0.5f;
            SkiaTextGlow.drawText(graphics, iconFont, icon, x + iconPad, iconTop,
                    accentColor, accentColor, 2.5f, 0.9f, scale, "icon");
        }
        SkiaTextGlow.drawText(graphics, title, textX, titleTop, 0xFFFFFFFF, 0xFFFFFFFF, 2.0f, 0.7f, scale);
        SkiaTextGlow.drawText(graphics, message, textX, messageTop, textColor, textColor, 2.0f, 0.7f, scale);

        float lineWidth = Math.max(1.0f, (cardWidth - 8.0f) * remainingFraction);
        graphics.fill((int) (x + 4.0f), (int) (y + cardHeight - 2.0f),
                (int) (x + 4.0f + lineWidth), (int) (y + cardHeight - 1.0f),
                withAlpha(accentColor, 220));
    }

    private float modernCardWidth(Notification n) {
        var window = mc.getWindow();
        float scale = window.getWidth() / (float) window.getGuiScaledWidth();
        if (scale <= 0.0f) return 125.0f;
        io.github.humbleui.skija.Font font = SkiaFonts.font(scale);
        float invScale = 1.0f / scale;
        float titleW = font.measureTextWidth(n.title) * invScale;
        float messageW = font.measureTextWidth(n.message) * invScale;
        float iconW = n.icon == null ? 0.0f
                : SkiaFonts.iconFontAt(Math.max(6, Math.round(FontRenderUtil.height() * 1.55f * scale)))
                        .measureTextWidth(n.icon) * invScale;
        return Math.max(120.0f, 6.0f + iconW + (iconW > 0 ? 5.0f : 0.0f)
                + Math.max(titleW, messageW) + 8.0f);
    }

    private void drawString(GuiGraphics graphics, String text, float x, float y, int color) {
        if (Booger.fontManager != null && !Booger.fontManager.useMinecraftFont()) {
            FontRenderer fr = Booger.fontManager.renderer();
            fr.draw(graphics, text, (int) x, (int) (y + Booger.fontManager.offset()), color, true);
            return;
        }
        graphics.drawString(mc.font, text, (int) x, (int) y, color, true);
    }

    private float getStringWidth(String text) {
        if (Booger.fontManager != null && !Booger.fontManager.useMinecraftFont()) {
            return (float) Booger.fontManager.renderer().width(text);
        }
        return (float) mc.font.width(text);
    }

    private static int withAlpha(int rgb, int alpha) {
        return (rgb & 0x00FFFFFF) | (Mth.clamp(alpha, 0, 255) << 24);
    }

    private static class Notification {
        final String id;
        String icon;
        final String title;
        String message;
        int rectColor;
        int textColor;
        final long startTime;
        long endTime;
        boolean fixedWidth = false;

        int currentPopCount = -1;
        int prevPopCount = -1;
        float flipProgress = 1.0f;

        Notification(String id, String icon, String title, String message, int rectColor, int textColor, long now, long durationMs) {
            this.id = id;
            this.icon = icon;
            this.title = title;
            this.message = message;
            this.rectColor = rectColor;
            this.textColor = textColor;
            this.startTime = now;
            this.endTime = now + durationMs;
        }
    }
}
