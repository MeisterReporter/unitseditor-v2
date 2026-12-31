// f_meshgloss.glsl
#version 330 core

// Inputs from Vertex Shader
in vec3 fragNormal;
in vec2 fragTexCoord;
in vec3 fragPosition;

// Output
out vec4 FragColor;

uniform vec3 lightPos;
uniform vec3 viewPos;
uniform vec3 lightColor;

// Material Properties
uniform vec4 Emissive;
uniform vec4 Diffuse;
uniform vec4 Specular;
uniform float Shininess;

uniform sampler2D BaseTexture;

void main() {
    // Normalize interpolated vectors
    vec3 N = normalize(fragNormal);
    vec3 L = normalize(lightPos - fragPosition);
    vec3 V = normalize(viewPos - fragPosition);

    vec4 texel = texture(BaseTexture, fragTexCoord);

    // Extract the Gloss value from the Alpha channel
    float glossMask = texel.a;

    // Diffuse Lighting (Lambert)
    float diffFactor = max(dot(N, L), 0.0);
    vec3 diffuseLight = diffFactor * lightColor;

    // Specular Lighting (Blinn-Phong)
    vec3 H = normalize(L + V); // Halfway vector
    float specFactor = pow(max(dot(N, H), 0.0), Shininess);

    // Apply the Gloss Mask to the specular light!
    vec3 specularLight = Specular.rgb * specFactor * lightColor * glossMask;

    // Calculate Final EaW "2x Diffuse" Color
    // Original HLSL: diffuse = In.Diff.rgb * base_texel.rgb * 2.0;
    vec3 finalDiffuse = (Diffuse.rgb * diffuseLight) + Emissive.rgb;
    vec3 finalRGB = texel.rgb * finalDiffuse * 2.0;

    finalRGB += specularLight;

    FragColor = vec4(finalRGB, 1.0);
}