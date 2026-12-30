package studio.booger.manager;

import studio.booger.Booger;
import studio.booger.features.modules.client.FontModule;
import studio.booger.util.render.LuminRenderSystem;
import studio.booger.util.render.batch.BatchRenderer;
import studio.booger.util.render.StrinovaBlur;
import net.minecraft.client.gui.GuiGraphics;

public final class FontRenderManager {
    private final BatchRenderer batch = new BatchRenderer();

    public void beginFrame() {
        LuminRenderSystem.beginRenderFrame();
        StrinovaBlur.beginFrame();
    }

    public BatchRenderer batch() {
        return batch;
    }

    public void beginHudBatch(GuiGraphics graphics) {
        FontModule module = Booger.moduleManager == null
                ? null
                : Booger.moduleManager.getModuleByClass(FontModule.class);
        if (module != null && module.isEnabled() && module.batchRendering.getValue()) {
            batch.open(graphics);
        }
    }

    public void flushHudBatch() {
        if (batch.isActive()) {
            batch.flush();
        }
    }
}
