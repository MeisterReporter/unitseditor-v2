package org.rawedit.unitseditor.petroglyph.files.fx;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The states of the Direct3D 9 effect framework. The identifiers are numbered from 0 without gaps, in the order of
 * {@link #NAMES}.
 */
public final class FxState {

    private static final String[] NAMES = {
            "ZEnable", "FillMode", "ShadeMode", "ZWriteEnable", "AlphaTestEnable", "LastPixel", "SrcBlend",
            "DestBlend", "CullMode", "ZFunc", "AlphaRef", "AlphaFunc", "DitherEnable", "AlphaBlendEnable",
            "FogEnable", "SpecularEnable", "FogColor", "FogTableMode", "FogStart", "FogEnd", "FogDensity",
            "RangeFogEnable", "StencilEnable", "StencilFail", "StencilZFail", "StencilPass", "StencilFunc",
            "StencilRef", "StencilMask", "StencilWriteMask", "TextureFactor", "Wrap0", "Wrap1", "Wrap2", "Wrap3",
            "Wrap4", "Wrap5", "Wrap6", "Wrap7", "Wrap8", "Wrap9", "Wrap10", "Wrap11", "Wrap12", "Wrap13", "Wrap14",
            "Wrap15", "Clipping", "Lighting", "Ambient", "FogVertexMode", "ColorVertex", "LocalViewer",
            "NormalizeNormals", "DiffuseMaterialSource", "SpecularMaterialSource", "AmbientMaterialSource",
            "EmissiveMaterialSource", "VertexBlend", "ClipPlaneEnable", "PointSize", "PointSize_Min",
            "PointSize_Max", "PointSpriteEnable", "PointScaleEnable", "PointScale_A", "PointScale_B", "PointScale_C",
            "MultiSampleAntialias", "MultiSampleMask", "PatchEdgeStyle", "DebugMonitorToken",
            "IndexedVertexBlendEnable", "ColorWriteEnable", "TweenFactor", "BlendOp", "PositionDegree",
            "NormalDegree", "ScissorTestEnable", "SlopeScaleDepthBias", "AntialiasedLineEnable",
            "MinTessellationLevel", "MaxTessellationLevel", "AdaptiveTess_X", "AdaptiveTess_Y", "AdaptiveTess_Z",
            "AdaptiveTess_W", "EnableAdaptiveTessellation", "TwoSidedStencilMode", "CCW_StencilFail",
            "CCW_StencilZFail", "CCW_StencilPass", "CCW_StencilFunc", "ColorWriteEnable1", "ColorWriteEnable2",
            "ColorWriteEnable3", "BlendFactor", "SRGBWriteEnable", "DepthBias", "SeparateAlphaBlendEnable",
            "SrcBlendAlpha", "DestBlendAlpha", "BlendOpAlpha", "ColorOp", "ColorArg0", "ColorArg1", "ColorArg2",
            "AlphaOp", "AlphaArg0", "AlphaArg1", "AlphaArg2", "ResultArg", "BumpEnvMat00", "BumpEnvMat01",
            "BumpEnvMat10", "BumpEnvMat11", "TexCoordIndex", "BumpEnvLScale", "BumpEnvLOffset",
            "TextureTransformFlags", "Constant", "PatchSegments", "FVF", "ProjectionTransform", "ViewTransform",
            "WorldTransform", "TextureTransform", "MaterialDiffuse", "MaterialAmbient", "MaterialSpecular",
            "MaterialEmissive", "MaterialPower", "LightType", "LightDiffuse", "LightSpecular", "LightAmbient",
            "LightPosition", "LightDirection", "LightRange", "LightFalloff", "LightAttenuation0",
            "LightAttenuation1", "LightAttenuation2", "LightTheta", "LightPhi", "LightEnable", "VertexShader",
            "PixelShader", "VertexShaderConstantF", "VertexShaderConstantB", "VertexShaderConstantI",
            "VertexShaderConstant", "VertexShaderConstant1", "VertexShaderConstant2", "VertexShaderConstant3",
            "VertexShaderConstant4", "PixelShaderConstantF", "PixelShaderConstantB", "PixelShaderConstantI",
            "PixelShaderConstant", "PixelShaderConstant1", "PixelShaderConstant2", "PixelShaderConstant3",
            "PixelShaderConstant4", "Texture", "AddressU", "AddressV", "AddressW", "BorderColor", "MagFilter",
            "MinFilter", "MipFilter", "MipMapLodBias", "MaxMipLevel", "MaxAnisotropy", "SRGBTexture", "ElementIndex",
            "DMAPOffset", "Sampler"
    };

    /** States whose value Direct3D passes as the bits of a float. */
    private static final int[] FLOAT_STATES = {
            18, 19, 20, 60, 61, 62, 65, 66, 67, 74, 79, 81, 82, 83, 84, 85, 86, 98, 112, 113, 114, 115, 117, 118,
            131, 138, 139, 140, 141, 142, 143, 144, 148, 151, 152, 153, 154, 155, 156, 159, 160, 161, 162, 163
    };

    public static final int ZENABLE = 0;
    public static final int FILL_MODE = 1;
    public static final int SHADE_MODE = 2;
    public static final int ZWRITE_ENABLE = 3;
    public static final int ALPHA_TEST_ENABLE = 4;
    public static final int SRC_BLEND = 6;
    public static final int DEST_BLEND = 7;
    public static final int CULL_MODE = 8;
    public static final int ZFUNC = 9;
    public static final int ALPHA_REF = 10;
    public static final int ALPHA_FUNC = 11;
    public static final int ALPHA_BLEND_ENABLE = 13;
    public static final int FOG_ENABLE = 14;
    public static final int SPECULAR_ENABLE = 15;
    public static final int STENCIL_ENABLE = 22;
    public static final int STENCIL_FAIL = 23;
    public static final int STENCIL_ZFAIL = 24;
    public static final int STENCIL_PASS = 25;
    public static final int STENCIL_FUNC = 26;
    public static final int STENCIL_REF = 27;
    public static final int STENCIL_MASK = 28;
    public static final int STENCIL_WRITE_MASK = 29;
    public static final int TEXTURE_FACTOR = 30;
    public static final int LIGHTING = 48;
    public static final int AMBIENT = 49;
    public static final int COLOR_VERTEX = 51;
    public static final int NORMALIZE_NORMALS = 53;
    public static final int DIFFUSE_MATERIAL_SOURCE = 54;
    public static final int SPECULAR_MATERIAL_SOURCE = 55;
    public static final int AMBIENT_MATERIAL_SOURCE = 56;
    public static final int EMISSIVE_MATERIAL_SOURCE = 57;
    public static final int VERTEX_BLEND = 58;
    public static final int INDEXED_VERTEX_BLEND_ENABLE = 72;
    public static final int COLOR_WRITE_ENABLE = 73;
    public static final int BLEND_OP = 75;
    public static final int SLOPE_SCALE_DEPTH_BIAS = 79;
    public static final int TWO_SIDED_STENCIL_MODE = 88;
    public static final int CCW_STENCIL_FAIL = 89;
    public static final int CCW_STENCIL_ZFAIL = 90;
    public static final int CCW_STENCIL_PASS = 91;
    public static final int CCW_STENCIL_FUNC = 92;
    public static final int DEPTH_BIAS = 98;
    public static final int SEPARATE_ALPHA_BLEND_ENABLE = 99;
    public static final int SRC_BLEND_ALPHA = 100;
    public static final int DEST_BLEND_ALPHA = 101;
    public static final int BLEND_OP_ALPHA = 102;
    public static final int COLOR_OP = 103;
    public static final int COLOR_ARG0 = 104;
    public static final int COLOR_ARG1 = 105;
    public static final int COLOR_ARG2 = 106;
    public static final int ALPHA_OP = 107;
    public static final int ALPHA_ARG0 = 108;
    public static final int ALPHA_ARG1 = 109;
    public static final int ALPHA_ARG2 = 110;
    public static final int RESULT_ARG = 111;
    public static final int BUMP_ENV_MAT00 = 112;
    public static final int BUMP_ENV_MAT01 = 113;
    public static final int BUMP_ENV_MAT10 = 114;
    public static final int BUMP_ENV_MAT11 = 115;
    public static final int TEX_COORD_INDEX = 116;
    public static final int BUMP_ENV_LSCALE = 117;
    public static final int BUMP_ENV_LOFFSET = 118;
    public static final int TEXTURE_TRANSFORM_FLAGS = 119;
    public static final int TEXTURE_TRANSFORM = 126;
    public static final int MATERIAL_DIFFUSE = 127;
    public static final int MATERIAL_AMBIENT = 128;
    public static final int MATERIAL_SPECULAR = 129;
    public static final int MATERIAL_EMISSIVE = 130;
    public static final int MATERIAL_POWER = 131;
    public static final int LIGHT_ENABLE = 145;
    public static final int VERTEX_SHADER = 146;
    public static final int PIXEL_SHADER = 147;
    public static final int TEXTURE = 164;
    public static final int ADDRESS_U = 165;
    public static final int ADDRESS_V = 166;
    public static final int ADDRESS_W = 167;
    public static final int BORDER_COLOR = 168;
    public static final int MAG_FILTER = 169;
    public static final int MIN_FILTER = 170;
    public static final int MIP_FILTER = 171;
    public static final int MIP_MAP_LOD_BIAS = 172;
    public static final int MAX_MIP_LEVEL = 173;
    public static final int MAX_ANISOTROPY = 174;
    public static final int SRGB_TEXTURE = 175;
    public static final int ELEMENT_INDEX = 176;
    public static final int SAMPLER = 178;

    private static final BitSet FLOATS = new BitSet();
    private static final Map<String, Integer> IDS = new HashMap<>();

    static {
        for (int state : FLOAT_STATES) {
            FLOATS.set(state);
        }
        for (int i = 0; i < NAMES.length; i++) {
            IDS.put(NAMES[i].toLowerCase(Locale.ROOT), i);
        }
    }

    private FxState() {
    }

    /**
     * Returns the name of a state, e.g. {@code ZWriteEnable}.
     */
    public static String name(int id) {
        return id >= 0 && id < NAMES.length ? NAMES[id] : "State" + id;
    }

    /**
     * Returns the identifier of a state name (case-insensitive), or -1.
     */
    public static int find(String name) {
        return IDS.getOrDefault(name.toLowerCase(Locale.ROOT), -1);
    }

    /**
     * Whether the state takes a float, so that integer data for it is the bits of a float.
     */
    public static boolean isFloat(int id) {
        return FLOATS.get(id);
    }
}
