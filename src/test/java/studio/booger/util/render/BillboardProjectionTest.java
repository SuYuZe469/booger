package studio.booger.util.render;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class BillboardProjectionTest {
    @Test void reusableProjectionMatchesOriginalFourCornerMath() {
        var random = new Random(2198);
        var projector = new BillboardProjection();
        var actual = new Vector4f();
        var matrix = new Matrix4f().perspective((float) Math.toRadians(90), 16f / 9, .05f, 1024);
        for (int i = 0; i < 2000; i++) {
            double x = random.nextDouble() * 100 - 50, y = random.nextDouble() * 20 - 10;
            double z = -1 - random.nextDouble() * 100;
            float width = .6f, height = 1.8f, scale = 1.85f;
            double length = Math.sqrt(x * x + z * z), half = width * .5 * scale;
            double rx = -z / length * half, rz = x / length * half;
            float left = Float.POSITIVE_INFINITY, top = left, right = -left, bottom = right;
            for (int h = 0; h <= 1; h++) for (int side : new int[]{-1, 1}) {
                var p = matrix.transform(new Vector4f((float) (x + side * rx), (float) (y + height * h), (float) (z + side * rz), 1));
                float sx = (p.x / p.w + 1) * .5f * 1920, sy = (1 - p.y / p.w) * .5f * 1080;
                left = Math.min(left, sx); right = Math.max(right, sx);
                top = Math.min(top, sy); bottom = Math.max(bottom, sy);
            }
            assertTrue(projector.project(matrix, x, y, z, width, height, scale, 1920, 1080, actual));
            assertEquals(left, actual.x, .001f); assertEquals(right, actual.z, .001f);
            assertEquals(top, actual.y, .001f); assertEquals(bottom, actual.w, .001f);
        }
    }

    @Test void rejectsBehindCameraAndPreservesScreenEdgeOverlays() {
        var projector = new BillboardProjection();
        var result = new Vector4f();
        var matrix = new Matrix4f().perspective(1.2f, 1.7f, .05f, 1024);
        assertFalse(projector.project(matrix, 0, 0, 3, .6f, 1.8f, 1.85f, 1920, 1080, result));
        assertTrue(BillboardProjection.intersectsScreen(new Vector4f(-60, 20, -10, 80), 1920, 1080, 96));
        assertFalse(BillboardProjection.intersectsScreen(new Vector4f(-300, 20, -100, 80), 1920, 1080, 96));
        assertTrue(projector.project(matrix, 2, -1, -6, .6f, 1.8f, 1.85f, 1920, 1080, result));
        assertTrue(result.isFinite());
    }
}
