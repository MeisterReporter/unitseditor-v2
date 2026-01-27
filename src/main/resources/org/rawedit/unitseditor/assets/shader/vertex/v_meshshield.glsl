// v_meshshield.glsl
#version 330 core

// Vertex inputs
layout (location = 0) in vec3 aPosition;
layout (location = 1) in vec3 aNormal;
layout (location = 2) in vec2 aTexCoord;
// TODO: Vertex Colors are currently not supported
// layout (location = 3) in vec4 aColor;

// Outputs to fragment shader
out vec2 fragTexBase;
out vec2 fragTexWave;
out vec2 fragTexDistort;
// MeshShield specific outputs
out vec4 fragVertexColor;
out vec3 fragNormalView;
out vec3 fragViewDir;

uniform mat4 model;
uniform mat4 view;
uniform mat4 projection;
uniform float time;

// MeshShield-specific UV scales and scroll rates
uniform float BaseUVScale;
uniform float WaveUVScale;
uniform float DistortUVScale;
uniform float BaseUVScrollRate;
uniform float WaveUVScrollRate;
uniform float DistortUVScrollRate;

uniform vec4 Color;

void main() {
    // Compute view-space position for this vertex
    vec4 viewPos = view * model * vec4(aPosition, 1.0);

    // Prepare vectors for the fragment shader:
    // In view space the camera is at (0,0,0), so the view direction is simply -position.
    fragViewDir = -viewPos.xyz;

    // Transform normal into view space correctly (use inverse-transpose of view*model)
    fragNormalView = mat3(transpose(inverse(view * model))) * aNormal;

    // Vertex color placeholder (currently not provided per-vertex)
    fragVertexColor = vec4(1, 1, 1, 1);

    // Animate UV coordinates separately for base, distortion and wave maps.
    fragTexBase = (BaseUVScale * aTexCoord);
    fragTexBase.y += time * BaseUVScrollRate;

    fragTexDistort = (WaveUVScale * aTexCoord);
    fragTexDistort.y += time * WaveUVScrollRate;

    fragTexWave = (DistortUVScale * aTexCoord);
    fragTexWave.y += time * DistortUVScrollRate;

    // Output clip-space position
    gl_Position = projection * viewPos;
}