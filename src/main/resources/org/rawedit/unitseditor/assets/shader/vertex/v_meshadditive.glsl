// v_meshadditive.glsl
#version 330 core

// Vertex attributes
layout (location = 0) in vec3 aPosition;
layout (location = 1) in vec3 aNormal;
layout (location = 2) in vec2 aTexCoord;

// Outputs to fragment shader
out vec3 fragNormal;
out vec2 fragTexCoord;
out vec3 fragPosition;

// Transformation matrices and animation uniforms
uniform mat4 model;
uniform mat4 view;
uniform mat4 projection;
uniform float time;
uniform vec4 UVScrollRate;

void main() {
    // Compute world-space position and pass to fragment shader
    vec4 worldPos = model * vec4(aPosition, 1.0);
    fragPosition = worldPos.xyz;

    // Transform normal into world space (using inverse-transpose of model matrix)
    fragNormal = mat3(transpose(inverse(model))) * aNormal;

    // Animate texture coordinates using time and a provided scroll rate (xy components)
    fragTexCoord = aTexCoord + time * UVScrollRate.xy;

    // Final clip-space position
    gl_Position = projection * view * worldPos;
}