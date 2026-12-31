// f_meshalpha.glsl
#version 330 core

// Interpolated inputs from the vertex shader
in vec3 fragNormal;
in vec2 fragTexCoord;
in vec3 fragPosition;

// Final fragment color output
out vec4 FragColor;

// Lighting and material uniforms (not all are strictly required by this simple shader)
uniform vec3 lightPos;
uniform vec3 viewPos;
uniform vec3 lightColor;

uniform vec4 Emissive;
uniform vec4 Diffuse;
uniform vec4 Specular;
uniform float Shininess;

// Base texture for surface color
uniform sampler2D BaseTexture;

void main() {
    // Normalize vectors for correct lighting calculations
    vec3 N = normalize(fragNormal);
    vec3 L = normalize(lightPos - fragPosition);
    vec3 V = normalize(viewPos - fragPosition);

    // Diffuse lighting (Lambertian)
    // How strongly the light hits the surface
    float diffFactor = max(dot(N, L), 0.0);
    vec3 diffuseLight = diffFactor * lightColor;

    // Specular highlight (Blinn-Phong)
    // H is the half-vector between light and view directions
    vec3 H = normalize(L + V);
    float specFactor = pow(max(dot(N, H), 0.0), Shininess);
    vec3 specularLight = Specular.rgb * specFactor * lightColor;

    vec4 texel = texture(BaseTexture, fragTexCoord);

    // Recreate the "2xDiffuse" formula used in the original engine/codebase:
    // Original: pixel.rgb = texel.rgb * In.Diff * 2.0f
    // Where In.Diff was: Diffuse * diff_light + Emissive
    vec3 finalDiffuse = (Diffuse.rgb * diffuseLight) + Emissive.rgb;
    vec3 finalRGB = texel.rgb * finalDiffuse * 2.0;

    // Add specular contribution
    finalRGB += specularLight;

    // Alpha (transparency) calculation:
    // Original: pixel.a = texel.a * In.Diff.a
    float finalAlpha = texel.a * Diffuse.a;

    FragColor = vec4(finalRGB, finalAlpha);
}