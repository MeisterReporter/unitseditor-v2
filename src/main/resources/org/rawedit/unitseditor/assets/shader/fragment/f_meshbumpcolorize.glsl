// f_meshbumpcolorize.glsl
#version 330 core

in vec3 fragNormal;
in vec2 fragTexCoord;
in vec3 fragPosition;

out vec4 FragColor;

uniform vec3 lightPos;
uniform vec3 viewPos;
uniform vec3 lightColor;
uniform vec3 objectColor;

uniform vec4 Emissive;
uniform vec4 Diffuse;
uniform vec4 Specular;
uniform float Shininess;
uniform vec4 Colorization;

uniform sampler2D BaseTexture;
uniform sampler2D NormalTexture;

void main() {
    // Sample Color Map
    vec4 colorMapSample = texture(BaseTexture, fragTexCoord);
    // Sample normal map (RGBA: RGB=Normal, A=Specular)
    vec4 normalMapSample = texture(NormalTexture, fragTexCoord);

    // Apply Faction Colorization
    // The baseTexel.a determines how much faction color is applied.
    vec3 factionColor = Colorization.rgb * colorMapSample.rgb;
    vec3 surfaceColor = mix(colorMapSample.rgb, factionColor, colorMapSample.a);

    // Default specular
    float specularIntensity = 0.5;
    // Get normal from normal map or use vertex normal
    // Calculate TBN matrix in fragment shader using derivatives
    vec3 Q1 = dFdx(fragPosition);
    vec3 Q2 = dFdy(fragPosition);
    vec2 st1 = dFdx(fragTexCoord);
    vec2 st2 = dFdy(fragTexCoord);

    vec3 N = normalize(fragNormal);
    vec3 T = normalize(Q1 * st2.t - Q2 * st1.t);
    vec3 B = -normalize(cross(N, T));
    mat3 TBN = mat3(T, B, N);

    // Normal Mapping
    // Normal maps are stored in [0, 1] range. We must unpack them to [-1, 1].
    // Original HLSL: 2.0f*(normalTexel.rgb - 0.5f) [cite: 174]
    vec3 tangentNormal = normalMapSample.rgb * 2.0 - 1.0;

    // Transform the normal from tangent space to world space using the TBN matrix.
    vec3 O = normalize(TBN * tangentNormal);

    // Lighting Vectors
    vec3 L = normalize(lightPos - fragPosition);
    vec3 V = normalize(viewPos - fragPosition);

    // Diffuse Lighting
    float diffFactor = max(dot(O, L), 0.0);
    vec3 diffuseLight = diffFactor * lightColor;

    // Specular Lighting with Gloss Mask
    vec3 H = normalize(L + V); // Halfway vector
    float specFactor = pow(max(dot(O, H), 0.0), Shininess);

    // Specular is modulated by the normal map's alpha channel (gloss)
    vec3 specularLight = Specular.rgb * specFactor * lightColor * normalMapSample.a;

    // Put it all together (EaW 2x Diffuse Formula)
    vec3 finalDiffuse = (Diffuse.rgb * diffuseLight) + Emissive.rgb;
    vec3 finalRGB = surfaceColor * finalDiffuse * 2.0;

    // Add specular on top
    finalRGB += specularLight;

    FragColor = vec4(finalRGB.bgr, 1.0);
}