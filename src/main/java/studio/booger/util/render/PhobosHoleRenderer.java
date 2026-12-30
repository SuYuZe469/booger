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

public final class PhobosHoleRenderer {
    public record Entry(AABB box, int fill, int line, int glow, float width, boolean glowing) {}

    private static final int[] FACES = {0, 1, 5, 4, 2, 6, 7, 3, 0, 2, 3, 1,
            1, 3, 7, 5, 4, 5, 7, 6, 0, 4, 6, 2};
    private static final int[] EDGES = {0, 1, 1, 5, 5, 4, 4, 0,
            0, 2, 1, 3, 5, 7, 4, 6, 2, 3, 3, 7, 7, 6, 6, 2};

    private PhobosHoleRenderer() {}

    public static void render(PoseStack stack, Vec3 camera, List<Entry> entries) {
        OrderedBatch batch = new OrderedBatch();
        for (Entry entry : entries) emit(batch, stack.last(), camera, entry);
        batch.flush();
    }

    interface Sink {
        VertexConsumer buffer(boolean lines);
    }

    static void emit(Sink sink, PoseStack.Pose pose, Vec3 camera, Entry entry) {
        AABB box = entry.box;
        float x0 = (float) (box.minX - camera.x), x1 = (float) (box.maxX - camera.x);
        float y0 = (float) (box.minY - camera.y), y1 = (float) (box.maxY - camera.y);
        float z0 = (float) (box.minZ - camera.z), z1 = (float) (box.maxZ - camera.z);
        if ((entry.fill >>> 24) != 0) {
            faces(sink.buffer(false), pose, x0, y0, z0, x1, y1, z1,
                    entry.fill, entry.fill, entry.glowing ? 4 : 24);
        }
        if ((entry.line >>> 24) != 0 && entry.width > 0.0f
                && (entry.glowing || box.maxY > box.minY)) {
            VertexConsumer buffer = sink.buffer(true);
            int count = entry.glowing ? 8 : EDGES.length;
            for (int i = 0; i < count; i += 2) {
                int a = EDGES[i], b = EDGES[i + 1];
                float ax = (a & 1) == 0 ? x0 : x1, bx = (b & 1) == 0 ? x0 : x1;
                float ay = (a & 2) == 0 ? y0 : y1, by = (b & 2) == 0 ? y0 : y1;
                float az = (a & 4) == 0 ? z0 : z1, bz = (b & 4) == 0 ? z0 : z1;
                buffer.addVertex(pose, ax, ay, az).setColor(entry.line)
                        .setNormal(pose, bx - ax, by - ay, bz - az).setLineWidth(entry.width);
                buffer.addVertex(pose, bx, by, bz).setColor(entry.line)
                        .setNormal(pose, bx - ax, by - ay, bz - az).setLineWidth(entry.width);
            }
        }
        if (entry.glowing && (entry.glow >>> 24) != 0 && box.maxY > box.minY) {

            faces(sink.buffer(false), pose, x0, y0, z0, x1, y1, z1, entry.glow, 0, 24);
        }
    }

    private static void faces(VertexConsumer buffer, PoseStack.Pose pose,
                              float x0, float y0, float z0, float x1, float y1, float z1,
                              int bottom, int top, int count) {
        for (int i = 0; i < count; i++) {
            int corner = FACES[i];
            buffer.addVertex(pose.pose(), (corner & 1) == 0 ? x0 : x1,
                            (corner & 2) == 0 ? y0 : y1, (corner & 4) == 0 ? z0 : z1)
                    .setColor((corner & 2) == 0 ? bottom : top);
        }
    }

    private static final class OrderedBatch implements Sink {
        private BufferBuilder builder;
        private boolean lines;

        @Override
        public VertexConsumer buffer(boolean nextLines) {
            if (builder != null && lines != nextLines) flush();
            if (builder == null) {
                lines = nextLines;
                builder = Tesselator.getInstance().begin(lines ? VertexFormat.Mode.LINES : VertexFormat.Mode.QUADS,
                        lines ? DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH : DefaultVertexFormat.POSITION_COLOR);
            }
            return builder;
        }

        private void flush() {
            if (builder == null) return;
            (lines ? Layers.lines() : Layers.quads()).draw(builder.buildOrThrow());
            builder = null;
        }
    }
}
