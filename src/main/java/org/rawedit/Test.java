package org.rawedit;

import org.joml.Vector2f;

public class Test {

    public static int textureIndex = 4;
    public static int tilesX = 16;
    public static int tilesY = 16;

    public static void main(String[] args) {
        int index = textureIndex;
        int totalTiles = tilesX * tilesY;
        index = Math.clamp(index, 0, totalTiles - 1);

        // Calculate tile position in grid
        int tileX = index % tilesX;
        int tileY = (index / tilesX);  // Flip Y (sprites start top-left)

        // Calculate UV offset and scale for this tile
        float tileWidth = 1.0f / (float) tilesX;
        float tileHeight = 1.0f / (float) tilesY;

        System.out.println("U " + (tileX * tileWidth * 2048));
        System.out.println("V " + (tileY * tileHeight * 2048));
    }
}
