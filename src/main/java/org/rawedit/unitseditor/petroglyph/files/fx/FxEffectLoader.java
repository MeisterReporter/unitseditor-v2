package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;

/**
 * Finds the file of an effect the way the engine does and reads it.
 * <p>
 * Materials name {@code MeshGloss.fx}, engine effects live in subfolders ({@code Engine/PrimAlpha}). The name without
 * its extension is looked up below {@code Data/Art/Shaders}. The data with the highest rank that has a {@code .fxo} or
 * {@code .fx} file wins; if it has both, the compiled {@code .fxo} does. A file that cannot be used gives way to the
 * other one.
 */
public final class FxEffectLoader {

    public static final String SHADER_FOLDER = "data/art/shaders/";

    /**
     * An effect and the file it was read from.
     */
    public record Loaded(FxEffect effect, String path) {
    }

    private FxEffectLoader() {
    }

    /**
     * Returns the name of an effect relative to the shader folder, in lower case and without extension.
     */
    public static String stemOf(String name) {
        String stem = name.replace('\\', '/').toLowerCase(Locale.ROOT).trim();
        if (stem.startsWith(SHADER_FOLDER)) {
            stem = stem.substring(SHADER_FOLDER.length());
        }
        int dot = stem.lastIndexOf('.');
        return dot > stem.lastIndexOf('/') ? stem.substring(0, dot) : stem;
    }

    /**
     * Returns the files that may supply an effect, the one the engine would use first.
     *
     * @param tierOf rank of the data a path is found in
     */
    public static List<String> findFiles(ResourceProvider provider, ToIntFunction<String> tierOf, String name) {
        String compiled = SHADER_FOLDER + stemOf(name) + ".fxo";
        String source = SHADER_FOLDER + stemOf(name) + ".fx";
        List<String> files = new ArrayList<>();
        if (provider.exists(compiled)) {
            files.add(compiled);
        }
        if (provider.exists(source)) {
            boolean first = !files.isEmpty() && tierOf.applyAsInt(source) > tierOf.applyAsInt(compiled);
            files.add(first ? 0 : files.size(), source);
        }
        return files;
    }

    /**
     * Reads an effect.
     *
     * @throws FxException if there is no usable file; the message says what is wrong with each
     */
    public static Loaded load(ResourceProvider provider, ToIntFunction<String> tierOf, String name)
            throws FxException {
        StringBuilder failures = new StringBuilder();
        for (String path : findFiles(provider, tierOf, name)) {
            try {
                byte[] bytes = provider.read(path);
                if (bytes == null) {
                    throw new FxException("the file cannot be read");
                }
                FxEffect effect = path.endsWith(".fxo") ? FxEffect.parse(bytes, path)
                        : FxCompiler.compile(provider, path, bytes);
                return new Loaded(effect, path);
            } catch (FxException | RuntimeException e) {
                failures.append("\n  ").append(path).append(": ").append(e.getMessage());
            }
        }
        throw new FxException(failures.isEmpty() ? "effect '%s' not found (neither .fxo nor .fx)"
                .formatted(stemOf(name)) : "effect '%s' cannot be used:%s".formatted(stemOf(name), failures));
    }
}
