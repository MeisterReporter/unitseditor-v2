#version 330 core

in vec4 fragColor;
in vec2 fragTexCoord;

out vec4 outColor;

uniform sampler2D particleTexture;
uniform bool useTexture;

void main() {
    vec4 texel = useTexture ? texture(particleTexture, fragTexCoord) : vec4(1.0);
    outColor = texel * fragColor;
}
