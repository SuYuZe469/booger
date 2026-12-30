package studio.booger.features.modules.hud;

import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2f;

import java.awt.Color;

public final class ArmorHudModule extends HudModule {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public final Setting<Boolean> durability = bool("Durability", true);
    public final Setting<Boolean> shadow = bool("Shadow", true);

    public ArmorHudModule() {
        super("Armor", "Displays worn armor and durability.", 80.0f, 26.0f);
        pos.setValueNoEvent(new Vector2f(0.515625f, 0.8785186f));
    }

    @Override
    protected void render(Render2DEvent event) {
        setWidth(80.0f);
        setHeight(durability.getValue() ? 26.0f : 18.0f);
        super.render(event);
        if (nullCheck()) return;

        int x = (int) getX();
        int y = (int) getY();
        for (int index = 0; index < SLOTS.length; index++) {
            ItemStack stack = mc.player.getItemBySlot(SLOTS[index]);
            if (stack.isEmpty()) continue;

            int itemX = x + index * 20;
            event.getContext().renderItem(stack, itemX, y);
            event.getContext().renderItemDecorations(mc.font, stack, itemX, y);
            if (durability.getValue() && stack.isDamageableItem()) {
                int percent = Math.round((stack.getMaxDamage() - stack.getDamageValue()) * 100.0f / stack.getMaxDamage());
                float hue = Math.max(0.0f, Math.min(1.0f, percent / 100.0f)) / 3.0f;
                int color = Color.HSBtoRGB(hue, 0.92f, 1.0f) | 0xFF000000;
                FontRenderUtil.draw(event.getContext(), percent + "%", itemX, y + 17.0f, color, shadow.getValue());
            }
        }
    }
}
