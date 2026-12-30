package studio.booger.util.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrollHoleRendererTest {
    private static final int COLOR = 0x7F33CC66;
    private static final AABB BOX = new AABB(0, 0, 0, 2, 1, 2);

    @Test
    void glowHasOneBottomFourWallsAndTransparentUpperVertices() {
        Recording recording = new Recording();
        TrollHoleRenderer.fill(recording.consumer, new PoseStack().last(), Vec3.ZERO, BOX,
                COLOR, TrollHoleRenderer.Style.Glow);
        assertEquals(20, recording.vertices.size());
        assertEquals(8, recording.vertices.stream().filter(v -> v.y == 1.0f).count());
        for (Vertex vertex : recording.vertices) {
            assertEquals(0x33CC66, vertex.color & 0xFFFFFF);
            assertEquals(vertex.y == 0.0f ? 127 : 0, vertex.color >>> 24);
        }
        for (int face = 1; face < 5; face++) {
            assertEquals(2, recording.vertices.subList(face * 4, face * 4 + 4).stream()
                    .filter(v -> v.y == 0.0f).count());
        }
    }

    @Test
    void flatFillAndFullBlockFillMatchTrollhackFaceCounts() {
        for (TrollHoleRenderer.Style style : TrollHoleRenderer.Style.values()) {
            Recording recording = new Recording();
            TrollHoleRenderer.fill(recording.consumer, new PoseStack().last(), Vec3.ZERO, BOX, COLOR, style);
            int expected = switch (style) {
                case Glow -> 20;
                case Flat -> 4;
                case BlockHole, BlockFloor -> 24;
            };
            assertEquals(expected, recording.vertices.size());
        }
    }

    @Test
    void outlinesUseValidNormalsWidthsAndFadeOnlyVerticalGlowEdges() {
        for (TrollHoleRenderer.Style style : TrollHoleRenderer.Style.values()) {
            for (boolean flat : new boolean[]{false, true}) {
                Recording recording = new Recording();
                TrollHoleRenderer.outline(recording.consumer, new PoseStack().last(), Vec3.ZERO, BOX,
                        COLOR, 1.5f, style, flat);
                int expected = style == TrollHoleRenderer.Style.Glow ? (flat ? 8 : 16) : 24;
                assertEquals(expected, recording.vertices.size());
                for (Vertex vertex : recording.vertices) {
                    assertEquals(1.5f, vertex.width);
                    assertEquals(1.0f, vertex.normalLength, 0.00001f);
                    int alpha = style == TrollHoleRenderer.Style.Glow && vertex.y == 1.0f ? 0 : 127;
                    assertEquals(alpha, vertex.color >>> 24);
                }
            }
        }
    }

    @Test
    void zeroHeightGlowDoesNotEmitDegenerateWallsOrVerticalLines() {
        AABB flatBox = new AABB(0, 0, 0, 1, 0, 1);
        Recording fill = new Recording();
        Recording outline = new Recording();
        TrollHoleRenderer.fill(fill.consumer, new PoseStack().last(), Vec3.ZERO, flatBox,
                COLOR, TrollHoleRenderer.Style.Glow);
        TrollHoleRenderer.outline(outline.consumer, new PoseStack().last(), Vec3.ZERO, flatBox,
                COLOR, 1.0f, TrollHoleRenderer.Style.Glow, false);
        assertEquals(4, fill.vertices.size());
        assertEquals(8, outline.vertices.size());
    }

    @Test
    void cameraSubtractionRetainsPrecisionNearWorldBorder() {
        Recording recording = new Recording();
        AABB box = new AABB(29_999_990, 64, 29_999_990, 29_999_991, 65, 29_999_991);
        Vec3 camera = new Vec3(29_999_990.25, 64.5, 29_999_990.25);
        TrollHoleRenderer.fill(recording.consumer, new PoseStack().last(), camera, box,
                COLOR, TrollHoleRenderer.Style.Glow);
        for (Vertex vertex : recording.vertices) {
            assertTrue(vertex.x == -0.25f || vertex.x == 0.75f);
            assertTrue(vertex.z == -0.25f || vertex.z == 0.75f);
            assertTrue(vertex.y == -0.5f || vertex.y == 0.5f);
        }
    }

    @Test
    void emptyOrInvisibleBatchesDoNotAttemptGpuSubmission() {
        PoseStack pose = new PoseStack();
        TrollHoleRenderer.render(pose, Vec3.ZERO, List.of(), TrollHoleRenderer.Style.Glow, true, true, false);
        TrollHoleRenderer.render(pose, Vec3.ZERO,
                List.of(new TrollHoleRenderer.Entry(BOX, 0x0033CC66, COLOR, 0.0f)),
                TrollHoleRenderer.Style.Glow, true, true, false);
    }

    private static final class Vertex {
        float x, y, z, width, normalLength;
        int color;
    }

    private static final class Recording {
        final List<Vertex> vertices = new ArrayList<>();
        final VertexConsumer consumer = (VertexConsumer) Proxy.newProxyInstance(
                VertexConsumer.class.getClassLoader(), new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addVertex")) {
                        Vertex vertex = new Vertex();
                        vertex.x = (float) args[1];
                        vertex.y = (float) args[2];
                        vertex.z = (float) args[3];
                        vertices.add(vertex);
                    } else if (method.getName().equals("setColor")) {
                        vertices.getLast().color = (int) args[0];
                    } else if (method.getName().equals("setLineWidth")) {
                        vertices.getLast().width = (float) args[0];
                    } else if (method.getName().equals("setNormal")) {
                        float x = (float) args[1], y = (float) args[2], z = (float) args[3];
                        vertices.getLast().normalLength = (float) Math.sqrt(x * x + y * y + z * z);
                    }
                    return proxy;
                });
    }
}
