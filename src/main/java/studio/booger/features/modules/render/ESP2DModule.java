package studio.booger.features.modules.render;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderer;
import studio.booger.util.render.ProjectionUtil;
import studio.booger.util.render.BillboardProjection;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.awt.Color;
import java.text.DecimalFormat;

public class ESP2DModule extends Module {
    public static ESP2DModule INSTANCE;

    public enum BoxMode { Box, Corners }
    public enum HpBarMode { Dot, Line }
    public enum HpTextMode { Health, Percent }
    public enum ColorMode { Custom, Rainbow }

    public final Setting<BoxMode> boxMode = mode("BoxMode", BoxMode.Corners);
    public final Setting<ColorMode> colorMode = mode("ColorMode", ColorMode.Custom);
    public final Setting<Color> boxColor = color("BoxColor", 255, 255, 255, 255);
    public final Setting<Double> widthScale = num("WidthScale", 1.85, 0.8, 2.0, 0.05);

    public final Setting<Boolean> healthBar = bool("HealthBar", true);
    public final Setting<HpBarMode> hpBarMode = mode("HpBarMode", HpBarMode.Line);
    public final Setting<Boolean> healthNumber = bool("HealthNumber", true);
    public final Setting<HpTextMode> hpMode = mode("HpMode", HpTextMode.Health);

    public final Setting<Boolean> tags = bool("Tags", false);
    public final Setting<Boolean> tagsBG = bool("TagsBackground", true);
    public final Setting<Boolean> friendColor = bool("FriendColor", true);

    public final Setting<Boolean> armorItems = bool("ArmorItems", true);
    public final Setting<Boolean> armorDur = bool("ArmorDurability", true);
    public final Setting<Boolean> itemTags = bool("ItemTags", false);

    public final Setting<Boolean> self = bool("Self", false);
    public final Setting<Boolean> players = bool("Players", true);
    public final Setting<Boolean> monsters = bool("Monsters", false);
    public final Setting<Boolean> animals = bool("Animals", false);
    public final Setting<Boolean> droppedItems = bool("Items", false);

    private static final DecimalFormat DF = new DecimalFormat("0.0");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] PERCENTAGES = new String[101];
    static { for (int i = 0; i <= 100; i++) PERCENTAGES[i] = i + "%"; }
    private final BillboardProjection projector = new BillboardProjection();
    private final Vector4f projectedBounds = new Vector4f();
    private int frameColor;

    public ESP2DModule() {
        super("ESP2D", "High-performance 2D ESP with screen projection.", Category.RENDER);
        INSTANCE = this;
        configureVisibility();
    }

    private void configureVisibility() {
        boxColor.setVisibility(v -> colorMode.getValue() == ColorMode.Custom);
        hpBarMode.setVisibility(v -> healthBar.getValue());
        healthNumber.setVisibility(v -> healthBar.getValue());
        hpMode.setVisibility(v -> healthBar.getValue() && healthNumber.getValue());
        tagsBG.setVisibility(v -> tags.getValue());
        armorDur.setVisibility(v -> armorItems.getValue());
    }

    @Subscribe
    public void onRender2D(Render2DEvent event) {
        if (nullCheck() || mc.level == null) return;

        GuiGraphics graphics = event.getContext();
        if (graphics == null) return;

        float tickDelta = event.getDelta();
        Matrix4f mvpMatrix = ProjectionUtil.getMVPMatrix();
        var camera = mc.gameRenderer.getMainCamera().position();
        float screenWidth = (float) (mc.getWindow().getWidth() / mc.getWindow().getGuiScale());
        float screenHeight = (float) (mc.getWindow().getHeight() / mc.getWindow().getGuiScale());
        float scale = widthScale.getValue().floatValue();
        frameColor = colorMode.getValue() == ColorMode.Rainbow
                ? Color.HSBtoRGB((System.currentTimeMillis() % 4000L) / 4000.0f, 0.8f, 1.0f) : boxColor.getValue().getRGB();
        boolean playersOnly = !monsters.getValue() && !animals.getValue() && !droppedItems.getValue();
        if (playersOnly && !players.getValue() && !self.getValue()) return;

        for (Entity entity : playersOnly ? mc.level.players() : mc.level.entitiesForRendering()) {
            if (!isValidEntity(entity)) continue;

            if (!projector.project(mvpMatrix,
                    Mth.lerp(tickDelta, entity.xo, entity.getX()) - camera.x,
                    Mth.lerp(tickDelta, entity.yo, entity.getY()) - camera.y,
                    Mth.lerp(tickDelta, entity.zo, entity.getZ()) - camera.z,
                    entity.getBbWidth(), entity.getBbHeight(), scale, screenWidth, screenHeight, projectedBounds)) continue;
            Vector4f screenBounds = projectedBounds;

            if (!tags.getValue() && !itemTags.getValue()
                    && !BillboardProjection.intersectsScreen(screenBounds, screenWidth, screenHeight, 96)) continue;

            float left = screenBounds.x;
            float top = screenBounds.y;
            float right = screenBounds.z;
            float bottom = screenBounds.w;

            float height = bottom - top;
            if (height < 6.0f) continue;

            int primaryColor = getEntityColor(entity);

            drawBoxOutline(graphics, left, top, right, bottom, primaryColor);

            if (entity instanceof LivingEntity living) {
                float hp = living.getHealth();
                float maxHp = living.getMaxHealth();

                if (healthBar.getValue()) {
                    drawHealthBar(graphics, left, top, bottom, hp, maxHp);
                }

                if (tags.getValue()) {
                    drawNameTags(graphics, living, left, top, right);
                }

                if (armorItems.getValue() && living instanceof Player player) {
                    drawArmor(graphics, player, right, top, bottom);
                }

                if (itemTags.getValue()) {
                    drawHeldItems(graphics, living, left, bottom, right);
                }
            } else if (entity instanceof ItemEntity itemEntity && tags.getValue()) {
                String itemName = itemEntity.getItem().getHoverName().getString() + " x" + itemEntity.getItem().getCount();
                float textWidth = getStringWidth(itemName);
                float centerX = (left + right) / 2.0f;
                drawString(graphics, itemName, centerX - textWidth / 2.0f, top - 10.0f, -1);
            }
        }
    }

    private void drawBoxOutline(GuiGraphics graphics, float left, float top, float right, float bottom, int color) {
        float h = bottom - top;
        int black = 0xAA000000;

        if (boxMode.getValue() == BoxMode.Box) {

            if (h > 40.0f) {
                drawRect(graphics, left - 1, top - 1, right + 1, top, black);
                drawRect(graphics, left - 1, bottom, right + 1, bottom + 1, black);
                drawRect(graphics, left - 1, top, left, bottom, black);
                drawRect(graphics, right, top, right + 1, bottom, black);
            }
            drawRect(graphics, left, top, right, top + 1, color);
            drawRect(graphics, left, bottom - 1, right, bottom, color);
            drawRect(graphics, left, top + 1, left + 1, bottom - 1, color);
            drawRect(graphics, right - 1, top + 1, right, bottom - 1, color);
        } else {

            float cw = Math.max(3.0f, (right - left) / 4.0f);
            float ch = Math.max(3.0f, (bottom - top) / 4.0f);

            drawRect(graphics, left, top, left + cw, top + 1, color);
            drawRect(graphics, left, top, left + 1, top + ch, color);

            drawRect(graphics, right - cw, top, right, top + 1, color);
            drawRect(graphics, right - 1, top, right, top + ch, color);

            drawRect(graphics, left, bottom - 1, left + cw, bottom, color);
            drawRect(graphics, left, bottom - ch, left + 1, bottom, color);

            drawRect(graphics, right - cw, bottom - 1, right, bottom, color);
            drawRect(graphics, right - 1, bottom - ch, right, bottom, color);
        }
    }

    private void drawHealthBar(GuiGraphics graphics, float left, float top, float bottom, float hp, float maxHp) {
        float height = bottom - top;
        float percent = Mth.clamp(hp / maxHp, 0.0f, 1.0f);
        float barHeight = height * percent;
        int hpColor = getHealthColor(percent);

        float barWidth = height < 50.0f ? 1.0f : 1.5f;
        float barRight = left - 2.0f;
        float barLeft = barRight - barWidth;

        drawRect(graphics, barLeft - 0.5f, top - 0.5f, barRight + 0.5f, bottom + 0.5f, 0x88000000);

        if (hpBarMode.getValue() == HpBarMode.Line) {

            drawRect(graphics, barLeft, bottom - barHeight, barRight, bottom, hpColor);
        } else {

            float segmentGap = height / 10.0f;
            for (int i = 0; i < 10; i++) {
                float segBottom = bottom - (segmentGap * i);
                float segTop = segBottom - segmentGap + 0.5f;
                if (hp / maxHp >= (i + 1) / 10.0f) {
                    drawRect(graphics, barLeft, segTop, barRight, segBottom, hpColor);
                }
            }
        }

        if (healthNumber.getValue() && height > 25.0f) {
            String text = hpMode.getValue() == HpTextMode.Health ? DF.format(hp) : PERCENTAGES[(int) (percent * 100)];
            float textWidth = getStringWidth(text);
            float numX = barLeft - 2.0f - textWidth;
            float numY = bottom - barHeight - 4.0f;
            drawString(graphics, text, numX, numY, -1);
        }
    }

    private void drawNameTags(GuiGraphics graphics, LivingEntity living, float left, float top, float right) {
        String name = living.getName().getString();
        if (friendColor.getValue() && living instanceof Player player && Booger.friendManager != null && Booger.friendManager.isFriend(player)) {
            name = "§b" + name;
        }

        float textWidth = getStringWidth(name);
        float centerX = left + (right - left) / 2.0f;
        float textX = centerX - textWidth / 2.0f;
        float textY = top - 11.0f;

        if (tagsBG.getValue()) {
            drawRect(graphics, textX - 2.0f, textY - 2.0f, textX + textWidth + 2.0f, textY + 9.0f, 0x88000000);
        }
        drawString(graphics, name, textX, textY, -1);
    }

    private void drawArmor(GuiGraphics graphics, Player player, float right, float top, float bottom) {
        float boxHeight = bottom - top;

        float scale = Mth.clamp(boxHeight / 90.0f, 0.35f, 0.75f);
        float itemStep = 16.0f * scale;

        float curY = top;

        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty()) {

                graphics.pose().pushMatrix();
                graphics.pose().translate(right + 2.0f, curY);
                graphics.pose().scale(scale, scale);
                graphics.renderItem(stack, 0, 0);
                graphics.pose().popMatrix();

                if (armorDur.getValue() && stack.isDamageableItem() && boxHeight > 40.0f) {
                    int maxDamage = stack.getMaxDamage();
                    int curDamage = maxDamage - stack.getDamageValue();
                    int durPercent = (int) (((float) curDamage / maxDamage) * 100);
                    String durText = PERCENTAGES[Mth.clamp(durPercent, 0, 100)];
                    drawString(graphics, durText, right + 4.0f + itemStep, curY + (itemStep / 4.0f), getHealthColor(durPercent / 100.0f));
                }

                curY += itemStep + 1.0f;
            }
        }
    }

    private void drawHeldItems(GuiGraphics graphics, LivingEntity living, float left, float bottom, float right) {
        ItemStack main = living.getMainHandItem();
        ItemStack off = living.getOffhandItem();

        String mainName = main.isEmpty() ? "" : main.getHoverName().getString();
        String offName = off.isEmpty() ? "" : off.getHoverName().getString();

        float textY = bottom + 2.0f;
        float centerX = left + (right - left) / 2.0f;

        if (!mainName.isEmpty()) {
            float w = getStringWidth(mainName);
            drawString(graphics, mainName, centerX - w / 2.0f, textY, -1);
            textY += 9.0f;
        }
        if (!offName.isEmpty()) {
            float w = getStringWidth(offName);
            drawString(graphics, offName, centerX - w / 2.0f, textY, -1);
        }
    }

    private void drawRect(GuiGraphics graphics, float x1, float y1, float x2, float y2, int color) {
        RenderUtil.rect(graphics, x1, y1, x2, y2, color);
    }

    private void drawString(GuiGraphics graphics, String text, float x, float y, int color) {
        if (text == null || text.isEmpty()) return;

        if (Booger.fontManager != null && !Booger.fontManager.useMinecraftFont()) {
            FontRenderer fr = Booger.fontManager.renderer();
            fr.draw(graphics, text, (int) x, (int) (y + Booger.fontManager.offset()), color, true);
            return;
        }

        graphics.drawString(mc.font, text, (int) x, (int) y, color, true);
    }

    private float getStringWidth(String text) {
        if (text == null || text.isEmpty()) return 0.0f;

        if (Booger.fontManager != null && !Booger.fontManager.useMinecraftFont()) {
            return (float) Booger.fontManager.renderer().width(text);
        }
        return (float) mc.font.width(text);
    }

    private boolean isValidEntity(Entity entity) {
        if (entity == null || !entity.isAlive()) return false;
        if (entity == mc.player) return self.getValue() && !mc.options.getCameraType().isFirstPerson();
        if (entity instanceof Player) return players.getValue();
        if (entity instanceof Monster) return monsters.getValue();
        if (entity instanceof Animal) return animals.getValue();
        if (entity instanceof ItemEntity) return droppedItems.getValue();
        return false;
    }

    private int getEntityColor(Entity entity) {
        if (entity instanceof Player player && Booger.friendManager != null && Booger.friendManager.isFriend(player)) {
            return 0xFF00E5FF;
        }
        return frameColor;
    }

    private int getHealthColor(float percent) {
        return Color.HSBtoRGB(Math.max(0.0f, percent) * 0.33f, 0.9f, 1.0f);
    }
}
