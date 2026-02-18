#version 330 core

in vec4 fragColor;
in vec2 fragTexCoord;
in float fragTextureIndex;
in float fragLighting;

out vec4 outColor;

uniform sampler2D particleTexture;
uniform bool useTexture;
uniform vec3 lightColor;
uniform int tilesX;
uniform int tilesY;
uniform bool diffuseLighting;

void main() {
    vec4 finalColor;
    if (useTexture) {
        // Calculate sprite sheet UV coordinates
        int index = int(fragTextureIndex);
        int totalTiles = tilesX * tilesY;
        index = clamp(index, 0, totalTiles - 1);

        // Calculate tile position in grid
        int tileX = index % tilesX;
        int tileY = index / tilesX;

        // Calculate UV offset and scale for this tile
        float tileWidth = 1.0 / float(tilesX);
        float tileHeight = 1.0 / float(tilesY);

        // Map fragTexCoord (0-1) to the specific tile
        vec2 tileUV = vec2(
        float(tileX) * tileWidth + fragTexCoord.x * tileWidth,
        float(tileY) * tileHeight + fragTexCoord.y * tileHeight
        );

        // Sample texture at calculated UV
        vec4 texColor = texture(particleTexture, tileUV);
        finalColor = texColor * fragColor * vec4(lightColor, 1.0);
    } else {
        // Procedural circle for non-textured particles
        vec2 coord = fragTexCoord - vec2(0.5);
        float dist = length(coord);

        if (dist > 0.5) {
            discard;
        }

        // Soft edge falloff
        float alpha = 1.0 - smoothstep(0.3, 0.5, dist);
        finalColor = vec4(fragColor.rgb * lightColor.rgb, fragColor.a * alpha);
    }

    if (diffuseLighting) {
        // Apply lighting
        // fragLighting ranges from 0.0 (facing away) to 1.0 (facing light)
        // We darken particles that face away from light
        float minBrightness = 0.3;
        float lightingFactor = mix(minBrightness, 1.0, fragLighting);
        finalColor.rgb *= lightingFactor;
    }

    outColor = finalColor.bgra;
}