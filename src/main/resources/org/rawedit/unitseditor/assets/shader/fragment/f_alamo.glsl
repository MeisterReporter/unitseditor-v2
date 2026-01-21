// fragment.glsl
#version 330 core

in vec3 fragNormal;
in vec2 fragTexCoord;
in vec3 fragPosition;

out vec4 FragColor;

uniform vec3 lightPos;
uniform vec3 viewPos;
uniform vec3 lightColor;
uniform vec3 objectColor;

uniform sampler2D texture_diffuse;
uniform bool useTexture;

void main() {
    // Ambient
    float ambientStrength = 0.3;
    vec3 ambient = ambientStrength * lightColor;

    // Diffuse
    vec3 norm = normalize(fragNormal);
    vec3 lightDir = normalize(lightPos - fragPosition);
    float diff = max(dot(norm, lightDir), 0.0);
    vec3 diffuse = diff * lightColor;

    // Specular
    float specularStrength = 0.5;
    vec3 viewDir = normalize(viewPos - fragPosition);
    vec3 reflectDir = reflect(-lightDir, norm);
    float spec = pow(max(dot(viewDir, reflectDir), 0.0), 32);
    vec3 specular = specularStrength * spec * lightColor;

    // Texture oder Farbe
    vec3 color;
    if (useTexture) {
        color = texture(texture_diffuse, fragTexCoord).rgb;
    } else {
        color = objectColor;
    }

    vec3 result = (ambient + diffuse + specular) * color;
    FragColor = vec4(result.bgr, 1.0);
}