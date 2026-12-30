package studio.booger.features.modules.misc;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.event.impl.render.Render2DEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

public class TooltipsModule extends Module {
    public static TooltipsModule INSTANCE;
    public final Setting<Boolean> shulkers = register(new Setting<>(
            "Shulkers", true, "Show the 3x9 inventory preview when hovering a shulker box."));
    public final Setting<Boolean> maps = register(new Setting<>(
            "Maps", true, "Show a 128x128 map preview when hovering a filled map."));
    public final Setting<Boolean> shulkerSpy = register(new Setting<>(
            "ShulkerSpy", true, "Show the contents of shulker boxes held by nearby players."));
    public final Setting<Boolean> own = register(new Setting<>(
            "Own", true, "Include your own held shulker box in ShulkerSpy."));
    public final Setting<Double> range = register(new Setting<>(
            "Range", 8.0, 2.0, 32.0, "Maximum distance used by ShulkerSpy."));

    public TooltipsModule() {
        super("ToolTips", "Earthhack item tooltip controls", Category.MISC);
        INSTANCE = this;
    }

    @Override public void onRender2D(Render2DEvent event) {
        if (nullCheck() || !shulkerSpy.getValue()) return;
        int x = 5;
        int y = mc.getWindow().getGuiScaledHeight() / 2;
        for (Player player : mc.level.players()) {
            if ((player == mc.player && !own.getValue()) || player.distanceTo(mc.player) > range.getValue()) continue;
            ItemStack stack = findShulker(player);
            if (stack.isEmpty()) continue;
            ItemContainerContents contents = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
            if (contents == null) continue;
            event.getContext().drawString(mc.font, player.getName().getString() + "'s Shulker:", x, y, 0xFFFFFFFF, true);
            y += 10;
            for (ItemStack item : contents.nonEmptyItems()) {
                event.getContext().drawString(mc.font, "  " + item.getCount() + "x " + item.getHoverName().getString(), x, y, 0xFFAAAAAA, true);
                y += 10;
            }
            y += 4;
        }
    }

    public static boolean renderHoveredShulker(GuiGraphics graphics, ItemStack stack, int mouseX, int mouseY) {
        TooltipsModule module = INSTANCE;
        if (module == null || !module.isEnabled() || !module.shulkers.getValue() || !isShulker(stack)) return false;
        ItemContainerContents contents = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        int x = mouseX + 12;
        int y = mouseY + 12;
        int width = 9 * 18 + 8;
        int height = 3 * 18 + 7;
        graphics.fill(x - 3, y - 13, x + width, y + height, 0xE0101010);
        graphics.renderOutline(x - 3, y - 13, width + 3, height + 13, 0xFF8050FF);
        graphics.drawString(module.mc.font, stack.getHoverName(), x, y - 10, 0xFFFFFFFF, true);
        int index = 0;
        if (contents != null) {
            for (ItemStack item : contents.nonEmptyItems()) {
                int ix = x + (index % 9) * 18;
                int iy = y + (index / 9) * 18;
                graphics.renderItem(item, ix, iy);
                graphics.renderItemDecorations(module.mc.font, item, ix, iy);
                if (++index >= 27) break;
            }
        }
        return true;
    }

    public static void renderMapPreview(GuiGraphics graphics, ItemStack stack, int mouseX, int mouseY) {
        TooltipsModule module = INSTANCE;
        if (module == null || !module.isEnabled() || !module.maps.getValue() || !stack.is(net.minecraft.world.item.Items.FILLED_MAP) || mc.level == null) return;
        net.minecraft.world.level.saveddata.maps.MapId mapId = stack.get(net.minecraft.core.component.DataComponents.MAP_ID);
        if (mapId == null) return;
        net.minecraft.world.level.saveddata.maps.MapItemSavedData mapData = mc.level.getMapData(mapId);
        if (mapData == null) return;
        net.minecraft.resources.Identifier texture = mc.getMapTextureManager().prepareMapTexture(mapId, mapData);
        int x = Math.min(mouseX + 12, mc.getWindow().getGuiScaledWidth() - 132);
        int y = Math.min(mouseY + 12, mc.getWindow().getGuiScaledHeight() - 132);
        graphics.fill(x - 3, y - 3, x + 131, y + 131, 0xE0101010);
        graphics.renderOutline(x - 3, y - 3, 134, 134, 0xFF8050FF);
        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, 128, 128, 128, 128, 128, 128);
    }

    private ItemStack findShulker(Player player) {
        ItemStack main = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (isShulker(main)) return main;
        ItemStack off = player.getItemInHand(InteractionHand.OFF_HAND);
        return isShulker(off) ? off : ItemStack.EMPTY;
    }

    private static boolean isShulker(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock;
    }
}
