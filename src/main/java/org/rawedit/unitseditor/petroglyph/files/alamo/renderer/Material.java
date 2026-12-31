package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Parameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEngineParameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxException;
import org.rawedit.unitseditor.petroglyph.files.fx.FxParameterValues;
import org.rawedit.unitseditor.petroglyph.files.fx.FxProgram;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Dimension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.opengl.GL33.*;

/**
 * Draws with the shader, the values and the textures of an ALO material.
 * <p>
 * The shader is the effect of the game or the mod. If that does not exist or cannot be used, one of the built-in GLSL
 * shaders takes its place. Everything is loaded in the background; a material is not drawn before it is complete. The
 * {@link MaterialInfo} is read again for every picture, so changes to it show up at once.
 */
public class Material {

    /**
     * When the engine draws something.
     */
    public enum Phase {
        OPAQUE, TRANSPARENT, SHADOW,
        /** Heat distortion and occluded units need the finished picture and are not drawn. */
        SKIPPED
    }

    private static final Logger log = Logger.getClientInstance();

    /** Prefix of a texture that is chosen by its sampler register, for effects that name no texture. */
    public static final String REGISTER_PREFIX = "#";

    private static final Set<String> TRANSPARENT_SHADERS = Set.of("meshadditive", "meshshield", "meshalpha",
            "rskinadditive", "rskinalpha", "batchmeshalpha", "meshalphascroll", "nebula");
    private static final Set<String> ALPHA_SHADERS = Set.of("meshalpha", "rskinalpha", "batchmeshalpha",
            "meshalphascroll");

    private final MaterialInfo materialInfo;
    private final boolean vertexColor;

    private String shaderName;
    private CompletableFuture<FxProgram> program;
    private EffectRenderer effect;
    private FxParameterValues values;
    private Phase phase = Phase.OPAQUE;
    /** Names of texture parameters whose missing texture is white instead of black. */
    private final Set<String> whiteTextures = new HashSet<>();
    private ShaderProgram builtIn;

    private final Map<String, Texture> textures = new HashMap<>();
    private final Map<String, String> textureNames = new HashMap<>();
    private boolean complete;

    /**
     * @param materialInfo the material of the file, or {@code null}
     * @param vertexColor  whether the vertices have a colour
     */
    public Material(MaterialInfo materialInfo, boolean vertexColor) {
        this.materialInfo = materialInfo != null ? materialInfo : new MaterialInfo();
        this.vertexColor = vertexColor;
        startLoading();
    }

    private void startLoading() {
        releaseEffect();
        shaderName = materialInfo.getShaderName();
        program = EffectLibrary.load(shaderName, vertexColor);
        updateTextures();
    }

    /**
     * Continues loading and takes over changes of the material.
     *
     * @return whether it can be drawn
     */
    public boolean prepare() {
        if (!materialInfo.getShaderName().equals(shaderName)) {
            startLoading();
        }
        if (effect == null && builtIn == null) {
            if (!program.isDone()) {
                return false;
            }
            link(program.getNow(null));
        }
        updateTextures();
        if (!complete) {
            complete = textures.values().stream().allMatch(texture -> texture == null || texture.isLoaded());
        }
        return complete;
    }

    /**
     * Waits until loading in the background is over.
     */
    void waitUntilLoaded() {
        program.join();
        textures.values().stream().filter(java.util.Objects::nonNull).forEach(Texture::waitUntilLoaded);
    }

    private void link(FxProgram loaded) {
        if (loaded != null) {
            try {
                effect = EffectLibrary.acquire(loaded);
            } catch (FxException e) {
                log.warning("Effect %s: %s, using a built-in shader".formatted(shaderName, e.getMessage()));
            }
        }
        if (effect == null) {
            builtIn = ShaderLibrary.getShader(shaderName);
            phase = stemOf(shaderName).endsWith("shadowvolume") ? Phase.SHADOW
                    : requiresTransparency() ? Phase.TRANSPARENT : Phase.OPAQUE;
            return;
        }
        FxEffect source = loaded.getEffect();
        values = new FxParameterValues(source);
        phase = phaseOf(source);
        for (Parameter parameter : source.getParameters()) {
            String semantic = parameter.semantic.toUpperCase(Locale.ROOT);
            if (semantic.equals("FOW_TEXTURE") || semantic.equals("CLOUD_TEXTURE")) {
                whiteTextures.add(parameter.name);
            }
        }
    }

    private static Phase phaseOf(FxEffect effect) {
        Parameter parameter = effect.findParameter("_ALAMO_RENDER_PHASE");
        String name = parameter == null || parameter.value == null || parameter.value.length == 0 ? ""
                : effect.getString(parameter.value[0]);
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "transparent", "terrainwater" -> Phase.TRANSPARENT;
            case "shadow" -> Phase.SHADOW;
            case "heat", "occluded" -> Phase.SKIPPED;
            default -> Phase.OPAQUE;
        };
    }

    private void updateTextures() {
        for (Map.Entry<String, Object> property : materialInfo.materialProperties.entrySet()) {
            if (property.getValue() instanceof String file && !file.equals(textureNames.get(property.getKey()))) {
                Texture previous = textures.put(property.getKey(), TextureLoader.acquire(file));
                textureNames.put(property.getKey(), file);
                if (previous != null) {
                    previous.release();
                }
            }
        }
        Iterator<Map.Entry<String, Texture>> iterator = textures.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Texture> entry = iterator.next();
            if (!(materialInfo.materialProperties.get(entry.getKey()) instanceof String)) {
                if (entry.getValue() != null) {
                    entry.getValue().release();
                }
                textureNames.remove(entry.getKey());
                iterator.remove();
            }
        }
    }

    /**
     * Draws something with this material. {@link #prepare()} has to have returned {@code true}.
     *
     * @param world    from the object's to the game's space
     * @param particle whether blended passes leave the depth buffer alone unless the effect says otherwise
     * @param draw     issues the draw call; the vertex array is bound already
     */
    public void draw(SceneFrame frame, Matrix4f world, boolean particle, Runnable draw) {
        if (effect != null) {
            for (Map.Entry<String, Object> property : materialInfo.materialProperties.entrySet()) {
                float[] numbers = numbersOf(property.getValue());
                if (numbers != null) {
                    values.set(property.getKey(), numbers);
                }
            }
            try {
                effect.draw(values, frame.getEngine(), this::textureOf, frame.getWidth(), frame.getHeight(), particle,
                        draw);
                return;
            } catch (FxException e) {
                log.warning("Effect %s: %s, using a built-in shader".formatted(shaderName, e.getMessage()));
                releaseEffect();
                link(null);
                RenderStates.reset();
            }
        }
        drawBuiltIn(frame, world, draw);
    }

    private static float[] numbersOf(Object value) {
        return value instanceof Number number ? new float[]{number.floatValue()}
                : value instanceof float[] vector ? vector : null;
    }

    private int textureOf(int register, String parameter, Dimension dimension) {
        Texture texture = textures.get(parameter != null ? parameter : REGISTER_PREFIX + register);
        int id = texture == null ? 0 : texture.getId(dimension);
        return id != 0 ? id : TextureLoader.getPlainTexture(dimension, whiteTextures.contains(parameter));
    }

    // -------------------
    // Built-in shaders --
    // -------------------

    private void drawBuiltIn(SceneFrame frame, Matrix4f world, Runnable draw) {
        RenderStates.reset();
        if (requiresTransparency()) {
            glEnable(GL_BLEND);
            glDepthMask(false);
            if (ALPHA_SHADERS.contains(stemOf(shaderName))) {
                glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            } else {
                glBlendFunc(GL_ONE, GL_ONE);
            }
        }

        builtIn.bind();
        builtIn.setUniform("Colorization", new Vector4f(1f, 1f, 1f, 1f));
        int unit = 0;
        for (Map.Entry<String, Object> property : materialInfo.materialProperties.entrySet()) {
            String name = property.getKey();
            if (property.getValue() instanceof String) {
                glActiveTexture(GL_TEXTURE0 + unit);
                glBindTexture(GL_TEXTURE_2D, textureOf(0, name, Dimension.TEXTURE_2D));
                builtIn.setUniform(name, unit++);
                continue;
            }
            float[] numbers = numbersOf(property.getValue());
            if (numbers == null) {
                continue;
            }
            switch (numbers.length) {
                // The built-in shaders have no integer parameters
                case 1 -> builtIn.setUniform(name, numbers[0]);
                case 3 -> builtIn.setUniform(name, new Vector3f(numbers));
                case 4 -> builtIn.setUniform(name, new Vector4f(numbers));
                default -> {
                    // Unknown to the built-in shaders
                }
            }
        }
        frame.applyTo(builtIn, world);
        draw.run();
        builtIn.unbind();
    }

    private static String stemOf(String shaderName) {
        String name = shaderName.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }

    private void releaseEffect() {
        if (effect != null) {
            EffectLibrary.release(effect);
        }
        effect = null;
        values = null;
        builtIn = null;
        complete = false;
        whiteTextures.clear();
    }

    /**
     * Gives textures and shaders back. The material cannot be used afterwards.
     */
    public void release() {
        releaseEffect();
        textures.values().forEach(texture -> {
            if (texture != null) {
                texture.release();
            }
        });
        textures.clear();
        textureNames.clear();
    }

    // Getters & Setters
    public String getShaderName() {
        return shaderName;
    }

    /**
     * Whether the effect of the game or the mod is used, not a built-in shader.
     */
    public boolean usesEffect() {
        return effect != null;
    }

    public Phase getPhase() {
        return phase;
    }

    public MaterialInfo getMaterialInfo() {
        return materialInfo;
    }

    /**
     * Whether the effect depends on the time, so that a still picture is not enough.
     */
    public boolean isAnimated() {
        return effect != null && effect.getProgram().getEffect().getParameters().stream()
                .anyMatch(parameter -> FxEngineParameter.of(parameter) == FxEngineParameter.TIME);
    }

    /** The OpenGL textures of the material that are loaded. */
    public List<Integer> getTextureIDs() {
        List<Integer> ids = new ArrayList<>();
        for (Texture texture : textures.values()) {
            int id = texture == null ? 0 : texture.getId(Dimension.TEXTURE_2D);
            if (id != 0) {
                ids.add(id);
            }
        }
        return ids;
    }

    /**
     * The OpenGL texture of one parameter, empty if there is none.
     */
    public List<Integer> getTextureIDs(String parameter) {
        Texture texture = textures.get(parameter);
        int id = texture == null ? 0 : texture.getId(Dimension.TEXTURE_2D);
        return id == 0 ? List.of() : List.of(id);
    }

    /**
     * Whether the built-in shader of this material blends.
     */
    public boolean requiresTransparency() {
        return TRANSPARENT_SHADERS.contains(stemOf(shaderName));
    }
}
