// f_meshshield.glsl
#version 330 core

// Inputs from vertex shader
in vec4 fragVertexColor;
in vec3 fragNormalView;
in vec3 fragViewDir;

// MeshShield-specific UV inputs (base texture, wave, distortion)
in vec2 fragTexBase;
in vec2 fragTexWave;
in vec2 fragTexDistort;

// Output color for the fragment
out vec4 FragColor;

// Common uniforms (some may not be used directly here)
uniform vec3 lightPos;
uniform vec3 viewPos;
uniform vec3 lightColor;
uniform vec4 Color;

// MeshShield-specific parameters and textures
uniform float EdgeBrightness;
uniform sampler2D BaseTexture;
uniform sampler2D WaveTexture;
uniform sampler2D DistortionTexture;

void main() {
    // Normalize interpolated vectors (important for per-pixel shading).
    // Interpolated vectors from the vertex shader may not remain unit length.
    vec3 N = normalize(fragNormalView);
    vec3 V = normalize(fragViewDir);

    // Compute per-pixel edge (Fresnel-like) factor.
    // dot(N, V) gives the viewing angle: 1.0 when viewing head-on, 0.0 at grazing angles.
    float NdotV = max(dot(N, V), 0.0);

    // Invert for edge highlight (1.0 - NdotV) and add optional brightness,
    // then clamp the result to [0,1] to avoid overbright values.
    float edgeFactor = clamp((1.0 - NdotV) + EdgeBrightness, 0.0, 1.0);

    // Sample distortion texture to perturb base UVs, then sample base and wave textures.
    float DISTORT_SCALE = 0.25;
    vec4 distortionTexel = texture(DistortionTexture, fragTexDistort);
    vec2 perturbedUV = fragTexBase + (distortionTexel.xy * DISTORT_SCALE);
    vec4 baseTexel = texture(BaseTexture, perturbedUV);
    vec4 waveTexel = texture(WaveTexture, fragTexWave);

    // Combine base texture, wave effect, vertex color, global Color and edge factor.
    vec4 result = baseTexel * waveTexel * fragVertexColor * Color * edgeFactor;
    // Swizzle to BGR format
    FragColor = vec4(result.bgr, result.a);
}