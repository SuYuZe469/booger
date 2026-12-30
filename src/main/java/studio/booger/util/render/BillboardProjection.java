package studio.booger.util.render;

import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class BillboardProjection {
    private final Vector4f bl = new Vector4f(), br = new Vector4f();
    private final Vector4f tl = new Vector4f(), tr = new Vector4f();

    public boolean project(Matrix4f matrix, double x, double y, double z, float width, float height,
                           float widthScale, float screenWidth, float screenHeight, Vector4f result) {
        if (x * x + y * y + z * z < 0.05) return false;
        double length = Math.sqrt(x * x + z * z);
        double half = width * 0.5 * widthScale;
        double rx = length > 0.001 ? -z / length * half : half;
        double rz = length > 0.001 ? x / length * half : 0;
        boolean a = point(matrix, x - rx, y, z - rz, screenWidth, screenHeight, bl);
        boolean b = point(matrix, x + rx, y, z + rz, screenWidth, screenHeight, br);
        boolean c = point(matrix, x - rx, y + height, z - rz, screenWidth, screenHeight, tl);
        boolean d = point(matrix, x + rx, y + height, z + rz, screenWidth, screenHeight, tr);
        if (!(a && b && c && d)) {
            if (!point(matrix, x, y, z, screenWidth, screenHeight, bl)
                    || !point(matrix, x, y + height, z, screenWidth, screenHeight, tl)) return false;
            float h = Math.abs(bl.y - tl.y);
            float w = h * (width / Math.max(0.1f, height)) * widthScale;
            result.set(bl.x - w * 0.5f, tl.y, bl.x + w * 0.5f, bl.y);
        } else {
            result.set(Math.min(Math.min(bl.x, br.x), Math.min(tl.x, tr.x)),
                    Math.min(Math.min(bl.y, br.y), Math.min(tl.y, tr.y)),
                    Math.max(Math.max(bl.x, br.x), Math.max(tl.x, tr.x)),
                    Math.max(Math.max(bl.y, br.y), Math.max(tl.y, tr.y)));
        }
        return result.isFinite();
    }

    private static boolean point(Matrix4f matrix, double x, double y, double z, float screenWidth,
                                 float screenHeight, Vector4f out) {
        matrix.transform(out.set((float) x, (float) y, (float) z, 1));
        if (out.w <= 0.05f) return false;
        out.x = (out.x / out.w + 1) * 0.5f * screenWidth;
        out.y = (1 - out.y / out.w) * 0.5f * screenHeight;
        return true;
    }

    public static boolean intersectsScreen(Vector4f box, float width, float height, float padding) {
        return box.z >= -padding && box.x <= width + padding && box.w >= -padding && box.y <= height + padding;
    }
}
