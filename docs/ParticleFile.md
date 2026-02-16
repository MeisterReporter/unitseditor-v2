# Particle File Format Architecture

## Package Structure

```
org.rawedit.unitseditor.particle/
├── ParticleFile.java           # Root container (chunk 0x00000900)
├── ParticleEmitter.java         # Single emitter (chunk 0x00000700)
├── EmitterConnections.java      # Birth/death emitter links
│
├── properties/
│   ├── EmitterProperties.java   # 45+ emitter behavior fields
│   ├── PropertyGroup.java       # Interface for spawn distributions
│   ├── PropertyGroupSet.java    # Container for 3 property groups
│   ├── PropertyGroupType.java   # Enum: EXACT, BOX, CUBE, SPHERE, CYLINDER
│   ├── ExactPropertyGroup.java  # Fixed value
│   ├── BoxPropertyGroup.java    # Cube centered at origin
│   ├── CubePropertyGroup.java   # Axis-aligned bounding box
│   ├── SpherePropertyGroup.java # Spherical distribution
│   ├── CylinderPropertyGroup.java # Cylindrical distribution
│   ├── Vector3.java             # 3D vector utility
│   └── Vector4.java             # 4D vector for RGBA
│
└── track/
    ├── Track.java               # Abstract base for animation tracks
    ├── TrackSet.java            # Container for all 7 tracks
    ├── ColorTrack.java          # Byte-based track (0-255)
    ├── FloatTrack.java          # Float-based track
    ├── InterpolationType.java   # Enum: LINEAR, SMOOTH, STEP
    └── Keyframe.java            # Time-value pair

```

## Class Relationships

```
ParticleFile
  └── List<ParticleEmitter>
        ├── EmitterProperties (45+ fields)
        ├── PropertyGroupSet
        │     ├── PropertyGroup initialSpeed
        │     └── PropertyGroup position
        ├── TrackSet
        │     ├── ColorTrack red, green, blue, alpha
        │     └── FloatTrack scale, textureIndex, rotationSpeed
        └── EmitterConnections
              ├── deathEmitterIndex: int
              └── birthEmitterIndex: int
```

## Key Design Decisions

### 1. PropertyGroup Polymorphism
- Interface `PropertyGroup` with 5 implementations
- Each type handles its own value generation logic
- Avoids massive class with unused fields

### 2. Generic Tracks
- `Track<Byte>` for color channels (0-255)
- `Track<Float>` for scale, index, rotation
- Prevents boxing overhead for byte values

### 3. Computed Lifetime Group
- Lifetime property group is redundant (always BOX type)
- Computed on-demand from `EmitterProperties.lifetime` and `randomizedLifetime`
- `PropertyGroupSet.computeLifetimeGroup()` generates it when needed

### 4. Emitter Connections
- `-1` indicates no connection
- `hasDeathEmitter()` / `hasBirthEmitter()` convenience methods

### 5. Track Evaluation
- `evaluate(float normalizedTime)` computes interpolated value
- Handles keyframes, first/last keys, and interpolation type
- Linear, Smooth (hermite), and Step interpolation

## Chunk ID Reference

| Chunk ID     | Description                    | Class                      |
|--------------|--------------------------------|----------------------------|
| `0x00000900` | Particle System Container      | ParticleFile               |
| `0x00000000` | Name                           | String                     |
| `0x00000001` | ID                             | int                        |
| `0x00000002` | Persist flag                   | boolean                    |
| `0x00000800` | Emitters Container             | List<ParticleEmitter>      |
| `0x00000700` | Emitter Container              | ParticleEmitter            |
| `0x00000016` | Emitter Name                   | String                     |
| `0x00000003` | Color Texture                  | String                     |
| `0x00000045` | Bump/Depth Texture             | String                     |
| `0x00000002` | Properties (in emitter)        | EmitterProperties          |
| `0x00000029` | Property Groups                | PropertyGroupSet           |
| `0x00001100` | Property Group Container       | PropertyGroup              |
| `0x00001101` | Property Group Data            | type + fields              |
| `0x00000001` | Tracks Container               | TrackSet                   |
| `0x00000000` | Track Properties               | firstKey, lastKey, interp. |
| `0x00000001` | Track Data                     | List<Keyframe>             |
| `0x00000036` | Connections                    | EmitterConnections         |

## Mini-Chunk Reference (within chunks)

| ID   | Description        | Type   |
|------|--------------------|--------|
| `02` | First Key (color)  | byte   |
| `03` | Last Key (color)   | byte   |
| `02` | First Key (float)  | float  |
| `03` | Last Key (float)   | float  |
| `04` | Interpolation Type | int    |
| `05` | Keyframe Time      | float  |
| `02` | Keyframe Value     | int    |
| `37` | Death Emitter      | int    |
| `39` | Birth Emitter      | int    |

## Notes

- Color tracks use byte values (0-255), stored as unsigned
- Float tracks use standard 32-bit floats
- Property groups define spawn randomization (position, speed)
- Tracks define animation over particle lifetime (color, scale, rotation)
- Keyframes are sorted by time before evaluation
- Hermite interpolation provides smooth curves between keyframes
