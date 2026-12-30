package studio.booger.features.modules.hud;

import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.client.HudModule;
import studio.booger.util.font.FontRenderUtil;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector2f;

public final class TotemHudModule extends HudModule {
    public TotemHudModule() {
        super("Totem", "Displays the number of totems in inventory, offhand and crafting grid.", 18.0f, 18.0f);
        pos.setValueNoEvent(new Vector2f(0.490625f, 0.8962963f));
    }

    @Override
    protected void render(Render2DEvent event) {
        setWidth(18.0f);
        setHeight(18.0f);
        super.render(event);
        if (nullCheck()) return;

        int x = (int) getX();
        int y = (int) getY();
        ItemStack icon = new ItemStack(Items.TOTEM_OF_UNDYING);
        event.getContext().renderItem(icon, x, y);

        String amount = Integer.toString(countTotems());
        float textX = x + 19.0f - FontRenderUtil.width(amount);
        float textY = y + 11.0f;

        FontRenderUtil.draw(event.getContext(), amount, textX, textY, 0xFFFFFFFF, true);
    }

    private int countTotems() {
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

        InventoryMenu menu = mc.player.inventoryMenu;
        for (int slot = 1; slot <= 4; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (stack.is(Items.TOTEM_OF_UNDYING)) {
                count += stack.getCount();
            }
        }

        return count;
    }
}
