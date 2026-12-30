package studio.booger.features.modules.combat.AutoCrystal;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import studio.booger.util.render.Layers;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.Collection;
import java.util.List;

public final class PredictionRenderer {
    private PredictionRenderer() {
    }

    public static void draw(PoseStack stack, Collection<CrystalPrediction.PredictionPath> paths,
                            Color color, float width) {
        if (stack == null || paths == null || paths.isEmpty() || color == null || width <= 0.0f) return;

        Vec3 camera = Minecraft.getInstance().getEntityRenderDispatcher().camera.position();
        BufferBuilder builder = Tesselator.getInstance().begin(
                VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH
        );
        PoseStack.Pose pose = stack.last();
        int argb = color.getRGB();
        boolean hasVertices = false;

        for (CrystalPrediction.PredictionPath path : paths) {
            List<Vec3> points = path.positions();
            for (int index = 1; index < points.size(); index++) {
                Vec3 from = points.get(index - 1);
                Vec3 to = points.get(index);
                if (from.distanceToSqr(to) <= 1.0E-8) continue;

                float x1 = (float) (from.x - camera.x);
                float y1 = (float) (from.y - camera.y);
                float z1 = (float) (from.z - camera.z);
                float x2 = (float) (to.x - camera.x);
                float y2 = (float) (to.y - camera.y);
                float z2 = (float) (to.z - camera.z);
                float nx = x2 - x1;
                float ny = y2 - y1;
                float nz = z2 - z1;
                builder.addVertex(pose, x1, y1, z1)
                        .setColor(argb).setNormal(pose, nx, ny, nz).setLineWidth(width);
                builder.addVertex(pose, x2, y2, z2)
                        .setColor(argb).setNormal(pose, nx, ny, nz).setLineWidth(width);
                hasVertices = true;
            }
        }

        if (hasVertices) Layers.lines().draw(builder.buildOrThrow());
    }
}
