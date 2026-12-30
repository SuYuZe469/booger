package studio.booger.util.render.batch;

import studio.booger.util.render.LuminRenderSystem;
import studio.booger.util.render.immediate.LuminImmediateRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.Map;

public final class BatchRenderer {

    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final int INITIAL_CAPACITY = 512;

    private float[] x0 = new float[INITIAL_CAPACITY];
    private float[] y0 = new float[INITIAL_CAPACITY];
    private float[] x1 = new float[INITIAL_CAPACITY];
    private float[] y1 = new float[INITIAL_CAPACITY];
    private float[] u0 = new float[INITIAL_CAPACITY];
    private float[] v0 = new float[INITIAL_CAPACITY];
    private float[] u1 = new float[INITIAL_CAPACITY];
    private float[] v1 = new float[INITIAL_CAPACITY];
    private int[] colorTopLeft = new int[INITIAL_CAPACITY];
    private int[] colorBottomLeft = new int[INITIAL_CAPACITY];
    private int[] colorBottomRight = new int[INITIAL_CAPACITY];
    private int[] colorTopRight = new int[INITIAL_CAPACITY];
    private Identifier[] textures = new Identifier[INITIAL_CAPACITY];
    private int count;

    private boolean active;

    private final BatchStats live = new BatchStats();
    private final BatchStats lastStats = new BatchStats();

    public boolean isActive() {
        return active;
    }

    public BatchStats lastStats() {
        return lastStats;
    }

    public Scope open(GuiGraphics graphics) {
        active = true;
        count = 0;
        live.reset();
        return Scope.INSTANCE;
    }

    public void submitGlyph(Identifier texture, float px0, float py0, float px1, float py1,
                            float tu0, float tv0, float tu1, float tv1,
                            int colorLeft, int colorRight) {
        if (!active) return;
        int index = reserve();
        store(index, texture, px0, py0, px1, py1, tu0, tv0, tu1, tv1, colorLeft, colorLeft, colorRight, colorRight);
        live.addGlyph();
        live.addQuad();
    }

    public void submitImage(Identifier texture, float x, float y, float width, float height,
                            float tu0, float tv0, float tu1, float tv1, int color) {
        submitImageGradient(texture, x, y, width, height, tu0, tv0, tu1, tv1, color, color, color, color);
    }

    public void submitImageGradient(Identifier texture, float x, float y, float width, float height,
                                    float tu0, float tv0, float tu1, float tv1,
                                    int cTopLeft, int cBottomLeft, int cBottomRight, int cTopRight) {
        if (!active || width <= 0.0f || height <= 0.0f) return;
        int index = reserve();
        store(index, texture, x, y, x + width, y + height, tu0, tv0, tu1, tv1,
                cTopLeft, cBottomLeft, cBottomRight, cTopRight);
        live.addImage();
        live.addQuad();
    }

    public void flush() {
        try {
            if (count == 0) {
                return;
            }
            LinkedHashMap<Identifier, IntList> groups = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                groups.computeIfAbsent(textures[i], ignored -> new IntList()).add(i);
            }

            LuminRenderSystem.applyMinecraftGuiProjection();
            for (Map.Entry<Identifier, IntList> entry : groups.entrySet()) {
                emitGroup(entry.getKey(), entry.getValue());
                live.addDrawCall();
            }
            LuminImmediateRenderer.endFrame();
        } finally {
            lastStats.copyFrom(live);
            active = false;
            count = 0;

            for (int i = 0; i < textures.length; i++) {
                textures[i] = null;
            }
        }
    }

    private void emitGroup(Identifier texture, IntList indices) {
        LuminImmediateRenderer.PosTexColorQuads quads =
                LuminImmediateRenderer.beginPosTexColorQuads(RenderPipelines.GUI_TEXTURED, texture);
        for (int n = 0; n < indices.size; n++) {
            int i = indices.data[n];

            quads.vertex(IDENTITY, x0[i], y0[i], 0.0f, u0[i], v0[i], colorTopLeft[i]);
            quads.vertex(IDENTITY, x0[i], y1[i], 0.0f, u0[i], v1[i], colorBottomLeft[i]);
            quads.vertex(IDENTITY, x1[i], y1[i], 0.0f, u1[i], v1[i], colorBottomRight[i]);
            quads.vertex(IDENTITY, x1[i], y0[i], 0.0f, u1[i], v0[i], colorTopRight[i]);
        }
        quads.end();
    }

    private int reserve() {
        if (count == textures.length) {
            grow();
        }
        return count++;
    }

    private void store(int i, Identifier texture, float px0, float py0, float px1, float py1,
                       float tu0, float tv0, float tu1, float tv1,
                       int cTopLeft, int cBottomLeft, int cBottomRight, int cTopRight) {
        x0[i] = px0;
        y0[i] = py0;
        x1[i] = px1;
        y1[i] = py1;
        u0[i] = tu0;
        v0[i] = tv0;
        u1[i] = tu1;
        v1[i] = tv1;
        colorTopLeft[i] = cTopLeft;
        colorBottomLeft[i] = cBottomLeft;
        colorBottomRight[i] = cBottomRight;
        colorTopRight[i] = cTopRight;
        textures[i] = texture;
    }

    private void grow() {
        int newSize = textures.length * 2;
        x0 = grow(x0, newSize);
        y0 = grow(y0, newSize);
        x1 = grow(x1, newSize);
        y1 = grow(y1, newSize);
        u0 = grow(u0, newSize);
        v0 = grow(v0, newSize);
        u1 = grow(u1, newSize);
        v1 = grow(v1, newSize);
        colorTopLeft = grow(colorTopLeft, newSize);
        colorBottomLeft = grow(colorBottomLeft, newSize);
        colorBottomRight = grow(colorBottomRight, newSize);
        colorTopRight = grow(colorTopRight, newSize);
        Identifier[] newTextures = new Identifier[newSize];
        System.arraycopy(textures, 0, newTextures, 0, textures.length);
        textures = newTextures;
    }

    private static float[] grow(float[] array, int newSize) {
        float[] out = new float[newSize];
        System.arraycopy(array, 0, out, 0, array.length);
        return out;
    }

    private static int[] grow(int[] array, int newSize) {
        int[] out = new int[newSize];
        System.arraycopy(array, 0, out, 0, array.length);
        return out;
    }

    private static final class IntList {
        private int[] data = new int[16];
        private int size;

        private void add(int value) {
            if (size == data.length) {
                int[] out = new int[data.length * 2];
                System.arraycopy(data, 0, out, 0, data.length);
                data = out;
            }
            data[size++] = value;
        }
    }

    public static final class Scope implements AutoCloseable {
        private static final Scope INSTANCE = new Scope();

        private Scope() {
        }

        @Override
        public void close() {

        }
    }
}
