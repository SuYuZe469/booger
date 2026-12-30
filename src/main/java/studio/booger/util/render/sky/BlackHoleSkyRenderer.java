package studio.booger.util.render.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import studio.booger.Booger;
import org.joml.Matrix4f;
import static org.lwjgl.opengl.GL32C.*;

public final class BlackHoleSkyRenderer implements AutoCloseable {
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_DELAY_NANOS = 5_000_000_000L;
    private static final String DIRECTORY = "sky/blackhole/";

    private final SkyAnimationClock clock = new SkyAnimationClock();
    private final Matrix4f rotation = new Matrix4f();
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f viewProjection = new Matrix4f();
    private final SkyViewAnchor anchor = new SkyViewAnchor();
    private final SkyTraceBudget budget = new SkyTraceBudget();
    private final SkyUpdateSchedule schedule = new SkyUpdateSchedule();
    private final SkyFramebuffer[] scene = new SkyFramebuffer[2];
    private SkyFramebuffer samples;
    private SkyFramebuffer cache;
    private SkyFramebuffer combined;
    private SkyDirectionalCache directionalCache;
    private SkyFramebuffer bloomHorizontal;
    private final SkyFramebuffer[] bloom = new SkyFramebuffer[2];
    private SkyShader traceShader;
    private SkyShader reconstructionShader;
    private SkyShader bloomShader;
    private SkyShader bloomHorizontalShader;
    private SkyShader blurShader;
    private SkyShader compositeShader;
    private SkyShader cachedShader;
    private SkyShader layerShader;
    private SkyCube cube;
    private SkyGpuTimer timer;
    private int width;
    private int height;
    private int writeIndex;
    private boolean historyValid;
    private double previousTime;
    private int failures;
    private long retryAfterNanos;

    public boolean prepare(int destinationWidth, int destinationHeight) {
        RenderSystem.assertOnRenderThread();
        if (destinationWidth <= 0 || destinationHeight <= 0) return false;
        long now = System.nanoTime();
        if (failures >= MAX_ATTEMPTS || (failures > 0 && now - retryAfterNanos < 0)) return false;
        int targetWidth = destinationWidth + 2 * SkyViewAnchor.GUARD_PIXELS;
        int targetHeight = destinationHeight + 2 * SkyViewAnchor.GUARD_PIXELS;
        if (cube != null && width == targetWidth && height == targetHeight) return true;

        try (SkyRenderState ignored = new SkyRenderState()) {
            SkyGL.disableScissor();
            SkyGL.colorMask(true, true, true, true);
            if (traceShader == null) traceShader = new SkyShader(DIRECTORY + "fullscreen.vert", DIRECTORY + "sparse.frag");
            if (reconstructionShader == null) reconstructionShader = new SkyShader("sky/star.vert", DIRECTORY + "reconstruct.frag");
            if (bloomShader == null) bloomShader = new SkyShader(DIRECTORY + "fullscreen.vert", DIRECTORY + "bloom-vertical.frag");
            if (bloomHorizontalShader == null) bloomHorizontalShader = new SkyShader(DIRECTORY + "fullscreen.vert", DIRECTORY + "bloom-horizontal.frag");
            if (blurShader == null) blurShader = new SkyShader(DIRECTORY + "fullscreen.vert", DIRECTORY + "blur.frag");
            if (compositeShader == null) compositeShader = new SkyShader("sky/star.vert", DIRECTORY + "cache-bloom.frag");
            if (cachedShader == null) cachedShader = new SkyShader("sky/star.vert", DIRECTORY + "cached.frag");
            if (layerShader == null) layerShader = new SkyShader("sky/star.vert", DIRECTORY + "compose.frag");
            if (cube == null) cube = SkyCube.create();
            if (directionalCache == null) {
                SkyGL.disableDepth();
                SkyGL.disableBlend();
                SkyGL.disableCull();
                cube.bind();
                directionalCache = new SkyDirectionalCache();
            }
            if (timer == null) timer = new SkyGpuTimer();
            resize(targetWidth, targetHeight);
            return true;
        } catch (RuntimeException exception) {
            onFailure(now, exception);
            return false;
        }
    }

    public void resetHistory() {
        historyValid = false;
        previousTime = 0.0;
        previousViewProjection.identity();
        writeIndex = 0;
        budget.reset();
        schedule.reset();
    }

    public boolean render(int destinationWidth, int destinationHeight, int depthTexture,
                          Matrix4f view, Matrix4f projection, double speed,
                          double budgetMillis, boolean useDepth) {
        RenderSystem.assertOnRenderThread();
        long now = System.nanoTime();
        double time = clock.advance(now, speed);
        if (!prepare(destinationWidth, destinationHeight)) return false;

        try (SkyRenderState state = new SkyRenderState()) {
            budgetMillis = Double.isFinite(budgetMillis) ? Math.max(0.25, Math.min(8.0, budgetMillis)) : 1.25;
            timer.poll(budget, schedule, budgetMillis);
            SkyGL.disableScissor();
            SkyGL.disableBlend();
            SkyGL.disableCull();
            SkyGL.depthMask(false);
            SkyGL.colorMask(true, true, true, true);
            glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS);
            rotation.set(view).setTranslation(0, 0, 0);
            viewProjection.set(projection).mul(rotation);
            cube.bind();

            boolean cacheCoversView = historyValid
                    && anchor.contains(rotation, projection, destinationWidth, destinationHeight);
            if (!schedule.update(now, budgetMillis, !historyValid || !cacheCoversView)) {
                timer.begin(0);
                timer.endTrace();
                drawCached(projection, useDepth);
                timer.end();
                return true;
            }

            int stride = budget.stride();
            int offsetX = budget.offsetX();
            int offsetY = budget.offsetY();
            anchor.update(rotation, projection, destinationWidth, destinationHeight, historyValid);
            timer.begin(stride);
            samples.bind((width + stride - 1) / stride, (height + stride - 1) / stride);
            SkyGL.disableDepth();
            traceShader.bind();
            traceShader.set("iResolution", width, height);
            traceShader.set("u_InverseViewProjection", anchor.inverseViewProjection());
            traceShader.set("u_DepthViewProjection", viewProjection);
            traceShader.set("u_Time", time);
            traceShader.set("u_Stride", stride);
            traceShader.set("u_Offset", offsetX, offsetY);
            traceShader.set("u_Depth", 0);
            traceShader.set("u_UseDepth", useDepth && depthTexture > 0);
            SkyGL.bindTexture(useDepth ? depthTexture : 0, 0);
            traceShader.set("u_LensCube", 1);
            directionalCache.bindLens(1);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            timer.endTrace();

            SkyFramebuffer current = scene[writeIndex];
            current.bind(width, height);
            current.clear();
            reconstructionShader.bind();
            setAnchorView(reconstructionShader);
            reconstructionShader.set("u_Current", 0);
            reconstructionShader.set("u_History", 1);
            reconstructionShader.set("u_CurrentMap", 2);
            reconstructionShader.set("u_HistoryMap", 3);
            reconstructionShader.set("u_Stride", stride);
            reconstructionShader.set("u_Offset", offsetX, offsetY);
            reconstructionShader.set("u_DetailRetention", Math.exp(-Math.min(1.0, Math.abs(time - previousTime)) * 0.75));
            reconstructionShader.set("u_HistoryValid", historyValid);
            reconstructionShader.set("u_StableGrid", historyValid && anchor.viewProjection().equals(previousViewProjection));
            reconstructionShader.set("u_PreviousViewProjection", previousViewProjection);
            SkyGL.bindTexture(samples.texture(), 0);
            SkyGL.bindTexture(scene[writeIndex ^ 1].texture(), 1);
            SkyGL.bindTexture(samples.auxiliary(), 2);
            SkyGL.bindTexture(scene[writeIndex ^ 1].auxiliary(), 3);
            cube.draw();

            SkyGL.disableDepth();
            combined.bind(width, height);
            layerShader.bind();
            setAnchorView(layerShader);
            layerShader.set("u_StarPixelAngle", 2.0 / (Math.abs(anchor.projection().m11()) * height));
            bindLayers(layerShader, current, 0);
            cube.draw();
            bloomHorizontal.bind((width + 1) / 2 + 8, height);
            bloomHorizontalShader.bind();
            bloomHorizontalShader.set("iChannel0", 0);
            bloomHorizontalShader.set("iResolution", width, height);
            SkyGL.bindTexture(combined.texture(), 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            bloomShader.bind();
            bloomShader.set("u_Horizontal", 1);
            SkyGL.bindTexture(bloomHorizontal.texture(), 1);
            drawPass(bloomShader, combined, bloom[0]);
            blurShader.bind();
            blurShader.set("u_Direction", 0.5, 0.0);
            drawPass(blurShader, bloom[0], bloom[1]);
            blurShader.set("u_Direction", 0.0, 0.5);
            drawPass(blurShader, bloom[1], bloom[0]);

            cache.bind(width, height);
            compositeShader.bind();
            setAnchorView(compositeShader);
            compositeShader.set("iChannel3", 1);
            SkyGL.bindTexture(bloom[0].texture(), 1);
            cube.draw();

            previousViewProjection.set(anchor.viewProjection());
            previousTime = time;
            historyValid = true;
            writeIndex ^= 1;
            budget.advance();
            state.bindDestination();
            drawCached(projection, useDepth);
            timer.end();
            failures = 0;
            return true;
        } catch (RuntimeException exception) {
            onFailure(now, exception);
            return false;
        }
    }

    private void setView(SkyShader shader, Matrix4f projection) {
        shader.set("u_SkyView", rotation);
        shader.set("u_SkyProjection", projection);
        shader.set("iResolution", width, height);
    }

    private void setAnchorView(SkyShader shader) {
        shader.set("u_SkyView", anchor.view());
        shader.set("u_SkyProjection", anchor.projection());
        shader.set("iResolution", width, height);
    }

    private void drawCached(Matrix4f projection, boolean useDepth) {
        setDepth(useDepth);
        cachedShader.bind();
        setView(cachedShader, projection);
        cachedShader.set("u_CacheViewProjection", previousViewProjection);
        cachedShader.set("u_Cache", 0);
        cachedShader.set("u_StarPixelAngle", 2.0 / (Math.abs(projection.m11()) * (height - 2 * SkyViewAnchor.GUARD_PIXELS)));
        SkyGL.bindTexture(cache.texture(), 0);
        bindLayers(cachedShader, scene[writeIndex ^ 1], 1);
        cube.draw();
    }

    private void bindLayers(SkyShader shader, SkyFramebuffer disk, int firstSlot) {
        shader.set("u_Disk", firstSlot);
        shader.set("u_RayMap", firstSlot + 1);
        shader.set("u_LensCube", firstSlot + 2);
        shader.set("u_StarCube", firstSlot + 3);
        shader.set("u_StarFieldHeight", SkyDirectionalCache.STAR_FIELD_HEIGHT);
        SkyGL.bindTexture(disk.texture(), firstSlot);
        SkyGL.bindTexture(disk.auxiliary(), firstSlot + 1);
        directionalCache.bindLens(firstSlot + 2);
        directionalCache.bindStars(firstSlot + 3);
    }

    private void drawPass(SkyShader shader, SkyFramebuffer input, SkyFramebuffer output) {
        output.bind(width, height);
        shader.bind();
        shader.set("iChannel0", 0);
        shader.set("iResolution", width, height);
        SkyGL.bindTexture(input.texture(), 0);
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    private static void setDepth(boolean enabled) {
        if (enabled) {
            SkyGL.enableDepth();
            SkyGL.depthFunc(GL_LEQUAL);
        } else {
            SkyGL.disableDepth();
        }
    }

    private void resize(int newWidth, int newHeight) {
        if (width == newWidth && height == newHeight) return;
        releaseTargets();
        int maxSize = glGetInteger(GL_MAX_TEXTURE_SIZE);
        if (newWidth > maxSize || newHeight > maxSize) {
            throw new IllegalStateException("Sky dimensions exceed GPU texture limit: " + newWidth + "x" + newHeight);
        }
        for (int i = 0; i < scene.length; i++) {
            scene[i] = new SkyFramebuffer(newWidth, newHeight);
            scene[i].addAuxiliary(newWidth, newHeight);
            bloom[i] = new SkyFramebuffer(newWidth, newHeight);
        }
        samples = new SkyFramebuffer((newWidth + SkyTraceBudget.MIN_STRIDE - 1) / SkyTraceBudget.MIN_STRIDE,
            (newHeight + SkyTraceBudget.MIN_STRIDE - 1) / SkyTraceBudget.MIN_STRIDE);
        samples.addAuxiliary((newWidth + SkyTraceBudget.MIN_STRIDE - 1) / SkyTraceBudget.MIN_STRIDE,
            (newHeight + SkyTraceBudget.MIN_STRIDE - 1) / SkyTraceBudget.MIN_STRIDE);
        cache = new SkyFramebuffer(newWidth, newHeight);
        combined = new SkyFramebuffer(newWidth, newHeight);
        bloomHorizontal = new SkyFramebuffer((newWidth + 1) / 2 + 8, newHeight, GL_RGBA32F);
        width = newWidth;
        height = newHeight;
    }

    private void releaseTargets() {
        for (int i = 0; i < scene.length; i++) {
            if (scene[i] != null) scene[i].close();
            if (bloom[i] != null) bloom[i].close();
            scene[i] = null;
            bloom[i] = null;
        }
        if (samples != null) samples.close();
        if (cache != null) cache.close();
        if (combined != null) combined.close();
        if (bloomHorizontal != null) bloomHorizontal.close();
        samples = cache = combined = null;
        bloomHorizontal = null;
        width = height = writeIndex = 0;
        resetHistory();
    }

    private void onFailure(long now, RuntimeException exception) {
        failures++;
        retryAfterNanos = now + RETRY_DELAY_NANOS;
        releaseResources();
        Booger.LOGGER.error("BlackHole2 sky rendering failed (attempt {}/{}); using the existing sky fallback.", failures, MAX_ATTEMPTS, exception);
    }

    private void releaseResources() {
        releaseTargets();
        if (cube != null) cube.close();
        if (traceShader != null) traceShader.close();
        if (reconstructionShader != null) reconstructionShader.close();
        if (bloomShader != null) bloomShader.close();
        if (bloomHorizontalShader != null) bloomHorizontalShader.close();
        if (blurShader != null) blurShader.close();
        if (compositeShader != null) compositeShader.close();
        if (cachedShader != null) cachedShader.close();
        if (layerShader != null) layerShader.close();
        if (directionalCache != null) directionalCache.close();
        if (timer != null) timer.close();
        timer = null;
        cube = null;
        traceShader = reconstructionShader = bloomShader = blurShader = compositeShader = cachedShader = null;
        bloomHorizontalShader = null;
        layerShader = null;
        directionalCache = null;
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        releaseResources();
        clock.reset();
        failures = 0;
        retryAfterNanos = 0;
    }
}
