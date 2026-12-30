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

class PhobosHoleRendererTest {
    private static final int FILL = 0x4B559655, LINE = 0xFF00FF00, GLOW = 0x2400FF00;
    private static final AABB BOX = new AABB(0, 0, 0, 2, 1, 1);

    @Test
    void glowingHolesPreserveBaseOutlineGlowOrderAndBlackTransparentTop() {
        Recording recording = new Recording();
        var entry = new PhobosHoleRenderer.Entry(BOX, FILL, LINE, GLOW, 1.0f, true);
        PhobosHoleRenderer.emit(recording, new PoseStack().last(), Vec3.ZERO, entry);
        PhobosHoleRenderer.emit(recording, new PoseStack().last(), Vec3.ZERO, entry);
        assertEquals(List.of(false, true, false, false, true, false), recording.requests);

        assertEquals(72, recording.vertices.size());
        for (int offset : new int[]{0, 36}) {
            assertTrue(recording.vertices.subList(offset, offset + 4).stream().allMatch(v -> v.color == FILL));
            assertTrue(recording.vertices.subList(offset + 4, offset + 12).stream().allMatch(v -> v.color == LINE));
            for (Vertex vertex : recording.vertices.subList(offset + 12, offset + 36)) {
                assertEquals(vertex.y == 0.0f ? GLOW : 0, vertex.color);
            }

            for (int i = 0; i < 4; i++) {
                Vertex a = recording.vertices.get(offset + i), b = recording.vertices.get(offset + 12 + i);
                assertEquals(a.x, b.x);
                assertEquals(a.y, b.y);
                assertEquals(a.z, b.z);
            }
        }
    }

    @Test
    void invisibleAndZeroHeightPassesDoNotSubmitEmptyBatches() {
        Recording recording = new Recording();
        PhobosHoleRenderer.emit(recording, new PoseStack().last(), Vec3.ZERO,
                new PhobosHoleRenderer.Entry(BOX, 0, 0, 0, 1, true));
        assertTrue(recording.requests.isEmpty());
        AABB flat = new AABB(0, 0, 0, 1, 0, 1);
        PhobosHoleRenderer.emit(recording, new PoseStack().last(), Vec3.ZERO,
                new PhobosHoleRenderer.Entry(flat, FILL, LINE, GLOW, 1, true));
        assertEquals(List.of(false, true), recording.requests);
        assertEquals(12, recording.vertices.size());
    }

    @Test
    void nonGlowKeepsSixFacesTwelveEdgesAndWorldBorderPrecision() {
        Recording recording = new Recording();
        PhobosHoleRenderer.emit(recording, new PoseStack().last(), new Vec3(29_999_990.25, 64.5, 29_999_990.25),
                new PhobosHoleRenderer.Entry(new AABB(29_999_990, 64, 29_999_990, 29_999_991, 65, 29_999_991),
                        FILL, LINE, GLOW, 1, false));
        assertEquals(List.of(false, true), recording.requests);
        assertEquals(48, recording.vertices.size());
        for (Vertex vertex : recording.vertices) {
            assertTrue(vertex.x == -0.25f || vertex.x == 0.75f);
            assertTrue(vertex.y == -0.5f || vertex.y == 0.5f);
            assertTrue(vertex.z == -0.25f || vertex.z == 0.75f);
        }
    }

    private static final class Vertex {
        float x, y, z;
        int color;
    }

    private static final class Recording implements PhobosHoleRenderer.Sink {
        final List<Boolean> requests = new ArrayList<>();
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
                    }
                    return proxy;
                });

        @Override
        public VertexConsumer buffer(boolean lines) {
            requests.add(lines);
            return consumer;
        }
    }
}
