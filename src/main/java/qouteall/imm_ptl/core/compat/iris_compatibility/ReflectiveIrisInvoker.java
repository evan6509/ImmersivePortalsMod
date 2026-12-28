package qouteall.imm_ptl.core.compat.iris_compatibility;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

/** Iris's current pipeline API, available in both the default and optional builds. */
public class ReflectiveIrisInvoker extends IrisInterface.Invoker {
    private final Method currentPack;
    private final Method packName;
    private final Method pipelineManager;
    private final Method currentDimension;
    private final Method preparePipeline;
    private final Method destroyPipeline;
    private final Field levelPipeline;
    private final Field managerPipeline;
    private final Field lastDimension;
    private final Field shadowActive;
    private final Field pipelineFactory;
    private final Method closePipeline;
    private final Method pipelineGeneration;
    private final Map<LevelRenderer, Object> viewPipelines = new IdentityHashMap<>();
    private int viewPipelineGeneration = -1;

    public ReflectiveIrisInvoker() throws ReflectiveOperationException {
        Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
        Class<?> manager = Class.forName("net.irisshaders.iris.pipeline.PipelineManager");
        currentPack = iris.getMethod("getCurrentPack");
        packName = iris.getMethod("getCurrentPackName");
        pipelineManager = iris.getMethod("getPipelineManager");
        currentDimension = iris.getMethod("getCurrentDimension");
        preparePipeline = manager.getMethod("preparePipeline", currentDimension.getReturnType());
        destroyPipeline = manager.getMethod("destroyPipeline");
        levelPipeline = LevelRenderer.class.getDeclaredField("pipeline");
        managerPipeline = manager.getDeclaredField("pipeline");
        lastDimension = iris.getField("lastDimension");
        shadowActive = Class.forName("net.irisshaders.iris.shadows.ShadowRenderer").getField("ACTIVE");
        pipelineFactory = manager.getDeclaredField("pipelineFactory");
        pipelineFactory.setAccessible(true);
        closePipeline = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline").getMethod("destroy");
        pipelineGeneration = manager.getMethod("getVersionCounterForSodiumShaderReload");
        levelPipeline.setAccessible(true);
        managerPipeline.setAccessible(true);
    }

    @Override
    public boolean isIrisPresent() { return true; }

    @Override
    public boolean isShaders() { return ((Optional<?>) invoke(currentPack, null)).isPresent(); }

    @Override
    public boolean isRenderingShadowMap() { return Boolean.TRUE.equals(read(shadowActive, null)); }

    @Override
    public Object getPipeline(LevelRenderer renderer) { return read(levelPipeline, renderer); }

    @Override
    public void setPipeline(LevelRenderer renderer, Object pipeline) { write(levelPipeline, renderer, pipeline); }

    @Override
    public Object beginView(ClientLevel world, LevelRenderer renderer) {
        Object manager = invoke(pipelineManager, null);
        ViewContext saved = new ViewContext(renderer, read(levelPipeline, renderer), manager,
            read(managerPipeline, manager), read(lastDimension, null));
        try {
            // Core installs world/camera/target owners before entering this scope.
            Object dimension = invoke(currentDimension, null);
            Object pipeline;
            if (isShaders()) {
                int generation = (Integer) invoke(pipelineGeneration, manager);
                if (generation != viewPipelineGeneration) {
                    closeViewPipelines();
                    viewPipelineGeneration = generation;
                }
                pipeline = viewPipelines.computeIfAbsent(renderer, ignored -> createViewPipeline(manager, dimension));
                write(managerPipeline, manager, pipeline);
                write(lastDimension, null, dimension);
            }
            else {
                pipeline = invoke(preparePipeline, manager, dimension);
            }
            write(levelPipeline, renderer, pipeline);
            return saved;
        }
        catch (RuntimeException | Error failure) {
            endView(saved);
            throw failure;
        }
    }

    @Override
    public void endView(Object context) {
        if (context instanceof ViewContext saved) {
            write(levelPipeline, saved.renderer(), saved.levelPipeline());
            write(managerPipeline, saved.manager(), saved.managerPipeline());
            write(lastDimension, null, saved.lastDimension());
        }
    }

    @SuppressWarnings("unchecked")
    private Object createViewPipeline(Object manager, Object dimension) {
        return ((Function<Object, Object>) read(pipelineFactory, manager)).apply(dimension);
    }

    @Override
    public void closeView(LevelRenderer renderer) {
        Object pipeline = viewPipelines.remove(renderer);
        if (pipeline != null) invoke(closePipeline, pipeline);
    }

    @Override
    public void reloadPipelines() {
        closeViewPipelines();
        invoke(destroyPipeline, invoke(pipelineManager, null));
        viewPipelineGeneration = -1;
    }

    private void closeViewPipelines() {
        for (Object pipeline : viewPipelines.values()) invoke(closePipeline, pipeline);
        viewPipelines.clear();
    }

    @Override
    public String getShaderpackName() { return (String) invoke(packName, null); }

    private record ViewContext(LevelRenderer renderer, Object levelPipeline, Object manager,
                               Object managerPipeline, Object lastDimension) {}

    private static Object read(Field field, Object receiver) {
        try { return field.get(receiver); }
        catch (IllegalAccessException e) { throw new IllegalStateException("Cannot read Iris context", e); }
    }

    private static void write(Field field, Object receiver, Object value) {
        try { field.set(receiver, value); }
        catch (IllegalAccessException e) { throw new IllegalStateException("Cannot restore Iris context", e); }
    }

    private static Object invoke(Method method, Object receiver, Object... arguments) {
        try { return method.invoke(receiver, arguments); }
        catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException exception) throw exception;
            if (e.getCause() instanceof Error error) throw error;
            throw new IllegalStateException("Iris callback failed", e.getCause());
        }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("Iris callback failed", e); }
    }
}
