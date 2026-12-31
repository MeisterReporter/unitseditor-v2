package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffectLoader;
import org.rawedit.unitseditor.petroglyph.files.fx.FxException;
import org.rawedit.unitseditor.petroglyph.files.fx.FxProgram;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToIntFunction;

/**
 * The effects of the game and the mod. Each is read and translated once, in the background, and its OpenGL programs
 * are shared by all viewers.
 */
public final class EffectLibrary {

    private static final Logger log = Logger.getClientInstance();

    private static final Map<String, CompletableFuture<FxProgram>> programs = new ConcurrentHashMap<>();
    /** Linked effects and their users; only used on the thread of the context. */
    private static final Map<FxProgram, EffectRenderer> renderers = new IdentityHashMap<>();
    private static final Map<EffectRenderer, Integer> users = new HashMap<>();

    private EffectLibrary() {
    }

    /**
     * Starts to load an effect, or returns it if that has happened before. May be called from any thread.
     *
     * @param shaderName  name as in a material, e.g. {@code MeshAlpha.fx} or {@code Engine/PrimAlpha}
     * @param vertexColor whether the vertices have a colour
     *
     * @return completes with {@code null} if the effect does not exist or cannot be used
     */
    public static CompletableFuture<FxProgram> load(String shaderName, boolean vertexColor) {
        ResourceProvider provider = RenderResources.getProvider();
        ToIntFunction<String> tiers = RenderResources.getTiers();
        return programs.computeIfAbsent(FxEffectLoader.stemOf(shaderName) + '|' + vertexColor,
                key -> CompletableFuture.supplyAsync(() -> build(provider, tiers, shaderName, vertexColor),
                        RenderResources.getLoader()));
    }

    /**
     * Loads effects ahead of their first use.
     */
    public static void preload(Collection<String> shaderNames) {
        shaderNames.forEach(name -> load(name, false));
    }

    private static FxProgram build(ResourceProvider provider, ToIntFunction<String> tiers, String shaderName,
                                   boolean vertexColor) {
        try {
            FxEffectLoader.Loaded loaded = FxEffectLoader.load(provider, tiers, shaderName);
            return FxProgram.build(loaded.effect(), loaded.path(), FxProgram.LOD_DX9, vertexColor);
        } catch (FxException e) {
            log.warning(e.getMessage() + ", using a built-in shader");
        } catch (RuntimeException | StackOverflowError e) {
            log.warning("Effect %s: %s, using a built-in shader".formatted(shaderName, e));
        }
        return null;
    }

    /**
     * Forgets the effects, so that the next user reads the file again. Current users keep theirs.
     */
    static void clear() {
        programs.clear();
    }

    /**
     * Returns the OpenGL side of an effect. Every call needs a {@link #release}.
     *
     * @throws FxException if the driver refuses a shader
     */
    static EffectRenderer acquire(FxProgram program) throws FxException {
        EffectRenderer renderer = renderers.get(program);
        if (renderer == null) {
            renderer = new EffectRenderer(program);
            renderers.put(program, renderer);
        }
        users.merge(renderer, 1, Integer::sum);
        return renderer;
    }

    static void release(EffectRenderer renderer) {
        if (users.merge(renderer, -1, Integer::sum) <= 0) {
            users.remove(renderer);
            renderers.remove(renderer.getProgram());
            renderer.delete();
        }
    }
}
