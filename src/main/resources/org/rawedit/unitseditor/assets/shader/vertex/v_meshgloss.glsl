// v_meshgloss.glsl
#version 330 core

// Input
layout (location = 0) in vec3 aPosition;
layout (location = 1) in vec3 aNormal;
layout (location = 2) in vec2 aTexCoord;

// Output
out vec3 fragNormal;
out vec2 fragTexCoord;
out vec3 fragPosition;

uniform mat4 model;
uniform mat4 view;
uniform mat4 projection;

void main() {
    // Calculate world position for lighting calculations
    vec4 worldPos = model * vec4(aPosition, 1.0);
    fragPosition = worldPos.xyz;

    // Transform the normal into world space
    // Using the inverse transpose ensures normals stay correct even if the model is scaled unevenly.
    fragNormal = mat3(transpose(inverse(model))) * aNormal;

    fragTexCoord = aTexCoord;

    gl_Position = projection * view * worldPos;
}