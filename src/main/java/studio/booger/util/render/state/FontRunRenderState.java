package studio.booger.util.render.state;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import org.jetbrains.annotations.Nullable;
import java.util.function.Consumer;

public record FontRunRenderState(TextureSetup textureSetup, @Nullable ScreenRectangle scissorArea,
                                 ScreenRectangle bounds, Consumer<VertexConsumer> vertices)
        implements GuiElementRenderState {
    @Override
    public RenderPipeline pipeline() { return RenderPipelines.GUI_TEXTURED; }

    @Override
    public void buildVertices(VertexConsumer consumer) { vertices.accept(consumer); }
}
