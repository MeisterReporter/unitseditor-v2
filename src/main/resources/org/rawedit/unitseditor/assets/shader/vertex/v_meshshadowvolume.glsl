// v_meshshadowvolume.glsl
#version 330 core

layout (location = 0) in vec3 aPosition;
layout (location = 1) in vec3 aNormal;
layout (location = 2) in vec2 aTexCoord;

out vec4 color;

uniform mat4 model;
uniform mat4 view;
uniform mat4 projection;

uniform vec3 lightDirObj;
uniform float extrusionDist;
uniform vec4 debugColor;

void main() {
    vec3 objPos = aPosition;
    float ndotl = dot(aNormal, lightDirObj);

    color = debugColor;

    if (ndotl < 0.0) {
        objPos -= extrusionDist * lightDirObj;
        color = 0.3 * debugColor;
    }

    gl_Position = projection * view * model * vec4(objPos, 1.0);
}