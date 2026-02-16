package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import org.rawedit.logging.Logger;

import java.util.HashMap;

public class MaterialInfo {

    public enum MaterialType {
        SOLID_COLOR, DIFFUSE_NORMAL, DIFFUSE_ONLY, TRANSPARENT, ADDITIVE, ERROR
    }

    public static String[] ShaderList = {"alDefault.fx", "BatchMeshAlpha.fx", "BatchMeshGloss.fx", "Grass.fx",
            "MeshAdditive.fx", "MeshAlpha.fx", "MeshAlphaScroll.fx", "MeshBumpColorize.fx", "MeshBumpColorizeVertex.fx",
            "MeshBumpColorizeDetail.fx", "MeshBumpLight.fx", "MeshCollision.fx", "MeshGloss.fx", "MeshGlossColorize.fx",
            "MeshShadowVolume.fx", "MeshShield.fx", "Nebula.fx", "Planet.fx", "RSkinAdditive.fx", "RSkinAlpha.fx",
            "RSkinBumpColorize.fx", "RSkinGloss.fx", "RSkinGlossColorize.fx", "RSkinShadowVolume.fx", "Skydome.fx",
            "TerrainMeshBump.fx", "TerrainMeshGloss.fx", "Tree.fx", "LightProxy.fx"};

    private static final Logger log = Logger.getClientInstance();

    private String shaderName = "alDefault.fx";

    public HashMap<String, Object> materialProperties = new HashMap<>();

    public String getShaderName() {
        return shaderName;
    }

    public void setShaderName(String shaderName) {
        for (String shader : ShaderList) {
            if (shader.toLowerCase().equals(shaderName.toLowerCase())) {
                this.shaderName = shaderName;

                return;
            }
        }

        this.shaderName = "alDefault.fx";
    }

    public MaterialType getMaterialType() {
        if (shaderName.equalsIgnoreCase("MeshBumpColorize.fx")
                || shaderName.equalsIgnoreCase("MeshBumpColorizeVertex.fx")
                || shaderName.equalsIgnoreCase("MeshBumpColorizeDetail.fx")
                || shaderName.equalsIgnoreCase("Planet.fx")) {
            return MaterialType.DIFFUSE_NORMAL;
        } else if (shaderName.equalsIgnoreCase("BatchMeshGloss.fx") || shaderName.equalsIgnoreCase("MeshGloss.fx")
                || shaderName.equalsIgnoreCase("MeshGlossColorize.fx")) {
            return MaterialType.DIFFUSE_ONLY;
        } else if (shaderName.equalsIgnoreCase("MeshAlpha.fx") || shaderName.equalsIgnoreCase("RSkinAlpha.fx")) {
            return MaterialType.TRANSPARENT;
        } else if (shaderName.equalsIgnoreCase("MeshAdditive.fx") || shaderName.equalsIgnoreCase("RSkinAdditive.fx")) {
            return MaterialType.ADDITIVE;
        } else if (shaderName.equalsIgnoreCase("alDefault.fx")) {
            return MaterialType.ERROR;
        } else {
            return MaterialType.SOLID_COLOR;
        }
    }

    private String propertiesToString() {
        StringBuilder result = new StringBuilder("{");

        for (Object key : materialProperties.keySet().toArray()) {
            Object property = materialProperties.get(key);
            if (property instanceof String || property instanceof Float || property instanceof Integer) {
                result.append(key).append("=").append(property).append(", ");
            } else {
                try {
                    StringBuilder array = new StringBuilder("[");
                    for (float f : (float[]) property) {
                        array.append(String.valueOf(f)).append(", ");
                    }
                    array = new StringBuilder(array.substring(0, array.length() - 2) + "]");
                    result.append(String.valueOf(key)).append("=").append(array).append(", ");
                } catch (Exception e) {
                    log.error(e);
                    result.append(String.valueOf(key)).append("=").append("ErrorType").append(", ");
                }
            }
        }

        if (result.length() > 1) {
            result = new StringBuilder(result.substring(0, result.length() - 2) + "}");
        } else {
            result.append("}");
        }
        return result.toString();
    }

    @Override
    public String toString() {
        return "Shader Name = " + shaderName + ", Material Properties = " + propertiesToString();
    }
}
