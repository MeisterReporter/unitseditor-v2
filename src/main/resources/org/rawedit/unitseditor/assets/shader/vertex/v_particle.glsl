#version 330 core

layout(location = 0) in vec3 position;
layout(location = 1) in vec4 color;
layout(location = 2) in float size;
layout(location = 3) in float textureIndex;

out vec4 fragColor;
out float fragTextureIndex;

uniform mat4 projection;
uniform mat4 view;
uniform mat4 model;

void main() {
    vec4 worldPos = model * vec4(position, 1.0);
    vec4 viewPos = view * worldPos;
    gl_Position = projection * viewPos;

    // Calculate distance-based size (perspective-correct)
    float distance = length(viewPos.xyz);
    float pointSize = size * 100.0 / distance;
    gl_PointSize = pointSize;

    fragTextureIndex = textureIndex;
    fragColor = color;
}