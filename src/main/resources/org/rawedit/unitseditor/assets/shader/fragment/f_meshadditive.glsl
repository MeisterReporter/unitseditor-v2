// f_meshadditive.glsl
#version 330 core

// Inputs from vertex shader
in vec3 fragNormal;
in vec2 fragTexCoord;
in vec3 fragPosition;

// Output color for the fragment
out vec4 FragColor;

// Lighting and color uniforms (not all used in this simple shader)
uniform vec3 lightPos;
uniform vec3 viewPos;
uniform vec3 lightColor;
uniform vec4 Color;

// Base texture sampler
uniform sampler2D BaseTexture;

void main() {
    // Sample the base texture and modulate with the provided Color.
    // This shader performs a simple additive/textured multiply and
    // intentionally does not perform per-pixel lighting.
    vec4 texColor = texture(BaseTexture, fragTexCoord);

    vec4 result = texColor * Color;
    FragColor = vec4(result.bgr, result.a);
}