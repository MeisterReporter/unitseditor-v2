// f_aldefault.glsl
#version 330 core

in vec3 fragNormal;
in vec2 fragTexCoord;
in vec3 fragPosition;

out vec4 FragColor;

uniform vec3 lightPos;
uniform vec3 viewPos;
uniform vec3 lightColor;
uniform vec3 objectColor;

void main() {
    // A material without a shader is plain green, as in the engine
    FragColor = vec4(0, 1.0, 0, 1.0);
}