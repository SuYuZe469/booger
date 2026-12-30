package studio.booger.util.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class TrollHoleRenderer {
    public enum Style { Glow, Flat, BlockHole, BlockFloor }
    public record Entry(AABB box, int fillColor, int lineColor, float lineWidth) {}

    private TrollHoleRenderer() {}

    public static void render(PoseStack stack, Vec3 camera, List<Entry> entries, Style style,
                              boolean filled, boolean outline, boolean flatOutline) {
        if (entries.isEmpty()) return;
        PoseStack.Pose pose = stack.last();
        if (filled) {
            BufferBuilder buffer = null;
            for (Entry entry : entries) {
                if ((entry.fillColor >>> 24) == 0) continue;
                if (buffer == null) {
                    buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                }
                fill(buffer, pose, camera, entry.box, entry.fillColor, style);
            }
            if (buffer != null) Layers.quads().draw(buffer.buildOrThrow());
        }
        if (outline) {
            BufferBuilder buffer = null;
            for (Entry entry : entries) {
                if ((entry.lineColor >>> 24) == 0 || entry.lineWidth <= 0.0f) continue;
                if (buffer == null) {
                    buffer = Tesselator.getInstance().begin(VertexFormat.Mode.LINES,
                            DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH);
                }
                outline(buffer, pose, camera, entry.box, entry.lineColor, entry.lineWidth, style, flatOutline);
            }
            if (buffer != null) Layers.lines().draw(buffer.buildOrThrow());
        }
    }

    static void fill(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, AABB box, int color, Style style) {
        float x0 = (float) (box.minX - camera.x), x1 = (float) (box.maxX - camera.x);
        float y0 = (float) (box.minY - camera.y), y1 = (float) (box.maxY - camera.y);
        float z0 = (float) (box.minZ - camera.z), z1 = (float) (box.maxZ - camera.z);

        vertex(buffer, pose, x1, y0, z0, color);
        vertex(buffer, pose, x1, y0, z1, color);
        vertex(buffer, pose, x0, y0, z1, color);
        vertex(buffer, pose, x0, y0, z0, color);
        if (style == Style.Flat || y1 <= y0) return;
        int top = style == Style.Glow ? color & 0x00FFFFFF : color;

        vertex(buffer, pose, x0, y0, z0, color);
        vertex(buffer, pose, x0, y0, z1, color);
        vertex(buffer, pose, x0, y1, z1, top);
        vertex(buffer, pose, x0, y1, z0, top);

        vertex(buffer, pose, x1, y0, z1, color);
        vertex(buffer, pose, x1, y0, z0, color);
        vertex(buffer, pose, x1, y1, z0, top);
        vertex(buffer, pose, x1, y1, z1, top);

        vertex(buffer, pose, x1, y0, z0, color);
        vertex(buffer, pose, x0, y0, z0, color);
        vertex(buffer, pose, x0, y1, z0, top);
        vertex(buffer, pose, x1, y1, z0, top);

        vertex(buffer, pose, x0, y0, z1, color);
        vertex(buffer, pose, x1, y0, z1, color);
        vertex(buffer, pose, x1, y1, z1, top);
        vertex(buffer, pose, x0, y1, z1, top);

        if (style != Style.Glow) {
            vertex(buffer, pose, x0, y1, z0, color);
            vertex(buffer, pose, x0, y1, z1, color);
            vertex(buffer, pose, x1, y1, z1, color);
            vertex(buffer, pose, x1, y1, z0, color);
        }
    }

    static void outline(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, AABB box,
                        int color, float width, Style style, boolean flatOutline) {
        float x0 = (float) (box.minX - camera.x), x1 = (float) (box.maxX - camera.x);
        float y0 = (float) (box.minY - camera.y), y1 = (float) (box.maxY - camera.y);
        float z0 = (float) (box.minZ - camera.z), z1 = (float) (box.maxZ - camera.z);
        line(buffer, pose, x0, y0, z0, x1, y0, z0, color, color, width);
        line(buffer, pose, x1, y0, z0, x1, y0, z1, color, color, width);
        line(buffer, pose, x1, y0, z1, x0, y0, z1, color, color, width);
        line(buffer, pose, x0, y0, z1, x0, y0, z0, color, color, width);
        if (y1 <= y0 || (style == Style.Glow && flatOutline)) return;

        int top = style == Style.Glow ? color & 0x00FFFFFF : color;
        line(buffer, pose, x0, y0, z0, x0, y1, z0, color, top, width);
        line(buffer, pose, x1, y0, z0, x1, y1, z0, color, top, width);
        line(buffer, pose, x1, y0, z1, x1, y1, z1, color, top, width);
        line(buffer, pose, x0, y0, z1, x0, y1, z1, color, top, width);

        if (style != Style.Glow) {
            line(buffer, pose, x0, y1, z0, x1, y1, z0, color, color, width);
            line(buffer, pose, x1, y1, z0, x1, y1, z1, color, color, width);
            line(buffer, pose, x1, y1, z1, x0, y1, z1, color, color, width);
            line(buffer, pose, x0, y1, z1, x0, y1, z0, color, color, width);
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, int color) {
        buffer.addVertex(pose.pose(), x, y, z).setColor(color);
    }

    private static void line(VertexConsumer buffer, PoseStack.Pose pose,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             int bottom, int top, float width) {
        float nx = x1 - x0, ny = y1 - y0, nz = z1 - z0;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length <= 0.0f) return;
        nx /= length;
        ny /= length;
        nz /= length;
        buffer.addVertex(pose, x0, y0, z0).setColor(bottom).setNormal(pose, nx, ny, nz).setLineWidth(width);
        buffer.addVertex(pose, x1, y1, z1).setColor(top).setNormal(pose, nx, ny, nz).setLineWidth(width);
    }
}
