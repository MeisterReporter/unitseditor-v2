#version 330 core

in vec4 fragColor;
in float fragTextureIndex;
out vec4 outColor;

uniform sampler2D particleTexture;
uniform bool useTexture;
uniform int tilesX;  // Number of sprites horizontally
uniform int tilesY;  // Number of sprites horizontally

void main() {
    // Soft edge falloff
    vec2 coord = gl_PointCoord - vec2(0.5);
    float dist = length(coord);
    float alpha = 1.0 - smoothstep(0.3, 0.5, dist);

    vec4 finalColor;
    if (useTexture) {
        // Calculate sprite sheet UV coordinates
        int index = int(fragTextureIndex);
        int totalTiles = tilesX * tilesY;
        index = clamp(index, 0, totalTiles - 1);

        // Calculate tile position in grid
        // Starting at top-left with index 0
        int tileX = index % tilesX;
        int tileY = index / tilesX;

        // Calculate UV offset and scale for this tile
        float tileWidth = 1.0 / float(tilesX);
        float tileHeight = 1.0 / float(tilesY);

        // Map gl_PointCoord (0-1) to the specific tile
        vec2 tileUV = vec2(
        float(tileX) * tileWidth + gl_PointCoord.x * tileWidth,
        float(tileY) * tileHeight + (1.0 - gl_PointCoord.y) * tileHeight
        );

        // Sample texture at calculated UV
        vec4 texColor = texture(particleTexture, tileUV);
        finalColor = texColor * fragColor;
    } else {
        // Use procedural circle
        finalColor = vec4(fragColor.rgb, fragColor.a * alpha);
    }

    outColor = finalColor.bgra;
}