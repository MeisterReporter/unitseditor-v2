package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.opengl.GL;
import org.rawedit.unitseditor.petroglyph.files.fx.FxPassState;

import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT;
import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT;
import static org.lwjgl.opengl.GL33.*;

/**
 * Sets Direct3D render and sampler states in OpenGL. The projection keeps Direct3D's meaning of front faces: clockwise
 * triangles are the back faces of OpenGL.
 */
public final class RenderStates {

    /** One step of a 24 bit depth buffer. Direct3D's depth bias is a depth, OpenGL counts such steps. */
    private static final float DEPTH_STEPS = 1 << 24;

    private static final Map<String, Integer> samplers = new HashMap<>();
    private static float maxAnisotropy = -1f;

    /** Draws edges instead of filled triangles. */
    private static boolean wireframe = false;

    private RenderStates() {
    }

    /**
     * Sets the states of a pass.
     *
     * @param blendedNoDepth keeps passes that blend from writing depth unless they ask for it
     */
    static void apply(FxPassState state, boolean blendedNoDepth) {
        toggle(GL_DEPTH_TEST, state.depthTest);
        glDepthFunc(compareOf(state.depthFunction));
        glDepthMask(state.depthWrite && !(blendedNoDepth && state.blend && !state.depthWriteAssigned));

        toggle(GL_BLEND, state.blend);
        if (state.blend) {
            glBlendFunc(blendFactorOf(state.sourceBlend), blendFactorOf(state.destinationBlend));
            glBlendEquation(switch (state.blendOperation) {
                case 2 -> GL_FUNC_SUBTRACT;
                case 3 -> GL_FUNC_REVERSE_SUBTRACT;
                case 4 -> GL_MIN;
                case 5 -> GL_MAX;
                default -> GL_FUNC_ADD;
            });
        }

        toggle(GL_CULL_FACE, state.cull != 1);
        glCullFace(state.cull == 3 ? GL_FRONT : GL_BACK);
        glPolygonMode(GL_FRONT_AND_BACK, state.fill == 1 ? GL_POINT
                : wireframe || state.fill == 2 ? GL_LINE : GL_FILL);
        glColorMask((state.colorWriteMask & 1) != 0, (state.colorWriteMask & 2) != 0,
                (state.colorWriteMask & 4) != 0, (state.colorWriteMask & 8) != 0);

        toggle(GL_POLYGON_OFFSET_FILL, state.depthBias != 0f || state.slopeScaleDepthBias != 0f);
        glPolygonOffset(state.slopeScaleDepthBias, state.depthBias * DEPTH_STEPS);

        toggle(GL_STENCIL_TEST, state.stencil);
        if (state.stencil) {
            int[] back = state.clockwiseStencil;
            int[] front = state.twoSidedStencil ? state.counterClockwiseStencil : back;
            stencil(GL_BACK, back, state);
            stencil(GL_FRONT, front, state);
            glStencilMask(state.stencilWriteMask);
        }
    }

    private static void stencil(int face, int[] operations, FxPassState state) {
        glStencilOpSeparate(face, stencilOperationOf(operations[0]), stencilOperationOf(operations[1]),
                stencilOperationOf(operations[2]));
        glStencilFuncSeparate(face, compareOf(operations[3]), state.stencilReference, state.stencilReadMask);
    }

    /**
     * Goes back to the states the built-in shaders expect.
     */
    public static void reset() {
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LEQUAL);
        glDepthMask(true);
        glDisable(GL_BLEND);
        glBlendEquation(GL_FUNC_ADD);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);
        glFrontFace(GL_CCW);
        glPolygonMode(GL_FRONT_AND_BACK, wireframe ? GL_LINE : GL_FILL);
        glColorMask(true, true, true, true);
        glDisable(GL_POLYGON_OFFSET_FILL);
        glDisable(GL_STENCIL_TEST);
        glStencilMask(0xFFFFFFFF);
        glUseProgram(0);
        for (int unit = 0; unit < 16; unit++) {
            glBindSampler(unit, 0);
        }
        glActiveTexture(GL_TEXTURE0);
    }

    static void setWireframe(boolean on) {
        wireframe = on;
    }

    private static void toggle(int capability, boolean on) {
        if (on) {
            glEnable(capability);
        } else {
            glDisable(capability);
        }
    }

    /** {@code D3DCMPFUNC} to OpenGL. */
    private static int compareOf(int function) {
        return switch (function) {
            case 1 -> GL_NEVER;
            case 2 -> GL_LESS;
            case 3 -> GL_EQUAL;
            case 4 -> GL_LEQUAL;
            case 5 -> GL_GREATER;
            case 6 -> GL_NOTEQUAL;
            case 7 -> GL_GEQUAL;
            default -> GL_ALWAYS;
        };
    }

    /** {@code D3DBLEND} to OpenGL. The blend factor of the device is always white. */
    private static int blendFactorOf(int blend) {
        return switch (blend) {
            case 1, 15 -> GL_ZERO;
            case 3 -> GL_SRC_COLOR;
            case 4 -> GL_ONE_MINUS_SRC_COLOR;
            case 5 -> GL_SRC_ALPHA;
            case 6 -> GL_ONE_MINUS_SRC_ALPHA;
            case 7 -> GL_DST_ALPHA;
            case 8 -> GL_ONE_MINUS_DST_ALPHA;
            case 9 -> GL_DST_COLOR;
            case 10 -> GL_ONE_MINUS_DST_COLOR;
            case 11 -> GL_SRC_ALPHA_SATURATE;
            default -> GL_ONE;
        };
    }

    /** {@code D3DSTENCILOP} to OpenGL. */
    private static int stencilOperationOf(int operation) {
        return switch (operation) {
            case 2 -> GL_ZERO;
            case 3 -> GL_REPLACE;
            case 4 -> GL_INCR;
            case 5 -> GL_DECR;
            case 6 -> GL_INVERT;
            case 7 -> GL_INCR_WRAP;
            case 8 -> GL_DECR_WRAP;
            default -> GL_KEEP;
        };
    }

    // -----------
    // Samplers --
    // -----------

    /**
     * Returns the sampler object with these states. There are only a few different ones, so they are kept.
     */
    static int samplerOf(FxPassState.Sampler sampler) {
        return samplers.computeIfAbsent(sampler.key(), key -> {
            int id = glGenSamplers();
            glSamplerParameteri(id, GL_TEXTURE_WRAP_S, addressOf(sampler.address[0]));
            glSamplerParameteri(id, GL_TEXTURE_WRAP_T, addressOf(sampler.address[1]));
            glSamplerParameteri(id, GL_TEXTURE_WRAP_R, addressOf(sampler.address[2]));
            glSamplerParameteri(id, GL_TEXTURE_MAG_FILTER, sampler.magFilter <= 1 ? GL_NEAREST : GL_LINEAR);
            boolean smooth = sampler.minFilter > 1;
            glSamplerParameteri(id, GL_TEXTURE_MIN_FILTER, switch (sampler.mipFilter) {
                case 0 -> smooth ? GL_LINEAR : GL_NEAREST;
                case 1 -> smooth ? GL_LINEAR_MIPMAP_NEAREST : GL_NEAREST_MIPMAP_NEAREST;
                default -> smooth ? GL_LINEAR_MIPMAP_LINEAR : GL_NEAREST_MIPMAP_LINEAR;
            });
            glSamplerParameterf(id, GL_TEXTURE_LOD_BIAS, sampler.lodBias);
            if (sampler.maxMipLevel > 0) {
                glSamplerParameterf(id, GL_TEXTURE_MIN_LOD, sampler.maxMipLevel);
            }
            glSamplerParameterfv(id, GL_TEXTURE_BORDER_COLOR, sampler.borderColor);
            // The game's "linear" looks washed out at flat angles; its own option raises it to anisotropic as well
            if (smooth && sampler.mipFilter > 0) {
                float limit = getMaxAnisotropy();
                if (limit > 1f) {
                    glSamplerParameterf(id, GL_TEXTURE_MAX_ANISOTROPY_EXT,
                            Math.min(limit, Math.max(8f, sampler.maxAnisotropy)));
                }
            }
            return id;
        });
    }

    private static int addressOf(int address) {
        return switch (address) {
            case 2, 5 -> GL_MIRRORED_REPEAT;
            case 3 -> GL_CLAMP_TO_EDGE;
            case 4 -> GL_CLAMP_TO_BORDER;
            default -> GL_REPEAT;
        };
    }

    private static float getMaxAnisotropy() {
        if (maxAnisotropy < 0f) {
            maxAnisotropy = GL.getCapabilities().GL_EXT_texture_filter_anisotropic
                    ? glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT) : 0f;
        }
        return maxAnisotropy;
    }
}
