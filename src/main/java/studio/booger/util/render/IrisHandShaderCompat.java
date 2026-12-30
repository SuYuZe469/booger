package studio.booger.util.render;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

public final class IrisHandShaderCompat {
    private static final Scope NOOP = () -> {};
    private static Access access;

    private IrisHandShaderCompat() {}

    public static boolean isShaderPackActive() throws ReflectiveOperationException {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return false;
        if (access == null) access = new Access();
        return (boolean) access.isPackInUse.invoke(null);
    }

    public static boolean isShadowPass() throws ReflectiveOperationException {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return false;
        if (access == null) access = new Access();
        return (boolean) access.isShadowPass.invoke(null);
    }

    public static Scope pauseShaderOverrides() throws ReflectiveOperationException {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return NOOP;
        if (access == null) access = new Access();
        Object manager = access.getManager.invoke(null);
        Object pipeline = ((Optional<?>) access.getPipeline.invoke(manager)).orElse(null);
        if (!access.pipelineClass.isInstance(pipeline)) return NOOP;
        boolean previous = access.mainBound.getBoolean(pipeline);
        access.setMainBound.invoke(pipeline, false);
        return () -> access.setMainBound.invoke(pipeline, previous);
    }

    public static boolean bindWorldTarget() throws ReflectiveOperationException {
        if (!isShaderPackActive() || isShadowPass()) return false;
        Object manager = access.getManager.invoke(null);
        Object pipeline = ((Optional<?>) access.getPipeline.invoke(manager)).orElse(null);
        if (!access.pipelineClass.isInstance(pipeline)) return false;
        access.bindDefault.invoke(pipeline);
        return true;
    }

    public interface Scope extends AutoCloseable {
        @Override
        void close() throws ReflectiveOperationException;
    }

    private static final class Access {
        private final Method isPackInUse = Class.forName("net.irisshaders.iris.Iris").getMethod("isPackInUseQuick");
        private final Method isShadowPass = Class.forName("net.irisshaders.iris.shadows.ShadowRenderingState")
                .getMethod("areShadowsCurrentlyBeingRendered");
        private final Class<?> pipelineClass = Class.forName("net.irisshaders.iris.pipeline.IrisRenderingPipeline");
        private final Method getManager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager");
        private final Method getPipeline = Class.forName("net.irisshaders.iris.pipeline.PipelineManager").getMethod("getPipeline");
        private final Method setMainBound = pipelineClass.getMethod("setIsMainBound", boolean.class);
        private final Method bindDefault = pipelineClass.getMethod("bindDefault");
        private final Field mainBound = pipelineClass.getDeclaredField("isMainBound");

        private Access() throws ReflectiveOperationException {
            mainBound.setAccessible(true);
        }
    }
}
