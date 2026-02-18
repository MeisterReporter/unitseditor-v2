#version 330 core

layout (location = 0) in vec3 position;       // Particle center position (world space)
layout (location = 1) in vec4 color;          // Particle color
layout (location = 2) in float size;          // Particle size
layout (location = 3) in float textureIndex;  // Sprite index
layout (location = 4) in vec2 vertexOffset;   // Corner offset (-1,-1), (1,-1), (1,1), (-1,1)
layout (location = 5) in float rotation;      // Rotation angle in radians

out vec4 fragColor;
out vec2 fragTexCoord;
out float fragTextureIndex;
out float fragLighting;

uniform mat4 projection;
uniform mat4 view;
uniform mat4 model;
uniform vec3 lightPos;

void main() {
    // Transform particle center to world space
    vec4 worldPos = model * vec4(position, 1.0);

    // Extract camera right and up vectors from view matrix
    // The view matrix columns are the camera's axes in world space (transposed)
    // So the rows give us the world-space directions
    vec3 cameraRight = vec3(view[0][0], view[1][0], view[2][0]);
    vec3 cameraUp = vec3(view[0][1], view[1][1], view[2][1]);

    // Billboard normal = camera forward (perpendicular to right and up)
    vec3 billboardNormal = normalize(cross(cameraRight, cameraUp));

    // Light direction from particle to light
    vec3 lightDir = normalize(lightPos - worldPos.xyz);

    // Calculate lighting: dot product between normal and light direction
    // dot = 1.0 when facing light (bright)
    // dot = -1.0 when facing away from light (dark)
    // Remap from [-1, 1] to [0, 1] for lighting intensity
    float dotProduct = dot(billboardNormal, lightDir);
    fragLighting = dotProduct * 0.5 + 0.5;  // Map [-1,1] to [0,1]

    // Apply rotation to vertex offset
    float cosRot = cos(rotation);
    float sinRot = sin(rotation);
    vec2 rotatedOffset = vec2(
    vertexOffset.x * cosRot - vertexOffset.y * sinRot,
    vertexOffset.x * sinRot + vertexOffset.y * cosRot
    );

    // Build billboard quad in world space
    vec3 billboardPos = worldPos.xyz + cameraRight * rotatedOffset.x * size + cameraUp * rotatedOffset.y * size;

    // Transform to clip space
    gl_Position = projection * view * vec4(billboardPos, 1.0);

    // Convert vertex offset (-1 to 1) to texture coordinates (0 to 1)
    fragTexCoord = vertexOffset * 0.5 + 0.5;

    fragColor = color;
    fragTextureIndex = textureIndex;
}