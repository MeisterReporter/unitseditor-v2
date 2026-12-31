package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToIntFunction;

/**
 * Where the renderer takes shaders and textures from, and the threads that load them.
 * <p>
 * The application sets the provider of the open project once. Without one, the loose files of the folder a model was
 * loaded with are used.
 */
public final class RenderResources {

    private static final AtomicInteger THREADS = new AtomicInteger();
    private static final ExecutorService LOADER = Executors.newFixedThreadPool(3, task -> {
        Thread thread = new Thread(task, "Render resources " + THREADS.incrementAndGet());
        thread.setDaemon(true);
        return thread;
    });

    private static volatile ResourceProvider provider;
    private static volatile ToIntFunction<String> tierOf = path -> 0;
    private static volatile ResourceProvider directory;
    private static volatile File directoryFile;

    private RenderResources() {
    }

    /**
     * Sets where resources come from, {@code null} for the folder of the model.
     */
    public static void setProvider(ResourceProvider newProvider) {
        setProvider(newProvider, null);
    }

    /**
     * Sets where resources come from.
     *
     * @param tierOfPath rank of the data (EaW, FoC, mod: higher wins) the provider finds a path in, or {@code null}. It
     *                   decides whether the {@code .fx} of a mod beats the {@code .fxo} of the game. Without it the
     *                   {@code .fxo} always wins.
     */
    public static void setProvider(ResourceProvider newProvider, ToIntFunction<String> tierOfPath) {
        provider = newProvider;
        tierOf = tierOfPath == null ? path -> 0 : tierOfPath;
        invalidate();
    }

    /**
     * Returns the provider in use, never {@code null}.
     */
    public static ResourceProvider getProvider() {
        ResourceProvider current = provider;
        if (current == null) {
            current = directory;
        }
        return current != null ? current : new DirectoryResourceProvider();
    }

    static ToIntFunction<String> getTiers() {
        return provider == null ? path -> 0 : tierOf;
    }

    /**
     * Sets the {@code Data} folder that is used while no provider is set.
     */
    static void useDirectory(File dataDirectory) {
        if (dataDirectory != null && !dataDirectory.equals(directoryFile)) {
            directoryFile = dataDirectory;
            directory = new DirectoryResourceProvider(dataDirectory);
            if (provider == null) {
                invalidate();
            }
        }
    }

    /**
     * Forgets loaded shaders and textures, for example after files changed. Models that are already loaded keep theirs.
     */
    public static void invalidate() {
        EffectLibrary.clear();
        TextureLoader.clear();
    }

    /** The daemon threads that read and translate resources. */
    static ExecutorService getLoader() {
        return LOADER;
    }
}
