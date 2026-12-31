#version 330 core

layout (location = 0) in vec3 position; // Corner of the quad (game space)
layout (location = 2) in vec2 texCoord;
layout (location = 8) in vec4 color;

out vec4 fragColor;
out vec2 fragTexCoord;

uniform mat4 projection;
uniform mat4 view;
uniform mat4 model;

void main() {
    gl_Position = projection * view * model * vec4(position, 1.0);
    fragTexCoord = texCoord;
    fragColor = color;
}
