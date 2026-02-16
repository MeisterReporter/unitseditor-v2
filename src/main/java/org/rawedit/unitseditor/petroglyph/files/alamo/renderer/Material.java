package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glBindTexture;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;

/**
 * Material wrapper that binds shader programs, sets material uniforms and manages material textures.
 * <p>
 * Material properties are read from the ALO MaterialInfo structure and converted to shader uniforms. Texture names are
 * resolved and uploaded to OpenGL using the TextureLoader.
 */
public class Material {

    private static final Logger log = Logger.getClientInstance();

    private static final List<String> TRANSPARENT_SHADERS = List.of(
            "meshadditive.fx",
            "meshshield.fx",
            "meshalpha.fx"
    );

    private String shaderName;
    private ShaderProgram shader;

    private final List<Integer> textureIds;
    private final List<String> textureNames;
    private File dataDirectory;

    private MaterialInfo materialInfo;

    public Material(MaterialInfo materialInfo, ShaderProgram shader, File dataDirectory) {
        this.materialInfo = materialInfo;
        this.shaderName = materialInfo != null ? materialInfo.getShaderName() : "alDefault.fx";
        this.shader = shader;
        this.dataDirectory = dataDirectory;
        this.textureIds = new ArrayList<>();
        this.textureNames = new ArrayList<>();
        loadTextures();
        /*System.out.println("Material Properties for shader: " + shaderName);
        for (String key : materialInfo.materialProperties.keySet()) {
            Object obj = materialInfo.materialProperties.get(key);
            try {
                float[] vector = (float[]) obj;
                System.out.print(" - " + key + ": " + Arrays.toString(vector));
            } catch (Exception e) {
                System.out.println(" - " + key + ": " + obj.toString());
            }
        }*/
    }

    private void loadTextures() {
        for (String key : materialInfo.materialProperties.keySet()) {
            Object obj = materialInfo.materialProperties.get(key);
            if (String.class.isAssignableFrom(obj.getClass())) {
                // Is Texture Name
                String texName = (String) obj;
                File textureFile = TextureLoader.findTextureFile(texName, dataDirectory);
                int textureId = TextureLoader.loadTexture(textureFile);
                this.textureIds.add(textureId);
                this.textureNames.add(key);
            }
        }
    }

    /**
     * Binds the material (shader + textures + uniforms).
     */
    public void bind() {
        shader.bind();

        // Bind normal Uniforms
        for (String key : materialInfo.materialProperties.keySet()) {
            Object obj = materialInfo.materialProperties.get(key);
            if (Number.class.isAssignableFrom(obj.getClass())) {
                // Is Int or Float
                Number num = (Number) obj;
                // Check if int
                int i = num.intValue();
                float f = num.floatValue();
                if (((float) i) != f) {
                    shader.setUniform(key, i);
                } else {
                    shader.setUniform(key, f);
                }
            } else if (String.class.isAssignableFrom(obj.getClass())) {
                // Is Texture Name, handled later
                continue;
            } else {
                // Try to cast as float array
                try {
                    float[] vector = (float[]) obj;
                    if (vector.length == 3) {
                        shader.setUniform(key, new Vector3f(vector[0], vector[1], vector[2]));
                    } else if (vector.length == 4) {
                        shader.setUniform(key, new Vector4f(vector[0], vector[1], vector[2], vector[3]));
                    }
                } catch (Exception e) {
                    log.error("Material property %s is of unknown type %s".formatted(key,
                            obj.getClass().getSimpleName()));
                    log.error(e);
                }
            }
        }
        // Bind texture uniforms
        for (int i = 0; i < textureIds.size(); i++) {
            int id = textureIds.get(i);
            String name = textureNames.get(i);
            glActiveTexture(GL_TEXTURE0 + i);
            glBindTexture(GL_TEXTURE_2D, id);
            shader.setUniform(name, i);
        }
    }

    /**
     * Unbinds the material, disabling the shader and textures.
     */
    public void unbind() {
        shader.unbind();
    }

    // Getters & Setters
    public String getShaderName() {
        return shaderName;
    }

    public ShaderProgram getShader() {
        return shader;
    }

    public List<Integer> getTextureIDs() {
        return new ArrayList<>(textureIds);
    }

    public boolean requiresTransparency() {
        return TRANSPARENT_SHADERS.contains(shaderName.toLowerCase());
    }
}