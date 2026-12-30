package studio.booger.util.render.sky;

import org.joml.Matrix4f;
import org.joml.Vector4f;

final class SkyViewAnchor {
    static final int GUARD_PIXELS = 32;
    private final Matrix4f view = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f sourceProjection = new Matrix4f();
    private final Matrix4f viewProjection = new Matrix4f();
    private final Matrix4f inverseViewProjection = new Matrix4f();
    private final Matrix4f currentInverse = new Matrix4f();
    private final Vector4f direction = new Vector4f();

    void update(Matrix4f currentView, Matrix4f currentProjection, int width, int height, boolean historyValid) {
        if (historyValid && contains(currentView, currentProjection, width, height)) return;
        view.set(currentView);
        sourceProjection.set(currentProjection);
        projection.set(currentProjection);
        projection.m00(projection.m00() * width / (width + 2 * GUARD_PIXELS));
        projection.m11(projection.m11() * height / (height + 2 * GUARD_PIXELS));
        viewProjection.set(projection).mul(view);
        inverseViewProjection.set(viewProjection).invert();
    }

    boolean contains(Matrix4f currentView, Matrix4f currentProjection, int width, int height) {
        if (!currentProjection.equals(sourceProjection, 0.00001f)) return false;
        direction.set(-currentView.m02(), -currentView.m12(), -currentView.m22(), 0);
        viewProjection.transform(direction);
        if (direction.w <= 0 || Math.abs(direction.x) * (width + 2 * GUARD_PIXELS) > direction.w * GUARD_PIXELS
            || Math.abs(direction.y) * (height + 2 * GUARD_PIXELS) > direction.w * GUARD_PIXELS) return false;
        currentInverse.set(currentProjection).mul(currentView).invert();
        float limitX = 1 - 2f / (width + 2 * GUARD_PIXELS);
        float limitY = 1 - 2f / (height + 2 * GUARD_PIXELS);
        for (int x = -1; x <= 1; x += 2) {
            for (int y = -1; y <= 1; y += 2) {
                direction.set(x, y, 1, 1);
                currentInverse.transform(direction);
                direction.w = 0;
                viewProjection.transform(direction);
                if (direction.w <= 0 || Math.abs(direction.x) > direction.w * limitX
                    || Math.abs(direction.y) > direction.w * limitY) return false;
            }
        }
        return true;
    }

    Matrix4f view() { return view; }
    Matrix4f projection() { return projection; }
    Matrix4f viewProjection() { return viewProjection; }
    Matrix4f inverseViewProjection() { return inverseViewProjection; }
}
