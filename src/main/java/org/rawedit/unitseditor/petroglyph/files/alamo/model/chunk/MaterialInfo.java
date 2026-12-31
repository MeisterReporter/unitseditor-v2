package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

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

    private String shaderName = "alDefault.fx";

    /**
     * Values by name, as the renderer binds them. Change them through {@link #setParameterValue}, so that they stay the
     * same as the {@link #getParameters() parameters}.
     */
    public final HashMap<String, Object> materialProperties = new LinkedHashMap<>();

    private final List<MaterialParameter> parameters = new ArrayList<>();
    private AlamoChunk chunk;

    /**
     * The name of the effect file exactly as the file says, also if there is no shader for it.
     */
    public String getShaderName() {
        return shaderName;
    }

    public void setShaderName(String shaderName) {
        this.shaderName = shaderName;
    }

    /**
     * The chunk the material was read from, or null.
     */
    public AlamoChunk getChunk() {
        return chunk;
    }

    public void setChunk(AlamoChunk chunk) {
        this.chunk = chunk;
    }

    /**
     * All parameters in file order. The list cannot be modified.
     */
    public List<MaterialParameter> getParameters() {
        return Collections.unmodifiableList(parameters);
    }

    /**
     * Finds a parameter by name, ignoring the case.
     *
     * @return the parameter or null
     */
    public MaterialParameter getParameter(String name) {
        for (MaterialParameter parameter : parameters) {
            if (parameter.getName().equalsIgnoreCase(name)) return parameter;
        }
        return null;
    }

    public void addParameter(MaterialParameter parameter) {
        addParameter(parameters.size(), parameter);
    }

    public void addParameter(int index, MaterialParameter parameter) {
        parameters.add(index, parameter);
        materialProperties.put(parameter.getName(), parameter.getValue());
    }

    public void removeParameter(MaterialParameter parameter) {
        parameters.remove(parameter);
        materialProperties.remove(parameter.getName());
    }

    public void setParameterValue(MaterialParameter parameter, Object value) {
        parameter.setValue(value);
        materialProperties.put(parameter.getName(), value);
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

    @Override
    public String toString() {
        return "Shader Name = " + shaderName + ", Material Properties = " + parameters;
    }
}
