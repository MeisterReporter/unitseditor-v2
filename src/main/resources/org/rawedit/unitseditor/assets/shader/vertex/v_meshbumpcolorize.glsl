// v_meshbumpcolorize.glsl
#version 330 core

layout (location = 0) in vec3 aPosition;
layout (location = 1) in vec3 aNormal;
layout (location = 2) in vec2 aTexCoord;

out vec3 fragNormal;
out vec2 fragTexCoord;
out vec3 fragPosition;

uniform mat4 model;
uniform mat4 view;
uniform mat4 projection;
uniform vec4 UVOffset;

void main() {
    vec4 worldPos = model * vec4(aPosition, 1.0);
    fragPosition = worldPos.xyz;

    // Transform normal to world space
    fragNormal = mat3(transpose(inverse(model))) * aNormal;

    fragTexCoord = aTexCoord + UVOffset.xy;

    gl_Position = projection * view * worldPos;
}